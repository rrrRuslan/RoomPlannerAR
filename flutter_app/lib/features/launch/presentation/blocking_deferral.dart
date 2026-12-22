import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'blocking_deferral.g.dart';

/// Reasons why the blocking update screen must wait (spec `app-launch`,
/// "Cached launch data is refreshed in session"). Features that must not be
/// interrupted report themselves here; nothing else is needed from them.
abstract final class DeferralReason {
  /// Active AR session (placing models or scanning a room), until its result
  /// is saved or discarded.
  static const arSession = 'ar_session';

  /// Editing a design.
  static const designEditing = 'design_editing';

  /// The catalog opened from the editor: it belongs to the editing (A12), so
  /// the screen shows after the editor is left, not after the catalog.
  static const catalogFromEditor = 'catalog_from_editor';
}

/// One hold on the blocking screen. Returned by [BlockingDeferral.acquire];
/// the owner calls [release] when it is done (after saving or discarding).
/// Releasing twice is harmless, and releasing a token never affects the
/// tokens of other owners, even with the same reason.
final class DeferralToken {
  DeferralToken._(this.reason, this._onRelease);

  final String reason;
  final void Function(DeferralToken) _onRelease;
  bool _released = false;

  bool get isReleased => _released;

  void release() {
    if (_released) return;
    _released = true;
    _onRelease(this);
  }
}

/// The holds that currently defer the blocking screen. Empty (the default)
/// means "show at once". A feature takes a token when it starts and releases
/// it when it is left; the last release makes the screen appear before the
/// next screen becomes usable. Tokens are per owner, as `BusyRegistry` on
/// Android: two owners with the same reason do not release each other.
///
/// Held in memory only: a process that dies loses the deferral, and the next
/// cold start shows the screen from the cached fresh configuration.
@Riverpod(keepAlive: true)
class BlockingDeferral extends _$BlockingDeferral {
  @override
  List<DeferralToken> build() => const [];

  DeferralToken acquire(String reason) {
    final token = DeferralToken._(reason, _drop);
    state = [...state, token];
    return token;
  }

  void _drop(DeferralToken token) {
    if (!ref.mounted) return;
    state = [
      for (final held in state)
        if (!identical(held, token)) held,
    ];
  }
}
