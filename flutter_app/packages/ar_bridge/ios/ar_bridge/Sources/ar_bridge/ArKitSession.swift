import ARKit
import AVFoundation
import CoreImage
import RealityKit

/// One AR session on ARKit, from opening the screen to leaving it. A retry is a
/// new instance. Never asks for the camera permission: without it the session
/// fails.
@MainActor
final class ArKitSession: NSObject {
  /// The camera, the scan grid and the editor; nil when the session could not start.
  private(set) var view: ARView?

  private var model: ArSessionModel!
  private var gridEntity: ScanGridEntity?
  private let editor: ArEditorModel
  private let editorScene = EditorScene()
  private var loading: Task<Void, Never>?
  private var planes: [UUID: DetectedPlane] = [:]
  private var isInterrupted = false
  private var timer: Timer?

  init(
    onChange: @escaping (ArSessionState) -> Void,
    onEdit: @escaping (ArEditorState, ArEditorEvent?) -> Void
  ) {
    editor = ArEditorModel(onUpdate: onEdit)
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
    // Light and reflections of the room on the models.
    configuration.environmentTexturing = .automatic
    view.session.run(configuration)
    view.scene.addAnchor(editorScene.root)
    addGestures(to: view)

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

  // MARK: Editor

  func addModel(_ model: EditorModel, file: URL) {
    guard isReadyForPlacement, let id = editor.addModel(model) else { return }
    loading?.cancel()
    loading = Task { [weak self] in
      let result: Result<Entity, ModelLoadError>
      do {
        result = .success(try await ModelFileChecker.model(file))
      } catch is DamagedModel {
        result = .failure(.damaged)
      } catch {
        // Also a cancelled one; nobody waits for its id any more.
        result = .failure(.fileNotReadable)
      }
      guard let self, !Task.isCancelled else { return }
      switch result {
      case .success(let entity):
        editor.modelLoaded(id: id, box: editorScene.add(entity, id: id))
        editorScene.update(editor)
      case .failure(let error): editor.modelFailed(id: id, error: error)
      }
    }
  }

  func confirmPlacement() -> Bool {
    var isPlaced = false
    edit { isPlaced = $0.confirmPlacement() }
    return isPlaced
  }

  /// A command or a gesture; nothing before the editor and after a failure.
  func edit(_ change: (ArEditorModel) -> Void) {
    guard isReadyForPlacement else { return }
    change(editor)
    editorScene.update(editor)
  }

  private var isReadyForPlacement: Bool {
    if case .running(_, .readyForPlacement) = model.state { return true }
    return false
  }

  private func updateEditor(_ frame: ARFrame) {
    guard isReadyForPlacement else { return }
    var camera: ScreenCamera?
    if case .normal = frame.camera.trackingState, let size = view?.bounds.size, size.width > 0,
      size.height > 0
    {
      camera = ScreenCamera(frame.camera, viewport: size)
    }
    editor.onFrame(
      timeMillis: Int(frame.timestamp * 1000), camera: camera, planes: Array(planes.values))
    editorScene.update(editor)
  }

  private func addGestures(to view: ARView) {
    // One gesture excludes the others: they have no common delegate. Pinching
    // does nothing.
    let drag = UIPanGestureRecognizer(target: self, action: #selector(dragged))
    drag.maximumNumberOfTouches = 1
    for gesture in [
      drag, UIRotationGestureRecognizer(target: self, action: #selector(rotated)),
      UILongPressGestureRecognizer(target: self, action: #selector(pressed)),
    ] {
      view.addGestureRecognizer(gesture)
    }
  }

  @objc private func pressed(_ gesture: UILongPressGestureRecognizer) {
    if gesture.state == .began { edit { $0.longPress(at: point(gesture.location(in: view))) } }
  }

  @objc private func dragged(_ gesture: UIPanGestureRecognizer) {
    let finger = point(gesture.location(in: view))
    switch gesture.state {
    case .began:
      let way = gesture.translation(in: view)
      let place = gesture.location(in: view)
      edit {
        $0.beginDrag(from: point(CGPoint(x: place.x - way.x, y: place.y - way.y)), at: finger)
      }
    case .changed: edit { $0.drag(to: finger) }
    default: edit { $0.endGesture() }
    }
  }

  @objc private func rotated(_ gesture: UIRotationGestureRecognizer) {
    switch gesture.state {
    case .began, .changed:
      edit {
        if gesture.state == .began {
          $0.beginRotation(
            at: (0..<gesture.numberOfTouches).map { point(gesture.location(ofTouch: $0, in: view)) }
          )
        }
        $0.rotate(clockwise: gesture.rotation)
      }
      gesture.rotation = 0
    default: edit { $0.endGesture() }
    }
  }

  /// In the coordinates of `ScreenCamera`.
  private func point(_ place: CGPoint) -> SIMD2<Double> {
    guard let size = view?.bounds.size else { return .zero }
    return [2 * place.x / size.width - 1, 1 - 2 * place.y / size.height]
  }

  // MARK: Session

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
    loading?.cancel()
    editorScene.root.removeFromParent()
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
      updateEditor(frame)
    }
  }

  nonisolated func session(_ session: ARSession, didAdd anchors: [ARAnchor]) {
    MainActor.assumeIsolated { updatePlanes(anchors) }
  }

  nonisolated func session(_ session: ARSession, didUpdate anchors: [ARAnchor]) {
    MainActor.assumeIsolated { updatePlanes(anchors) }
  }

  nonisolated func session(_ session: ARSession, didRemove anchors: [ARAnchor]) {
    MainActor.assumeIsolated {
      for anchor in anchors { planes[anchor.identifier] = nil }
    }
  }

  private func updatePlanes(_ anchors: [ARAnchor]) {
    for case let anchor as ARPlaneAnchor in anchors {
      planes[anchor.identifier] = DetectedPlane(anchor)
    }
  }

  nonisolated func sessionWasInterrupted(_ session: ARSession) {
    MainActor.assumeIsolated {
      isInterrupted = true
      model.onInterrupted()
      edit { $0.onFrame(timeMillis: 0, camera: nil, planes: []) }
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

extension DetectedPlane {
  init(_ anchor: ARPlaneAnchor) {
    func world(_ point: SIMD3<Float>, _ w: Float) -> SIMD3<Double> {
      let moved = anchor.transform * SIMD4(point, w)
      return SIMD3(Double(moved.x), Double(moved.y), Double(moved.z))
    }
    var normal = normalize(world([0, 1, 0], 0))
    // A ceiling faces down, whatever axes its anchor has. ARKit finds a
    // plane first and classifies it later.
    var isFacingKnown = true
    switch anchor.classification {
    case .ceiling: normal = normal.y > 0 ? -normal : normal
    case .floor, .table, .seat: break
    default: isFacingKnown = anchor.alignment != .horizontal
    }
    self.init(
      normal: normal,
      extent: [Double(anchor.planeExtent.width), Double(anchor.planeExtent.height)],
      boundary: anchor.geometry.boundaryVertices.map { world($0, 1) },
      isFacingKnown: isFacingKnown)
  }
}

extension ScreenCamera {
  /// The app is only in portrait; the view shows the camera image cropped to its
  /// size, and the projection takes that into account.
  init(_ camera: ARCamera, viewport: CGSize) {
    let projection = camera.projectionMatrix(
      for: .portrait, viewportSize: viewport, zNear: 0.01, zFar: 100)
    self.init(
      pose: CameraPose(camera.transform),
      viewProjection: simd_double4x4(projection) * simd_double4x4(camera.viewMatrix(for: .portrait))
    )
  }
}

extension simd_double4x4 {
  init(_ matrix: simd_float4x4) {
    let c = matrix.columns
    self.init(SIMD4<Double>(c.0), SIMD4<Double>(c.1), SIMD4<Double>(c.2), SIMD4<Double>(c.3))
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
