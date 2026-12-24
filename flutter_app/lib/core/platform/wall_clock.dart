import 'package:riverpod_annotation/riverpod_annotation.dart';

part 'wall_clock.g.dart';

/// The calendar clock (what day it is), replaced in tests.
@Riverpod(keepAlive: true)
DateTime Function() wallClock(Ref ref) => DateTime.now;
