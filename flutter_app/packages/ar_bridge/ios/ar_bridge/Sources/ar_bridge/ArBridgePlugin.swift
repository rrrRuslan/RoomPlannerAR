import ARKit
import Flutter
import UIKit

/// iOS side of `ar_bridge` (stub).
///
/// Capability checks are real: AR = ARKit world tracking, scanning = LiDAR
/// scene reconstruction, the same check the reference app uses to hide the
/// scan mode on iPhones without LiDAR.
/// TODO(ar-dev): the ARKit/RoomPlan session, `CapturedRoom` -> `RoomModel`
/// conversion (axes per contracts/room-model.schema.json) and session events,
/// adapted from reference/ios-app.
/// Channel names must match `lib/src/ar_bridge_channels.dart`.
public final class ArBridgePlugin: NSObject, FlutterPlugin, FlutterStreamHandler {
  static let methodChannelName = "com.roomplannerar.ar_bridge/methods"
  static let eventChannelName = "com.roomplannerar.ar_bridge/session_events"
  static let arViewType = "com.roomplannerar.ar_bridge/ar_view"

  private var eventSink: FlutterEventSink?

  public static func register(with registrar: FlutterPluginRegistrar) {
    let instance = ArBridgePlugin()
    let methods = FlutterMethodChannel(
      name: methodChannelName, binaryMessenger: registrar.messenger())
    registrar.addMethodCallDelegate(instance, channel: methods)
    let events = FlutterEventChannel(
      name: eventChannelName, binaryMessenger: registrar.messenger())
    events.setStreamHandler(instance)
    registrar.register(StubArViewFactory(), withId: arViewType)
  }

  public func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
    switch call.method {
    case "isArSupported":
      result(ARWorldTrackingConfiguration.isSupported)
    case "isScanningSupported":
      result(
        ARWorldTrackingConfiguration.isSupported
          && ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh))
    default:
      result(FlutterMethodNotImplemented)
    }
  }

  public func onListen(
    withArguments arguments: Any?, eventSink events: @escaping FlutterEventSink
  ) -> FlutterError? {
    // No session yet: events (["state": <wire name>]) are sent once a real
    // ARKit/RoomPlan session runs.
    eventSink = events
    return nil
  }

  public func onCancel(withArguments arguments: Any?) -> FlutterError? {
    eventSink = nil
    return nil
  }
}

/// Placeholder until the ARKit/RoomPlan view.
final class StubArViewFactory: NSObject, FlutterPlatformViewFactory {
  func create(
    withFrame frame: CGRect, viewIdentifier viewId: Int64, arguments args: Any?
  ) -> FlutterPlatformView {
    StubArView(frame: frame)
  }

  func createArgsCodec() -> FlutterMessageCodec & NSObjectProtocol {
    FlutterStandardMessageCodec.sharedInstance()
  }
}

final class StubArView: NSObject, FlutterPlatformView {
  private let stubView: UIView

  init(frame: CGRect) {
    stubView = UIView(frame: frame)
    stubView.backgroundColor = .black
    super.init()
  }

  func view() -> UIView { stubView }
}
