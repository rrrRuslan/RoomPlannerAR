import 'dart:async';

/// A time limit that counts only while it is not suspended.
class Countdown {
  Countdown(this.length, this._now, this._onDone);

  final Duration length;
  final Duration Function() _now;
  final void Function() _onDone;

  Timer? _timer;
  Duration? _left;
  Duration _since = Duration.zero;
  bool _suspended = false;

  /// Counts [length] from now.
  void start() {
    _timer?.cancel();
    _timer = null;
    _left = length;
    _run();
  }

  void suspend() {
    _suspended = true;
    final left = _left;
    if (_timer == null || left == null) return;
    _timer!.cancel();
    _timer = null;
    final rest = left - (_now() - _since);
    _left = rest.isNegative ? Duration.zero : rest;
  }

  void resume() {
    _suspended = false;
    if (_timer == null) _run();
  }

  void cancel() {
    _timer?.cancel();
    _timer = null;
    _left = null;
  }

  void _run() {
    final left = _left;
    if (left == null || _suspended) return;
    _since = _now();
    _timer = Timer(left, () {
      _timer = null;
      _left = null;
      _onDone();
    });
  }
}
