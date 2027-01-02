import 'package:flutter/widgets.dart' show StringCharacters;

/// The name of a scan (`room-scan`, "Scan name"): 3 to 30 characters as the
/// user sees them, without the spaces at the ends.
abstract final class ScanName {
  static const minLength = 3;
  static const maxLength = 30;

  /// The name to save, or null when [input] cannot be one.
  static String? of(String input) {
    final name = input.trim();
    final length = name.characters.length;
    return length < minLength || length > maxLength ? null : name;
  }
}
