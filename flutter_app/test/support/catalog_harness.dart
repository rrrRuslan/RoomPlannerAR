import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'package:ar_bridge/ar_bridge.dart';
import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/platform_info.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/storage/local_text.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_image_store.dart';
import 'package:room_planner_ar/features/catalog/data/catalog_providers.dart';
import 'package:room_planner_ar/features/catalog/data/model_file_store.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';
import 'package:room_planner_ar/features/catalog/presentation/model_downloads.dart';
import 'package:room_planner_ar/features/launch/data/launch_cache.dart';
import 'package:room_planner_ar/features/launch/data/launch_providers.dart';
import 'package:room_planner_ar/features/launch/data/launch_remote.dart';
import 'package:room_planner_ar/features/launch/domain/launch_part.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';

import 'catalog_fixtures.dart';
import 'fake_ar_bridge.dart';
import 'fake_connectivity.dart';
import 'launch_fixtures.dart';

/// Waits for something that happens in real time (sockets, files).
Future<void> until(bool Function() done, [String what = 'condition']) async {
  final watch = Stopwatch()..start();
  while (!done()) {
    if (watch.elapsed > const Duration(seconds: 10)) {
      fail('timed out waiting for $what');
    }
    await Future<void>.delayed(const Duration(milliseconds: 5));
  }
}

Future<void> settle() => Future<void>.delayed(const Duration(milliseconds: 50));

/// Bytes of a model file; the check of a 3D model is [CheckingBridge].
Uint8List glb([int size = 64]) {
  final bytes = Uint8List(size);
  ByteData.sublistView(bytes).setUint32(0, 0x46546C67, Endian.little);
  return bytes;
}

/// The check of a model file by `ar_bridge`: `ready` unless [answer] is
/// replaced.
class CheckingBridge extends FakeArBridge {
  Future<ModelFileCheck> Function(String path) answer = (_) async =>
      ModelFileCheck.ready;
  final paths = <String>[];

  @override
  Future<ModelFileCheck> checkModelFile(String path) {
    paths.add(path);
    return answer(path);
  }
}

String sha(List<int> bytes) => sha256.convert(bytes).toString();

/// The smallest picture the store accepts.
const png = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1];

/// A real HTTP server on the loopback interface.
class FileServer {
  FileServer._(this._server) {
    _server.listen((request) async {
      final path = request.uri.path;
      requests.add(path);
      try {
        await (routes[path] ?? status(404))(request);
      } on Object {
        // The client went away.
      }
    });
  }

  static Future<FileServer> start() async =>
      FileServer._(await HttpServer.bind(InternetAddress.loopbackIPv4, 0));

  final HttpServer _server;
  final requests = <String>[];
  final routes = <String, Future<void> Function(HttpRequest)>{};

  Uri url(String path) => Uri.parse('http://127.0.0.1:${_server.port}$path');

  int count(String path) => requests.where((p) => p == path).length;

  static Future<void> Function(HttpRequest) body(
    List<int> bytes, {
    String? type,
  }) => (r) async {
    r.response.headers.set(
      HttpHeaders.contentTypeHeader,
      type ??
          (bytes.length > 4 && bytes[0] == 0x89
              ? 'image/png'
              : 'application/octet-stream'),
    );
    r.response.contentLength = bytes.length;
    r.response.add(bytes);
    await r.response.close();
  };

  static Future<void> Function(HttpRequest) status(int code) => (r) async {
    r.response.statusCode = code;
    await r.response.close();
  };

  /// Sends the first half, waits for [gate], then sends the rest, or drops
  /// the connection when the gate answers `false`.
  static Future<void> Function(HttpRequest) gated(
    List<int> bytes,
    Completer<bool> gate,
  ) => (r) async {
    r.response
      ..bufferOutput = false
      ..contentLength = bytes.length;
    r.response.add(bytes.sublist(0, bytes.length ~/ 2));
    await r.response.flush();
    if (await gate.future) {
      r.response.add(bytes.sublist(bytes.length ~/ 2));
      await r.response.close();
    } else {
      // Destroys the socket of an unfinished response.
      r.response.deadline = Duration.zero;
    }
  };

  Future<void> close() => _server.close(force: true);
}

class MemoryText implements LocalText {
  MemoryText([this.value]);
  String? value;

  @override
  Future<String?> read() async => value;

  @override
  Future<void> write(String next) async => value = next;
}

class RecordingInsertion implements ModelInsertion {
  final inserted = <ReadyModel>[];

  List<String> get ids => [for (final r in inserted) r.model.id];

  @override
  void insert(ReadyModel ready) => inserted.add(ready);
}

/// The catalog over in-memory launch data, a temporary directory and real
/// HTTP for files. Create it inside a test.
class CatalogHarness {
  CatalogHarness({
    bool online = true,
    this.platform = AppPlatform.android,
    Map<LaunchPart, Uint8List>? bodies,
    MemoryLaunchCache? cache,
    String? storedRoom,
    bool watchDownloads = true,

    /// The providers of the app over the directory, not the test doubles.
    bool realStorage = false,
    Directory? directory,
    List<Override> overrides = const [],
  }) : source = FakeConnectivitySource(online: online),
       cache = cache ?? MemoryLaunchCache(),
       remote = FakeLaunchRemote(bodies: bodies ?? catalogBodies()),
       room = MemoryText(storedRoom),
       directory = directory ?? Directory.systemTemp.createTempSync('catalog') {
    TestWidgetsFlutterBinding.ensureInitialized();
    // The test binding answers every request with 400 unless told not to.
    HttpOverrides.global = null;
    store = ModelFileStore(this.directory);
    images = Directory('${this.directory.path}/images')..createSync();
    if (realStorage) mockStorageChannel((_) => this.directory.path);
    container = ProviderContainer(
      overrides: [
        connectivitySourceProvider.overrideWithValue(source),
        appPlatformProvider.overrideWithValue(platform),
        launchCacheProvider.overrideWith(
          (ref) async => this.cache as LaunchCache,
        ),
        launchRemoteProvider.overrideWithValue(remote as LaunchRemote),
        dioProvider.overrideWithValue(dio),
        arBridgeProvider.overrideWithValue(bridge),
        if (!realStorage) ...[
          selectedRoomStoreProvider.overrideWithValue(room),
          modelFileStoreProvider.overrideWith((ref) async => store),
          catalogImageStoreProvider.overrideWith(
            (ref) async => CatalogImageStore(
              images,
              dio,
              slots: ref.watch(pictureSlotsProvider),
            ),
          ),
          guideIconStoreProvider.overrideWith(
            (ref) async => CatalogImageStore(
              Directory('${this.directory.path}/guide_icons')..createSync(),
              dio,
              maxFileBytes: maxGuideIconBytes,
              maxBytes: maxGuideIconStoreBytes,
              slots: ref.watch(pictureSlotsProvider),
            ),
          ),
        ],
        ...overrides,
      ],
    );
    container.listen(reconnectRetryProvider, (_, _) {});
    container.listen(isOnlineProvider, (_, _) {});
    if (watchDownloads) container.listen(modelDownloadsProvider, (_, _) {});
    addTearDown(() {
      container.dispose();
      dio.close(force: true);
      if (this.directory.existsSync()) {
        this.directory.deleteSync(recursive: true);
      }
    });
  }

  final AppPlatform platform;
  final FakeConnectivitySource source;
  final MemoryLaunchCache cache;
  final FakeLaunchRemote remote;
  final MemoryText room;
  final Directory directory;
  final dio = Dio(BaseOptions(receiveTimeout: const Duration(seconds: 5)));
  final insertion = RecordingInsertion();
  final bridge = CheckingBridge();
  late final ModelFileStore store;
  late final Directory images;
  late final ProviderContainer container;

  ModelDownloads get downloads =>
      container.read(modelDownloadsProvider.notifier);
  ModelDownloadsState get state => container.read(modelDownloadsProvider);

  ModelList openList(String category) =>
      downloads.openList(category, insertion);

  /// A new opening of a category screen.
  CategoryOpening opening(String category, [String? room]) =>
      CategoryOpening(category, room ?? kitchen, insertion);

  Future<void> launch() async {
    await until(() => container.read(isOnlineProvider).hasValue);
    await container.read(launchLoaderProvider.notifier).start();
  }

  Future<void> connect(bool online) async {
    source.set(online: online);
    await until(() => container.read(isOnlineProvider).value == online);
  }

  /// Files under the store, relative: finished ones and leftovers.
  List<String> files() => [
    for (final e in directory.listSync(recursive: true))
      if (e is File) e.path.substring(directory.path.length + 1),
  ]..sort();
}

/// Answers for the platform side of `noBackupDirectory`.
void mockStorageChannel(String? Function(MethodCall) answer) {
  const channel = MethodChannel('com.roomplannerar.flutter/storage');
  final messenger = TestWidgetsFlutterBinding.instance.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(channel, (call) async => answer(call));
  addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
}

/// A model whose file is [bytes] at [url].
CatalogModel remoteModel(
  int n,
  Uri url,
  List<int> bytes, {
  int version = 1,
  String? category,
  int? size,
  String? hash,
  ModelFormat format = ModelFormat.glb,
}) => CatalogModel(
  id: id(n),
  name: 'Model $n',
  version: version,
  categoryId: category ?? chairs,
  surface: PlacementSurface.floor,
  file: ModelFile(
    url: url,
    sizeBytes: size ?? bytes.length,
    sha256: hash ?? sha(bytes),
    format: format,
  ),
);
