import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'banner_inset.g.dart';

/// Where a screen's top controls end, for banner placement.
@immutable
class BannerInsetData {
  const BannerInsetData({required this.extent, this.darkBanner = false});

  /// Height of the top controls below the safe-area top, in dp. The banner
  /// sits at safe area top + [extent] + 8 (README: `sm`). 0 where there is no
  /// top bar (launch screens).
  final double extent;

  /// Camera/video screens: banner in the Dark variant regardless of theme.
  final bool darkBanner;

  @override
  bool operator ==(Object other) =>
      other is BannerInsetData &&
      other.extent == extent &&
      other.darkBanner == darkBanner;

  @override
  int get hashCode => Object.hash(extent, darkBanner);
}

/// Insets published by the mounted screens, with whether the screen's route is
/// the current (topmost) one. The banner follows the current route, not the
/// order of publication: a covered screen that is built or rebuilt later must
/// not take the inset over. With no publisher the banner uses extent 0
/// (safe area top + 8).
///
/// If the current route has no [BannerInsetScope] of its own, the inset of the
/// screen below it (the last published one) applies. That is right for
/// dialogs and sheets, which cover their screen only partly. A full-screen
/// route without a top bar must wrap itself in `BannerInsetScope(extent: 0)`,
/// otherwise the banner keeps the inset of the screen under it.
@Riverpod(keepAlive: true)
class BannerInsetStack extends _$BannerInsetStack {
  @override
  List<(Object, BannerInsetData, bool)> build() => const [];

  /// Adds [owner], or updates its entry in place.
  void publish(Object owner, BannerInsetData data, {required bool current}) {
    if (!ref.mounted) return;
    final known = state.any((e) => e.$1 == owner);
    state = [
      for (final e in state) e.$1 == owner ? (owner, data, current) : e,
      if (!known) (owner, data, current),
    ];
  }

  void withdraw(Object owner) {
    if (!ref.mounted) return;
    state = [
      for (final e in state)
        if (e.$1 != owner) e,
    ];
  }
}

@riverpod
BannerInsetData currentBannerInset(Ref ref) {
  final stack = ref.watch(bannerInsetStackProvider);
  if (stack.isEmpty) return const BannerInsetData(extent: 0);
  final current = stack.where((e) => e.$3);
  return (current.isEmpty ? stack.last : current.last).$2;
}

/// Bottom edge of the visible connection banner in logical pixels from the top
/// of the screen (0 while there is none). Published by the overlay so that
/// full-screen states (launch error, offline, update) can start their content
/// below the banner (`docs/design/screens/launch.md`, LaunchState).
@Riverpod(keepAlive: true)
class BannerBottom extends _$BannerBottom {
  @override
  double build() => 0;

  void publish(double value) {
    if (ref.mounted && state != value) state = value;
  }
}

/// A screen wraps itself in this to publish its top-controls height so that
/// the connection banner moves below them and never covers them.
class BannerInsetScope extends ConsumerStatefulWidget {
  const BannerInsetScope({
    required this.extent,
    required this.child,
    this.darkBanner = false,
    super.key,
  });

  final double extent;
  final bool darkBanner;
  final Widget child;

  @override
  ConsumerState<BannerInsetScope> createState() => _BannerInsetScopeState();
}

class _BannerInsetScopeState extends ConsumerState<BannerInsetScope> {
  late final BannerInsetStack _stack;

  BannerInsetData get _data =>
      BannerInsetData(extent: widget.extent, darkBanner: widget.darkBanner);

  /// Whether this screen's route is the topmost one (true without a route).
  bool _current = true;

  void _publishLater() {
    // Providers must not change while the tree is building.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _stack.publish(this, _data, current: _current);
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final route = ModalRoute.of(context);
    final current = route?.isCurrent ?? true;
    if (current != _current) {
      _current = current;
      _publishLater();
    }
  }

  @override
  void initState() {
    super.initState();
    _stack = ref.read(bannerInsetStackProvider.notifier);
    _publishLater();
  }

  @override
  void didUpdateWidget(BannerInsetScope oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.extent == widget.extent &&
        oldWidget.darkBanner == widget.darkBanner) {
      return;
    }
    _publishLater();
  }

  @override
  void dispose() {
    // Deferred for the same reason; safe after dispose (notifier is kept alive).
    final stack = _stack;
    final owner = this;
    Future.microtask(() => stack.withdraw(owner));
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
