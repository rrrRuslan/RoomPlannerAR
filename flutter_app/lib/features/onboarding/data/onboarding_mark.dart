import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/core/platform/no_backup_directory.dart';
import 'package:room_planner_ar/core/storage/local_flag.dart';

part 'onboarding_mark.g.dart';

/// Set when the onboarding is completed, for this installation: outside
/// backups, so that a reinstalled app shows it again.
@Riverpod(keepAlive: true)
LocalFlag onboardingMark(Ref ref) =>
    // Not excluded from a backup: not written, so onboarding is shown again.
    FileFlag(excludedDirectory, 'onboarding-completed');
