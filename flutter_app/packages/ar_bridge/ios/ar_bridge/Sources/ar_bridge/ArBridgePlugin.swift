import Flutter
import UIKit

/// iOS side of `ar_bridge`: the capability profile and the ARKit session of a
/// new design. TODO(ar-dev): RoomPlan and `CapturedRoom` -> `RoomModel` (axes per
/// contracts/room-model.schema.json) with `add-room-scan`.
/// Channel names must match `lib/src/ar_bridge_channels.dart`.
@MainActor
public final class ArBridgePlugin: NSObject, @preconcurrency FlutterPlugin,
  @preconcurrency FlutterStreamHandler
{
  static let methodChannelName = "com.roomplannerar.ar_bridge/methods"
  static let eventChannelName = "com.roomplannerar.ar_bridge/session_events"
  static let arViewType = "com.roomplannerar.ar_bridge/ar_view"

  private let modelFiles = ModelFileChecker(
    isInBackground: { UIApplication.shared.applicationState == .background })
  private var eventSink: FlutterEventSink?
  private var session: ArKitSession?
  private weak var viewContainer: ArViewContainer?

  public static func register(with registrar: FlutterPluginRegistrar) {
    let instance = ArBridgePlugin()
    let methods = FlutterMethodChannel(
      name: methodChannelName, binaryMessenger: registrar.messenger())
    registrar.addMethodCallDelegate(instance, channel: methods)
    let events = FlutterEventChannel(
      name: eventChannelName, binaryMessenger: registrar.messenger())
    events.setStreamHandler(instance)
    registrar.register(ArViewFactory(plugin: instance), withId: arViewType)
    // Only a published plugin gets detachFromEngine.
    registrar.publish(instance)
  }

  public func detachFromEngine(for registrar: FlutterPluginRegistrar) {
    modelFiles.cancelAll()
  }

  public func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    switch call.method {
    case "getCapabilityProfile":
      return result(DeviceCapabilityProfile.current().wire)
    case "checkModelFile":
      guard let path = call.arguments as? String else {
        return result(ModelFileCheck.notChecked.rawValue)
      }
      Task { [modelFiles] in
        result(await modelFiles.check(URL(fileURLWithPath: path)).rawValue)
      }
      return
    case "startViewSnapshot":
      return result(session?.startViewSnapshot.map(FlutterStandardTypedData.init(bytes:)))
    case "openSession": openSession()
    case "closeSession": closeSession()
    case "scan": session?.scan()
    case "skip": session?.skip()
    case "confirm": session?.confirm()
    case "restart": session?.restart()
    case "addModel":
      guard let wire = call.arguments as? [String: Any], let model = EditorModel(wire: wire),
        let path = wire["filePath"] as? String
      else { return result(FlutterError(code: "unknown", message: "Wrong model", details: nil)) }
      session?.addModel(model, file: URL(fileURLWithPath: path))
    case "confirmPlacement": return result(session?.confirmPlacement() ?? false)
    case "cancelPlacement": session?.edit { $0.cancelPlacement() }
    case "done": session?.edit { $0.done() }
    case "deleteSelected": session?.edit { $0.deleteSelected() }
    default:
      return result(FlutterMethodNotImplemented)
    }
    result(nil)
  }

  /// Also the retry after a failure: every attempt is a new session.
  private func openSession() {
    closeSession()
    let session = ArKitSession(
      onChange: { [weak self] state in self?.eventSink?(state.wire) },
      onEdit: { [weak self] state, event in
        self?.eventSink?(["editor": state.wire(with: event)])
      })
    self.session = session
    eventSink?(ArSessionState.starting.wire)
    // The screen stays on while the AR screen is open, also with an error.
    UIApplication.shared.isIdleTimerDisabled = true
    session.start()
    viewContainer?.show(session.view)
  }

  private func closeSession() {
    guard let session else { return }
    session.close()
    self.session = nil
    UIApplication.shared.isIdleTimerDisabled = false
  }

  /// The view and the session may come in any order.
  fileprivate func attach(_ container: ArViewContainer) {
    viewContainer = container
    container.show(session?.view)
  }

  public func onListen(
    withArguments arguments: Any?, eventSink events: @escaping FlutterEventSink
  ) -> FlutterError? {
    eventSink = events
    return nil
  }

  public func onCancel(withArguments arguments: Any?) -> FlutterError? {
    eventSink = nil
    return nil
  }
}

@MainActor
private final class ArViewFactory: NSObject, @preconcurrency FlutterPlatformViewFactory {
  private weak var plugin: ArBridgePlugin?

  init(plugin: ArBridgePlugin) { self.plugin = plugin }

  func create(
    withFrame frame: CGRect, viewIdentifier viewId: Int64, arguments args: Any?
  ) -> FlutterPlatformView {
    let container = ArViewContainer(frame: frame)
    plugin?.attach(container)
    return container
  }
}

/// Black until a session shows its camera here.
private final class ArViewContainer: UIView, FlutterPlatformView {
  override init(frame: CGRect) {
    super.init(frame: frame)
    backgroundColor = .black
  }

  required init?(coder: NSCoder) { nil }

  func view() -> UIView { self }

  func show(_ camera: UIView?) {
    guard let camera else { return }
    camera.frame = bounds
    camera.autoresizingMask = [.flexibleWidth, .flexibleHeight]
    addSubview(camera)
  }
}
