import 'dart:convert';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/core/network/dev_ca.dart';
import 'package:room_planner_ar/core/network/dio_provider.dart';

/// A CA and a certificate for `localhost` signed by it, made for one test run.
/// No key is stored in the repository.
class TestPki {
  TestPki._(this.directory);

  factory TestPki.create() {
    final pki = TestPki._(Directory.systemTemp.createTempSync('dev_ca_test'));
    File('${pki.directory.path}/openssl.cnf').writeAsStringSync('''
[req]
distinguished_name = name
[name]
[ca]
basicConstraints = critical, CA:TRUE
keyUsage = critical, keyCertSign, cRLSign
subjectKeyIdentifier = hash
[leaf]
basicConstraints = CA:FALSE
keyUsage = critical, digitalSignature, keyEncipherment
extendedKeyUsage = serverAuth
subjectAltName = DNS:localhost
authorityKeyIdentifier = keyid
''');
    pki
      .._openssl(
        'req -x509 -newkey rsa:2048 -nodes -sha256 -days 2 '
        '-subj /CN=TEST-ONLY-CA -config openssl.cnf -extensions ca '
        '-keyout ca.key -out ca.crt',
      )
      .._openssl(
        'req -newkey rsa:2048 -nodes -sha256 -subj /CN=localhost '
        '-config openssl.cnf -keyout leaf.key -out leaf.csr',
      )
      .._openssl(
        'x509 -req -in leaf.csr -CA ca.crt -CAkey ca.key -CAcreateserial '
        '-sha256 -days 2 -extfile openssl.cnf -extensions leaf '
        '-out leaf.crt',
      );
    return pki;
  }

  final Directory directory;

  String get caBase64 =>
      base64.encode(File('${directory.path}/ca.crt').readAsBytesSync());

  SecurityContext get server => SecurityContext()
    ..useCertificateChain('${directory.path}/leaf.crt')
    ..usePrivateKey('${directory.path}/leaf.key');

  void _openssl(String arguments) {
    final result = Process.runSync(
      'openssl',
      arguments.split(' '),
      workingDirectory: directory.path,
    );
    if (result.exitCode != 0) throw StateError('openssl: ${result.stderr}');
  }
}

/// The app's own client. The test binding answers 400 to every request unless
/// its override is removed, and it installs it before each test.
Dio client(String url, {String devCa = ''}) {
  HttpOverrides.global = null;
  return createDio(url, devCa: devCa);
}

Matcher get certificateError => throwsA(
  isA<DioException>().having(
    (e) => e.error,
    'error',
    isA<HandshakeException>(),
  ),
);

void main() {
  late TestPki pki;
  late HttpServer server;
  late String url;

  setUpAll(() async {
    pki = TestPki.create();
    server = await HttpServer.bindSecure(
      InternetAddress.loopbackIPv4,
      0,
      pki.server,
    );
    server.listen((request) {
      request.response
        ..write('ok')
        ..close();
    });
    url = 'https://localhost:${server.port}';
  });

  tearDownAll(() async {
    await server.close(force: true);
    pki.directory.deleteSync(recursive: true);
  });

  test('skeleton_devCa_theGivenCaIsTrusted', () async {
    final response = await client(url, devCa: pki.caBase64).get<String>('/');

    expect(response.data, 'ok');
  });

  test('skeleton_devCa_withoutItTheCertificateIsRejected', () async {
    await expectLater(client(url).get<String>('/'), certificateError);
  });

  test('skeleton_devCa_anotherCaDoesNotHelp', () async {
    final other = TestPki.create();
    addTearDown(() => other.directory.deleteSync(recursive: true));

    await expectLater(
      client(url, devCa: other.caBase64).get<String>('/'),
      certificateError,
    );
  });

  test('skeleton_devCa_theHostNameIsStillChecked', () async {
    final dio = client('https://127.0.0.1:${server.port}', devCa: pki.caBase64);

    await expectLater(dio.get<String>('/'), certificateError);
  });

  for (final (name, value) in [
    ('notBase64', 'not base64 !'),
    ('notACertificate', base64.encode(utf8.encode('hello'))),
    ('aPathInsteadOfTheContent', '~/Desktop/roomplanner-dev-root.crt'),
  ]) {
    test('skeleton_devCa_aWrongValueIsReported_$name', () {
      expect(
        () => devSecurityContext(value),
        throwsA(
          isA<StateError>().having(
            (e) => e.message,
            'message',
            contains('DEV_CA_BASE64'),
          ),
        ),
      );
    });
  }

  test('skeleton_devCa_noValueAddsNothing', () {
    expect(devSecurityContext(''), isNull);
  });
}
