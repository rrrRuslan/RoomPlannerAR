/// `major.minor.patch` comparison from spec `app-launch`, "Version comparison"
/// and `design.md` section 3.
final class AppVersion implements Comparable<AppVersion> {
  const AppVersion(this.major, this.minor, this.patch);

  final int major;
  final int minor;
  final int patch;

  static final _valid = RegExp(r'^[0-9]{1,9}(\.[0-9]{1,9}){0,2}$');

  /// Everything from the first `-` or `+` is dropped; the rest must be one to
  /// three ASCII-digit components. Anything else (empty, `v2.1`, `2.1.0.4`,
  /// spaces) is invalid and gives `null`.
  static AppVersion? tryParse(String? value) {
    if (value == null) return null;
    final cut = value.indexOf(RegExp('[-+]'));
    final core = cut < 0 ? value : value.substring(0, cut);
    if (!_valid.hasMatch(core)) return null;
    final parts = core.split('.').map(int.parse).toList();
    return AppVersion(
      parts[0],
      parts.length > 1 ? parts[1] : 0,
      parts.length > 2 ? parts[2] : 0,
    );
  }

  /// Normalised `major.minor.patch`, stored with the "Later" record.
  String get normalized => '$major.$minor.$patch';

  @override
  int compareTo(AppVersion other) {
    final byMajor = major.compareTo(other.major);
    if (byMajor != 0) return byMajor;
    final byMinor = minor.compareTo(other.minor);
    return byMinor != 0 ? byMinor : patch.compareTo(other.patch);
  }

  bool operator <(AppVersion other) => compareTo(other) < 0;

  @override
  bool operator ==(Object other) =>
      other is AppVersion && compareTo(other) == 0;

  @override
  int get hashCode => Object.hash(major, minor, patch);

  @override
  String toString() => normalized;
}
