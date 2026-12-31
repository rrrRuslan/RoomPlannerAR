import 'package:room_planner_ar/core/storage/local_flag.dart';

class MemoryFlag implements LocalFlag {
  MemoryFlag({this.value = false, this.failWrites = false});

  bool value;

  /// A write is then dropped, as the file mark does it.
  bool failWrites;
  int writes = 0;

  @override
  Future<bool> isSet() async => value;

  @override
  Future<void> set(bool next) async {
    writes++;
    if (!failWrites) value = next;
  }
}
