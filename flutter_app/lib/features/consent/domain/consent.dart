/// The answer to the consent request. Anything but [granted] means that
/// nothing is collected.
enum ConsentDecision { unanswered, granted, denied }

/// What is kept on the device about consent (ADR-013, section 2).
class ConsentRecord {
  const ConsentRecord({required this.granted, this.cleanupPending = false});

  final bool granted;

  /// Consent was withdrawn and data collected before may still be on the
  /// device.
  final bool cleanupPending;

  @override
  bool operator ==(Object other) =>
      other is ConsentRecord &&
      other.granted == granted &&
      other.cleanupPending == cleanupPending;

  @override
  int get hashCode => Object.hash(granted, cleanupPending);

  @override
  String toString() =>
      'ConsentRecord(granted: $granted, cleanupPending: $cleanupPending)';
}
