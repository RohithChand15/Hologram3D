package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DrawingMode
import com.example.model.HandGesture
import com.example.model.HoloPaletteColor
import com.example.model.HoloShapeType
import com.example.model.SavedSceneInfo
import com.example.model.TrackingStatus
import com.example.ui.theme.HoloAmber
import com.example.ui.theme.HoloBorderGlow
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloDanger
import com.example.ui.theme.HoloMagenta
import com.example.ui.theme.HoloPanelGlass
import com.example.ui.theme.HoloSurfaceElevated
import com.example.ui.theme.HoloTeal
import com.example.ui.theme.HoloTextPrimary
import com.example.ui.theme.HoloTextSecondary
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.HoloVoid
import com.example.viewmodel.ActivePanel
import com.example.viewmodel.HoloDrawUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HoloGlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = HoloBorderGlow,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = HoloPanelGlass,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 4.dp
    ) {
        content()
    }
}

@Composable
fun TopTelemetryBar(
    state: HoloDrawUiState,
    onFlipCamera: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleTorch: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenScenes: () -> Unit,
    onExportScreenshot: () -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (state.trackingStatus) {
        TrackingStatus.TRACKING_ONE, TrackingStatus.TRACKING_TWO -> HoloTeal
        TrackingStatus.SEARCHING -> HoloCyan
        TrackingStatus.PAUSED -> HoloAmber
        TrackingStatus.ERROR -> HoloDanger
        else -> HoloTextSecondary
    }

    val gestureColor = when (state.activeGesture) {
        HandGesture.DRAW_INDEX -> HoloCyan
        HandGesture.PINCH_GRAB -> HoloTeal
        HandGesture.OPEN_PALM -> HoloViolet
        HandGesture.FIST_PAUSE -> HoloAmber
        HandGesture.TWO_HAND_TRANSFORM -> HoloMagenta
        HandGesture.NONE -> HoloTextSecondary
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HoloGlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand + Tracking status
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = "HOLODRAW 3D",
                            style = MaterialTheme.typography.titleMedium,
                            color = HoloCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.trackingStatus.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1
                        )
                        if (state.hasCameraPermission && !state.touchStudioMode && state.fps > 0) {
                            Text(
                                text = "${state.fps} FPS · ${state.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoloTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Active Gesture Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = gestureColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, gestureColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = state.activeGesture.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = gestureColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Compact Camera & Quick Utility Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.hasCameraPermission && !state.touchStudioMode) {
                HudIconPill(
                    icon = Icons.Default.Cameraswitch,
                    label = if (state.isFrontCamera) "Front" else "Back",
                    active = false,
                    testTag = "flip_camera_button",
                    onClick = onFlipCamera
                )
                HudIconPill(
                    icon = Icons.Default.Flip,
                    label = "Mirror",
                    active = state.isMirrored,
                    testTag = "mirror_camera_button",
                    onClick = onToggleMirror
                )
                if (!state.isFrontCamera) {
                    HudIconPill(
                        icon = if (state.isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        label = "Torch",
                        active = state.isTorchOn,
                        testTag = "torch_button",
                        onClick = onToggleTorch
                    )
                }
                HudIconPill(
                    icon = if (state.isCameraPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    label = if (state.isCameraPaused) "Resume" else "Pause",
                    active = state.isCameraPaused,
                    testTag = "pause_camera_button",
                    onClick = onTogglePause
                )
                HudIconPill(
                    icon = if (state.showSkeleton) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    label = "Hand HUD",
                    active = state.showSkeleton,
                    testTag = "toggle_skeleton_button",
                    onClick = onToggleSkeleton
                )
            }
            HudIconPill(
                icon = Icons.Default.GridOn,
                label = "Grid",
                active = state.showGrid,
                testTag = "toggle_grid_button",
                onClick = onToggleGrid
            )
            HudIconPill(
                icon = Icons.Default.FolderOpen,
                label = "Scenes",
                active = state.activePanel == ActivePanel.SCENES,
                testTag = "scenes_button",
                onClick = onOpenScenes
            )
            HudIconPill(
                icon = Icons.Default.PhotoCamera,
                label = "Capture",
                active = false,
                testTag = "screenshot_button",
                onClick = onExportScreenshot
            )
            HudIconPill(
                icon = Icons.Default.HelpOutline,
                label = "Gestures",
                active = state.activePanel == ActivePanel.GESTURE_GUIDE,
                testTag = "gesture_guide_button",
                onClick = onOpenGuide
            )
        }
    }
}

@Composable
private fun HudIconPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val border = if (active) HoloCyan else HoloBorderGlow
    val bg = if (active) HoloCyan.copy(alpha = 0.2f) else HoloPanelGlass
    val tint = if (active) HoloCyan else HoloTextPrimary

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
fun CompactToolDock(
    state: HoloDrawUiState,
    onToggleShapes: () -> Unit,
    onToggleStyle: () -> Unit,
    onCycleMode: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modeIcon = when (state.drawingMode) {
        DrawingMode.AIR_DRAW -> Icons.Default.Draw
        DrawingMode.PULSE_NODES -> Icons.Default.Grain
        DrawingMode.LASER_BEAM -> Icons.Default.Timeline
        DrawingMode.INTERACT -> Icons.Default.PanTool
    }

    HoloGlassCard(modifier = modifier.widthIn(max = 560.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockActionButton(
                icon = modeIcon,
                label = state.drawingMode.label,
                active = state.drawingMode != DrawingMode.INTERACT,
                accentColor = state.selectedColor.composeColor,
                testTag = "mode_cycle_button",
                onClick = onCycleMode
            )
            DockActionButton(
                icon = Icons.Outlined.ViewInAr,
                label = "Shapes",
                active = state.activePanel == ActivePanel.SHAPES,
                accentColor = HoloCyan,
                testTag = "shapes_panel_button",
                onClick = onToggleShapes
            )
            DockActionButton(
                icon = Icons.Default.Palette,
                label = "Style",
                active = state.activePanel == ActivePanel.STYLE,
                accentColor = state.selectedColor.composeColor,
                testTag = "style_panel_button",
                onClick = onToggleStyle
            )
            DockActionButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                active = false,
                enabled = state.canUndo,
                accentColor = HoloCyan,
                testTag = "undo_button",
                onClick = onUndo
            )
            DockActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                active = false,
                enabled = state.canRedo,
                accentColor = HoloCyan,
                testTag = "redo_button",
                onClick = onRedo
            )
            DockActionButton(
                icon = Icons.Default.DeleteSweep,
                label = "Clear",
                active = false,
                enabled = state.strokes.isNotEmpty() || state.objects.isNotEmpty(),
                accentColor = HoloDanger,
                testTag = "clear_button",
                onClick = onClear
            )
        }
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> HoloTextSecondary.copy(alpha = 0.35f)
        active -> accentColor
        else -> HoloTextPrimary
    }
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) accentColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
fun LeftLaptopToolRail(
    state: HoloDrawUiState,
    onSelectMode: (DrawingMode) -> Unit,
    onToggleShapes: () -> Unit,
    onToggleStyle: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    HoloGlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DrawingMode.entries.forEachIndexed { idx, mode ->
                val icon = when (mode) {
                    DrawingMode.AIR_DRAW -> Icons.Default.Draw
                    DrawingMode.PULSE_NODES -> Icons.Default.Grain
                    DrawingMode.LASER_BEAM -> Icons.Default.Timeline
                    DrawingMode.INTERACT -> Icons.Default.PanTool
                }
                DockActionButton(
                    icon = icon,
                    label = "${idx + 1}·${mode.label.substringBefore(' ')}",
                    active = state.drawingMode == mode,
                    accentColor = state.selectedColor.composeColor,
                    testTag = "rail_mode_${mode.name.lowercase()}",
                    onClick = { onSelectMode(mode) }
                )
            }

            Spacer(Modifier.height(4.dp))

            DockActionButton(
                icon = Icons.Outlined.ViewInAr,
                label = "Shapes",
                active = state.activePanel == ActivePanel.SHAPES,
                accentColor = HoloCyan,
                testTag = "shapes_panel_button",
                onClick = onToggleShapes
            )
            DockActionButton(
                icon = Icons.Default.Palette,
                label = "Style",
                active = state.activePanel == ActivePanel.STYLE,
                accentColor = state.selectedColor.composeColor,
                testTag = "style_panel_button",
                onClick = onToggleStyle
            )
            DockActionButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                active = false,
                enabled = state.canUndo,
                accentColor = HoloCyan,
                testTag = "undo_button",
                onClick = onUndo
            )
            DockActionButton(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Redo",
                active = false,
                enabled = state.canRedo,
                accentColor = HoloCyan,
                testTag = "redo_button",
                onClick = onRedo
            )
            DockActionButton(
                icon = Icons.Default.DeleteSweep,
                label = "Clear",
                active = false,
                enabled = state.strokes.isNotEmpty() || state.objects.isNotEmpty(),
                accentColor = HoloDanger,
                testTag = "clear_button",
                onClick = onClear
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShapesTrayPanel(
    state: HoloDrawUiState,
    onAddShape: (HoloShapeType) -> Unit,
    onCycleSelection: () -> Unit,
    onToggleAutoSpin: () -> Unit,
    onDeleteSelected: () -> Unit,
    onResetView: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedObj = state.objects.firstOrNull { it.id == state.selectedObjectId }

    HoloGlassCard(modifier = modifier.widthIn(max = 560.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "3D HOLOGRAPHIC MODELS",
                    style = MaterialTheme.typography.labelMedium,
                    color = HoloCyan
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(32.dp).testTag("close_shapes_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close shapes", tint = HoloTextSecondary)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HoloShapeType.entries.forEach { shape ->
                    FilterChip(
                        selected = false,
                        onClick = { onAddShape(shape) },
                        modifier = Modifier.testTag("spawn_${shape.name.lowercase()}"),
                        label = { Text("+ ${shape.label}", style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = HoloSurfaceElevated,
                            labelColor = HoloTextPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = HoloBorderGlow
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.objects.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onCycleSelection,
                        modifier = Modifier.testTag("cycle_object_button"),
                        border = BorderStroke(1.dp, HoloBorderGlow)
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(selectedObj?.type?.label ?: "Select", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onToggleAutoSpin,
                        modifier = Modifier.testTag("toggle_spin_button"),
                        border = BorderStroke(1.dp, if (selectedObj?.autoSpin == true) HoloTeal else HoloBorderGlow)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (selectedObj?.autoSpin == true) "Spin On" else "Spin Off", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = onDeleteSelected,
                        modifier = Modifier.testTag("delete_object_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete selected", tint = HoloDanger)
                    }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onResetView,
                    modifier = Modifier.testTag("reset_view_button"),
                    border = BorderStroke(1.dp, HoloBorderGlow)
                ) {
                    Text("Reset 3D", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleTrayPanel(
    state: HoloDrawUiState,
    onSelectMode: (DrawingMode) -> Unit,
    onSelectColor: (HoloPaletteColor) -> Unit,
    onGlowChange: (Float) -> Unit,
    onSizeChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    HoloGlassCard(modifier = modifier.widthIn(max = 560.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HOLOGRAM STYLE & MODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = HoloCyan
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(32.dp).testTag("close_style_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close style", tint = HoloTextSecondary)
                }
            }

            // Drawing mode chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrawingMode.entries.forEach { mode ->
                    val selected = state.drawingMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier.testTag("mode_${mode.name.lowercase()}"),
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HoloCyan.copy(alpha = 0.22f),
                            selectedLabelColor = HoloCyan,
                            containerColor = HoloSurfaceElevated,
                            labelColor = HoloTextSecondary
                        )
                    )
                }
            }

            // Color swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoloPaletteColor.entries.forEach { palette ->
                    val isSelected = state.selectedColor == palette
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.composeColor.copy(alpha = 0.25f))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color.White else palette.composeColor,
                                shape = CircleShape
                            )
                            .testTag("color_${palette.name.lowercase()}")
                            .clickable { onSelectColor(palette) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.composeColor)
                        )
                    }
                }
            }

            // Glow slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Glow Intensity", style = MaterialTheme.typography.labelMedium, color = HoloTextSecondary)
                    Text("${(state.glowIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                }
                Slider(
                    value = state.glowIntensity,
                    onValueChange = onGlowChange,
                    valueRange = 0.35f..1.8f,
                    modifier = Modifier.testTag("glow_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = HoloCyan,
                        activeTrackColor = HoloCyan,
                        inactiveTrackColor = HoloSurfaceElevated
                    )
                )
            }

            // Size slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Beam & Shape Scale", style = MaterialTheme.typography.labelMedium, color = HoloTextSecondary)
                    Text("${state.brushSize.toInt()}px", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                }
                Slider(
                    value = state.brushSize,
                    onValueChange = onSizeChange,
                    valueRange = 2.5f..15f,
                    modifier = Modifier.testTag("size_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = HoloTeal,
                        activeTrackColor = HoloTeal,
                        inactiveTrackColor = HoloSurfaceElevated
                    )
                )
            }
        }
    }
}

@Composable
fun SavedScenesPanel(
    scenes: List<SavedSceneInfo>,
    onSaveScene: (String) -> Unit,
    onLoadScene: (String) -> Unit,
    onDeleteScene: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sceneName by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    HoloGlassCard(modifier = modifier.widthIn(max = 560.dp)) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SAVED HOLOGRAM SCENES", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(32.dp).testTag("close_scenes_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close scenes", tint = HoloTextSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = sceneName,
                    onValueChange = { sceneName = it },
                    placeholder = { Text("Scene name...", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("scene_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HoloCyan,
                        unfocusedBorderColor = HoloBorderGlow,
                        focusedTextColor = HoloTextPrimary,
                        unfocusedTextColor = HoloTextPrimary
                    )
                )
                Button(
                    onClick = {
                        onSaveScene(sceneName)
                        sceneName = ""
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("save_scene_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = HoloCyan, contentColor = HoloVoid)
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }

            if (scenes.isEmpty()) {
                Text(
                    text = "No saved holograms yet. Sculpt in 3D and save your creation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HoloTextSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(scenes, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = HoloSurfaceElevated,
                            border = BorderStroke(1.dp, HoloBorderGlow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLoadScene(item.id) }
                                .testTag("load_scene_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, color = HoloTextPrimary)
                                    Text(
                                        "${item.strokeCount} strokes · ${item.objectCount} models · ${dateFmt.format(Date(item.timestampMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HoloTextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteScene(item.id) },
                                    modifier = Modifier.testTag("delete_scene_${item.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete scene", tint = HoloDanger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GestureGuideOverlay(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    HoloGlassCard(modifier = modifier.widthIn(max = 520.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(18.dp))
                    Text("GESTURES & LAPTOP CONTROLS", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp).testTag("close_guide_button")) {
                    Icon(Icons.Default.Close, contentDescription = "Close gesture guide", tint = HoloTextSecondary)
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    GestureRow("Index Finger Extended", "Draw glowing 3D lines in mid-air", HoloCyan)
                }
                item {
                    GestureRow("Pinch (Thumb + Index)", "Grab & move nearest 3D hologram", HoloTeal)
                }
                item {
                    GestureRow("Open Palm", "Activate 3D interaction & orbit scene", HoloViolet)
                }
                item {
                    GestureRow("Closed Fist", "Pause drawing cleanly", HoloAmber)
                }
                item {
                    GestureRow("Two Hands", "Spread/pinch to resize & tilt to rotate", HoloMagenta)
                }
                item {
                    GestureRow("Mouse / Trackpad", "Left-drag draw/grab · Right-drag 3D orbit · Scroll zoom", HoloCyan)
                }
                item {
                    GestureRow("Keyboard Shortcuts", "1-4 Modes · Ctrl+Z/Y Undo/Redo · Space Pause · G Grid · H Hand HUD · M Mirror · R Reset · Tab Select", HoloTeal)
                }
            }
        }
    }
}

@Composable
private fun GestureRow(title: String, desc: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(HoloSurfaceElevated.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = HoloTextPrimary)
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = HoloTextSecondary)
        }
    }
}

@Composable
fun CameraPermissionCard(
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onContinueTouchStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A1D36), HoloVoid)
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        HoloGlassCard(
            modifier = Modifier.widthIn(max = 440.dp),
            borderColor = HoloCyan.copy(alpha = 0.6f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = HoloCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.5.dp, HoloCyan),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = HoloCyan,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = HoloTextPrimary
                )

                Text(
                    text = if (permissionDenied) {
                        stringResource(R.string.camera_permission_denied)
                    } else {
                        stringResource(R.string.camera_permission_desc)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = HoloTextSecondary
                )

                Button(
                    onClick = if (permissionDenied) onOpenSettings else onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("camera_permission_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HoloCyan,
                        contentColor = HoloVoid
                    )
                ) {
                    Text(
                        text = if (permissionDenied) stringResource(R.string.open_settings)
                        else stringResource(R.string.camera_permission_cta),
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onContinueTouchStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("touch_studio_fallback_button"),
                    border = BorderStroke(1.dp, HoloBorderGlow)
                ) {
                    Text(stringResource(R.string.continue_touch_mode), color = HoloCyan)
                }
            }
        }
    }
}

@Composable
fun StatusToastPill(
    message: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier
    ) {
        if (message != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = HoloPanelGlass,
                border = BorderStroke(1.dp, HoloCyan.copy(alpha = 0.7f))
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = HoloCyan,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}
