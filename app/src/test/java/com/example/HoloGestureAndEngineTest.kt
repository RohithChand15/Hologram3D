package com.example

import com.example.engine.Holo3DEngine
import com.example.model.HandGesture
import com.example.model.Vec3
import com.example.tracking.GestureRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HoloGestureAndEngineTest {

    private fun baseHandLandmarks(): MutableList<Vec3> {
        // 21 landmarks centered around wrist (0.5, 0.8)
        return MutableList(21) { Vec3(0.5f, 0.8f, 0f) }.apply {
            this[0] = Vec3(0.50f, 0.80f, 0f) // Wrist
            this[1] = Vec3(0.45f, 0.74f, 0f) // Thumb CMC
            this[2] = Vec3(0.42f, 0.68f, 0f) // Thumb MCP
            this[3] = Vec3(0.40f, 0.64f, 0f) // Thumb IP
            this[4] = Vec3(0.41f, 0.61f, 0f) // Thumb TIP

            this[5] = Vec3(0.46f, 0.60f, 0f) // Index MCP
            this[6] = Vec3(0.46f, 0.54f, 0f) // Index PIP
            this[7] = Vec3(0.46f, 0.58f, 0f)
            this[8] = Vec3(0.46f, 0.62f, 0f) // Index TIP (curled by default)

            this[9] = Vec3(0.50f, 0.59f, 0f) // Middle MCP
            this[10] = Vec3(0.50f, 0.53f, 0f)
            this[11] = Vec3(0.50f, 0.57f, 0f)
            this[12] = Vec3(0.50f, 0.62f, 0f) // Middle TIP (curled)

            this[13] = Vec3(0.54f, 0.60f, 0f) // Ring MCP
            this[14] = Vec3(0.54f, 0.55f, 0f)
            this[15] = Vec3(0.54f, 0.59f, 0f)
            this[16] = Vec3(0.54f, 0.63f, 0f) // Ring TIP (curled)

            this[17] = Vec3(0.58f, 0.62f, 0f) // Pinky MCP
            this[18] = Vec3(0.58f, 0.58f, 0f)
            this[19] = Vec3(0.58f, 0.61f, 0f)
            this[20] = Vec3(0.58f, 0.65f, 0f) // Pinky TIP (curled)
        }
    }

    @Test
    fun recognizesFistPauseGesture() {
        val recognizer = GestureRecognizer()
        val lm = baseHandLandmarks()
        val tracked = recognizer.classifyHand(0, true, lm)
        assertEquals(HandGesture.FIST_PAUSE, tracked.gesture)
    }

    @Test
    fun recognizesIndexDrawGesture() {
        val recognizer = GestureRecognizer()
        val lm = baseHandLandmarks().apply {
            this[6] = Vec3(0.46f, 0.50f, 0f)
            this[8] = Vec3(0.46f, 0.36f, 0f) // Extended index
        }
        val tracked = recognizer.classifyHand(0, true, lm)
        assertEquals(HandGesture.DRAW_INDEX, tracked.gesture)
    }

    @Test
    fun recognizesOpenPalmGesture() {
        val recognizer = GestureRecognizer()
        val lm = baseHandLandmarks().apply {
            this[4] = Vec3(0.32f, 0.58f, 0f) // Thumb out
            this[8] = Vec3(0.46f, 0.35f, 0f) // Index up
            this[12] = Vec3(0.50f, 0.33f, 0f) // Middle up
            this[16] = Vec3(0.54f, 0.36f, 0f) // Ring up
            this[20] = Vec3(0.59f, 0.42f, 0f) // Pinky up
        }
        val tracked = recognizer.classifyHand(0, true, lm)
        assertEquals(HandGesture.OPEN_PALM, tracked.gesture)
    }

    @Test
    fun recognizesPinchGrabGesture() {
        val recognizer = GestureRecognizer()
        val lm = baseHandLandmarks().apply {
            this[4] = Vec3(0.44f, 0.48f, 0f)
            this[8] = Vec3(0.45f, 0.485f, 0f) // Pinch touching
            this[12] = Vec3(0.50f, 0.34f, 0f) // Middle extended
        }
        val tracked = recognizer.classifyHand(0, true, lm)
        assertEquals(HandGesture.PINCH_GRAB, tracked.gesture)
    }

    @Test
    fun screenToWorldRoundTripMatchesProjection() {
        val rot = Vec3(0.25f, -0.4f, 0.15f)
        val scale = 1.2f
        val w = 1080f
        val h = 1920f

        val world = Holo3DEngine.screenNormToWorld(0.35f, 0.42f, 0.1f, rot, scale, w, h)
        val projected = Holo3DEngine.projectPoint(world, rot, scale, w, h)

        assertNotNull(projected)
        assertTrue(kotlin.math.abs(projected!!.x / w - 0.35f) < 0.01f)
        assertTrue(kotlin.math.abs(projected.y / h - 0.42f) < 0.01f)
    }
}
