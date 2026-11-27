package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.Holo3DEngine
import com.example.model.DrawingMode
import com.example.model.HandGesture
import com.example.model.HoloObject
import com.example.model.HoloPaletteColor
import com.example.model.HoloSceneSnapshot
import com.example.model.HoloShapeType
import com.example.model.HoloStroke
import com.example.model.SavedSceneInfo
import com.example.model.TrackedHand
import com.example.model.TrackingStatus
import com.example.model.Vec3
import com.example.storage.SceneStorage
import com.example.tracking.GestureRecognizer
import com.example.tracking.HandFrameResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.PI
import kotlin.math.atan2

enum class ActivePanel {
    NONE,
    SHAPES,
    STYLE,
    SCENES,
    GESTURE_GUIDE
}

data class HoloDrawUiState(
    val hasCameraPermission: Boolean = false,
    val touchStudioMode: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isMirrored: Boolean = true,
    val isTorchOn: Boolean = false,
    val isCameraPaused: Boolean = false,
    val showSkeleton: Boolean = true,
    val showGrid: Boolean = true,
    val hoverScreenNorm: Pair<Float, Float>? = null,
    val trackingStatus: TrackingStatus = TrackingStatus.INITIALIZING,
    val activeGesture: HandGesture = HandGesture.NONE,
    val trackedHands: List<TrackedHand> = emptyList(),
    val frameWidth: Int = 480,
    val frameHeight: Int = 640,
    val fps: Int = 0,
    val latencyMs: Long = 0L,
    val viewportWidth: Float = 1080f,
    val viewportHeight: Float = 1920f,
    val strokes: List<HoloStroke> = emptyList(),
    val activeStroke: HoloStroke? = null,
    val objects: List<HoloObject> = emptyList(),
    val selectedObjectId: String? = null,
    val sceneRotation: Vec3 = Vec3(0.12f, 0f, 0f),
    val sceneScale: Float = 1f,
    val selectedColor: HoloPaletteColor = HoloPaletteColor.CYAN,
    val glowIntensity: Float = 1.15f,
    val brushSize: Float = 6.5f,
    val drawingMode: DrawingMode = DrawingMode.AIR_DRAW,
    val activePanel: ActivePanel = ActivePanel.NONE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val savedScenes: List<SavedSceneInfo> = emptyList(),
    val statusBanner: String? = null,
    val lastExportShareUri: Uri? = null,
    val animPhase: Float = 0f
)

class HoloDrawViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = SceneStorage(application.applicationContext)
    private val gestureRecognizer = GestureRecognizer()

    private val undoStack = ArrayDeque<HoloSceneSnapshot>()
    private val redoStack = ArrayDeque<HoloSceneSnapshot>()

    private val _uiState = MutableStateFlow(
        HoloDrawUiState(
            objects = listOf(
                HoloObject(
                    id = "starter-cube",
                    type = HoloShapeType.CUBE,
                    position = Vec3(0f, 0.05f, 0f),
                    rotation = Vec3(0.38f, 0.55f, 0f),
                    scale = 1f,
                    colorArgb = HoloPaletteColor.CYAN.argb,
                    glowIntensity = 1.15f,
                    autoSpin = true
                )
            ),
            selectedObjectId = "starter-cube",
            savedScenes = storage.listSavedScenes()
        )
    )
    val uiState: StateFlow<HoloDrawUiState> = _uiState.asStateFlow()

    // Smoothing & gesture delta state
    private var smoothedIndexScreen: Pair<Float, Float>? = null
    private var smoothedPalmScreen: Pair<Float, Float>? = null
    private var smoothedPinchScreen: Pair<Float, Float>? = null
    private var prevPalmForOrbit: Pair<Float, Float>? = null
    private var prevTwoHandSpan: Float? = null
    private var prevTwoHandAngle: Float? = null
    private var grabbedObjectId: String? = null
    private var transformUndoPushed = false
    private var laserAnchorPoint: Vec3? = null

    private var frameCounter = 0
    private var lastFpsTimestampMs = SystemClock.uptimeMillis()

    init {
        // 60fps animation tick for holographic pulse & auto-spinning shapes
        viewModelScope.launch {
            var lastTick = SystemClock.uptimeMillis()
            while (true) {
                delay(16L)
                val now = SystemClock.uptimeMillis()
                val dt = ((now - lastTick) / 1000f).coerceIn(0.001f, 0.05f)
                lastTick = now
                _uiState.update { state ->
                    val updatedObjects = state.objects.map { obj ->
                        if (obj.autoSpin && obj.id != grabbedObjectId) {
                            obj.copy(
                                rotation = obj.rotation.copy(
                                    y = obj.rotation.y + dt * 0.72f,
                                    x = obj.rotation.x + dt * 0.22f
                                )
                            )
                        } else obj
                    }
                    state.copy(
                        objects = updatedObjects,
                        animPhase = (state.animPhase + dt) % 1000f
                    )
                }
            }
        }
    }

    fun setCameraPermissionGranted(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                trackingStatus = if (granted) TrackingStatus.SEARCHING else TrackingStatus.NO_CAMERA
            )
        }
    }

    fun enableTouchStudioMode() {
        _uiState.update {
            it.copy(
                touchStudioMode = true,
                trackingStatus = TrackingStatus.NO_CAMERA,
                showSkeleton = false
            )
        }
        showBanner("Touch Studio active — drag to sculpt, pinch to zoom")
    }

    fun updateViewportSize(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        _uiState.update { it.copy(viewportWidth = width, viewportHeight = height) }
    }

    fun toggleCameraFacing() {
        gestureRecognizer.clearHistory()
        resetGestureTrackingState()
        _uiState.update {
            val nextFront = !it.isFrontCamera
            it.copy(
                isFrontCamera = nextFront,
                isMirrored = nextFront,
                isTorchOn = false,
                trackedHands = emptyList(),
                activeGesture = HandGesture.NONE
            )
        }
    }

    fun toggleMirror() {
        _uiState.update { it.copy(isMirrored = !it.isMirrored) }
    }

    fun toggleTorch() {
        _uiState.update { state ->
            if (state.isFrontCamera) state else state.copy(isTorchOn = !state.isTorchOn)
        }
    }

    fun toggleCameraPause() {
        _uiState.update { state ->
            val paused = !state.isCameraPaused
            if (paused) {
                commitActiveStroke()
                resetGestureTrackingState()
            }
            state.copy(
                isCameraPaused = paused,
                trackedHands = if (paused) emptyList() else state.trackedHands,
                activeGesture = if (paused) HandGesture.NONE else state.activeGesture,
                trackingStatus = when {
                    !state.hasCameraPermission -> TrackingStatus.NO_CAMERA
                    paused -> TrackingStatus.PAUSED
                    else -> TrackingStatus.SEARCHING
                }
            )
        }
    }

    fun toggleSkeleton() {
        _uiState.update { it.copy(showSkeleton = !it.showSkeleton) }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun setActivePanel(panel: ActivePanel) {
        _uiState.update { state ->
            state.copy(activePanel = if (state.activePanel == panel) ActivePanel.NONE else panel)
        }
    }

    fun setDrawingMode(mode: DrawingMode) {
        commitActiveStroke()
        _uiState.update { it.copy(drawingMode = mode) }
    }

    fun setSelectedColor(color: HoloPaletteColor) {
        _uiState.update { state ->
            val selId = state.selectedObjectId
            val updatedObjs = if (selId != null) {
                state.objects.map { if (it.id == selId) it.copy(colorArgb = color.argb) else it }
            } else state.objects
            state.copy(selectedColor = color, objects = updatedObjs)
        }
    }

    fun setGlowIntensity(glow: Float) {
        val clamped = glow.coerceIn(0.3f, 1.8f)
        _uiState.update { state ->
            val selId = state.selectedObjectId
            val updatedObjs = if (selId != null) {
                state.objects.map { if (it.id == selId) it.copy(glowIntensity = clamped) else it }
            } else state.objects
            state.copy(glowIntensity = clamped, objects = updatedObjs)
        }
    }

    fun setBrushSize(size: Float) {
        val clamped = size.coerceIn(2f, 16f)
        _uiState.update { state ->
            val selId = state.selectedObjectId
            val updatedObjs = if (selId != null && state.activePanel == ActivePanel.SHAPES) {
                state.objects.map {
                    if (it.id == selId) it.copy(scale = (clamped / 6.5f).coerceIn(0.4f, 2.4f)) else it
                }
            } else state.objects
            state.copy(brushSize = clamped, objects = updatedObjs)
        }
    }

    fun addHoloShape(type: HoloShapeType) {
        pushUndoSnapshot()
        val state = _uiState.value
        val offsetIndex = state.objects.size % 5
        val spawnPos = Vec3(
            x = (offsetIndex - 2) * 0.16f,
            y = ((offsetIndex % 3) - 1) * 0.12f,
            z = 0f
        )
        val newObj = HoloObject(
            id = UUID.randomUUID().toString(),
            type = type,
            position = spawnPos,
            rotation = Vec3(0.35f, 0.45f, 0f),
            scale = (state.brushSize / 6.5f).coerceIn(0.6f, 1.8f),
            colorArgb = state.selectedColor.argb,
            glowIntensity = state.glowIntensity,
            autoSpin = true
        )
        _uiState.update {
            it.copy(
                objects = it.objects + newObj,
                selectedObjectId = newObj.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        showBanner("Spawned ${type.label} hologram")
    }

    fun selectNextObject() {
        _uiState.update { state ->
            if (state.objects.isEmpty()) return@update state
            val idx = state.objects.indexOfFirst { it.id == state.selectedObjectId }
            val next = state.objects[(idx + 1) % state.objects.size]
            state.copy(selectedObjectId = next.id)
        }
    }

    fun toggleSelectedAutoSpin() {
        _uiState.update { state ->
            val selId = state.selectedObjectId ?: return@update state
            state.copy(
                objects = state.objects.map {
                    if (it.id == selId) it.copy(autoSpin = !it.autoSpin) else it
                }
            )
        }
    }

    fun deleteSelectedObject() {
        val selId = _uiState.value.selectedObjectId ?: return
        pushUndoSnapshot()
        _uiState.update { state ->
            val remaining = state.objects.filterNot { it.id == selId }
            state.copy(
                objects = remaining,
                selectedObjectId = remaining.lastOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun resetSceneView() {
        _uiState.update {
            it.copy(
                sceneRotation = Vec3(0.12f, 0f, 0f),
                sceneScale = 1f
            )
        }
        showBanner("3D camera view reset")
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        val current = currentSnapshot()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                strokes = prev.strokes,
                objects = prev.objects,
                sceneRotation = prev.sceneRotation,
                sceneScale = prev.sceneScale,
                activeStroke = null,
                selectedObjectId = prev.objects.lastOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val current = currentSnapshot()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                strokes = next.strokes,
                objects = next.objects,
                sceneRotation = next.sceneRotation,
                sceneScale = next.sceneScale,
                activeStroke = null,
                selectedObjectId = next.objects.lastOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun clearAll() {
        val state = _uiState.value
        if (state.strokes.isEmpty() && state.objects.isEmpty() && state.activeStroke == null) return
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                strokes = emptyList(),
                activeStroke = null,
                objects = emptyList(),
                selectedObjectId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        showBanner("Hologram workspace cleared")
    }

    fun saveCurrentScene(name: String) {
        val snapshot = currentSnapshot()
        viewModelScope.launch(Dispatchers.IO) {
            val saved = storage.saveScene(name, snapshot)
            val list = storage.listSavedScenes()
            _uiState.update {
                it.copy(
                    savedScenes = list,
                    activePanel = ActivePanel.NONE
                )
            }
            showBanner("Saved \"${saved.name}\"")
        }
    }

    fun loadScene(sceneId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = storage.loadScene(sceneId) ?: return@launch
            withContext(Dispatchers.Main) {
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        strokes = loaded.strokes,
                        objects = loaded.objects,
                        sceneRotation = loaded.sceneRotation,
                        sceneScale = loaded.sceneScale,
                        activeStroke = null,
                        selectedObjectId = loaded.objects.lastOrNull()?.id,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        activePanel = ActivePanel.NONE
                    )
                }
                showBanner("Hologram scene loaded")
            }
        }
    }

    fun deleteSavedScene(sceneId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.deleteScene(sceneId)
            val list = storage.listSavedScenes()
            _uiState.update { it.copy(savedScenes = list) }
        }
    }

    fun exportScreenshot(cameraBitmap: Bitmap?) {
        val state = _uiState.value
        val snapshot = currentSnapshot()
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                storage.exportCompositeScreenshot(
                    cameraBitmap = cameraBitmap,
                    width = state.viewportWidth.toInt(),
                    height = state.viewportHeight.toInt(),
                    snapshot = snapshot,
                    selectedObjectId = state.selectedObjectId,
                    showGrid = state.showGrid,
                    animPhase = state.animPhase
                )
            }
            res.onSuccess { export ->
                _uiState.update { it.copy(lastExportShareUri = export.shareUri) }
                showBanner(
                    if (export.savedToGallery) "Screenshot saved to Pictures/HoloDraw 3D"
                    else "Screenshot ready to share"
                )
            }.onFailure {
                showBanner("Screenshot export failed")
            }
        }
    }

    fun consumeShareUri() {
        _uiState.update { it.copy(lastExportShareUri = null) }
    }

    fun onTrackerError(message: String) {
        _uiState.update {
            it.copy(trackingStatus = TrackingStatus.ERROR)
        }
        showBanner(message)
    }

    fun onHandFrameResult(result: HandFrameResult) {
        val currentState = _uiState.value
        if (currentState.isCameraPaused || currentState.touchStudioMode) return

        // Update FPS counter
        frameCounter++
        val now = SystemClock.uptimeMillis()
        val elapsed = now - lastFpsTimestampMs
        var nextFps = currentState.fps
        if (elapsed >= 500L) {
            nextFps = ((frameCounter * 1000L) / elapsed).toInt()
            frameCounter = 0
            lastFpsTimestampMs = now
        }

        val classified = result.hands.map { raw ->
            gestureRecognizer.classifyHand(raw.index, raw.isRightHand, raw.landmarks)
        }

        if (classified.isEmpty()) {
            commitActiveStroke()
            resetGestureTrackingState()
            _uiState.update {
                it.copy(
                    trackedHands = emptyList(),
                    frameWidth = result.frameWidth,
                    frameHeight = result.frameHeight,
                    fps = nextFps,
                    latencyMs = result.latencyMs,
                    activeGesture = HandGesture.NONE,
                    trackingStatus = TrackingStatus.SEARCHING
                )
            }
            return
        }

        val status = if (classified.size >= 2) TrackingStatus.TRACKING_TWO else TrackingStatus.TRACKING_ONE

        // Handle Two-Hand Resize & Rotate when 2 hands are present and neither is making a Fist
        if (classified.size >= 2 &&
            classified[0].gesture != HandGesture.FIST_PAUSE &&
            classified[1].gesture != HandGesture.FIST_PAUSE
        ) {
            commitActiveStroke()
            val handA = classified[0]
            val handB = classified[1]
            val (span, angle) = GestureRecognizer.computeTwoHandSpanAndAngle(handA, handB)

            if (!transformUndoPushed) {
                pushUndoSnapshot()
                transformUndoPushed = true
            }

            val prevSpan = prevTwoHandSpan
            val prevAngle = prevTwoHandAngle
            if (prevSpan != null && prevAngle != null) {
                val scaleFactor = (span / prevSpan).coerceIn(0.92f, 1.08f)
                var dAngle = angle - prevAngle
                while (dAngle > PI.toFloat()) dAngle -= (2f * PI.toFloat())
                while (dAngle < -PI.toFloat()) dAngle += (2f * PI.toFloat())
                dAngle = dAngle.coerceIn(-0.25f, 0.25f)

                _uiState.update { st ->
                    val selId = st.selectedObjectId
                    if (selId != null && st.objects.any { it.id == selId }) {
                        st.copy(
                            objects = st.objects.map { obj ->
                                if (obj.id == selId) {
                                    obj.copy(
                                        scale = (obj.scale * scaleFactor).coerceIn(0.35f, 2.8f),
                                        rotation = obj.rotation.copy(
                                            z = obj.rotation.z - dAngle,
                                            y = obj.rotation.y + dAngle * 0.5f
                                        )
                                    )
                                } else obj
                            }
                        )
                    } else {
                        st.copy(
                            sceneScale = (st.sceneScale * scaleFactor).coerceIn(0.4f, 2.5f),
                            sceneRotation = st.sceneRotation.copy(
                                z = st.sceneRotation.z - dAngle
                            )
                        )
                    }
                }
            }
            prevTwoHandSpan = span
            prevTwoHandAngle = angle

            val twoHandList = classified.map { it.copy(gesture = HandGesture.TWO_HAND_TRANSFORM) }
            _uiState.update {
                it.copy(
                    trackedHands = twoHandList,
                    frameWidth = result.frameWidth,
                    frameHeight = result.frameHeight,
                    fps = nextFps,
                    latencyMs = result.latencyMs,
                    activeGesture = HandGesture.TWO_HAND_TRANSFORM,
                    trackingStatus = status
                )
            }
            return
        }

        // Reset two-hand anchors when back to 1 hand
        prevTwoHandSpan = null
        prevTwoHandAngle = null

        val primary = classified.first()
        val viewW = currentState.viewportWidth
        val viewH = currentState.viewportHeight

        when (primary.gesture) {
            HandGesture.FIST_PAUSE -> {
                commitActiveStroke()
                grabbedObjectId = null
                prevPalmForOrbit = null
                transformUndoPushed = false
            }

            HandGesture.DRAW_INDEX -> {
                grabbedObjectId = null
                prevPalmForOrbit = null
                transformUndoPushed = false

                if (currentState.drawingMode != DrawingMode.INTERACT) {
                    val (nx, ny) = Holo3DEngine.mapFrameNormToScreenNorm(
                        primary.indexTip.x, primary.indexTip.y,
                        result.frameWidth, result.frameHeight, viewW, viewH
                    )
                    val smoothed = emaSmooth(smoothedIndexScreen, nx to ny, 0.44f)
                    smoothedIndexScreen = smoothed

                    val zDepth = (-primary.indexTip.z * 1.4f).coerceIn(-0.55f, 0.55f)
                    val worldPt = Holo3DEngine.screenNormToWorld(
                        smoothed.first, smoothed.second, zDepth,
                        currentState.sceneRotation, currentState.sceneScale, viewW, viewH
                    )
                    appendPointToActiveStroke(worldPt)
                }
            }

            HandGesture.PINCH_GRAB -> {
                commitActiveStroke()
                prevPalmForOrbit = null
                smoothedIndexScreen = null

                val (nx, ny) = Holo3DEngine.mapFrameNormToScreenNorm(
                    primary.pinchCenter.x, primary.pinchCenter.y,
                    result.frameWidth, result.frameHeight, viewW, viewH
                )
                val smoothed = emaSmooth(smoothedPinchScreen, nx to ny, 0.45f)
                smoothedPinchScreen = smoothed

                if (grabbedObjectId == null) {
                    val nearest = Holo3DEngine.findNearestObject(
                        smoothed.first, smoothed.second,
                        currentState.objects, currentState.sceneRotation, currentState.sceneScale,
                        viewW, viewH, maxPixelDist = 260f
                    )
                    if (nearest != null) {
                        pushUndoSnapshot()
                        grabbedObjectId = nearest.id
                        _uiState.update { it.copy(selectedObjectId = nearest.id) }
                    }
                }

                val targetId = grabbedObjectId
                if (targetId != null) {
                    val currentObjZ = _uiState.value.objects.firstOrNull { it.id == targetId }?.position?.z ?: 0f
                    val targetWorld = Holo3DEngine.screenNormToWorld(
                        smoothed.first, smoothed.second, currentObjZ,
                        currentState.sceneRotation, currentState.sceneScale, viewW, viewH
                    )
                    _uiState.update { st ->
                        st.copy(
                            objects = st.objects.map { obj ->
                                if (obj.id == targetId) {
                                    obj.copy(position = obj.position.lerp(targetWorld, 0.55f))
                                } else obj
                            }
                        )
                    }
                }
            }

            HandGesture.OPEN_PALM -> {
                commitActiveStroke()
                grabbedObjectId = null
                smoothedIndexScreen = null
                smoothedPinchScreen = null

                val (nx, ny) = Holo3DEngine.mapFrameNormToScreenNorm(
                    primary.palmCenter.x, primary.palmCenter.y,
                    result.frameWidth, result.frameHeight, viewW, viewH
                )
                val smoothed = emaSmooth(smoothedPalmScreen, nx to ny, 0.38f)
                smoothedPalmScreen = smoothed

                val prev = prevPalmForOrbit
                if (prev != null) {
                    val dx = (smoothed.first - prev.first).coerceIn(-0.15f, 0.15f)
                    val dy = (smoothed.second - prev.second).coerceIn(-0.15f, 0.15f)
                    _uiState.update { st ->
                        if (st.drawingMode == DrawingMode.INTERACT && st.selectedObjectId != null) {
                            st.copy(
                                objects = st.objects.map { obj ->
                                    if (obj.id == st.selectedObjectId) {
                                        obj.copy(
                                            rotation = obj.rotation.copy(
                                                y = obj.rotation.y + dx * 4.2f,
                                                x = obj.rotation.x + dy * 4.2f
                                            )
                                        )
                                    } else obj
                                }
                            )
                        } else {
                            st.copy(
                                sceneRotation = st.sceneRotation.copy(
                                    y = st.sceneRotation.y + dx * 3.4f,
                                    x = (st.sceneRotation.x + dy * 3.0f).coerceIn(-1.35f, 1.35f)
                                )
                            )
                        }
                    }
                }
                prevPalmForOrbit = smoothed
            }

            HandGesture.NONE, HandGesture.TWO_HAND_TRANSFORM -> {
                commitActiveStroke()
                grabbedObjectId = null
                prevPalmForOrbit = null
                smoothedIndexScreen = null
                smoothedPinchScreen = null
                transformUndoPushed = false
            }
        }

        _uiState.update {
            it.copy(
                trackedHands = classified,
                frameWidth = result.frameWidth,
                frameHeight = result.frameHeight,
                fps = nextFps,
                latencyMs = result.latencyMs,
                activeGesture = primary.gesture,
                trackingStatus = status
            )
        }
    }

    // Touch companion interactions (seamless in Touch Studio or alongside webcam)
    fun onTouchDrawStart(normX: Float, normY: Float) {
        val state = _uiState.value
        if (state.drawingMode == DrawingMode.INTERACT) {
            val hit = Holo3DEngine.findNearestObject(
                normX, normY, state.objects, state.sceneRotation, state.sceneScale,
                state.viewportWidth, state.viewportHeight, maxPixelDist = 170f
            )
            if (hit != null) {
                pushUndoSnapshot()
                grabbedObjectId = hit.id
                _uiState.update { it.copy(selectedObjectId = hit.id) }
            }
            return
        }

        val worldPt = Holo3DEngine.screenNormToWorld(
            normX, normY, 0f,
            state.sceneRotation, state.sceneScale, state.viewportWidth, state.viewportHeight
        )
        appendPointToActiveStroke(worldPt)
    }

    fun onTouchDrawDrag(normX: Float, normY: Float, deltaNormX: Float, deltaNormY: Float) {
        val state = _uiState.value
        if (state.drawingMode == DrawingMode.INTERACT) {
            val targetId = grabbedObjectId
            if (targetId != null) {
                val objZ = state.objects.firstOrNull { it.id == targetId }?.position?.z ?: 0f
                val targetWorld = Holo3DEngine.screenNormToWorld(
                    normX, normY, objZ,
                    state.sceneRotation, state.sceneScale, state.viewportWidth, state.viewportHeight
                )
                _uiState.update { st ->
                    st.copy(
                        objects = st.objects.map { obj ->
                            if (obj.id == targetId) obj.copy(position = targetWorld) else obj
                        }
                    )
                }
            } else {
                _uiState.update { st ->
                    st.copy(
                        sceneRotation = st.sceneRotation.copy(
                            y = st.sceneRotation.y + deltaNormX * 3.4f,
                            x = (st.sceneRotation.x + deltaNormY * 3.0f).coerceIn(-1.35f, 1.35f)
                        )
                    )
                }
            }
            return
        }

        val worldPt = Holo3DEngine.screenNormToWorld(
            normX, normY, 0f,
            state.sceneRotation, state.sceneScale, state.viewportWidth, state.viewportHeight
        )
        appendPointToActiveStroke(worldPt)
    }

    fun onTouchDrawEnd() {
        grabbedObjectId = null
        commitActiveStroke()
    }

    fun onTouchPinchTransform(zoomFactor: Float, rotationRad: Float) {
        _uiState.update { st ->
            val selId = st.selectedObjectId
            if (st.drawingMode == DrawingMode.INTERACT && selId != null) {
                st.copy(
                    objects = st.objects.map { obj ->
                        if (obj.id == selId) {
                            obj.copy(
                                scale = (obj.scale * zoomFactor).coerceIn(0.35f, 2.8f),
                                rotation = obj.rotation.copy(z = obj.rotation.z + rotationRad)
                            )
                        } else obj
                    }
                )
            } else {
                st.copy(
                    sceneScale = (st.sceneScale * zoomFactor).coerceIn(0.4f, 2.5f),
                    sceneRotation = st.sceneRotation.copy(z = st.sceneRotation.z + rotationRad)
                )
            }
        }
    }

    fun onPointerHover(normX: Float, normY: Float) {
        _uiState.update { it.copy(hoverScreenNorm = normX.coerceIn(0f, 1f) to normY.coerceIn(0f, 1f)) }
    }

    fun onPointerExit() {
        _uiState.update { it.copy(hoverScreenNorm = null) }
    }

    fun onMouseOrbitDrag(deltaNormX: Float, deltaNormY: Float) {
        _uiState.update { st ->
            st.copy(
                sceneRotation = st.sceneRotation.copy(
                    y = st.sceneRotation.y + deltaNormX * 3.8f,
                    x = (st.sceneRotation.x + deltaNormY * 3.4f).coerceIn(-1.35f, 1.35f)
                )
            )
        }
    }

    fun onScrollZoom(scrollDeltaY: Float) {
        val factor = (1f - scrollDeltaY * 0.08f).coerceIn(0.85f, 1.15f)
        onTouchPinchTransform(factor, 0f)
    }

    private fun appendPointToActiveStroke(worldPt: Vec3) {
        val state = _uiState.value
        val active = state.activeStroke
        if (active == null) {
            laserAnchorPoint = worldPt
            _uiState.update {
                it.copy(
                    activeStroke = HoloStroke(
                        id = UUID.randomUUID().toString(),
                        points = listOf(worldPt),
                        colorArgb = state.selectedColor.argb,
                        baseWidth = state.brushSize,
                        glowIntensity = state.glowIntensity,
                        mode = state.drawingMode
                    )
                )
            }
            return
        }

        if (active.mode == DrawingMode.LASER_BEAM) {
            val anchor = laserAnchorPoint ?: active.points.first()
            _uiState.update {
                it.copy(activeStroke = active.copy(points = listOf(anchor, worldPt)))
            }
            return
        }

        val lastPt = active.points.lastOrNull()
        val minStep = if (active.mode == DrawingMode.PULSE_NODES) 0.055f else 0.02f
        if (lastPt == null || lastPt.distanceTo(worldPt) >= minStep) {
            _uiState.update {
                it.copy(activeStroke = active.copy(points = active.points + worldPt))
            }
        }
    }

    private fun commitActiveStroke() {
        val active = _uiState.value.activeStroke ?: return
        laserAnchorPoint = null
        if (active.points.isNotEmpty()) {
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    strokes = it.strokes + active,
                    activeStroke = null,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
        } else {
            _uiState.update { it.copy(activeStroke = null) }
        }
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(currentSnapshot())
        while (undoStack.size > 40) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun currentSnapshot(): HoloSceneSnapshot {
        val st = _uiState.value
        return HoloSceneSnapshot(
            strokes = st.strokes,
            objects = st.objects,
            sceneRotation = st.sceneRotation,
            sceneScale = st.sceneScale
        )
    }

    private fun resetGestureTrackingState() {
        smoothedIndexScreen = null
        smoothedPalmScreen = null
        smoothedPinchScreen = null
        prevPalmForOrbit = null
        prevTwoHandSpan = null
        prevTwoHandAngle = null
        grabbedObjectId = null
        transformUndoPushed = false
        laserAnchorPoint = null
    }

    private fun emaSmooth(
        prev: Pair<Float, Float>?,
        current: Pair<Float, Float>,
        alpha: Float
    ): Pair<Float, Float> {
        if (prev == null) return current
        return (prev.first + (current.first - prev.first) * alpha) to
            (prev.second + (current.second - prev.second) * alpha)
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
        viewModelScope.launch {
            delay(2400L)
            _uiState.update { st ->
                if (st.statusBanner == message) st.copy(statusBanner = null) else st
            }
        }
    }
}
