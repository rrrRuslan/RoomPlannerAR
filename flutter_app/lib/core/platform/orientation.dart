import 'package:flutter/services.dart';

/// Portrait only on every screen (ADR-009, spec `device-support`, "Portrait
/// orientation only"). The native configs (Info.plist, manifest) enforce the
/// same; this keeps Flutter in line with them.
Future<void> lockPortrait() =>
    SystemChrome.setPreferredOrientations(const [DeviceOrientation.portraitUp]);
