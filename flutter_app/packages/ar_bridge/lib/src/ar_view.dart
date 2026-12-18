import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'ar_bridge_channels.dart';

/// Native AR camera view embedded as a platform view.
///
/// Stub: the native side shows an empty view for now. Session control and
/// creation parameters arrive with the AR changes (`add-ar-session-setup`,
/// `add-room-scan`, `add-ar-placement`). On platforms other than Android and
/// iOS it renders nothing.
class ArView extends StatelessWidget {
  const ArView({super.key});

  /// Platform view type registered by the native plugin.
  static const String viewType = ArBridgeChannels.arViewType;

  @override
  Widget build(BuildContext context) {
    return switch (defaultTargetPlatform) {
      TargetPlatform.android => const AndroidView(
        viewType: viewType,
        creationParamsCodec: StandardMessageCodec(),
      ),
      TargetPlatform.iOS => const UiKitView(
        viewType: viewType,
        creationParamsCodec: StandardMessageCodec(),
      ),
      _ => const SizedBox.shrink(),
    };
  }
}
