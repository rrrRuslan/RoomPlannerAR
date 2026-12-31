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
  const GuideScreen({
    required this.onOpenTopic,
    required this.onOpenPrivacy,
    super.key,
  });

  /// Opens the player; completes when the user is back.
  final Future<void> Function(GuidePlayerArgs args) onOpenTopic;

  /// Opens the privacy settings; completes when the user is back.
  final Future<void> Function() onOpenPrivacy;

  @override
  ConsumerState<GuideScreen> createState() => _GuideScreenState();
}

class _GuideScreenState extends ConsumerState<GuideScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();
  final _menu = GlobalKey<_MenuState>();

  /// The same section in every state: the screen reader stays on its row.
  final _privacy = GlobalKey();
  final _privacyRow = GlobalKey();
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

  Future<void> _openPrivacy() async {
    if (_opening) return;
    _opening = true;
    await widget.onOpenPrivacy();
    _opening = false;
    if (mounted) focusWhenUncovered(context, _privacyRow);
  }

  /// A state of the menu with "Privacy" under it, scrolled as one column.
  Widget _with(Widget privacy, Widget state, {bool fill = true}) =>
      CustomScrollView(
        slivers: [
          SliverFillRemaining(
            hasScrollBody: false,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (fill) Expanded(child: state) else state,
                Padding(
                  padding: EdgeInsets.fromLTRB(
                    AppSpacing.lg,
                    fill ? 0 : AppSpacing.lg,
                    AppSpacing.lg,
                    MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
                  ),
                  child: privacy,
                ),
              ],
            ),
          ),
        ],
      );

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final state = ref.watch(guideProvider);
    ref.listen(isOnlineProvider, (_, next) {
      if (next.value == true) setState(() => _stillOffline = false);
    });
    final privacy = _PrivacySection(
      key: _privacy,
      rowKey: _privacyRow,
      onOpen: () => unawaited(_openPrivacy()),
    );
    return CatalogPage(
      title: l10n.guideTitle,
      messengerKey: _messenger,
      // A context under the bar, which has taken the top inset.
      body: Builder(
        builder: (context) => switch (state) {
          GuideLoading() => _with(privacy, const GuideSkeleton(), fill: false),
          GuideOffline() => _with(
            privacy,
            StateView.offline(
              context,
              onRetry: _retry,
              hint: _stillOffline ? l10n.catalogStillOffline : null,
              embedded: true,
            ),
          ),
          GuideError() => _with(
            privacy,
            StateView.error(context, onRetry: _retry, embedded: true),
          ),
          GuideEmpty() => _with(
            privacy,
            StateView(
              icon: Icons.help_outline,
              iconColor: Theme.of(context).colorScheme.onSurfaceVariant,
              title: l10n.guideEmptyTitle,
              message: l10n.guideEmptyHint,
              embedded: true,
            ),
          ),
          GuideContent(:final topics) => _Menu(
            key: _menu,
            topics: topics,
            privacy: privacy,
            onOpen: (topic) => unawaited(_open(topics, topic)),
          ),
        },
      ),
    );
  }
}

/// Sections with their topics. New content is applied in place: the topic at
/// the top of the screen stays where it is.
class _Menu extends StatefulWidget {
  const _Menu({
    required this.topics,
    required this.privacy,
    required this.onOpen,
    super.key,
  });

  final List<GuideTopic> topics;

  /// The last section, whatever the topics are.
  final Widget privacy;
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
            _SectionTitle(guideSectionTitle(l10n, section)),
            for (final topic in widget.topics)
              if (topic.section == section)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpacing.sm),
                  child: _MenuRow(
                    key: _key(topic.id),
                    title: topic.title,
                    // The place is kept for a topic without an icon too.
                    icon: SizedBox.square(
                      dimension: _iconSize,
                      child: CatalogPicture(
                        url: topic.iconUrl,
                        guideIcon: true,
                        width: _iconSize,
                        tint: Theme.of(context).colorScheme.onSurface,
                        placeholder: false,
                        fadeIn: const Duration(milliseconds: 150),
                      ),
                    ),
                    onTap: () => widget.onOpen(topic),
                    onRead: () => _read = topic.id,
                    onLeft: () {
                      if (_read == topic.id) _read = null;
                    },
                  ),
                ),
          ],
          const SizedBox(height: AppSpacing.xl - AppSpacing.sm),
          widget.privacy,
        ],
      ),
    );
  }
}

/// The section titles of the menu.
class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsetsDirectional.only(
        start: AppSpacing.lg,
        bottom: AppSpacing.sm,
      ),
      child: Semantics(
        header: true,
        child: Text(
          text,
          style: theme.textTheme.titleSmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
      ),
    );
  }
}

/// "Privacy" (`user-guide.md`, 2.6): the way to change consent, which depends
/// on neither the guide nor the network.
class _PrivacySection extends StatelessWidget {
  const _PrivacySection({
    required this.rowKey,
    required this.onOpen,
    super.key,
  });

  final Key rowKey;
  final VoidCallback onOpen;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _SectionTitle(l10n.privacyTitle),
        _MenuRow(
          key: rowKey,
          byScreen: true,
          title: l10n.privacyTitle,
          icon: ExcludeSemantics(
            child: Icon(
              Icons.lock,
              size: _iconSize,
              color: Theme.of(context).colorScheme.onSurface,
            ),
          ),
          onTap: onOpen,
        ),
      ],
    );
  }
}

/// One row of the menu (`user-guide.md`, 2.2 and 2.3).
class _MenuRow extends StatelessWidget {
  const _MenuRow({
    required this.title,
    required this.icon,
    required this.onTap,
    this.onRead,
    this.onLeft,
    this.byScreen = false,
    super.key,
  });

  /// The width of the words comes from the screen, not from the row.
  final bool byScreen;

  final String title;
  final Widget icon;
  final VoidCallback onTap;
  final VoidCallback? onRead;

  /// The screen reader moved away from the row.
  final VoidCallback? onLeft;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    // Above 1.3 the icon goes over the title and the chevron goes.
    final stacked = fontScaleOf(context) > 1.3;
    Widget fitted(double width) => Text(
      title,
      style: theme.textTheme.titleMedium,
      textScaler: wordFitScaler(context, [
        (title, theme.textTheme.titleMedium),
      ], width),
    );
    // Where the row stands in a column that asks for its height first, the
    // width of the words is told: what is left of the screen.
    final words = byScreen
        ? fitted(
            MediaQuery.sizeOf(context).width -
                AppSpacing.lg * 4 -
                (stacked ? 0 : _iconSize * 2 + AppSpacing.md + AppSpacing.sm),
          )
        : LayoutBuilder(
            builder: (context, constraints) => fitted(constraints.maxWidth),
          );
    return Semantics(
      container: true,
      button: true,
      enabled: true,
      label: title,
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
                        SizedBox(width: double.infinity, child: words),
                      ],
                    )
                  : Row(
                      children: [
                        icon,
                        const SizedBox(width: AppSpacing.md),
                        Expanded(child: words),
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
        child: Padding(
          padding: const EdgeInsets.all(AppSpacing.lg),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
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
      ),
    );
  }
}
