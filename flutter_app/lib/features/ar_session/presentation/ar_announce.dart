import 'dart:async';

import 'package:flutter/semantics.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';

/// Says [message] to a screen reader once, without moving its focus.
void arAnnounce(BuildContext context, String message) {
  unawaited(
    SemanticsService.sendAnnouncement(
      View.of(context),
      message,
      Directionality.of(context),
    ),
  );
}

/// Content that is announced when it appears or its [message] changes: a live
/// region on Android, an announcement on iOS. Nothing with [quiet].
///
/// The content is read as [message]. With [keepContent] it keeps its own
/// semantics (buttons), and both platforms get an announcement: a live region
/// without a label says nothing.
class ArAnnounced extends StatefulWidget {
  const ArAnnounced({
    required this.message,
    required this.child,
    this.quiet = false,
    this.keepContent = false,
    super.key,
  });

  final String message;
  final bool quiet;
  final bool keepContent;
  final Widget child;

  @override
  State<ArAnnounced> createState() => _ArAnnouncedState();
}

class _ArAnnouncedState extends State<ArAnnounced> {
  String? _said;

  @override
  Widget build(BuildContext context) {
    final explicit =
        widget.keepContent || announcesExplicitly(Theme.of(context).platform);
    if (explicit && !widget.quiet && _said != widget.message) {
      _said = widget.message;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) arAnnounce(this.context, widget.message);
      });
    }
    return Semantics(
      liveRegion: !explicit && !widget.quiet,
      sortKey: const OrdinalSortKey(1),
      container: true,
      label: widget.keepContent ? null : widget.message,
      excludeSemantics: !widget.keepContent,
      child: widget.child,
    );
  }
}
