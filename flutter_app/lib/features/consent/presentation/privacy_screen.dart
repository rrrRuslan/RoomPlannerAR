import 'dart:async';

import 'package:cupertino_ui/cupertino_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/consent/domain/consent.dart';
import 'package:room_planner_ar/features/consent/presentation/consent_controller.dart';
import 'package:room_planner_ar/features/launch/presentation/one_time_layout.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// `privacy_settings` (`settings-guide-update.md`, 1): consent can be changed
/// here at any time. The value is local, so there is nothing to load.
class PrivacyScreen extends ConsumerStatefulWidget {
  const PrivacyScreen({super.key});

  @override
  ConsumerState<PrivacyScreen> createState() => _PrivacyScreenState();
}

class _PrivacyScreenState extends ConsumerState<PrivacyScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();

  /// The position of the switch while the choice is being saved.
  bool? _saving;

  Future<void> _change({required bool from}) async {
    if (_saving != null) return;
    setState(() => _saving = !from);
    final saved = await ref.read(consentProvider.notifier).save(granted: !from);
    if (!mounted) return;
    setState(() => _saving = null);
    if (saved) return;
    final l10n = AppLocalizations.of(context);
    showCatalogMessage(
      context,
      _messenger,
      from ? l10n.privacySaveFailedOn : l10n.privacySaveFailedOff,
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    // Unknown is off.
    final granted = ref.watch(consentProvider).value == ConsentDecision.granted;
    final value = _saving ?? granted;
    return CatalogPage(
      title: l10n.privacyTitle,
      messengerKey: _messenger,
      avoidBanner: true,
      focusTitle: true,
      body: Builder(
        builder: (context) => SingleChildScrollView(
          padding: EdgeInsets.fromLTRB(
            AppSpacing.lg,
            AppSpacing.lg,
            AppSpacing.lg,
            MediaQuery.paddingOf(context).bottom + AppSpacing.xl,
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              _SwitchRow(
                label: l10n.privacySwitch,
                value: value,
                onToggle: () => unawaited(_change(from: value)),
              ),
              const SizedBox(height: AppSpacing.lg),
              for (final (i, text) in [
                l10n.privacyCollected,
                l10n.privacyNotCollected,
                l10n.privacyOffNote,
              ].indexed) ...[
                if (i > 0) const SizedBox(height: AppSpacing.md),
                Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: AppSpacing.lg,
                  ),
                  child: WholeWords(
                    text,
                    style: theme.textTheme.bodyMedium,
                    align: TextAlign.start,
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

/// The whole row is the switch; with a large font the control goes under its
/// label.
class _SwitchRow extends StatelessWidget {
  const _SwitchRow({
    required this.label,
    required this.value,
    required this.onToggle,
  });

  final String label;
  final bool value;
  final VoidCallback onToggle;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final words = WholeWords(
      label,
      style: theme.textTheme.titleMedium,
      align: TextAlign.start,
    );
    final control = theme.platform == TargetPlatform.iOS
        ? CupertinoSwitch(
            value: value,
            activeTrackColor: theme.colorScheme.primary,
            onChanged: (_) => onToggle(),
          )
        : Switch(value: value, onChanged: (_) => onToggle());
    return Semantics(
      container: true,
      toggled: value,
      // Without it iOS reads a switch as dimmed.
      enabled: true,
      label: label,
      onTap: onToggle,
      excludeSemantics: true,
      child: Material(
        color: theme.colorScheme.surfaceContainer,
        borderRadius: BorderRadius.circular(AppRadius.md),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onToggle,
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 56),
            child: Padding(
              padding: const EdgeInsets.symmetric(
                horizontal: AppSpacing.lg,
                vertical: AppSpacing.md,
              ),
              child: fontScaleOf(context) > 1.3
                  ? Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      spacing: AppSpacing.sm,
                      children: [
                        SizedBox(width: double.infinity, child: words),
                        control,
                      ],
                    )
                  : Row(
                      spacing: AppSpacing.md,
                      children: [
                        Expanded(child: words),
                        control,
                      ],
                    ),
            ),
          ),
        ),
      ),
    );
  }
}
