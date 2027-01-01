import AVFoundation
import Flutter
import Network
import UIKit

@main
@objc class AppDelegate: FlutterAppDelegate, FlutterImplicitEngineDelegate {
  override func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
  ) -> Bool {
    return super.application(application, didFinishLaunchingWithOptions: launchOptions)
  }

  func didInitializeImplicitFlutterEngine(_ engineBridge: FlutterImplicitEngineBridge) {
    GeneratedPluginRegistrant.register(with: engineBridge.pluginRegistry)
    connectivity.register(with: engineBridge.applicationRegistrar.messenger())
    registerStorageChannel(with: engineBridge.applicationRegistrar.messenger())
    registerDeviceSettingsChannel(with: engineBridge.applicationRegistrar.messenger())
    registerPermissionsChannel(with: engineBridge.applicationRegistrar.messenger())
  }

  /// Camera access (spec permissions). The system asks only once, so there is
  /// no rationale: after a denial only Settings can help.
  private func registerPermissionsChannel(with messenger: FlutterBinaryMessenger) {
    FlutterMethodChannel(
      name: "com.roomplannerar.flutter/permissions", binaryMessenger: messenger
    ).setMethodCallHandler { call, result in
      let facts = { () -> [String: Bool] in
        let status = AVCaptureDevice.authorizationStatus(for: .video)
        return [
          "granted": status == .authorized,
          "denied": status == .denied,
          "restricted": status == .restricted,
        ]
      }
      switch call.method {
      case "cameraFacts":
        result(facts())
      case "requestCamera":
        AVCaptureDevice.requestAccess(for: .video) { _ in
          DispatchQueue.main.async { result(facts()) }
        }
      case "openSettings":
        guard let url = URL(string: UIApplication.openSettingsURLString) else {
          result(false)
          return
        }
        UIApplication.shared.open(url, options: [:]) { result($0) }
      default:
        result(FlutterMethodNotImplemented)
      }
    }
  }

  /// Region and 12/24h setting of the device (spec localization): `j` in a
  /// date template resolves to the hour cycle the user chose.
  private func registerDeviceSettingsChannel(with messenger: FlutterBinaryMessenger) {
    FlutterMethodChannel(
      name: "com.roomplannerar.flutter/device_settings", binaryMessenger: messenger
    ).setMethodCallHandler { call, result in
      guard call.method == "read" else {
        result(FlutterMethodNotImplemented)
        return
      }
      let hour = DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: .current) ?? ""
      result([
        "region": Locale.current.region?.identifier ?? "",
        // The hour cycles of 0-23 and 1-24 are `H` and `k`.
        "use24HourFormat": hour.contains("H") || hour.contains("k"),
        // The region's system unless the user chose another one.
        "measurementSystem": Locale.current.measurementSystem == .us
          ? "us" : (Locale.current.measurementSystem == .uk ? "uk" : "metric"),
      ])
    }
  }

  private let connectivity = ConnectivityChannel()

  /// Marks the launch-data directory as excluded from the iCloud/iTunes
  /// backup (design.md, section 5). Set on the directory, because replacing a
  /// file atomically would drop the mark from the file.
  private func registerStorageChannel(with messenger: FlutterBinaryMessenger) {
    FlutterMethodChannel(name: "com.roomplannerar.flutter/storage", binaryMessenger: messenger)
      .setMethodCallHandler { call, result in
        guard call.method == "excludeFromBackup", let path = call.arguments as? String else {
          result(FlutterMethodNotImplemented)
          return
        }
        var url = URL(fileURLWithPath: path, isDirectory: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        do {
          try url.setResourceValues(values)
          result(nil)
        } catch {
          result(FlutterError(code: "exclude_failed", message: nil, details: nil))
        }
      }
  }
}

/// Connection verdict from `NWPathMonitor`: online only when the path is
/// `satisfied`. iOS does not report a Wi-Fi without internet as unsatisfied,
/// and that is intended (spec "iOS network without internet access").
final class ConnectivityChannel: NSObject, FlutterStreamHandler {
  private let monitor = NWPathMonitor()
  private var sink: FlutterEventSink?
  // Main-thread only. `currentPath` is unreliable before the first update, so
  // early "current" calls wait for it.
  private var known: Bool?
  private var waiting: [FlutterResult] = []

  func register(with messenger: FlutterBinaryMessenger) {
    FlutterMethodChannel(name: "com.roomplannerar.flutter/connectivity", binaryMessenger: messenger)
      .setMethodCallHandler { [weak self] call, result in
        if call.method == "current" {
          if let known = self?.known { result(known) } else { self?.waiting.append(result) }
        } else {
          result(FlutterMethodNotImplemented)
        }
      }
    FlutterEventChannel(name: "com.roomplannerar.flutter/connectivity/events", binaryMessenger: messenger)
      .setStreamHandler(self)
    monitor.pathUpdateHandler = { [weak self] path in
      DispatchQueue.main.async {
        guard let self = self else { return }
        let online = path.status == .satisfied
        self.known = online
        self.waiting.forEach { $0(online) }
        self.waiting.removeAll()
        self.sink?(online)
      }
    }
    monitor.start(queue: DispatchQueue(label: "com.roomplannerar.flutter.connectivity"))
  }

  func onListen(withArguments arguments: Any?, eventSink events: @escaping FlutterEventSink) -> FlutterError? {
    sink = events
    return nil
  }

  func onCancel(withArguments arguments: Any?) -> FlutterError? {
    sink = nil
    return nil
  }
}
