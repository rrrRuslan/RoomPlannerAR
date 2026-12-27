import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';

/// The CA of the local HTTPS proxy (`docs/runbooks/backend-dev.md`), the PEM
/// file in base64: `--dart-define=DEV_CA_BASE64=...`. A release build never
/// has it: the constant is empty there, so the define is not even compiled in.
const devCaBase64 = kReleaseMode ? '' : String.fromEnvironment('DEV_CA_BASE64');

/// Trusts the CA of [base64Pem] in addition to the system ones; `null` when
/// there is nothing to add. Certificates are still verified in full.
///
/// Throws a [StateError] on a value that is not a certificate: ignoring it
/// would only show up later as "no connection".
SecurityContext? devSecurityContext(String base64Pem) {
  if (kReleaseMode || base64Pem.isEmpty) return null;
  try {
    return SecurityContext(withTrustedRoots: true)
      ..setTrustedCertificatesBytes(base64.decode(base64Pem.trim()));
  } on Exception catch (error) {
    throw StateError(
      'DEV_CA_BASE64 is not a PEM certificate in base64 '
      '(${error.runtimeType}). See docs/runbooks/backend-dev.md.',
    );
  }
}
