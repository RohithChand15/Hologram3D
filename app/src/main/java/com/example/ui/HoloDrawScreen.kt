package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.Holo3DEngine
import com.example.model.DrawingMode
import com.example.ui.theme.HoloPanelGlass
import com.example.ui.theme.HoloTeal
import com.example.viewmodel.ActivePanel
import com.example.viewmodel.HoloDrawUiState
import com.example.viewmodel.HoloDrawViewModel
import kotlin.math.PI

@Composable
fun HoloDrawScreen(
    viewModel: HoloDrawViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val focusRequester = remember { FocusRequester() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setCameraPermissionGranted(granted)
        if (!granted) {
            permissionDeniedOnce = true
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setCameraPermissionGranted(granted)
        if (!granted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(enabled = state.activePanel != ActivePanel.NONE) {
        viewModel.setActivePanel(ActivePanel.NONE)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Don't hijack typing when Scenes name field is open
                if (state.activePanel == ActivePanel.SCENES && keyEvent.key != Key.Escape) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.key) {
                    Key.One -> { viewModel.setDrawingMode(DrawingMode.AIR_DRAW); true }
                    Key.Two -> { viewModel.setDrawingMode(DrawingMode.PULSE_NODES); true }
                    Key.Three -> { viewModel.setDrawingMode(DrawingMode.LASER_BEAM); true }
                    Key.Four -> { viewModel.setDrawingMode(DrawingMode.INTERACT); true }
                    Key.Z -> {
                        if (keyEvent.isCtrlPressed && keyEvent.isShiftPressed) viewModel.redo()
                        else viewModel.undo()
                        true
                    }
                    Key.Y -> { viewModel.redo(); true }
                    Key.G -> { viewModel.toggleGrid(); true }
                    Key.H -> { viewModel.toggleSkeleton(); true }
                    Key.M -> { viewModel.toggleMirror(); true }
                    Key.R -> { viewModel.resetSceneView(); true }
                    Key.Spacebar -> { viewModel.toggleCameraPause(); true }
                    Key.Tab -> { viewModel.selectNextObject(); true }
                    Key.Delete, Key.Backspace -> { viewModel.deleteSelectedObject(); true }
                    Key.F1, Key.Slash -> { viewModel.setActivePanel(ActivePanel.GESTURE_GUIDE); true }
                    Key.Escape -> {
                        if (state.activePanel != ActivePanel.NONE) {
                            viewModel.setActivePanel(ActivePanel.NONE)
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        val isLaptopLayout = maxWidth >= 840.dp

        // 1. Live Camera Feed (supports front, back, & external laptop webcams)
        CameraWorkspace(
            hasPermission = state.hasCameraPermission,
            touchStudioMode = state.touchStudioMode,
            isFrontCamera = state.isFrontCamera,
            isMirrored = state.isMirrored,
            isTorchOn = state.isTorchOn,
            isCameraPaused = state.isCameraPaused,
            onHandFrameResult = viewModel::onHandFrameResult,
            onTrackerError = viewModel::onTrackerError,
            onPreviewViewCreated = { pv -> previewViewRef = pv },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Real-time 3D Hologram Canvas + Multi-touch, Mouse Hover, Scroll Zoom & Right-Click Orbit
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("hologram_canvas")
                .onSizeChanged { sz ->
                    viewModel.updateViewportSize(sz.width.toFloat(), sz.height.toFloat())
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            when (event.type) {
                                PointerEventType.Move, PointerEventType.Enter -> {
                                    val pos = event.changes.firstOrNull()?.position
                                    if (pos != null) {
                                        viewModel.onPointerHover(pos.x / w, pos.y / h)
                                    }
                                }
                                PointerEventType.Exit -> viewModel.onPointerExit()
                                PointerEventType.Scroll -> {
                                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (scrollY != 0f) {
                                        viewModel.onScrollZoom(scrollY)
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(state.viewportWidth, state.viewportHeight) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)

                        var isMultiTouch = false
                        var isSecondaryOrbit = currentEvent.buttons.isSecondaryPressed
                        var prevX = firstDown.position.x
                        var prevY = firstDown.position.y

                        if (!isSecondaryOrbit) {
                            viewModel.onTouchDrawStart(prevX / w, prevY / h)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }
                            if (activePointers.isEmpty()) {
                                if (!isSecondaryOrbit) {
                                    viewModel.onTouchDrawEnd()
                                }
                                break
                            }

                            if (event.buttons.isSecondaryPressed) {
                                isSecondaryOrbit = true
                            }

                            if (activePointers.size >= 2) {
                                if (!isMultiTouch) {
                                    isMultiTouch = true
                                    viewModel.onTouchDrawEnd()
                                }
                                val zoom = event.calculateZoom()
                                val rotDeg = event.calculateRotation()
                                val rotRad = rotDeg * (PI.toFloat() / 180f)
                                if (zoom != 1f || rotRad != 0f) {
                                    viewModel.onTouchPinchTransform(zoom, rotRad)
                                }
                                event.changes.forEach { it.consume() }
                            } else if (!isMultiTouch) {
                                val pointer = activePointers.first()
                                val cx = pointer.position.x
                                val cy = pointer.position.y
                                val dx = (cx - prevX) / w
                                val dy = (cy - prevY) / h
                                prevX = cx
                                prevY = cy

                                if (isSecondaryOrbit) {
                                    viewModel.onMouseOrbitDrag(dx, dy)
                                } else {
                                    viewModel.onTouchDrawDrag(cx / w, cy / h, dx, dy)
                                }
                                pointer.consume()
                            }
                        }
                    }
                }
        ) {
            drawIntoCanvas { canvas ->
                Holo3DEngine.drawHologramScene(
                    canvas = canvas.nativeCanvas,
                    viewWidth = size.width,
                    viewHeight = size.height,
                    strokes = state.strokes,
                    activeStroke = state.activeStroke,
                    objects = state.objects,
                    selectedObjectId = state.selectedObjectId,
                    sceneRotation = state.sceneRotation,
                    sceneScale = state.sceneScale,
                    trackedHands = state.trackedHands,
                    frameWidth = state.frameWidth,
                    frameHeight = state.frameHeight,
                    showSkeleton = state.showSkeleton,
                    showGrid = state.showGrid,
                    animPhase = state.animPhase,
                    hoverScreenNorm = state.hoverScreenNorm,
                    hoverColorArgb = state.selectedColor.argb
                )
            }
        }

        // 3. Permission Onboarding Overlay if camera not granted and not in Touch Studio
        if (!state.hasCameraPermission && !state.touchStudioMode) {
            CameraPermissionCard(
                permissionDenied = permissionDeniedOnce,
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                onContinueTouchStudio = viewModel::enableTouchStudioMode,
                modifier = Modifier.fillMaxSize()
            )
            return@BoxWithConstraints
        }

        // 4. Floating Futuristic HUD Overlay (Adaptive for Phone vs Laptop/Desktop)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Top Telemetry & Camera Controls
            TopTelemetryBar(
                state = state,
                onFlipCamera = viewModel::toggleCameraFacing,
                onToggleMirror = viewModel::toggleMirror,
                onToggleTorch = viewModel::toggleTorch,
                onTogglePause = viewModel::toggleCameraPause,
                onToggleSkeleton = viewModel::toggleSkeleton,
                onToggleGrid = viewModel::toggleGrid,
                onOpenScenes = { viewModel.setActivePanel(ActivePanel.SCENES) },
                onExportScreenshot = {
                    val camBmp = previewViewRef?.bitmap
                    viewModel.exportScreenshot(camBmp)
                },
                onOpenGuide = { viewModel.setActivePanel(ActivePanel.GESTURE_GUIDE) },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Center-top transient toast + Share action when screenshot ready
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 112.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusToastPill(message = state.statusBanner)

                AnimatedVisibility(
                    visible = state.lastExportShareUri != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val shareUri = state.lastExportShareUri
                    if (shareUri != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = HoloPanelGlass,
                            border = BorderStroke(1.dp, HoloTeal)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "PNG Exported",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HoloTeal
                                )
                                OutlinedButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share HoloDraw 3D Capture")
                                        )
                                        viewModel.consumeShareUri()
                                    },
                                    border = BorderStroke(1.dp, HoloTeal),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HoloTeal),
                                    modifier = Modifier.testTag("share_screenshot_button")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            if (isLaptopLayout) {
                // Laptop / Desktop Studio Layout: Left vertical tool rail + Right docked inspector
                LeftLaptopToolRail(
                    state = state,
                    onSelectMode = viewModel::setDrawingMode,
                    onToggleShapes = { viewModel.setActivePanel(ActivePanel.SHAPES) },
                    onToggleStyle = { viewModel.setActivePanel(ActivePanel.STYLE) },
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onClear = viewModel::clearAll,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = 72.dp)
                )

                AnimatedVisibility(
                    visible = state.activePanel != ActivePanel.NONE,
                    enter = fadeIn() + slideInHorizontally { it / 2 },
                    exit = fadeOut() + slideOutHorizontally { it / 2 },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 72.dp)
                        .widthIn(max = 350.dp)
                ) {
                    ActiveInspectorContent(state = state, viewModel = viewModel)
                }
            } else {
                // Mobile / Handheld Layout: Compact bottom dock + expandable drawer
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(
                        visible = state.activePanel != ActivePanel.NONE,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        ActiveInspectorContent(state = state, viewModel = viewModel)
                    }

                    CompactToolDock(
                        state = state,
                        onToggleShapes = { viewModel.setActivePanel(ActivePanel.SHAPES) },
                        onToggleStyle = { viewModel.setActivePanel(ActivePanel.STYLE) },
                        onCycleMode = {
                            val modes = DrawingMode.entries
                            val next = modes[(modes.indexOf(state.drawingMode) + 1) % modes.size]
                            viewModel.setDrawingMode(next)
                        },
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onClear = viewModel::clearAll
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveInspectorContent(
    state: HoloDrawUiState,
    viewModel: HoloDrawViewModel
) {
    when (state.activePanel) {
        ActivePanel.SHAPES -> ShapesTrayPanel(
            state = state,
            onAddShape = viewModel::addHoloShape,
            onCycleSelection = viewModel::selectNextObject,
            onToggleAutoSpin = viewModel::toggleSelectedAutoSpin,
            onDeleteSelected = viewModel::deleteSelectedObject,
            onResetView = viewModel::resetSceneView,
            onClose = { viewModel.setActivePanel(ActivePanel.NONE) }
        )
        ActivePanel.STYLE -> StyleTrayPanel(
            state = state,
            onSelectMode = viewModel::setDrawingMode,
            onSelectColor = viewModel::setSelectedColor,
            onGlowChange = viewModel::setGlowIntensity,
            onSizeChange = viewModel::setBrushSize,
            onClose = { viewModel.setActivePanel(ActivePanel.NONE) }
        )
        ActivePanel.SCENES -> SavedScenesPanel(
            scenes = state.savedScenes,
            onSaveScene = viewModel::saveCurrentScene,
            onLoadScene = viewModel::loadScene,
            onDeleteScene = viewModel::deleteSavedScene,
            onClose = { viewModel.setActivePanel(ActivePanel.NONE) }
        )
        ActivePanel.GESTURE_GUIDE -> GestureGuideOverlay(
            onClose = { viewModel.setActivePanel(ActivePanel.NONE) }
        )
        ActivePanel.NONE -> Unit
    }
}
