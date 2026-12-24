import ARKit
import AVFoundation
import CoreImage
import RealityKit

/// One AR session on ARKit, from opening the screen to leaving it. A retry is a
/// new instance. Never asks for the camera permission: without it the session
/// fails.
@MainActor
final class ArKitSession: NSObject {
  /// The camera and the scan grid; nil when the session could not start.
  private(set) var view: ARView?

  private var model: ArSessionModel!
  private var gridEntity: ScanGridEntity?
  private var isInterrupted = false
  private var timer: Timer?

  init(onChange: @escaping (ArSessionState) -> Void) {
    super.init()
    model = ArSessionModel(
      takeSnapshot: { [weak self] in self?.takeSnapshot() }, onChange: onChange)
  }

  func start() {
    guard ARWorldTrackingConfiguration.isSupported else { return model.onFailed(.arNotAvailable) }
    // Running a session without this check would show the system request.
    guard Self.hasCameraPermission else { return model.onFailed(.cameraPermissionDenied) }

    let view = ARView(frame: .zero, cameraMode: .ar, automaticallyConfigureSession: false)
    self.view = view
    view.session.delegate = self
    let configuration = ARWorldTrackingConfiguration()
    configuration.planeDetection = [.horizontal, .vertical]
    view.session.run(configuration)

    let timer = Timer(timeInterval: 1, repeats: true) { [weak self] _ in
      MainActor.assumeIsolated { self?.onSecond() }
    }
    RunLoop.main.add(timer, forMode: .common)
    self.timer = timer
  }

  func scan() { model.scan() }

  func skip() { model.skip() }

  func confirm() { model.confirm() }

  func restart() {
    model.restart()
    updateGrid()
  }

  var startViewSnapshot: Data? { model.startViewSnapshot }

  func close() {
    stop()
    model.close()
    view?.removeFromSuperview()
    view = nil
  }

  private static var hasCameraPermission: Bool {
    AVCaptureDevice.authorizationStatus(for: .video) == .authorized
  }

  /// Releases the camera; the view stays under the error screen until `close`.
  private func stop() {
    timer?.invalidate()
    timer = nil
    view?.session.delegate = nil
    view?.session.pause()
    gridEntity?.removeFromParent()
    gridEntity = nil
  }

  private func onSecond() {
    let isActive = UIApplication.shared.applicationState == .active
    if model.onSecond(isAppActive: isActive, isInterrupted: isInterrupted) { stop() }
  }

  private func updateGrid() {
    guard let grid = model.grid else {
      gridEntity?.removeFromParent()
      gridEntity = nil
      return
    }
    // Restart and Skip between two frames give a new grid at another place.
    if gridEntity?.isAt(grid) != true {
      gridEntity?.removeFromParent()
      let entity = ScanGridEntity(grid)
      view?.scene.addAnchor(entity)
      gridEntity = entity
    }
    gridEntity?.update(grid)
  }

  /// The camera image without the grid, turned to portrait.
  private func takeSnapshot() -> Data? {
    guard let pixels = view?.session.currentFrame?.capturedImage else { return nil }
    let image = CIImage(cvPixelBuffer: pixels).oriented(.right)
      .transformed(by: CGAffineTransform(scaleX: 0.5, y: 0.5))
    return CIContext().jpegRepresentation(
      of: image, colorSpace: CGColorSpace(name: CGColorSpace.sRGB)!)
  }
}

// ARKit calls the delegate on the main queue (`delegateQueue` is nil).
extension ArKitSession: ARSessionDelegate {
  nonisolated func session(_ session: ARSession, didUpdate frame: ARFrame) {
    MainActor.assumeIsolated {
      isInterrupted = false
      model.onFrame(
        timeMillis: Int(frame.timestamp * 1000),
        camera: CameraPose(frame.camera.transform),
        tracking: ArTracking(
          frame.camera.trackingState,
          lightIntensity: frame.lightEstimate.map { Double($0.ambientIntensity) }))
      updateGrid()
    }
  }

  nonisolated func sessionWasInterrupted(_ session: ARSession) {
    MainActor.assumeIsolated {
      isInterrupted = true
      model.onInterrupted()
    }
  }

  nonisolated func sessionInterruptionEnded(_ session: ARSession) {
    MainActor.assumeIsolated { isInterrupted = false }
  }

  /// Keeps the world origin, and with it the grid and the models, after the
  /// background or a call.
  nonisolated func sessionShouldAttemptRelocalization(_ session: ARSession) -> Bool { true }

  nonisolated func session(_ session: ARSession, didFailWithError error: Error) {
    MainActor.assumeIsolated {
      var wasRunning = false
      if case .running = model.state { wasRunning = true }
      model.onFailed(ArSessionError(error, wasRunning: wasRunning))
      stop()
    }
  }
}

extension CameraPose {
  /// ARKit's camera looks along -Z, and its X axis points to the bottom edge of
  /// the phone in portrait.
  init(_ transform: simd_float4x4) {
    func axis(_ column: SIMD4<Float>) -> SIMD3<Double> {
      SIMD3(Double(column.x), Double(column.y), Double(column.z))
    }
    self.init(
      position: axis(transform.columns.3),
      forward: -axis(transform.columns.2),
      up: -axis(transform.columns.0))
  }
}
