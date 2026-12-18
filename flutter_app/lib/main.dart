import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/app/app.dart';

// TODO: add Firebase Analytics and Crashlytics (ADR-009) in a separate ticket
// once the Firebase projects exist; no Firebase configuration is committed.
void main() {
  runApp(const ProviderScope(child: RoomPlannerApp()));
}
