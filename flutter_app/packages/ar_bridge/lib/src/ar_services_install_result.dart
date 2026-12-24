/// How [ArBridge.installArServices] ended. Read the capability profile again
/// after any of them.
enum ArServicesInstallResult {
  /// Installed and up to date: enter AR.
  ready,

  /// The user said no: explain that AR needs the services; the rest of the app
  /// keeps working.
  declined,

  /// Show the error state with "Retry".
  failed,

  /// Nothing was started: show the offline state with "Retry".
  offline,
}
