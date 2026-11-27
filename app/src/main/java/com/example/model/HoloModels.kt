package com.example.model

import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)

    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun lerp(target: Vec3, t: Float): Vec3 = Vec3(
        x + (target.x - x) * t,
        y + (target.y - y) * t,
        z + (target.z - z) * t
    )

    fun rotateX(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x, y * c - z * s, y * s + z * c)
    }

    fun rotateY(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x * c + z * s, y, -x * s + z * c)
    }

    fun rotateZ(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x * c - y * s, x * s + y * c, z)
    }

    fun rotateEuler(euler: Vec3): Vec3 =
        rotateX(euler.x).rotateY(euler.y).rotateZ(euler.z)
}

enum class HoloPaletteColor(
    val label: String,
    val argb: Int,
    val composeColor: Color
) {
    CYAN("Cyan", 0xFF00F0FF.toInt(), Color(0xFF00F0FF)),
    TEAL("Teal", 0xFF00FFA3.toInt(), Color(0xFF00FFA3)),
    VIOLET("Violet", 0xFFB366FF.toInt(), Color(0xFFB366FF)),
    AMBER("Amber", 0xFFFFB800.toInt(), Color(0xFFFFB800)),
    MAGENTA("Magenta", 0xFFFF2E93.toInt(), Color(0xFFFF2E93)),
    ICE("Ice", 0xFFE6FBFF.toInt(), Color(0xFFE6FBFF))
}

enum class DrawingMode(val label: String) {
    AIR_DRAW("Air Draw"),
    PULSE_NODES("Pulse Nodes"),
    LASER_BEAM("Laser Line"),
    INTERACT("Interact")
}

enum class HoloShapeType(val label: String) {
    CUBE("Cube"),
    SPHERE("Sphere"),
    TORUS("Torus"),
    CRYSTAL("Crystal"),
    PYRAMID("Pyramid"),
    ORBITAL("Orbital"),
    DNA_HELIX("DNA Helix")
}

data class HoloStroke(
    val id: String,
    val points: List<Vec3>,
    val colorArgb: Int,
    val baseWidth: Float,
    val glowIntensity: Float,
    val mode: DrawingMode
)

data class HoloObject(
    val id: String,
    val type: HoloShapeType,
    val position: Vec3 = Vec3(0f, 0f, 0f),
    val rotation: Vec3 = Vec3(0.35f, 0.45f, 0f),
    val scale: Float = 1f,
    val colorArgb: Int = HoloPaletteColor.CYAN.argb,
    val glowIntensity: Float = 1.0f,
    val autoSpin: Boolean = true
)

data class HoloSceneSnapshot(
    val strokes: List<HoloStroke> = emptyList(),
    val objects: List<HoloObject> = emptyList(),
    val sceneRotation: Vec3 = Vec3(0f, 0f, 0f),
    val sceneScale: Float = 1f
)

data class SavedSceneInfo(
    val id: String,
    val name: String,
    val timestampMs: Long,
    val strokeCount: Int,
    val objectCount: Int
)

enum class HandGesture(val label: String) {
    NONE("Idle"),
    DRAW_INDEX("Index Draw"),
    PINCH_GRAB("Pinch Grab"),
    OPEN_PALM("Palm Orbit"),
    FIST_PAUSE("Fist Paused"),
    TWO_HAND_TRANSFORM("2-Hand Transform")
}

data class TrackedHand(
    val id: Int,
    val isRightHand: Boolean,
    /** Normalized [0..1] camera frame coordinates */
    val landmarks: List<Vec3>,
    val gesture: HandGesture,
    val indexTip: Vec3,
    val thumbTip: Vec3,
    val pinchCenter: Vec3,
    val palmCenter: Vec3,
    val normalizedPinchDist: Float
)

enum class TrackingStatus(val label: String) {
    INITIALIZING("Initializing Tracker"),
    NO_CAMERA("Touch Studio Mode"),
    SEARCHING("Searching for Hand"),
    TRACKING_ONE("1 Hand Locked"),
    TRACKING_TWO("2 Hands Locked"),
    PAUSED("Camera Paused"),
    ERROR("Tracker Offline")
}
