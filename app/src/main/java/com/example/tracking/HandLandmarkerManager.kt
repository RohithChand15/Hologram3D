package com.example.tracking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.example.model.Vec3
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

data class HandFrameResult(
    val hands: List<RawTrackedHand>,
    val frameWidth: Int,
    val frameHeight: Int,
    val latencyMs: Long
)

data class RawTrackedHand(
    val index: Int,
    val isRightHand: Boolean,
    val landmarks: List<Vec3>
)

class HandLandmarkerManager(
    private val context: Context,
    private val onResult: (HandFrameResult) -> Unit,
    private val onError: (String) -> Unit
) {
    private val landmarkerLock = Any()
    private val fallbackExecutor = Executors.newSingleThreadExecutor()
    private var handLandmarker: HandLandmarker? = null
    private var activeDelegate: Delegate = Delegate.CPU
    private val isClosed = AtomicBoolean(false)
    private val cpuFallbackTriggered = AtomicBoolean(false)

    private var rgbaBufferBitmap: Bitmap? = null
    private val matrix = Matrix()

    @Volatile
    private var lastFrameWidth = 480
    @Volatile
    private var lastFrameHeight = 640
    @Volatile
    private var lastTimestampMs = 0L

    fun initialize() {
        isClosed.set(false)
        synchronized(landmarkerLock) {
            if (handLandmarker != null) return

            // Emulators and SwiftShader GL drivers often lack glGetBufferParameteri64v needed by MediaPipe GPU delegate.
            val preferCpu = isProbablyEmulator()
            val initialized = if (preferCpu) {
                tryCreateLandmarker(Delegate.CPU)
            } else {
                tryCreateLandmarker(Delegate.GPU) || tryCreateLandmarker(Delegate.CPU)
            }

            if (!initialized) {
                onError("Failed to initialize MediaPipe Hand Landmarker.")
            }
        }
    }

    private fun tryCreateLandmarker(delegate: Delegate): Boolean {
        return try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .setDelegate(delegate)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.45f)
                .setMinHandPresenceConfidence(0.45f)
                .setMinTrackingConfidence(0.45f)
                .setResultListener { result, _ ->
                    handleMediaPipeResult(result)
                }
                .setErrorListener { error ->
                    val msg = error.message ?: "Hand tracking error"
                    Log.w(TAG, "MediaPipe error ($delegate): $msg")
                    if (delegate == Delegate.GPU && !isClosed.get() && cpuFallbackTriggered.compareAndSet(false, true)) {
                        fallbackToCpuAsync()
                    } else if (delegate == Delegate.CPU) {
                        onError(msg)
                    }
                }
                .build()

            handLandmarker = HandLandmarker.createFromOptions(context, options)
            activeDelegate = delegate
            Log.i(TAG, "MediaPipe HandLandmarker initialized with delegate=$delegate")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Could not init HandLandmarker with $delegate: ${t.message}")
            false
        }
    }

    private fun fallbackToCpuAsync() {
        fallbackExecutor.execute {
            if (isClosed.get()) return@execute
            synchronized(landmarkerLock) {
                if (isClosed.get() || activeDelegate == Delegate.CPU) return@synchronized
                Log.i(TAG, "Switching MediaPipe HandLandmarker from GPU to CPU delegate")
                try {
                    handLandmarker?.close()
                } catch (_: Throwable) {
                }
                handLandmarker = null
                if (!tryCreateLandmarker(Delegate.CPU)) {
                    onError("Hand tracking initialization failed on CPU fallback.")
                }
            }
        }
    }

    fun analyzeImageProxy(imageProxy: ImageProxy, isMirrored: Boolean) {
        if (isClosed.get()) {
            imageProxy.close()
            return
        }

        try {
            val width = imageProxy.width
            val height = imageProxy.height
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees

            val plane = imageProxy.planes[0]
            val buffer = plane.buffer
            buffer.rewind()

            val rawBmp = ensureRawBitmap(width, height)
            rawBmp.copyPixelsFromBuffer(buffer)

            // Downscale to ~360px max dimension for low-latency hand landmark inference
            val targetScale = minOf(1f, 360f / max(width, height).toFloat())
            matrix.reset()
            matrix.postRotate(rotationDegrees.toFloat())
            if (isMirrored) {
                matrix.postScale(-1f, 1f)
            }
            matrix.postScale(targetScale, targetScale)

            val outputBmp = Bitmap.createBitmap(
                rawBmp, 0, 0, width, height, matrix, false
            )

            lastFrameWidth = outputBmp.width
            lastFrameHeight = outputBmp.height

            val mpImage = BitmapImageBuilder(outputBmp).build()
            synchronized(landmarkerLock) {
                if (isClosed.get()) return
                val landmarker = handLandmarker ?: return
                val nowMs = maxOf(SystemClock.uptimeMillis(), lastTimestampMs + 1L)
                lastTimestampMs = nowMs
                landmarker.detectAsync(mpImage, nowMs)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Frame analysis error: ${t.message}")
        } finally {
            imageProxy.close()
        }
    }

    private fun handleMediaPipeResult(result: HandLandmarkerResult) {
        if (isClosed.get()) return
        val latency = (SystemClock.uptimeMillis() - result.timestampMs()).coerceIn(0L, 999L)

        val allLandmarks = result.landmarks()
        val handedness = result.handedness()

        val tracked = allLandmarks.mapIndexed { idx, handList ->
            val category = handedness.getOrNull(idx)?.firstOrNull()?.categoryName() ?: "Right"
            val pts = handList.map { lm ->
                Vec3(lm.x(), lm.y(), lm.z())
            }
            RawTrackedHand(
                index = idx,
                isRightHand = category.equals("Right", ignoreCase = true),
                landmarks = pts
            )
        }

        onResult(
            HandFrameResult(
                hands = tracked,
                frameWidth = lastFrameWidth,
                frameHeight = lastFrameHeight,
                latencyMs = latency
            )
        )
    }

    private fun ensureRawBitmap(width: Int, height: Int): Bitmap {
        val current = rgbaBufferBitmap
        if (current != null && current.width == width && current.height == height) {
            return current
        }
        current?.recycle()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            rgbaBufferBitmap = it
        }
    }

    private fun isProbablyEmulator(): Boolean {
        val fp = Build.FINGERPRINT.lowercase()
        val model = Build.MODEL.lowercase()
        val product = Build.PRODUCT.lowercase()
        val hardware = Build.HARDWARE.lowercase()
        val brand = Build.BRAND.lowercase()
        return fp.contains("generic") ||
            fp.contains("emulator") ||
            model.contains("emulator") ||
            model.contains("sdk_gphone") ||
            model.contains("android sdk built for") ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            hardware.contains("ranchu") ||
            hardware.contains("goldfish") ||
            (brand.startsWith("generic") && Build.DEVICE.lowercase().startsWith("generic"))
    }

    fun close() {
        isClosed.set(true)
        synchronized(landmarkerLock) {
            try {
                handLandmarker?.close()
            } catch (_: Throwable) {
            }
            handLandmarker = null
        }
        fallbackExecutor.shutdownNow()
        rgbaBufferBitmap?.recycle()
        rgbaBufferBitmap = null
    }

    companion object {
        private const val TAG = "HandLandmarkerManager"
    }
}
