import 'dart:async';

import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/network/reconnect_retry.dart';
import 'package:room_planner_ar/core/platform/connectivity.dart';
import 'package:room_planner_ar/core/platform/scan_support.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/core/ui/state_view.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_controller.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_focus.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_last_topic.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_screen.dart';
import 'package:room_planner_ar/features/launch/presentation/launch_loader.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Key of the guide in the shared reconnect-retry mechanism.
const guideReconnectKey = 'guide';

const _iconSize = 24.0;

/// The guide menu (`user-guide.md`, 2).
class GuideScreen extends ConsumerStatefulWidget {
  const GuideScreen({required this.onOpenTopic, super.key});

  /// Opens the player; completes when the user is back.
  final Future<void> Function(GuidePlayerArgs args) onOpenTopic;

  @override
  ConsumerState<GuideScreen> createState() => _GuideScreenState();
}

class _GuideScreenState extends ConsumerState<GuideScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();
  final _menu = GlobalKey<_MenuState>();
  late final ReconnectRetry _reconnect;

  /// "Retry" was pressed with no connection.
  bool _stillOffline = false;

  /// The player is opening or open: a second tap must not open another.
  bool _opening = false;

  @override
  void initState() {
    super.initState();
    _reconnect = ref.read(reconnectRetryProvider.notifier);
    // A profile that could not be read is asked for again.
    Future.microtask(() {
      if (mounted && !(ref.read(scansAvailableProvider).value ?? false)) {
        ref.invalidate(scansAvailableProvider);
      }
    });
    ref.listenManual(
      guideProvider,
      (_, next) => _awaitConnection(next is GuideOffline),
      fireImmediately: true,
    );
  }

  /// The menu without a connection loads once it is back, also when nothing
  /// else of the launch data waits for it. The registration stays after the
  /// screen: the data is as useful on the next opening.
  void _awaitConnection(bool offline) {
    Future.microtask(() {
      if (!mounted) return;
      if (!offline) {
        _reconnect.unregister(guideReconnectKey);
        return;
      }
      final loader = ref.read(launchLoaderProvider.notifier);
      _reconnect.register(guideReconnectKey, loader.retry);
    });
  }

  void _retry() {
    final started = ref.read(guideRetryProvider)();
    setState(() => _stillOffline = !started);
    // Android reads the hint itself: it is a live region.
    if (!started && announcesExplicitly(Theme.of(context).platform)) {
      catalogAnnounce(
        context,
        AppLocalizations.of(context).catalogStillOffline,
      );
    }
  }

  Future<void> _open(List<GuideTopic> topics, GuideTopic topic) async {
    if (_opening) return;
    _opening = true;
    final section = [
      for (final t in topics)
        if (t.section == topic.section) t,
    ];
    await widget.onOpenTopic((topics: section, index: section.indexOf(topic)));
    _opening = false;
    if (!mounted) return;
    // A screen reader comes back to the topic the player was on.
    final last = ref.read(guideLastTopicProvider);
    if (last != null) _menu.currentState?.focus(last);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(guideProvider);
    ref.listen(isOnlineProvider, (_, next) {
      if (next.value == true) setState(() => _stillOffline = false);
    });
    return CatalogPage(
      title: l10n.guideTitle,
      messengerKey: _messenger,
      body: switch (state) {
        GuideLoading() => const GuideSkeleton(),
        GuideOffline() => StateView.offline(
          context,
          onRetry: _retry,
          hint: _stillOffline ? l10n.catalogStillOffline : null,
        ),
        GuideError() => StateView.error(context, onRetry: _retry),
        GuideEmpty() => StateView(
          icon: Icons.help_outline,
          iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
          title: l10n.guideEmptyTitle,
          message: l10n.guideEmptyHint,
        ),
        GuideContent(:final topics) => _Menu(
          key: _menu,
          topics: topics,
          onOpen: (topic) => unawaited(_open(topics, topic)),
        ),
      },
    );
  }
}

/// Sections with their topics. New content is applied in place: the topic at
/// the top of the screen stays where it is.
class _Menu extends StatefulWidget {
  const _Menu({required this.topics, required this.onOpen, super.key});

  final List<GuideTopic> topics;
  final ValueChanged<GuideTopic> onOpen;

  @override
  State<_Menu> createState() => _MenuState();
}

class _MenuState extends State<_Menu> {
  final _scroll = ScrollController();
  final _rows = <String, GlobalKey>{};

  /// The topic a screen reader is on.
  String? _read;

  GlobalKey _key(String id) => _rows[id] ??= GlobalKey();

  void focus(String id) {
    final row = _rows[id];
    if (row != null) focusWhenUncovered(context, row);
  }

  /// Where the row of [id] is in the whole list.
  double? _offsetOf(String id) {
    final box = _rows[id]?.currentContext?.findRenderObject() as RenderBox?;
    if (box == null || !box.attached) return null;
    return RenderAbstractViewport.of(box).getOffsetToReveal(box, 0).offset;
  }

  /// Moves the list without ending a drag in progress, as `jumpTo` would.
  void _moveTo(double offset) {
    final position = _scroll.position;
    final target = offset.clamp(0.0, position.maxScrollExtent);
    position.correctBy(target - position.pixels);
    // A correction tells nobody: the list is painted again here.
    final box = _rows.values.firstOrNull?.currentContext?.findRenderObject();
    if (box == null) return;
    RenderAbstractViewport.of(box)
      ..markNeedsPaint()
      ..markNeedsSemanticsUpdate();
  }

  @override
  void didUpdateWidget(_Menu oldWidget) {
    super.didUpdateWidget(oldWidget);
    final kept = {for (final t in widget.topics) t.id};
    final old = oldWidget.topics;
    // The old rows are still laid out here.
    if (_scroll.hasClients && _scroll.offset > 0) {
      for (final topic in old) {
        final was = kept.contains(topic.id) ? _offsetOf(topic.id) : null;
        if (was == null || was < _scroll.offset) continue;
        WidgetsBinding.instance.addPostFrameCallback((_) {
          final now = _offsetOf(topic.id);
          if (now == null || !_scroll.hasClients) return;
          _moveTo(_scroll.offset + now - was);
        });
        break;
      }
    }
    // A screen reader on a topic that is gone moves to the next one.
    final read = _read;
    if (read != null && !kept.contains(read)) {
      final at = old.indexWhere((t) => t.id == read);
      final next = old.skip(at + 1).where((t) => kept.contains(t.id));
      if (at >= 0 && next.isNotEmpty) focusSemantics(_key(next.first.id));
      _read = null;
    }
    _rows.removeWhere((id, _) => !kept.contains(id));
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return SingleChildScrollView(
      controller: _scroll,
      padding: EdgeInsets.fromLTRB(
        AppSpacing.lg,
        AppSpacing.lg,
        AppSpacing.lg,
        MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final (i, section) in [
            for (final s in GuideSection.values)
              if (widget.topics.any((t) => t.section == s)) s,
          ].indexed) ...[
            if (i > 0) const SizedBox(height: AppSpacing.xl - AppSpacing.sm),
            Padding(
              padding: const EdgeInsetsDirectional.only(
                start: AppSpacing.lg,
                bottom: AppSpacing.sm,
              ),
              child: Semantics(
                header: true,
                child: Text(
                  guideSectionTitle(l10n, section),
                  style: theme.textTheme.titleSmall?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ),
            ),
            for (final topic in widget.topics)
              if (topic.section == section)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                  child: _TopicRow(
                    key: _key(topic.id),
                    topic: topic,
                    onTap: () => widget.onOpen(topic),
                    onRead: () => _read = topic.id,
                    onLeft: () {
                      if (_read == topic.id) _read = null;
                    },
                  ),
                ),
          ],
        ],
      ),
    );
  }
}

/// One topic (`user-guide.md`, 2.2 and 2.3).
class _TopicRow extends StatelessWidget {
  const _TopicRow({
    required this.topic,
    required this.onTap,
    required this.onRead,
    required this.onLeft,
    super.key,
  });

  final GuideTopic topic;
  final VoidCallback onTap;
  final VoidCallback onRead;

  /// The screen reader moved away from the row.
  final VoidCallback onLeft;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    // Above 1.3 the icon goes over the title and the chevron goes.
    final stacked = fontScaleOf(context) > 1.3;
    // The place is kept for a topic without an icon too.
    final icon = SizedBox.square(
      dimension: _iconSize,
      child: CatalogPicture(
        url: topic.iconUrl,
        guideIcon: true,
        width: _iconSize,
        tint: theme.colorScheme.onSurface,
        placeholder: false,
        fadeIn: const Duration(milliseconds: 150),
      ),
    );
    final title = LayoutBuilder(
      builder: (context, constraints) => Text(
        topic.title,
        style: theme.textTheme.titleMedium,
        textScaler: wordFitScaler(context, [
          (topic.title, theme.textTheme.titleMedium),
        ], constraints.maxWidth),
      ),
    );
    return Semantics(
      container: true,
      button: true,
      label: topic.title,
      onTap: onTap,
      onDidGainAccessibilityFocus: onRead,
      onDidLoseAccessibilityFocus: onLeft,
      excludeSemantics: true,
      child: Material(
        color: theme.colorScheme.surfaceContainer,
        borderRadius: BorderRadius.circular(AppRadius.md),
        clipBehavior: Clip.antiAlias,
        child: PressSurface(
          onTap: onTap,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 56),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: AppSpacing.lg,
                vertical: AppSpacing.md,
              ),
              child: stacked
                  ? Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      spacing: AppSpacing.sm,
                      children: [
                        icon,
                        SizedBox(width: double.infinity, child: title),
                      ],
                    )
                  : Row(
                      children: [
                        icon,
                        const SizedBox(width: AppSpacing.md),
                        Expanded(child: title),
                        const SizedBox(width: AppSpacing.sm),
                        Icon(
                          Icons.chevron_right,
                          size: 24,
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ],
                    ),
            ),
          ),
        ),
      ),
    );
  }
}

/// The shapes of a section title and four rows (`user-guide.md`, 2.4).
class GuideSkeleton extends StatelessWidget {
  const GuideSkeleton({super.key});

  @override
  Widget build(BuildContext context) {
    Widget shape({double? width, required double height}) => Align(
      alignment: Alignment.centerLeft,
      child: Container(
        width: width ?? double.infinity,
        height: height,
        decoration: BoxDecoration(
          color: Theme.of(context).colorScheme.surfaceContainer,
          borderRadius: BorderRadius.circular(AppRadius.md),
        ),
      ),
    );
    return Semantics(
      container: true,
      label: AppLocalizations.of(context).launchLoading,
      child: Pulse(
        child: ListView(
          physics: const NeverScrollableScrollPhysics(),
          padding: const EdgeInsets.all(AppSpacing.lg),
          children: [
            shape(width: 80, height: 20),
            const SizedBox(height: AppSpacing.sm),
            for (var i = 0; i < 4; i++) ...[
              shape(height: 56),
              const SizedBox(height: AppSpacing.sm),
            ],
          ],
        ),
      ),
    );
  }
}
