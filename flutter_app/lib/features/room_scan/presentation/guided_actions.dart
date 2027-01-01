import 'package:ar_bridge/ar_bridge.dart';
import 'package:room_planner_ar/features/room_scan/domain/guided_form.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';

/// What the controls of the guided scan do.
abstract interface class GuidedActions {
  /// "+".
  Future<void> mark();

  Future<void> undo();

  Future<void> setHeight(LengthInput height);

  /// "Add opening".
  void chooseOpening();

  void closeChooser();

  Future<void> addOpening(OpeningType type);

  Future<void> editOpening(String id);

  Future<void> cancelOpening();

  void changeOpening(OpeningForm opening);

  Future<void> saveOpening();

  Future<void> deleteOpening();
}
