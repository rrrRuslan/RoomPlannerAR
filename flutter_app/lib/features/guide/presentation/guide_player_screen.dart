import 'dart:async';

import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/connectivity/presentation/connectivity_banner_view.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_full_screen.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_last_topic.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_playback.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_video_controls.dart';
import 'package:room_planner_ar/features/guide/presentation/guide_video_window.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

export 'package:room_planner_ar/features/guide/presentation/guide_player_args.dart';

String guideSectionTitle(AppLocalizations l10n, GuideSection section) =>
    switch (section) {
      GuideSection.designs => l10n.guideSectionDesigns,
      GuideSection.scans => l10n.guideSectionScans,
    };

/// How long a button or the end of a video takes to turn the page.
const _pageTurn = Duration(milliseconds: 300);
const _pageFade = Duration(milliseconds: 150);

/// The player of a section (`user-guide.md`, 3): a page per topic, swiped or
/// turned by the buttons; the topic is current once its page comes to rest.
class GuidePlayerScreen extends ConsumerStatefulWidget {
  const GuidePlayerScreen({required this.args, super.key});

  final GuidePlayerArgs args;

  @override
  ConsumerState<GuidePlayerScreen> createState() => _GuidePlayerScreenState();
}

class _GuidePlayerScreenState extends ConsumerState<GuidePlayerScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();
  final _fullScreen = GlobalKey();
  late final _pages = PageController(initialPage: widget.args.index);

  /// With reduced motion a page fades in instead of sliding.
  bool _faded = false;

  List<GuideTopic> get _topics => widget.args.topics;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _remember(widget.args.index);
    });
  }

  @override
  void dispose() {
    _pages.dispose();
    super.dispose();
  }

  void _remember(int index) =>
      ref.read(guideLastTopicProvider.notifier).set(_topics[index].id);

  void _show(int page) {
    if (!_pages.hasClients) return;
    if (!MediaQuery.disableAnimationsOf(context)) {
      unawaited(
        _pages.animateToPage(page, duration: _pageTurn, curve: Curves.easeOut),
      );
      return;
    }
    setState(() => _faded = true);
    _pages.jumpToPage(page);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) setState(() => _faded = false);
    });
  }

  bool _settled(ScrollEndNotification notification) {
    // The pages themselves scroll vertically too.
    if (notification.depth != 0) return false;
    final page = _pages.page;
    if (page == null || (page - page.round()).abs() > 0.001) return false;
    final provider = guidePlayerProvider(widget.args);
    final state = ref.read(provider);
    if (page.round() != state.index) {
      ref.read(provider.notifier).setCurrent(page.round());
    } else if (state.advanceTo != null) {
      // A touch stopped the automatic move and left the page where it was.
      WidgetsBinding.instance
        ..addPostFrameCallback((_) {
          if (!mounted) return;
          final next = ref.read(provider).advanceTo;
          if (next != null) _show(next);
        })
        ..scheduleFrame();
    }
    return false;
  }

  void _changed(GuidePlayerState? previous, GuidePlayerState next) {
    final l10n = AppLocalizations.of(context);
    if (next.advanceTo != null && previous?.advanceTo != next.advanceTo) {
      _show(next.advanceTo!);
    }
    if (previous != null && previous.index != next.index) {
      _remember(next.index);
      final formats = ref.read(deviceFormattingProvider);
      catalogAnnounce(
        context,
        l10n.guideTopicAnnouncement(
          _topics[next.index].title,
          formats.formatNumber(next.index + 1),
          formats.formatNumber(_topics.length),
        ),
      );
    }
    final failed = switch (next.phase) {
      VideoPhase.offline => l10n.stateOfflineTitle,
      VideoPhase.error => l10n.stateErrorTitle,
      _ => null,
    };
    // Android reads the live region of the title itself.
    if (failed != null &&
        previous?.phase != next.phase &&
        announcesExplicitly(Theme.of(context).platform)) {
      catalogAnnounce(context, failed);
    }
  }

  Future<void> _openFullScreen() async {
    final provider = guidePlayerProvider(widget.args);
    ref.read(provider.notifier)
      ..setFullScreen(true)
      ..showControls();
    final route = guideFullScreenRoute(widget.args);
    unawaited(Navigator.of(context).push(route));
    // Not the result of the push: the screen under has no semantics until the
    // route is gone.
    await route.completed;
    if (!mounted) return;
    ref.read(provider.notifier)
      ..setFullScreen(false)
      ..showControls();
    focusSemantics(_fullScreen);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final provider = guidePlayerProvider(widget.args);
    ref.listen(provider, _changed);
    final index = ref.watch(provider.select((s) => s.index));
    final formats = ref.watch(deviceFormattingProvider);
    final position = l10n.guidePosition(
      formats.formatNumber(index + 1),
      formats.formatNumber(_topics.length),
    );
    return PopScope(
      onPopInvokedWithResult: (didPop, _) {
        // Silent at once, not when the closing animation is over.
        if (didPop) ref.read(provider.notifier).leave();
      },
      child: Semantics(
        container: true,
        explicitChildNodes: true,
        // The escape gesture of VoiceOver.
        onDismiss: () => unawaited(Navigator.of(context).maybePop()),
        child: CatalogPage(
          title: guideSectionTitle(l10n, _topics[index].section),
          messengerKey: _messenger,
          darkBanner: true,
          body: Column(
            children: [
              Expanded(
                child: AnimatedOpacity(
                  opacity: _faded ? 0 : 1,
                  duration: _faded ? Duration.zero : _pageFade,
                  child: NotificationListener<ScrollEndNotification>(
                    onNotification: _settled,
                    child: PageView.builder(
                      controller: _pages,
                      itemCount: _topics.length,
                      itemBuilder: (context, i) => _TopicPage(
                        args: widget.args,
                        topic: _topics[i],
                        position: position,
                        current: i == index,
                        onFullScreen: _openFullScreen,
                        fullScreenKey: i == index ? _fullScreen : null,
                      ),
                    ),
                  ),
                ),
              ),
              _Navigation(
                position: position,
                onPrevious: index > 0 ? () => _show(index - 1) : null,
                onNext: index < _topics.length - 1
                    ? () => _show(index + 1)
                    : null,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// The window and the title under it; scrolls when they do not fit.
class _TopicPage extends StatelessWidget {
  const _TopicPage({
    required this.args,
    required this.topic,
    required this.position,
    required this.current,
    required this.onFullScreen,
    this.fullScreenKey,
  });

  final GuidePlayerArgs args;
  final GuideTopic topic;

  /// "2 of 3": shown in the row below, said here.
  final String position;
  final bool current;
  final VoidCallback onFullScreen;
  final Key? fullScreenKey;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final room = MediaQuery.sizeOf(context).width - AppSpacing.lg * 2;
    return CustomScrollView(
      slivers: [
        SliverFillRemaining(
          hasScrollBody: false,
          child: Padding(
            padding: const EdgeInsets.all(AppSpacing.lg),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: AppSpacing.lg,
              children: [
                Expanded(
                  child: GuideVideoWindow(
                    args: args,
                    title: topic.title,
                    current: current,
                    onFullScreen: onFullScreen,
                    fullScreenKey: fullScreenKey,
                  ),
                ),
                // Read before the window above it: the title, then the
                // position of the topic.
                Stack(
                  children: [
                    Semantics(
                      header: true,
                      sortKey: const OrdinalSortKey(0),
                      child: SizedBox(
                        width: double.infinity,
                        child: Text(
                          topic.title,
                          textAlign: TextAlign.center,
                          style: theme.textTheme.titleLarge,
                          textScaler: wordFitScaler(context, [
                            (topic.title, theme.textTheme.titleLarge),
                          ], room),
                        ),
                      ),
                    ),
                    if (current)
                      Positioned(
                        left: 0,
                        right: 0,
                        bottom: 0,
                        height: 1,
                        child: Semantics(
                          container: true,
                          sortKey: const OrdinalSortKey(1),
                          label: position,
                        ),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

/// "Previous", "2 of 3", "Next" above the bottom safe area.
class _Navigation extends StatelessWidget {
  const _Navigation({
    required this.position,
    required this.onPrevious,
    required this.onNext,
  });

  final String position;
  final VoidCallback? onPrevious;
  final VoidCallback? onNext;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    Widget button(IconData icon, String label, VoidCallback? onPressed) =>
        VideoButton(
          icon: icon,
          label: label,
          onPressed: onPressed,
          size: 56,
          background: theme.colorScheme.surfaceContainerHighest,
          foreground: theme.colorScheme.onSurface,
        );
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: AppSpacing.lg,
          vertical: AppSpacing.md,
        ),
        child: Row(
          children: [
            button(Icons.chevron_left, l10n.guidePrevious, onPrevious),
            Expanded(
              child: ExcludeSemantics(
                child: Text(
                  position,
                  textAlign: TextAlign.center,
                  style: theme.textTheme.bodyLarge?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ),
            ),
            button(Icons.chevron_right, l10n.guideNext, onNext),
          ],
        ),
      ),
    );
  }
}
