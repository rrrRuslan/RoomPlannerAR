import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'connectivity.g.dart';

/// Whether the device has a network connection.
///
/// Stub: always online. Replaced by the real implementation in the
/// `add-connectivity` change.
@Riverpod(keepAlive: true)
Stream<bool> isOnline(Ref ref) => Stream<bool>.value(true);
