import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';
import 'package:room_planner_ar/core/ui/app_tokens.dart';
import 'package:room_planner_ar/features/room_scan/domain/length_input.dart';
import 'package:room_planner_ar/features/room_scan/presentation/scan_parts.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';

/// Digits and one point or comma (also the Arabic one).
final _meters = RegExp(r'^\d*([.,\u066B]\d*)?$');
final _digits = RegExp(r'^\d*$');

/// A length with its name: one field with meters, or feet and inches, which
/// stand one under another with a large font or on a narrow screen.
class LengthField extends StatelessWidget {
  const LengthField({
    required this.name,
    required this.input,
    required this.onChanged,
    this.isError = false,
    this.action = TextInputAction.done,
    super.key,
  });

  final String name;
  final LengthInput input;
  final ValueChanged<LengthInput> onChanged;
  final bool isError;
  final TextInputAction action;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final imperial = input.imperial;
    final main = _NumberField(
      value: input.main,
      onChanged: (text) => onChanged(input.copyWith(main: text)),
      suffix: imperial ? l10n.scanUnitFeet : l10n.scanUnitMeters,
      label: imperial ? l10n.scanFieldFeet(name) : l10n.scanFieldMeters(name),
      allowed: imperial ? _digits : _meters,
      maxLength: imperial ? 3 : 6,
      decimal: !imperial,
      isError: isError,
      action: imperial ? TextInputAction.next : action,
    );
    final inches = _NumberField(
      value: input.inches,
      onChanged: (text) => onChanged(input.copyWith(inches: text)),
      suffix: l10n.scanUnitInches,
      label: l10n.scanFieldInches(name),
      allowed: _digits,
      maxLength: 2,
      decimal: false,
      isError: isError,
      action: action,
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: AppSpacing.xs,
      children: [
        // The fields say it themselves.
        ExcludeSemantics(
          child: Text(name, style: Theme.of(context).textTheme.bodyMedium),
        ),
        if (!imperial)
          main
        else if (scanStacked(context)) ...[
          main,
          inches,
        ] else
          Row(
            spacing: AppSpacing.sm,
            children: [
              Expanded(child: main),
              Expanded(child: inches),
            ],
          ),
      ],
    );
  }
}

class _NumberField extends StatefulWidget {
  const _NumberField({
    required this.value,
    required this.onChanged,
    required this.suffix,
    required this.label,
    required this.allowed,
    required this.maxLength,
    required this.decimal,
    required this.isError,
    required this.action,
  });

  final String value;
  final ValueChanged<String> onChanged;
  final String suffix;
  final String label;
  final RegExp allowed;
  final int maxLength;
  final bool decimal;
  final bool isError;
  final TextInputAction action;

  @override
  State<_NumberField> createState() => _NumberFieldState();
}

class _NumberFieldState extends State<_NumberField> {
  late final _text = TextEditingController(text: widget.value);

  @override
  void didUpdateWidget(_NumberField old) {
    super.didUpdateWidget(old);
    if (widget.value != _text.text) _text.text = widget.value;
  }

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    OutlineInputBorder border(Color color) => OutlineInputBorder(
      borderRadius: BorderRadius.circular(AppRadius.sm),
      borderSide: BorderSide(color: color),
    );
    final color = widget.isError
        ? theme.colorScheme.error
        : theme.colorScheme.outline;
    return Semantics(
      label: widget.label,
      child: TextField(
        controller: _text,
        style: theme.textTheme.bodyLarge,
        keyboardType: TextInputType.numberWithOptions(decimal: widget.decimal),
        textInputAction: widget.action,
        inputFormatters: [
          TextInputFormatter.withFunction(
            (old, next) =>
                next.text.length <= widget.maxLength &&
                    widget.allowed.hasMatch(next.text)
                ? next
                : old,
          ),
        ],
        decoration: InputDecoration(
          isDense: true,
          suffixIcon: ExcludeSemantics(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: AppSpacing.md),
              child: Text(widget.suffix, style: theme.textTheme.bodyLarge),
            ),
          ),
          suffixIconConstraints: const BoxConstraints(),
          enabledBorder: border(color),
          focusedBorder: border(
            widget.isError ? color : theme.colorScheme.primary,
          ),
        ),
        onChanged: widget.onChanged,
      ),
    );
  }
}

/// The reason under a field; a screen reader says it when it appears.
class FieldError extends StatelessWidget {
  const FieldError({required this.text, super.key});

  final String text;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Semantics(
      liveRegion: true,
      child: Text(
        text,
        style: theme.textTheme.bodySmall?.copyWith(
          color: theme.colorScheme.error,
        ),
      ),
    );
  }
}
