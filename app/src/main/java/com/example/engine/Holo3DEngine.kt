package com.example.engine

import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import com.example.model.DrawingMode
import com.example.model.HandGesture
import com.example.model.HoloObject
import com.example.model.HoloShapeType
import com.example.model.HoloStroke
import com.example.model.TrackedHand
import com.example.model.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val depth: Float,
    val perspectiveScale: Float
)

private data class Segment3D(
    val a: ProjectedPoint,
    val b: ProjectedPoint,
    val avgDepth: Float,
    val colorArgb: Int,
    val strokeWidth: Float,
    val glowIntensity: Float,
    val isGrid: Boolean = false
)

object Holo3DEngine {

    private const val CAMERA_Z = 3.2f
    private const val FOV_FACTOR = 0.72f

    private val HAND_CONNECTIONS = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,       // Thumb
        0 to 5, 5 to 6, 6 to 7, 7 to 8,       // Index
        0 to 9, 9 to 10, 10 to 11, 11 to 12,  // Middle
        0 to 13, 13 to 14, 14 to 15, 15 to 16,// Ring
        0 to 17, 17 to 18, 18 to 19, 19 to 20,// Pinky
        5 to 9, 9 to 13, 13 to 17             // Palm arch
    )

    fun mapFrameNormToScreenNorm(
        frameNormX: Float,
        frameNormY: Float,
        frameWidth: Int,
        frameHeight: Int,
        viewWidth: Float,
        viewHeight: Float
    ): Pair<Float, Float> {
        if (frameWidth <= 0 || frameHeight <= 0 || viewWidth <= 0f || viewHeight <= 0f) {
            return frameNormX to frameNormY
        }
        val fw = frameWidth.toFloat()
        val fh = frameHeight.toFloat()
        val scale = maxOf(viewWidth / fw, viewHeight / fh)
        val scaledW = fw * scale
        val scaledH = fh * scale
        val offsetX = (viewWidth - scaledW) * 0.5f
        val offsetY = (viewHeight - scaledH) * 0.5f

        val sx = frameNormX * scaledW + offsetX
        val sy = frameNormY * scaledH + offsetY
        return (sx / viewWidth) to (sy / viewHeight)
    }

    fun screenNormToWorld(
        screenNormX: Float,
        screenNormY: Float,
        zWorld: Float,
        sceneRotation: Vec3,
        sceneScale: Float,
        viewWidth: Float,
        viewHeight: Float
    ): Vec3 {
        val minDim = min(viewWidth, viewHeight).coerceAtLeast(1f)
        val focal = minDim * FOV_FACTOR
        val px = (screenNormX - 0.5f) * viewWidth
        val py = (screenNormY - 0.5f) * viewHeight

        val camSpaceZ = (CAMERA_Z - zWorld).coerceAtLeast(0.6f)
        val wx = (px * camSpaceZ) / focal
        val wy = -(py * camSpaceZ) / focal

        val invScale = 1f / sceneScale.coerceAtLeast(0.25f)
        val scaled = Vec3(wx * invScale, wy * invScale, zWorld * invScale)
        // Inverse of Euler(x, y, z) = rotateZ(-z) -> rotateY(-y) -> rotateX(-x)
        return scaled
            .rotateZ(-sceneRotation.z)
            .rotateY(-sceneRotation.y)
            .rotateX(-sceneRotation.x)
    }

    fun projectPoint(
        worldPt: Vec3,
        sceneRotation: Vec3,
        sceneScale: Float,
        viewWidth: Float,
        viewHeight: Float
    ): ProjectedPoint? {
        val transformed = (worldPt * sceneScale).rotateEuler(sceneRotation)
        val dz = CAMERA_Z - transformed.z
        if (dz <= 0.35f) return null

        val minDim = min(viewWidth, viewHeight).coerceAtLeast(1f)
        val focal = minDim * FOV_FACTOR
        val perspective = focal / dz

        val sx = viewWidth * 0.5f + transformed.x * perspective
        val sy = viewHeight * 0.5f - transformed.y * perspective
        return ProjectedPoint(
            x = sx,
            y = sy,
            depth = dz,
            perspectiveScale = perspective / minDim
        )
    }

    fun findNearestObject(
        screenNormX: Float,
        screenNormY: Float,
        objects: List<HoloObject>,
        sceneRotation: Vec3,
        sceneScale: Float,
        viewWidth: Float,
        viewHeight: Float,
        maxPixelDist: Float = 150f
    ): HoloObject? {
        val targetX = screenNormX * viewWidth
        val targetY = screenNormY * viewHeight
        var bestObj: HoloObject? = null
        var bestDist = maxPixelDist
        for (obj in objects) {
            val proj = projectPoint(obj.position, sceneRotation, sceneScale, viewWidth, viewHeight) ?: continue
            val d = kotlin.math.hypot(proj.x - targetX, proj.y - targetY)
            if (d < bestDist) {
                bestDist = d
                bestObj = obj
            }
        }
        return bestObj
    }

    fun drawHologramScene(
        canvas: Canvas,
        viewWidth: Float,
        viewHeight: Float,
        strokes: List<HoloStroke>,
        activeStroke: HoloStroke?,
        objects: List<HoloObject>,
        selectedObjectId: String?,
        sceneRotation: Vec3,
        sceneScale: Float,
        trackedHands: List<TrackedHand>,
        frameWidth: Int,
        frameHeight: Int,
        showSkeleton: Boolean,
        showGrid: Boolean,
        animPhase: Float,
        hoverScreenNorm: Pair<Float, Float>? = null,
        hoverColorArgb: Int = 0xFF00F0FF.toInt()
    ) {
        if (viewWidth <= 0f || viewHeight <= 0f) return

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val segments = ArrayList<Segment3D>(512)
        val nodePoints = ArrayList<Triple<ProjectedPoint, Int, Float>>(128)

        // 1. Optional 3D Perspective Hologram Floor Grid
        if (showGrid) {
            val gridColor = 0xFF00C8E6.toInt()
            val gridY = -0.92f
            val gridSize = 1.6f
            val steps = 6
            val stepSize = (gridSize * 2f) / steps
            for (i in 0..steps) {
                val offset = -gridSize + i * stepSize
                addLineSegment(
                    Vec3(offset, gridY, -gridSize),
                    Vec3(offset, gridY, gridSize),
                    gridColor, 1.4f, 0.45f, true,
                    sceneRotation, sceneScale, viewWidth, viewHeight, segments
                )
                addLineSegment(
                    Vec3(-gridSize, gridY, offset),
                    Vec3(gridSize, gridY, offset),
                    gridColor, 1.4f, 0.45f, true,
                    sceneRotation, sceneScale, viewWidth, viewHeight, segments
                )
            }
        }

        // 2. 3D Holographic Shapes
        for (obj in objects) {
            val isSelected = obj.id == selectedObjectId
            val effectiveGlow = if (isSelected) (obj.glowIntensity * 1.25f).coerceAtMost(1.8f) else obj.glowIntensity
            val edges = generateShapeEdges(obj.type)
            val pulse = 1f + 0.025f * sin(animPhase * 2f * PI.toFloat())
            val objScale = obj.scale * pulse

            for ((localA, localB) in edges) {
                val worldA = (localA * objScale).rotateEuler(obj.rotation) + obj.position
                val worldB = (localB * objScale).rotateEuler(obj.rotation) + obj.position
                addLineSegment(
                    worldA, worldB,
                    obj.colorArgb,
                    if (isSelected) 3.4f else 2.5f,
                    effectiveGlow,
                    false,
                    sceneRotation, sceneScale, viewWidth, viewHeight, segments
                )
            }

            // Selected object glowing corner reticle
            if (isSelected) {
                val projCenter = projectPoint(obj.position, sceneRotation, sceneScale, viewWidth, viewHeight)
                if (projCenter != null) {
                    val bracketR = (90f * obj.scale * sceneScale * projCenter.perspectiveScale * 1.8f)
                        .coerceIn(36f, 180f)
                    drawSelectionBrackets(canvas, projCenter.x, projCenter.y, bracketR, obj.colorArgb, strokePaint)
                }
            }
        }

        // 3. Drawn 3D Strokes (saved + active)
        val allStrokes = if (activeStroke != null) strokes + activeStroke else strokes
        for (stroke in allStrokes) {
            val pts = stroke.points
            if (pts.isEmpty()) continue

            if (stroke.mode == DrawingMode.PULSE_NODES) {
                for (i in pts.indices) {
                    val p = projectPoint(pts[i], sceneRotation, sceneScale, viewWidth, viewHeight) ?: continue
                    val size = stroke.baseWidth * (0.85f + 0.35f * sin(animPhase * 4f + i * 0.5f)) *
                        (p.perspectiveScale * 2.1f).coerceIn(0.6f, 1.8f)
                    nodePoints.add(Triple(p, stroke.colorArgb, size))
                    if (i > 0) {
                        addLineSegment(
                            pts[i - 1], pts[i],
                            stroke.colorArgb,
                            stroke.baseWidth * 0.42f,
                            stroke.glowIntensity * 0.7f,
                            false,
                            sceneRotation, sceneScale, viewWidth, viewHeight, segments
                        )
                    }
                }
            } else {
                if (pts.size == 1) {
                    val p = projectPoint(pts[0], sceneRotation, sceneScale, viewWidth, viewHeight)
                    if (p != null) {
                        nodePoints.add(Triple(p, stroke.colorArgb, stroke.baseWidth * 1.2f))
                    }
                } else {
                    for (i in 1 until pts.size) {
                        addLineSegment(
                            pts[i - 1], pts[i],
                            stroke.colorArgb,
                            stroke.baseWidth,
                            stroke.glowIntensity,
                            false,
                            sceneRotation, sceneScale, viewWidth, viewHeight, segments
                        )
                    }
                }
            }
        }

        // 4. Depth-sort back-to-front (largest depth drawn first)
        segments.sortByDescending { it.avgDepth }

        for (seg in segments) {
            val depthAtten = (3.2f / seg.avgDepth.coerceAtLeast(1.2f)).coerceIn(0.45f, 1.45f)
            val w = (seg.strokeWidth * depthAtten).coerceIn(1f, 22f)

            if (seg.isGrid) {
                strokePaint.color = ColorUtils.setAlphaComponent(seg.colorArgb, (46 * depthAtten).toInt().coerceIn(12, 70))
                strokePaint.strokeWidth = w
                canvas.drawLine(seg.a.x, seg.a.y, seg.b.x, seg.b.y, strokePaint)
                continue
            }

            val glow = seg.glowIntensity.coerceIn(0.2f, 2.0f)
            // Outer bloom
            strokePaint.color = ColorUtils.setAlphaComponent(seg.colorArgb, (42 * glow).toInt().coerceIn(12, 110))
            strokePaint.strokeWidth = w * (2.6f + glow * 1.2f)
            canvas.drawLine(seg.a.x, seg.a.y, seg.b.x, seg.b.y, strokePaint)

            // Mid halo
            strokePaint.color = ColorUtils.setAlphaComponent(seg.colorArgb, (125 * glow).toInt().coerceIn(60, 210))
            strokePaint.strokeWidth = w * 1.55f
            canvas.drawLine(seg.a.x, seg.a.y, seg.b.x, seg.b.y, strokePaint)

            // Hot core filament
            val coreColor = ColorUtils.blendARGB(seg.colorArgb, AndroidColor.WHITE, 0.58f)
            strokePaint.color = ColorUtils.setAlphaComponent(coreColor, 245)
            strokePaint.strokeWidth = (w * 0.65f).coerceAtLeast(1.3f)
            canvas.drawLine(seg.a.x, seg.a.y, seg.b.x, seg.b.y, strokePaint)
        }

        // 5. Render glowing 3D energy nodes (for Pulse Nodes mode or single points)
        for ((pt, color, radius) in nodePoints) {
            val r = radius.coerceIn(3f, 28f)
            fillPaint.color = ColorUtils.setAlphaComponent(color, 55)
            canvas.drawCircle(pt.x, pt.y, r * 2.1f, fillPaint)
            fillPaint.color = ColorUtils.setAlphaComponent(color, 175)
            canvas.drawCircle(pt.x, pt.y, r * 1.15f, fillPaint)
            fillPaint.color = ColorUtils.blendARGB(color, AndroidColor.WHITE, 0.7f)
            canvas.drawCircle(pt.x, pt.y, r * 0.55f, fillPaint)
        }

        // 6. Render Hand Tracking Skeleton & Gesture Reticles
        if (showSkeleton && trackedHands.isNotEmpty()) {
            drawHandOverlays(
                canvas = canvas,
                hands = trackedHands,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                viewWidth = viewWidth,
                viewHeight = viewHeight,
                objects = objects,
                selectedObjectId = selectedObjectId,
                sceneRotation = sceneRotation,
                sceneScale = sceneScale,
                animPhase = animPhase,
                strokePaint = strokePaint,
                fillPaint = fillPaint
            )
        }

        // 7. Render Mouse / Trackpad Hover Crosshair Reticle
        if (hoverScreenNorm != null) {
            val hx = hoverScreenNorm.first * viewWidth
            val hy = hoverScreenNorm.second * viewHeight
            val r = 14f + 2f * sin(animPhase * 5f)
            strokePaint.color = ColorUtils.setAlphaComponent(hoverColorArgb, 195)
            strokePaint.strokeWidth = 2f
            canvas.drawCircle(hx, hy, r, strokePaint)
            canvas.drawLine(hx - r - 6f, hy, hx - 5f, hy, strokePaint)
            canvas.drawLine(hx + 5f, hy, hx + r + 6f, hy, strokePaint)
            canvas.drawLine(hx, hy - r - 6f, hx, hy - 5f, strokePaint)
            canvas.drawLine(hx, hy + 5f, hx, hy + r + 6f, strokePaint)
            fillPaint.color = AndroidColor.WHITE
            canvas.drawCircle(hx, hy, 3f, fillPaint)
        }
    }

    private fun addLineSegment(
        a: Vec3,
        b: Vec3,
        colorArgb: Int,
        strokeWidth: Float,
        glowIntensity: Float,
        isGrid: Boolean,
        sceneRotation: Vec3,
        sceneScale: Float,
        viewWidth: Float,
        viewHeight: Float,
        out: MutableList<Segment3D>
    ) {
        val pa = projectPoint(a, sceneRotation, sceneScale, viewWidth, viewHeight) ?: return
        val pb = projectPoint(b, sceneRotation, sceneScale, viewWidth, viewHeight) ?: return
        out.add(
            Segment3D(
                a = pa,
                b = pb,
                avgDepth = (pa.depth + pb.depth) * 0.5f,
                colorArgb = colorArgb,
                strokeWidth = strokeWidth,
                glowIntensity = glowIntensity,
                isGrid = isGrid
            )
        )
    }

    private fun drawSelectionBrackets(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        colorArgb: Int,
        paint: Paint
    ) {
        val len = radius * 0.35f
        paint.color = ColorUtils.setAlphaComponent(colorArgb, 210)
        paint.strokeWidth = 3f
        val corners = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)
        for ((sx, sy) in corners) {
            val x = cx + sx * radius
            val y = cy + sy * radius
            canvas.drawLine(x, y, x - sx * len, y, paint)
            canvas.drawLine(x, y, x, y - sy * len, paint)
        }
    }

    private fun drawHandOverlays(
        canvas: Canvas,
        hands: List<TrackedHand>,
        frameWidth: Int,
        frameHeight: Int,
        viewWidth: Float,
        viewHeight: Float,
        objects: List<HoloObject>,
        selectedObjectId: String?,
        sceneRotation: Vec3,
        sceneScale: Float,
        animPhase: Float,
        strokePaint: Paint,
        fillPaint: Paint
    ) {
        val palmScreenPositions = mutableListOf<Pair<Float, Float>>()

        for (hand in hands) {
            val gestureColor = when (hand.gesture) {
                HandGesture.DRAW_INDEX -> 0xFF00F0FF.toInt()
                HandGesture.PINCH_GRAB -> 0xFF00FFA3.toInt()
                HandGesture.OPEN_PALM -> 0xFFB366FF.toInt()
                HandGesture.FIST_PAUSE -> 0xFFFFB800.toInt()
                HandGesture.TWO_HAND_TRANSFORM -> 0xFFFF2E93.toInt()
                HandGesture.NONE -> 0xFF66B2CC.toInt()
            }

            val screenPts = hand.landmarks.map { lm ->
                val (nx, ny) = mapFrameNormToScreenNorm(
                    lm.x, lm.y, frameWidth, frameHeight, viewWidth, viewHeight
                )
                (nx * viewWidth) to (ny * viewHeight)
            }

            if (screenPts.size >= 21) {
                // Draw bones
                strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 90)
                strokePaint.strokeWidth = 6f
                for ((i, j) in HAND_CONNECTIONS) {
                    val (ax, ay) = screenPts[i]
                    val (bx, by) = screenPts[j]
                    canvas.drawLine(ax, ay, bx, by, strokePaint)
                }

                strokePaint.color = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(gestureColor, AndroidColor.WHITE, 0.45f), 210
                )
                strokePaint.strokeWidth = 2.2f
                for ((i, j) in HAND_CONNECTIONS) {
                    val (ax, ay) = screenPts[i]
                    val (bx, by) = screenPts[j]
                    canvas.drawLine(ax, ay, bx, by, strokePaint)
                }

                // Draw joints
                for (idx in screenPts.indices) {
                    val (jx, jy) = screenPts[idx]
                    val isTip = idx == 4 || idx == 8 || idx == 12 || idx == 16 || idx == 20
                    fillPaint.color = ColorUtils.setAlphaComponent(gestureColor, if (isTip) 210 else 130)
                    canvas.drawCircle(jx, jy, if (isTip) 6.5f else 3.8f, fillPaint)
                }

                val (palmNx, palmNy) = mapFrameNormToScreenNorm(
                    hand.palmCenter.x, hand.palmCenter.y, frameWidth, frameHeight, viewWidth, viewHeight
                )
                val palmPx = palmNx * viewWidth
                val palmPy = palmNy * viewHeight
                palmScreenPositions.add(palmPx to palmPy)

                // Active gesture reticle
                when (hand.gesture) {
                    HandGesture.DRAW_INDEX -> {
                        val (ix, iy) = screenPts[8]
                        val r = 18f + 4f * sin(animPhase * 6f)
                        strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 220)
                        strokePaint.strokeWidth = 2.5f
                        canvas.drawCircle(ix, iy, r, strokePaint)
                        fillPaint.color = AndroidColor.WHITE
                        canvas.drawCircle(ix, iy, 5f, fillPaint)
                    }
                    HandGesture.PINCH_GRAB -> {
                        val (pnx, pny) = mapFrameNormToScreenNorm(
                            hand.pinchCenter.x, hand.pinchCenter.y, frameWidth, frameHeight, viewWidth, viewHeight
                        )
                        val px = pnx * viewWidth
                        val py = pny * viewHeight
                        strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 235)
                        strokePaint.strokeWidth = 3f
                        canvas.drawCircle(px, py, 20f, strokePaint)
                        fillPaint.color = gestureColor
                        canvas.drawCircle(px, py, 6f, fillPaint)

                        // Magnetic tether to selected object
                        val sel = objects.firstOrNull { it.id == selectedObjectId }
                        val selProj = sel?.let { projectPoint(it.position, sceneRotation, sceneScale, viewWidth, viewHeight) }
                        if (selProj != null) {
                            strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 140)
                            strokePaint.strokeWidth = 2f
                            canvas.drawLine(px, py, selProj.x, selProj.y, strokePaint)
                        }
                    }
                    HandGesture.OPEN_PALM -> {
                        val r = 42f + 5f * sin(animPhase * 4f)
                        strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 180)
                        strokePaint.strokeWidth = 2.5f
                        canvas.drawCircle(palmPx, palmPy, r, strokePaint)
                    }
                    HandGesture.FIST_PAUSE -> {
                        strokePaint.color = ColorUtils.setAlphaComponent(gestureColor, 200)
                        strokePaint.strokeWidth = 3f
                        val s = 18f
                        canvas.drawRect(palmPx - s, palmPy - s, palmPx + s, palmPy + s, strokePaint)
                    }
                    else -> Unit
                }
            }
        }

        // Two-hand transform link beam
        if (palmScreenPositions.size == 2) {
            val (ax, ay) = palmScreenPositions[0]
            val (bx, by) = palmScreenPositions[1]
            strokePaint.color = 0x77FF2E93.toInt()
            strokePaint.strokeWidth = 7f
            canvas.drawLine(ax, ay, bx, by, strokePaint)
            strokePaint.color = 0xEEFFE6F2.toInt()
            strokePaint.strokeWidth = 2.2f
            canvas.drawLine(ax, ay, bx, by, strokePaint)
        }
    }

    private fun generateShapeEdges(type: HoloShapeType): List<Pair<Vec3, Vec3>> {
        return when (type) {
            HoloShapeType.CUBE -> cubeEdges
            HoloShapeType.SPHERE -> sphereEdges
            HoloShapeType.TORUS -> torusEdges
            HoloShapeType.CRYSTAL -> crystalEdges
            HoloShapeType.PYRAMID -> pyramidEdges
            HoloShapeType.ORBITAL -> orbitalEdges
            HoloShapeType.DNA_HELIX -> dnaEdges
        }
    }

    private val cubeEdges: List<Pair<Vec3, Vec3>> by lazy {
        val r = 0.32f
        val c = r * 0.52f
        val outer = listOf(
            Vec3(-r, -r, -r), Vec3(r, -r, -r), Vec3(r, r, -r), Vec3(-r, r, -r),
            Vec3(-r, -r, r), Vec3(r, -r, r), Vec3(r, r, r), Vec3(-r, r, r)
        )
        val inner = listOf(
            Vec3(-c, -c, -c), Vec3(c, -c, -c), Vec3(c, c, -c), Vec3(-c, c, -c),
            Vec3(-c, -c, c), Vec3(c, -c, c), Vec3(c, c, c), Vec3(-c, c, c)
        )
        val boxIdx = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 0,
            4 to 5, 5 to 6, 6 to 7, 7 to 4,
            0 to 4, 1 to 5, 2 to 6, 3 to 7
        )
        buildList {
            for ((i, j) in boxIdx) add(outer[i] to outer[j])
            for ((i, j) in boxIdx) add(inner[i] to inner[j])
            for (i in 0 until 8) add(outer[i] to inner[i])
        }
    }

    private val sphereEdges: List<Pair<Vec3, Vec3>> by lazy {
        val r = 0.36f
        val latSteps = 6
        val lonSteps = 12
        buildList {
            for (i in 1 until latSteps) {
                val phi = (PI * i / latSteps).toFloat()
                val y = r * cos(phi)
                val ringR = r * sin(phi)
                for (j in 0 until lonSteps) {
                    val t0 = (2.0 * PI * j / lonSteps).toFloat()
                    val t1 = (2.0 * PI * (j + 1) / lonSteps).toFloat()
                    add(
                        Vec3(ringR * cos(t0), y, ringR * sin(t0)) to
                            Vec3(ringR * cos(t1), y, ringR * sin(t1))
                    )
                }
            }
            for (j in 0 until lonSteps step 2) {
                val theta = (2.0 * PI * j / lonSteps).toFloat()
                for (i in 0 until latSteps) {
                    val p0 = (PI * i / latSteps).toFloat()
                    val p1 = (PI * (i + 1) / latSteps).toFloat()
                    add(
                        Vec3(r * sin(p0) * cos(theta), r * cos(p0), r * sin(p0) * sin(theta)) to
                            Vec3(r * sin(p1) * cos(theta), r * cos(p1), r * sin(p1) * sin(theta))
                    )
                }
            }
        }
    }

    private val torusEdges: List<Pair<Vec3, Vec3>> by lazy {
        val majorR = 0.32f
        val minorR = 0.13f
        val majorSegs = 16
        val minorSegs = 8
        fun torusPt(u: Float, v: Float): Vec3 {
            val cu = cos(u)
            val su = sin(u)
            val cv = cos(v)
            val sv = sin(v)
            val r = majorR + minorR * cv
            return Vec3(r * cu, minorR * sv, r * su)
        }
        buildList {
            for (i in 0 until majorSegs) {
                val u0 = (2.0 * PI * i / majorSegs).toFloat()
                val u1 = (2.0 * PI * (i + 1) / majorSegs).toFloat()
                for (j in 0 until minorSegs) {
                    val v0 = (2.0 * PI * j / minorSegs).toFloat()
                    val v1 = (2.0 * PI * (j + 1) / minorSegs).toFloat()
                    add(torusPt(u0, v0) to torusPt(u0, v1))
                    add(torusPt(u0, v0) to torusPt(u1, v0))
                }
            }
        }
    }

    private val crystalEdges: List<Pair<Vec3, Vec3>> by lazy {
        val top = Vec3(0f, 0.46f, 0f)
        val bot = Vec3(0f, -0.46f, 0f)
        val r = 0.28f
        val mid = (0 until 6).map { i ->
            val a = (2.0 * PI * i / 6).toFloat()
            Vec3(r * cos(a), 0f, r * sin(a))
        }
        buildList {
            for (i in 0 until 6) {
                val next = (i + 1) % 6
                add(mid[i] to mid[next])
                add(top to mid[i])
                add(bot to mid[i])
            }
            add(top to bot)
        }
    }

    private val pyramidEdges: List<Pair<Vec3, Vec3>> by lazy {
        val apex = Vec3(0f, 0.38f, 0f)
        val b = 0.34f
        val y = -0.26f
        val base = listOf(
            Vec3(-b, y, -b), Vec3(b, y, -b), Vec3(b, y, b), Vec3(-b, y, b)
        )
        val innerApex = Vec3(0f, -0.18f, 0f)
        val ib = 0.16f
        val innerBase = listOf(
            Vec3(-ib, 0.08f, -ib), Vec3(ib, 0.08f, -ib), Vec3(ib, 0.08f, ib), Vec3(-ib, 0.08f, ib)
        )
        buildList {
            for (i in 0 until 4) {
                val next = (i + 1) % 4
                add(base[i] to base[next])
                add(apex to base[i])
                add(innerBase[i] to innerBase[next])
                add(innerApex to innerBase[i])
            }
        }
    }

    private val orbitalEdges: List<Pair<Vec3, Vec3>> by lazy {
        val segs = 24
        val r = 0.38f
        val tilts = listOf(
            Vec3(0.4f, 0f, 0.2f),
            Vec3(-0.5f, 0.6f, -0.3f),
            Vec3(0.9f, -0.4f, 0.7f)
        )
        buildList {
            for (tilt in tilts) {
                for (i in 0 until segs) {
                    val a0 = (2.0 * PI * i / segs).toFloat()
                    val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
                    val p0 = Vec3(r * cos(a0), 0f, r * sin(a0)).rotateEuler(tilt)
                    val p1 = Vec3(r * cos(a1), 0f, r * sin(a1)).rotateEuler(tilt)
                    add(p0 to p1)
                }
            }
            // Core octahedron
            val c = 0.11f
            val n = listOf(Vec3(c, 0f, 0f), Vec3(-c, 0f, 0f), Vec3(0f, c, 0f), Vec3(0f, -c, 0f), Vec3(0f, 0f, c), Vec3(0f, 0f, -c))
            for (i in 0..1) for (j in 2..3) for (k in 4..5) {
                add(n[i] to n[j]); add(n[j] to n[k]); add(n[k] to n[i])
            }
        }
    }

    private val dnaEdges: List<Pair<Vec3, Vec3>> by lazy {
        val steps = 20
        val height = 0.84f
        val radius = 0.18f
        val turns = 2.0f * PI.toFloat() * 1.75f
        val strandA = mutableListOf<Vec3>()
        val strandB = mutableListOf<Vec3>()
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val y = -height * 0.5f + t * height
            val angle = t * turns
            strandA.add(Vec3(radius * cos(angle), y, radius * sin(angle)))
            strandB.add(Vec3(radius * cos(angle + PI.toFloat()), y, radius * sin(angle + PI.toFloat())))
        }
        buildList {
            for (i in 0 until steps) {
                add(strandA[i] to strandA[i + 1])
                add(strandB[i] to strandB[i + 1])
                if (i % 2 == 0) add(strandA[i] to strandB[i])
            }
            add(strandA.last() to strandB.last())
        }
    }
}
