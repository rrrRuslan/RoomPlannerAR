import 'package:ar_bridge/ar_bridge.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/formats/device_formats.dart';
import 'package:room_planner_ar/core/formats/length_label.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/room_scan/presentation/room_plan_painter.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_parts.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// "Scan preview": the scan as a plan from above, without a 3D model
/// (`room-scan.md`, 7).
class ScanPreview extends StatelessWidget {
  const ScanPreview({
    required this.model,
    required this.formats,
    required this.onClose,
    required this.onRestart,
    required this.onDone,
    super.key,
  });

  final RoomModel model;
  final DeviceFormats formats;
  final VoidCallback onClose;
  final VoidCallback onRestart;
  final VoidCallback onDone;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final close = TextButton(
      onPressed: onClose,
      style: TextButton.styleFrom(
        minimumSize: const Size.square(kMinTouchTarget),
        foregroundColor: context.extraColors.textAction,
        textStyle: theme.textTheme.titleMedium,
      ),
      child: Text(l10n.scanClose),
    );
    final title = Semantics(
      header: true,
      child: Text(
        l10n.scanPreviewTitle,
        textAlign: TextAlign.center,
        style: theme.textTheme.titleLarge,
      ),
    );
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: AppSpacing.sm),
          child: scanStacked(context)
              ? Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Align(alignment: Alignment.centerLeft, child: close),
                    title,
                  ],
                )
              : ConstrainedBox(
                  constraints: const BoxConstraints(minHeight: kToolbarHeight),
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      Align(alignment: Alignment.centerLeft, child: close),
                      Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 88),
                        child: title,
                      ),
                    ],
                  ),
                ),
        ),
        Expanded(
          child: Semantics(
            container: true,
            label: _planLabel(l10n),
            child: CustomPaint(
              size: Size.infinite,
              painter: RoomPlanPainter(
                model: model,
                colors: RoomPlanColors.of(theme.colorScheme),
                wallLabel: (meters) => lengthLabel(l10n, formats, meters),
                labelStyle: theme.textTheme.labelMedium,
                textScaler: MediaQuery.textScalerOf(context)
                    .clamp(maxScaleFactor: 1.5),
              ),
            ),
          ),
        ),
        // The height the user gave to a guided scan.
        if (model.scanMode == ScanMode.guided)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: AppSpacing.lg),
            child: Text(
              l10n.scanWallHeight(
                lengthLabel(l10n, formats, model.walls.first.height),
              ),
              textAlign: TextAlign.center,
              style: theme.textTheme.bodyMedium,
            ),
          ),
        ScanButtonRow(
          equal: true,
          left: ScanButton(label: l10n.scanRestart, onTap: onRestart),
          right: ScanButton(label: l10n.scanDone, onTap: onDone, primary: true),
        ),
      ],
    );
  }

  String _planLabel(AppLocalizations l10n) {
    final walls = model.walls.length;
    final doors = model.openings
        .where((o) => o.type == OpeningType.door)
        .length;
    final windows = model.openings
        .where((o) => o.type == OpeningType.window)
        .length;
    return l10n.scanPlanLabel(
      l10n.scanPlanWalls(walls, formats.formatNumber(walls)),
      l10n.scanPlanDoors(doors, formats.formatNumber(doors)),
      l10n.scanPlanWindows(windows, formats.formatNumber(windows)),
    );
  }
}
