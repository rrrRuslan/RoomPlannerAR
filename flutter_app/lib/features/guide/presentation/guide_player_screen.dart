import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/platform/device_settings.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/catalog/presentation/catalog_ui.dart';
import 'package:room_planner_ar/features/guide/domain/guide.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// The topics of one section, as the menu had them when the player opened,
/// and the chosen one.
typedef GuidePlayerArgs = ({List<GuideTopic> topics, int index});

String guideSectionTitle(AppLocalizations l10n, GuideSection section) =>
    switch (section) {
      GuideSection.designs => l10n.guideSectionDesigns,
      GuideSection.scans => l10n.guideSectionScans,
    };

/// The player of a section. The video comes with tasks 5.3 and 5.4; until then
/// it shows which topic was chosen.
class GuidePlayerScreen extends ConsumerStatefulWidget {
  const GuidePlayerScreen({required this.args, super.key});

  final GuidePlayerArgs args;

  @override
  ConsumerState<GuidePlayerScreen> createState() => _GuidePlayerScreenState();
}

class _GuidePlayerScreenState extends ConsumerState<GuidePlayerScreen> {
  final _messenger = GlobalKey<ScaffoldMessengerState>();

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    final (:topics, :index) = widget.args;
    final formats = ref.watch(deviceFormattingProvider);
    return CatalogPage(
      title: guideSectionTitle(l10n, topics[index].section),
      messengerKey: _messenger,
      body: ListView(
        padding: EdgeInsets.fromLTRB(
          AppSpacing.lg,
          AppSpacing.lg,
          AppSpacing.lg,
          MediaQuery.paddingOf(context).bottom + AppSpacing.lg,
        ),
        children: [
          Semantics(
            header: true,
            child: Text(
              topics[index].title,
              textAlign: TextAlign.center,
              style: theme.textTheme.titleLarge,
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          Text(
            l10n.guidePosition(
              formats.formatNumber(index + 1),
              formats.formatNumber(topics.length),
            ),
            textAlign: TextAlign.center,
            style: theme.textTheme.bodyLarge?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}
