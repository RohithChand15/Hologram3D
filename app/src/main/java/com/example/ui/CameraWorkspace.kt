package com.example.ui

import android.util.Size
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalLensFacing
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.tracking.HandFrameResult
import com.example.tracking.HandLandmarkerManager
import com.example.ui.theme.HoloVoid
import java.util.concurrent.Executors

@OptIn(ExperimentalLensFacing::class)
@Composable
fun CameraWorkspace(
    hasPermission: Boolean,
    touchStudioMode: Boolean,
    isFrontCamera: Boolean,
    isMirrored: Boolean,
    isTorchOn: Boolean,
    isCameraPaused: Boolean,
    onHandFrameResult: (HandFrameResult) -> Unit,
    onTrackerError: (String) -> Unit,
    onPreviewViewCreated: (PreviewView) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasPermission || touchStudioMode) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(HoloVoid)
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val landmarkerManager = remember(context) {
        HandLandmarkerManager(
            context = context,
            onResult = onHandFrameResult,
            onError = onTrackerError
        )
    }

    LaunchedEffect(landmarkerManager) {
        landmarkerManager.initialize()
    }

    DisposableEffect(Unit) {
        onDispose {
            landmarkerManager.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(boundCamera, isTorchOn, isFrontCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(!isFrontCamera && isTorchOn)
        }
    }

    // Apply horizontal mirror override when user toggles Webcam Mirror on laptop/desktop
    LaunchedEffect(previewViewRef, isMirrored, isFrontCamera) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val defaultMirrored = isFrontCamera
        pv.scaleX = if (isMirrored != defaultMirrored) -1f else 1f
    }

    LaunchedEffect(previewViewRef, isFrontCamera, isMirrored, isCameraPaused) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull()
                ?: return@addListener

            cameraProvider.unbindAll()
            if (isCameraPaused) {
                boundCamera = null
                return@addListener
            }

            val availableInfos = cameraProvider.availableCameraInfos
            val preferredLens = if (isFrontCamera) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }

            val selector = when {
                availableInfos.any { it.lensFacing == preferredLens } -> {
                    CameraSelector.Builder().requireLensFacing(preferredLens).build()
                }
                // Support laptop/ChromeOS external USB webcams seamlessly
                availableInfos.any { it.lensFacing == CameraSelector.LENS_FACING_EXTERNAL } -> {
                    CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_EXTERNAL).build()
                }
                availableInfos.any { it.lensFacing == CameraSelector.LENS_FACING_FRONT } -> {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                else -> CameraSelector.DEFAULT_BACK_CAMERA
            }

            val preview = Preview.Builder()
                .build()
                .also { it.surfaceProvider = pv.surfaceProvider }

            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val imageAnalysis = ImageAnalysis.Builder()
                .setResolutionSelector(resSelector)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                landmarkerManager.analyzeImageProxy(imageProxy, isMirrored)
            }

            try {
                boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            } catch (t: Throwable) {
                runCatching {
                    val fallbackSelector = if (isFrontCamera) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    boundCamera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        fallbackSelector,
                        preview,
                        imageAnalysis
                    )
                }.onFailure {
                    onTrackerError("Camera unavailable: ${t.localizedMessage ?: "hardware error"}")
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                previewViewRef = this
                onPreviewViewCreated(this)
            }
        }
    )
}
