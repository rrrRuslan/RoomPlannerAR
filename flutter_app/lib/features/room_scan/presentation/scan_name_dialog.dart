import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/room_scan/domain/name_state.dart';
import 'package:room_planner_ar/features/room_scan/domain/scan_name.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// "Name of scan" (`room-scan.md`, 8). The text is held by [controller].
class ScanNameDialog extends StatelessWidget {
  const ScanNameDialog({
    required this.state,
    required this.controller,
    required this.focusNode,
    required this.onChanged,
    required this.onSave,
    required this.onCancel,
    super.key,
  });

  final NameState state;
  final TextEditingController controller;
  final FocusNode focusNode;
  final VoidCallback onChanged;
  final VoidCallback onSave;
  final VoidCallback onCancel;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final saving = state is NameSaving || state is NameSaved;
    final error = switch (state) {
      NameEditing(error: NameError.length) => l10n.scanNameLength,
      NameEditing(error: NameError.noSpace) => l10n.scanSaveNoSpace,
      NameEditing(error: NameError.saveFailed) => l10n.scanSaveFailed,
      _ => null,
    };
    final textButton = TextButton.styleFrom(
      minimumSize: const Size.square(kMinTouchTarget),
      foregroundColor: context.extraColors.textAction,
      textStyle: theme.textTheme.titleSmall,
    );
    return Dialog(
      backgroundColor: context.extraColors.surfaceElevated,
      surfaceTintColor: Colors.transparent,
      insetPadding: const EdgeInsets.all(AppSpacing.xxl),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(AppRadius.lg),
      ),
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(AppSpacing.lg),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: AppSpacing.md,
          children: [
            Semantics(
              header: true,
              child: Text(
                l10n.scanNameTitle,
                style: theme.textTheme.headlineSmall,
              ),
            ),
            Text(
              l10n.scanNameMessage,
              style: theme.textTheme.bodyMedium?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
              ),
            ),
            TextField(
              controller: controller,
              focusNode: focusNode,
              autofocus: true,
              // Locked without losing the focus and the keyboard.
              readOnly: saving,
              // Counts the characters as the user sees them.
              maxLength: ScanName.maxLength,
              textCapitalization: TextCapitalization.sentences,
              textInputAction: TextInputAction.done,
              onChanged: (_) => onChanged(),
              onSubmitted: (_) => onSave(),
              // "Done" keeps the keyboard: the name may be too short.
              onEditingComplete: () {},
              decoration: InputDecoration(
                counterText: '',
                semanticCounterText: '',
                // Read by a screen reader together with the field.
                error: error == null
                    ? null
                    : Semantics(
                        liveRegion: true,
                        child: Text(
                          error,
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: theme.colorScheme.error,
                          ),
                        ),
                      ),
                border: const OutlineInputBorder(),
                suffixIcon: ListenableBuilder(
                  listenable: controller,
                  builder: (context, _) => controller.text.isEmpty || saving
                      ? const SizedBox.square(dimension: kMinTouchTarget)
                      : IconButton(
                          tooltip: l10n.scanNameClear,
                          icon: const Icon(Icons.close),
                          onPressed: () {
                            controller.clear();
                            onChanged();
                          },
                        ),
                ),
              ),
            ),
            OverflowBar(
              alignment: MainAxisAlignment.end,
              overflowAlignment: OverflowBarAlignment.end,
              overflowDirection: VerticalDirection.up,
              spacing: AppSpacing.sm,
              children: [
                TextButton(
                  onPressed: saving ? null : onCancel,
                  style: textButton,
                  child: Text(l10n.scanCancel),
                ),
                TextButton(
                  onPressed: saving ? null : onSave,
                  style: textButton,
                  child: saving
                      ? Semantics(
                          label: l10n.scanSave,
                          child: SizedBox.square(
                            dimension: 20,
                            child: theme.platform == TargetPlatform.iOS
                                ? const CupertinoActivityIndicator(radius: 10)
                                : CircularProgressIndicator(
                                    strokeWidth: 2,
                                    color: context.extraColors.textAction,
                                  ),
                          ),
                        )
                      : Text(l10n.scanSave),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
