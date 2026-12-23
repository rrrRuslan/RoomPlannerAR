/// Compares translated ARB files with the English template
/// (`localization`, "Plural and parameterized strings").
///
/// `dart run tool/arb_check.dart` reports mismatches (CI does the same in
/// `test/l10n/arb_check_test.dart`). With `--strip` it also removes the
/// mismatched messages from the translations, so that `flutter gen-l10n`
/// falls back to the English string for them.
library;

import 'dart:convert';
import 'dart:io';

const _template = 'app_en.arb';

/// Parameters of an ICU message: name to kind (`value`, `plural`, `select`).
/// Apostrophe escaping is not parsed: `use-escaping` is off in `l10n.yaml`.
/// Throws [FormatException] for unbalanced braces or a plural without `other`.
Map<String, String> messageParameters(String message) {
  final found = <String, String>{};
  var i = 0;

  void text({required bool nested}) {
    while (i < message.length) {
      final char = message[i++];
      if (char == '}') {
        if (nested) return;
        throw const FormatException('unexpected }');
      }
      if (char != '{') continue;
      final head = RegExp(r'\s*(\w+)\s*(?:,\s*(\w+)\s*,|\})')
          .matchAsPrefix(message, i);
      if (head == null) throw const FormatException('bad placeholder');
      i = head.end;
      final kind = head[2];
      found.update(
        head[1]!,
        (old) => old == 'value' ? kind ?? old : old,
        ifAbsent: () => kind ?? 'value',
      );
      if (kind == null) continue;
      final selector = RegExp(r'\s*(=?\w+)\s*\{');
      final cases = <String>{};
      for (
        var match = selector.matchAsPrefix(message, i);
        match != null;
        match = selector.matchAsPrefix(message, i)
      ) {
        cases.add(match[1]!);
        i = match.end;
        text(nested: true);
      }
      final end = RegExp(r'\s*\}').matchAsPrefix(message, i);
      if (end == null || !cases.contains('other')) {
        throw const FormatException('bad plural or select');
      }
      i = end.end;
    }
    if (nested) throw const FormatException('missing }');
  }

  text(nested: false);
  return found;
}

/// Keys of [translation] whose parameters differ from [template].
Map<String, String> arbIssues(
  Map<String, dynamic> template,
  Map<String, dynamic> translation,
) {
  final issues = <String, String>{};
  for (final MapEntry(:key, :value) in translation.entries) {
    if (key.startsWith('@')) continue;
    final original = template[key];
    if (original is! String) {
      issues[key] = 'not in the English template';
      continue;
    }
    if (value is! String) {
      issues[key] = 'not a string';
      continue;
    }
    // A broken English message is not the translation's fault: it is thrown,
    // so that nothing gets stripped.
    final expected = messageParameters(original);
    try {
      final actual = messageParameters(value);
      final types = _types(translation, key);
      final ok =
          expected.length == actual.length &&
          expected.entries.every((e) => actual[e.key] == e.value) &&
          types.entries.every((e) => _types(template, key)[e.key] == e.value);
      if (!ok) issues[key] = 'parameters $actual, English has $expected';
    } on FormatException catch (error) {
      issues[key] = error.message;
    }
  }
  return issues;
}

Map<String, Object?> _types(Map<String, dynamic> arb, String key) {
  final meta = arb['@$key'];
  final placeholders = meta is Map ? meta['placeholders'] : null;
  if (placeholders is! Map) return const {};
  return {
    for (final e in placeholders.entries)
      if (e.value case {'type': final Object type}) '${e.key}': type,
  };
}

/// Issues of every translation in [directory]; removes them if [strip].
List<String> checkArbDirectory(Directory directory, {bool strip = false}) {
  Map<String, dynamic> read(File file) =>
      jsonDecode(file.readAsStringSync()) as Map<String, dynamic>;
  final template = read(File('${directory.path}/$_template'));
  final report = <String>[];
  for (final file in directory.listSync().whereType<File>()) {
    final name = file.uri.pathSegments.last;
    if (!name.endsWith('.arb') || name == _template) continue;
    final translation = read(file);
    final issues = arbIssues(template, translation);
    for (final MapEntry(:key, :value) in issues.entries) {
      report.add('$name: $key: $value');
      translation
        ..remove(key)
        ..remove('@$key');
    }
    if (strip && issues.isNotEmpty) {
      file.writeAsStringSync(
        const JsonEncoder.withIndent('  ').convert(translation),
      );
    }
  }
  return report;
}

void main(List<String> args) {
  final report = checkArbDirectory(
    Directory('lib/l10n'),
    strip: args.contains('--strip'),
  );
  report.forEach(stderr.writeln);
  if (report.isNotEmpty) exitCode = 1;
}
