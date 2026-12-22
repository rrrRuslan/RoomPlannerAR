import 'dart:ffi';
import 'dart:io';

import 'package:ffi/ffi.dart';

/// `struct timespec`: both fields are `long` (32 bits on 32-bit Android).
final class _Timespec extends Struct {
  @Long()
  external int seconds;

  @Long()
  external int nanoseconds;
}

typedef _ClockGettimeNative = Int Function(Int, Pointer<_Timespec>);
typedef _ClockGettime = int Function(int, Pointer<_Timespec>);

/// Clock ids that keep running while the device sleeps:
/// - Android (bionic, `linux/time.h`): `CLOCK_BOOTTIME` = 7; Android's
///   `CLOCK_MONOTONIC` (1) stops in deep sleep, as does `SystemClock.uptimeMillis`;
///   `CLOCK_BOOTTIME` is what `SystemClock.elapsedRealtime` reads.
/// - iOS and macOS (`_time.h`): `_CLOCK_MONOTONIC` = 6, which per
///   `clock_gettime(3)` "will continue to increment while the system is
///   asleep" (unlike `CLOCK_UPTIME_RAW` = 8).
/// - Other hosts (Linux unit tests): `CLOCK_MONOTONIC` = 1.
int get _clockId => Platform.isAndroid
    ? 7
    : (Platform.isIOS || Platform.isMacOS)
    ? 6
    : 1;

_ClockGettime? _lookup() {
  try {
    final library = Platform.isAndroid
        ? DynamicLibrary.open('libc.so')
        : DynamicLibrary.process();
    return library.lookupFunction<_ClockGettimeNative, _ClockGettime>(
      'clock_gettime',
    );
  } on Object {
    return null;
  }
}

final Pointer<_Timespec> _buffer = calloc<_Timespec>();
final Stopwatch _fallback = Stopwatch()..start();

/// `clock_gettime`, if it exists and works: decided once by a trial call, so
/// one run never mixes its values with the fallback's (the two have different
/// origins).
final _ClockGettime? _clockGettime = () {
  final gettime = _lookup();
  return gettime != null && gettime(_clockId, _buffer) == 0 ? gettime : null;
}();

/// Time since an arbitrary point, monotonic and **running while the device
/// sleeps** (`design.md`, section 6, step 1: the attempt deadline must not
/// stretch over a sleep). `Stopwatch` does not do this: it stops with the
/// system uptime clock on both platforms. It stands in only for the whole run
/// if `clock_gettime` is not available.
Duration monotonicTimeIncludingSleep() {
  final gettime = _clockGettime;
  if (gettime == null) return _fallback.elapsed;
  // The trial call worked; a later failure repeats the last good value.
  if (gettime(_clockId, _buffer) == 0) {
    _last = Duration(
      seconds: _buffer.ref.seconds,
      microseconds: _buffer.ref.nanoseconds ~/ 1000,
    );
  }
  return _last;
}

Duration _last = Duration.zero;
