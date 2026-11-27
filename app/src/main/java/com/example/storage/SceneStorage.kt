package com.example.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.engine.Holo3DEngine
import com.example.model.DrawingMode
import com.example.model.HoloObject
import com.example.model.HoloSceneSnapshot
import com.example.model.HoloShapeType
import com.example.model.HoloStroke
import com.example.model.SavedSceneInfo
import com.example.model.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ScreenshotExportResult(
    val shareUri: Uri,
    val savedToGallery: Boolean
)

class SceneStorage(private val context: Context) {

    private val scenesDir: File
        get() = File(context.filesDir, "holodraw_scenes").apply { mkdirs() }

    fun listSavedScenes(): List<SavedSceneInfo> {
        val files = scenesDir.listFiles { file -> file.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val json = JSONObject(file.readText())
                SavedSceneInfo(
                    id = json.getString("id"),
                    name = json.getString("name"),
                    timestampMs = json.getLong("timestampMs"),
                    strokeCount = json.getJSONArray("strokes").length(),
                    objectCount = json.getJSONArray("objects").length()
                )
            }.getOrNull()
        }.sortedByDescending { it.timestampMs }
    }

    fun saveScene(name: String, snapshot: HoloSceneSnapshot): SavedSceneInfo {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val root = JSONObject().apply {
            put("id", id)
            put("name", name.ifBlank { "Hologram ${SimpleDateFormat("HH:mm", Locale.US).format(Date(now))}" })
            put("timestampMs", now)
            put("sceneScale", snapshot.sceneScale.toDouble())
            put("sceneRotation", vecToJson(snapshot.sceneRotation))
            put("strokes", JSONArray().apply {
                for (s in snapshot.strokes) {
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("colorArgb", s.colorArgb)
                        put("baseWidth", s.baseWidth.toDouble())
                        put("glowIntensity", s.glowIntensity.toDouble())
                        put("mode", s.mode.name)
                        put("points", JSONArray().apply {
                            for (p in s.points) put(vecToJson(p))
                        })
                    })
                }
            })
            put("objects", JSONArray().apply {
                for (o in snapshot.objects) {
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("type", o.type.name)
                        put("position", vecToJson(o.position))
                        put("rotation", vecToJson(o.rotation))
                        put("scale", o.scale.toDouble())
                        put("colorArgb", o.colorArgb)
                        put("glowIntensity", o.glowIntensity.toDouble())
                        put("autoSpin", o.autoSpin)
                    })
                }
            })
        }

        File(scenesDir, "$id.json").writeText(root.toString())
        return SavedSceneInfo(
            id = id,
            name = root.getString("name"),
            timestampMs = now,
            strokeCount = snapshot.strokes.size,
            objectCount = snapshot.objects.size
        )
    }

    fun loadScene(sceneId: String): HoloSceneSnapshot? {
        val file = File(scenesDir, "$sceneId.json")
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val sceneScale = root.optDouble("sceneScale", 1.0).toFloat()
            val sceneRotation = jsonToVec(root.optJSONObject("sceneRotation"))

            val strokesArr = root.getJSONArray("strokes")
            val strokes = buildList {
                for (i in 0 until strokesArr.length()) {
                    val s = strokesArr.getJSONObject(i)
                    val ptsArr = s.getJSONArray("points")
                    val pts = buildList {
                        for (j in 0 until ptsArr.length()) {
                            add(jsonToVec(ptsArr.getJSONObject(j)))
                        }
                    }
                    add(
                        HoloStroke(
                            id = s.getString("id"),
                            points = pts,
                            colorArgb = s.getInt("colorArgb"),
                            baseWidth = s.getDouble("baseWidth").toFloat(),
                            glowIntensity = s.getDouble("glowIntensity").toFloat(),
                            mode = DrawingMode.valueOf(s.getString("mode"))
                        )
                    )
                }
            }

            val objsArr = root.getJSONArray("objects")
            val objects = buildList {
                for (i in 0 until objsArr.length()) {
                    val o = objsArr.getJSONObject(i)
                    add(
                        HoloObject(
                            id = o.getString("id"),
                            type = HoloShapeType.valueOf(o.getString("type")),
                            position = jsonToVec(o.optJSONObject("position")),
                            rotation = jsonToVec(o.optJSONObject("rotation")),
                            scale = o.getDouble("scale").toFloat(),
                            colorArgb = o.getInt("colorArgb"),
                            glowIntensity = o.getDouble("glowIntensity").toFloat(),
                            autoSpin = o.optBoolean("autoSpin", true)
                        )
                    )
                }
            }

            HoloSceneSnapshot(
                strokes = strokes,
                objects = objects,
                sceneRotation = sceneRotation,
                sceneScale = sceneScale
            )
        }.getOrNull()
    }

    fun deleteScene(sceneId: String) {
        File(scenesDir, "$sceneId.json").delete()
    }

    fun exportCompositeScreenshot(
        cameraBitmap: Bitmap?,
        width: Int,
        height: Int,
        snapshot: HoloSceneSnapshot,
        selectedObjectId: String?,
        showGrid: Boolean,
        animPhase: Float
    ): ScreenshotExportResult {
        val outW = width.coerceIn(480, 1920)
        val outH = height.coerceIn(480, 1920)
        val composite = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)

        // Base background: camera frame or dark void
        if (cameraBitmap != null && !cameraBitmap.isRecycled) {
            val srcRect = android.graphics.Rect(0, 0, cameraBitmap.width, cameraBitmap.height)
            val dstRect = android.graphics.Rect(0, 0, outW, outH)
            canvas.drawBitmap(cameraBitmap, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
            // Subtle dark vignette for crisp hologram pop
            canvas.drawColor(0x28040810)
        } else {
            canvas.drawColor(0xFF040810.toInt())
        }

        // Render exact 3D hologram scene
        Holo3DEngine.drawHologramScene(
            canvas = canvas,
            viewWidth = outW.toFloat(),
            viewHeight = outH.toFloat(),
            strokes = snapshot.strokes,
            activeStroke = null,
            objects = snapshot.objects,
            selectedObjectId = selectedObjectId,
            sceneRotation = snapshot.sceneRotation,
            sceneScale = snapshot.sceneScale,
            trackedHands = emptyList(),
            frameWidth = outW,
            frameHeight = outH,
            showSkeleton = false,
            showGrid = showGrid,
            animPhase = animPhase
        )

        // Subtle futuristic watermark
        val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAA00F0FF.toInt()
            textSize = (outW * 0.028f).coerceIn(20f, 38f)
            letterSpacing = 0.14f
        }
        canvas.drawText("HOLODRAW 3D", outW * 0.04f, outH * 0.96f, wmPaint)

        // Save to FileProvider cache for instant Share sheet
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "HoloDraw_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png"
        val cacheFile = File(exportDir, fileName)
        FileOutputStream(cacheFile).use { fos ->
            composite.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )

        // Also persist to MediaStore Pictures/HoloDraw 3D on Android 10+ (zero permissions required)
        var savedToGallery = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HoloDraw 3D")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val mediaUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (mediaUri != null) {
                    resolver.openOutputStream(mediaUri)?.use { os ->
                        composite.compress(Bitmap.CompressFormat.PNG, 100, os)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(mediaUri, values, null, null)
                    savedToGallery = true
                }
            }
        }

        composite.recycle()
        return ScreenshotExportResult(shareUri = shareUri, savedToGallery = savedToGallery)
    }

    private fun vecToJson(v: Vec3): JSONObject = JSONObject().apply {
        put("x", v.x.toDouble())
        put("y", v.y.toDouble())
        put("z", v.z.toDouble())
    }

    private fun jsonToVec(obj: JSONObject?): Vec3 {
        if (obj == null) return Vec3()
        return Vec3(
            x = obj.optDouble("x", 0.0).toFloat(),
            y = obj.optDouble("y", 0.0).toFloat(),
            z = obj.optDouble("z", 0.0).toFloat()
        )
    }
}
