import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:room_planner_ar/app/app.dart';
import 'package:room_planner_ar/core/platform/orientation.dart';

// TODO: add Firebase Analytics and Crashlytics (ADR-009) in a separate ticket
// once the Firebase projects exist; no Firebase configuration is committed.
Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await lockPortrait();
  runApp(const ProviderScope(child: RoomPlannerApp()));
}
