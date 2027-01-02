import ARKit
import AVFoundation
import RoomPlan
import simd

/// One automatic scan on RoomPlan, from the camera to the model of the room. A
/// restart is a new instance. Never asks for the camera permission: without it the
/// scan fails.
@MainActor
final class RoomPlanScan: NSObject {
  /// The camera with the outlines of RoomPlan; nil when the scan could not start.
  private(set) var view: RoomCaptureView?

  private var model: RoomScanModel!
  private let onChange: (RoomScanState) -> Void
  private let viewDelegate = RoomPlanViewDelegate()
  private var isCapturing = false
  private var wentToBackground = false
  private var processing: Task<Void, Never>?
  private var timer: Timer?

  /// `startsAtOnce`: a restart, without the tips.
  init(startsAtOnce: Bool, onChange: @escaping (RoomScanState) -> Void) {
    self.onChange = onChange
    super.init()
    model = RoomScanModel(startsAtOnce: startsAtOnce) { [weak self] in self?.onState($0) }
  }

  func open() {
    guard RoomCaptureSession.isSupported else { return model.onStartFailed(.notSupported) }
    // Running a session without this check would show the system request.
    guard AVCaptureDevice.authorizationStatus(for: .video) == .authorized else {
      return model.onStartFailed(.cameraPermissionDenied)
    }

    let view = RoomCaptureView(frame: .zero)
    self.view = view
    viewDelegate.onEnded = { [weak self] in self?.onEnded($0, error: $1) }
    view.delegate = viewDelegate
    view.captureSession.delegate = self
    // The camera under the tips; nothing is scanned yet.
    view.captureSession.arSession.run(ARWorldTrackingConfiguration())

    NotificationCenter.default.addObserver(
      self, selector: #selector(didEnterBackground),
      name: UIApplication.didEnterBackgroundNotification, object: nil)
    let timer = Timer(timeInterval: Self.tick, repeats: true) { [weak self] _ in
      MainActor.assumeIsolated { self?.onTick() }
    }
    RunLoop.main.add(timer, forMode: .common)
    self.timer = timer
  }

  func start() { model.start() }

  func finish() { model.finish() }

  func close() {
    processing?.cancel()
    release()
    view?.removeFromSuperview()
    view = nil
  }

  private func onState(_ state: RoomScanState) {
    switch state {
    case .starting, .ready: break
    case .scanning: capture()
    case .processing:
      // Gives the data to `onEnded`.
      isCapturing = false
      view?.captureSession.stop()
    case .startFailed, .completed, .processingFailed, .interrupted: release()
    }
    onChange(state)
  }

  private func capture() {
    guard !isCapturing else { return }
    isCapturing = true
    var configuration = RoomCaptureSession.Configuration()
    // The hints are texts of the app.
    configuration.isCoachingEnabled = false
    view?.captureSession.run(configuration: configuration)
  }

  /// Releases the camera; the view stays under the next screen until `close`.
  private func release() {
    timer?.invalidate()
    timer = nil
    NotificationCenter.default.removeObserver(self)
    guard let session = view?.captureSession else { return }
    session.delegate = nil
    viewDelegate.onEnded = nil
    if isCapturing { session.stop() }
    isCapturing = false
    session.arSession.pause()
  }

  private func onTick() {
    let frame = view?.captureSession.arSession.currentFrame
    model.onTick(
      seconds: Self.tick, frame: frame?.timestamp,
      tracking: frame.map {
        ArTracking(
          $0.camera.trackingState,
          lightIntensity: $0.lightEstimate.map { Double($0.ambientIntensity) })
      } ?? .initializing,
      isAppActive: UIApplication.shared.applicationState == .active)
    if processing == nil, model.isDataLate { model.onProcessed(nil) }
  }

  @objc private func didEnterBackground() {
    wentToBackground = true
    model.onBackground()
  }

  /// RoomPlan may tell it twice: through the view and through the session.
  private func onEnded(_ data: CapturedRoomData, error: Error?) {
    guard processing == nil else { return }
    guard model.onEnded(RoomScanModel.End(error)) else { return }
    processing = Task { [weak self] in
      let room = await self?.process(data)
      guard !Task.isCancelled else { return }
      self?.model.onProcessed(room.map { RoomModel(ScannedRoom($0)) })
    }
  }

  /// In the background iOS may refuse the GPU: then once more after the return.
  private func process(_ data: CapturedRoomData) async -> CapturedRoom? {
    while !Task.isCancelled {
      while UIApplication.shared.applicationState == .background, !Task.isCancelled {
        try? await Task.sleep(for: .seconds(Self.tick))
      }
      wentToBackground = false
      if let room = try? await RoomBuilder(options: [.beautifyObjects]).capturedRoom(from: data) {
        return room
      }
      guard wentToBackground else { return nil }
    }
    return nil
  }

  private static let tick = 0.2
}

/// Without the 3D result of RoomPlan: the app shows its own plan. Not private only
/// because of NSCoding.
final class RoomPlanViewDelegate: NSObject, RoomCaptureViewDelegate {
  var onEnded: (@MainActor (CapturedRoomData, Error?) -> Void)?

  override init() {}

  // RoomPlan asks for NSCoding and does not use it.
  required init?(coder: NSCoder) { nil }

  func encode(with coder: NSCoder) {}

  func captureView(shouldPresent roomDataForProcessing: CapturedRoomData, error: Error?) -> Bool {
    DispatchQueue.main.async { self.onEnded?(roomDataForProcessing, error) }
    return false
  }
}

// RoomPlan does not promise the main queue.
extension RoomPlanScan: RoomCaptureSessionDelegate {
  nonisolated func captureSession(_ session: RoomCaptureSession, didUpdate room: CapturedRoom) {
    let wallCount = room.walls.count
    DispatchQueue.main.async { self.model.onRoom(wallCount: wallCount) }
  }

  nonisolated func captureSession(
    _ session: RoomCaptureSession, didProvide instruction: RoomCaptureSession.Instruction
  ) {
    let hint = RoomScanHint(instruction)
    DispatchQueue.main.async { self.model.onInstruction(hint) }
  }

  nonisolated func captureSession(
    _ session: RoomCaptureSession, didEndWith data: CapturedRoomData, error: Error?
  ) {
    DispatchQueue.main.async { self.onEnded(data, error: error) }
  }
}

extension RoomScanModel.End {
  init(_ error: Error?) {
    guard let error else {
      self = .data
      return
    }
    let isTrackingLost =
      error as? RoomCaptureSession.CaptureError == .worldTrackingFailure
    self = isTrackingLost ? .trackingLost : .failed
  }
}

extension RoomScanHint {
  init?(_ instruction: RoomCaptureSession.Instruction) {
    switch instruction {
    case .moveCloseToWall: self = .tooFar
    case .moveAwayFromWall: self = .tooClose
    case .slowDown: self = .fastMotion
    case .turnOnLight: self = .lowLight
    case .lowTexture: self = .lowTexture
    case .normal: return nil
    @unknown default: return nil
    }
  }
}

extension ScannedRoom {
  init(_ room: CapturedRoom) {
    self.init(
      walls: room.walls.map(Surface.init), doors: room.doors.map(Surface.init),
      windows: room.windows.map(Surface.init), openings: room.openings.map(Surface.init),
      floors: room.floors.map(Surface.init), objects: room.objects.map(Object.init))
  }
}

extension ScannedRoom.Surface {
  init(_ surface: CapturedRoom.Surface) {
    self.init(
      id: surface.identifier, transform: simd_double4x4(surface.transform),
      size: SIMD3(surface.dimensions), wallId: surface.parentIdentifier,
      curve: surface.curve.map {
        ScannedRoom.Curve(
          center: SIMD2($0.center), radius: Double($0.radius),
          startAngle: $0.startAngle.converted(to: .radians).value,
          endAngle: $0.endAngle.converted(to: .radians).value)
      },
      corners: surface.polygonCorners.map { SIMD3($0) })
  }
}

extension ScannedRoom.Object {
  init(_ object: CapturedRoom.Object) {
    self.init(
      id: object.identifier, category: RoomModel.ObjectCategory(object.category),
      transform: simd_double4x4(object.transform), size: SIMD3(object.dimensions))
  }
}

extension RoomModel.ObjectCategory {
  init(_ category: CapturedRoom.Object.Category) {
    self =
      switch category {
      case .bathtub: .bathtub
      case .bed: .bed
      case .chair: .chair
      case .dishwasher: .dishwasher
      case .fireplace: .fireplace
      case .oven: .oven
      case .refrigerator: .refrigerator
      case .sink: .sink
      case .sofa: .sofa
      case .stairs: .stairs
      case .storage: .storage
      case .stove: .stove
      case .table: .table
      case .television: .television
      case .toilet: .toilet
      case .washerDryer: .washerDryer
      @unknown default: .other
      }
  }
}
