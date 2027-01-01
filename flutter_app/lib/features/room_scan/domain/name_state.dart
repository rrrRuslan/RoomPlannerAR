import 'package:freezed_annotation/freezed_annotation.dart';

part 'name_state.freezed.dart';

/// What is wrong in the name dialog.
enum NameError { length, noSpace, saveFailed }

/// The states of the name dialog (`room-scan.md`, 8).
@freezed
sealed class NameState with _$NameState {
  const factory NameState.editing({NameError? error}) = NameEditing;
  const factory NameState.saving() = NameSaving;
  const factory NameState.saved() = NameSaved;
}
