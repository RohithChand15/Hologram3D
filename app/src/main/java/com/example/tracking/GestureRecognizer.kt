package com.example.tracking

import com.example.model.HandGesture
import com.example.model.TrackedHand
import com.example.model.Vec3
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Classifies MediaPipe 21-point hand landmarks into stable real-time gestures:
 * - Index Finger Extended (others curled) -> DRAW_INDEX
 * - Thumb + Index Tip close -> PINCH_GRAB
 * - Open Palm (4+ fingers extended) -> OPEN_PALM
 * - Fist (all fingers curled) -> FIST_PAUSE
 */
class GestureRecognizer {

    private val lastGestureByHand = mutableMapOf<Int, HandGesture>()

    fun classifyHand(
        handId: Int,
        isRightHand: Boolean,
        landmarks: List<Vec3>
    ): TrackedHand {
        if (landmarks.size < 21) {
            return TrackedHand(
                id = handId,
                isRightHand = isRightHand,
                landmarks = landmarks,
                gesture = HandGesture.NONE,
                indexTip = Vec3(),
                thumbTip = Vec3(),
                pinchCenter = Vec3(),
                palmCenter = Vec3(),
                normalizedPinchDist = 1f
            )
        }

        val wrist = landmarks[0]
        val thumbCmc = landmarks[1]
        val thumbMcp = landmarks[2]
        val thumbIp = landmarks[3]
        val thumbTip = landmarks[4]

        val indexMcp = landmarks[5]
        val indexPip = landmarks[6]
        val indexTip = landmarks[8]

        val middleMcp = landmarks[9]
        val middlePip = landmarks[10]
        val middleTip = landmarks[12]

        val ringMcp = landmarks[13]
        val ringPip = landmarks[14]
        val ringTip = landmarks[16]

        val pinkyMcp = landmarks[17]
        val pinkyPip = landmarks[18]
        val pinkyTip = landmarks[20]

        val handScale = dist2D(wrist, middleMcp).coerceAtLeast(0.05f)
        val pinchDist = dist2D(thumbTip, indexTip) / handScale
        val pinchCenter = thumbTip.lerp(indexTip, 0.5f)
        val palmCenter = Vec3(
            (wrist.x + indexMcp.x + middleMcp.x + ringMcp.x + pinkyMcp.x) / 5f,
            (wrist.y + indexMcp.y + middleMcp.y + ringMcp.y + pinkyMcp.y) / 5f,
            (wrist.z + indexMcp.z + middleMcp.z + ringMcp.z + pinkyMcp.z) / 5f
        )

        val indexExtended = isFingerExtended(wrist, indexMcp, indexPip, indexTip, handScale)
        val middleExtended = isFingerExtended(wrist, middleMcp, middlePip, middleTip, handScale)
        val ringExtended = isFingerExtended(wrist, ringMcp, ringPip, ringTip, handScale)
        val pinkyExtended = isFingerExtended(wrist, pinkyMcp, pinkyPip, pinkyTip, handScale)
        val thumbExtended = dist2D(thumbTip, pinkyMcp) > dist2D(thumbIp, pinkyMcp) * 1.08f &&
            dist2D(thumbTip, indexMcp) > handScale * 0.42f

        val prev = lastGestureByHand[handId] ?: HandGesture.NONE
        val pinchThreshold = if (prev == HandGesture.PINCH_GRAB) 0.48f else 0.35f

        val extendedCount = listOf(indexExtended, middleExtended, ringExtended, pinkyExtended).count { it }
        val isTightFist = !indexExtended && !middleExtended && !ringExtended && !pinkyExtended &&
            dist2D(indexTip, indexMcp) < handScale * 0.55f

        val rawGesture = when {
            // Fist: all four fingers tightly curled into the palm
            isTightFist -> {
                HandGesture.FIST_PAUSE
            }
            // Pinch: thumb & index tips meet while fingers aren't tucked into a fist
            pinchDist < pinchThreshold && (middleExtended || ringExtended || pinkyExtended || dist2D(indexTip, wrist) > handScale * 0.92f) -> {
                HandGesture.PINCH_GRAB
            }
            // Open palm: 4 fingers extended (or 3+ with thumb)
            extendedCount >= 4 || (extendedCount >= 3 && thumbExtended && indexExtended) -> {
                HandGesture.OPEN_PALM
            }
            // Index draw: index extended while middle, ring, pinky are curled
            indexExtended && !middleExtended && !ringExtended && !pinkyExtended -> {
                HandGesture.DRAW_INDEX
            }
            // Pointing fallback: index & middle extended, ring & pinky curled
            indexExtended && !ringExtended && !pinkyExtended -> {
                HandGesture.DRAW_INDEX
            }
            else -> HandGesture.NONE
        }

        lastGestureByHand[handId] = rawGesture

        return TrackedHand(
            id = handId,
            isRightHand = isRightHand,
            landmarks = landmarks,
            gesture = rawGesture,
            indexTip = indexTip,
            thumbTip = thumbTip,
            pinchCenter = pinchCenter,
            palmCenter = palmCenter,
            normalizedPinchDist = pinchDist
        )
    }

    fun clearHistory() {
        lastGestureByHand.clear()
    }

    private fun isFingerExtended(
        wrist: Vec3,
        mcp: Vec3,
        pip: Vec3,
        tip: Vec3,
        handScale: Float
    ): Boolean {
        val tipToWrist = dist2D(tip, wrist)
        val pipToWrist = dist2D(pip, wrist)
        val tipToMcp = dist2D(tip, mcp)
        return tipToWrist > pipToWrist * 1.12f && tipToMcp > handScale * 0.45f
    }

    private fun dist2D(a: Vec3, b: Vec3): Float = hypot(a.x - b.x, a.y - b.y)

    companion object {
        fun computeTwoHandSpanAndAngle(handA: TrackedHand, handB: TrackedHand): Pair<Float, Float> {
            val dx = handB.palmCenter.x - handA.palmCenter.x
            val dy = handB.palmCenter.y - handA.palmCenter.y
            val span = hypot(dx, dy).coerceAtLeast(0.05f)
            val angle = atan2(dy, dx)
            return span to angle
        }
    }
}
