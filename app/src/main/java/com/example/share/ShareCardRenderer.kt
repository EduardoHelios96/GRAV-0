package com.example.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.engine.RectBounds
import com.example.engine.ThumbnailProjection
import com.example.physics.BodyType
import com.example.physics.GravityPhysicsEngine
import com.example.physics.LevelDefinition
import com.example.physics.TrailPoint
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class ShareCardPayload(
    val level: LevelDefinition,
    val modeBadge: String,
    val score: Int,
    val stars: Int,
    val grazeCount: Int,
    val bounceCount: Int,
    val multiplier: Float,
    val winningPath: List<TrailPoint>,
    val simTimeAtEnd: Float,
    val targetPositionAtEnd: Vec2,
    val scoreLabel: String,
    val comboLabel: String,
    val grazeLabel: String,
    val bounceLabel: String,
    val footerText: String,
    val shareSubject: String,
    val shareText: String,
    val chooserTitle: String,
    val trailPrimaryArgb: Int = 0xFF22D3EEL.toInt(),
    val trailGlowArgb: Int = 0xFF38BDF8L.toInt(),
    val trailCoreArgb: Int = 0xFFE0F2FEL.toInt()
)

/**
 * Renders a crisp 1080x1350 deep-space PNG victory card off the main thread
 * and shares it via FileProvider without requiring any storage permissions.
 */
object ShareCardRenderer {
    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val SHARED_DIR = "shared"
    private const val SHARED_FILENAME = "grav0_card.png"

    suspend fun renderAndSave(context: Context, payload: ShareCardPayload): File =
        withContext(Dispatchers.Default) {
            val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                drawCard(canvas, payload)

                val outDir = File(context.cacheDir, SHARED_DIR)
                if (!outDir.exists() && !outDir.mkdirs()) {
                    throw IllegalStateException("Unable to create shared cache directory")
                }
                val outFile = File(outDir, SHARED_FILENAME)
                FileOutputStream(outFile).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IllegalStateException("PNG compression failed")
                    }
                    stream.flush()
                }
                outFile
            } finally {
                bitmap.recycle()
            }
        }

    fun launchShareIntent(context: Context, pngFile: File, payload: ShareCardPayload): Boolean {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, pngFile)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, payload.shareSubject)
                putExtra(Intent.EXTRA_TEXT, payload.shareText)
                clipData = ClipData.newUri(context.contentResolver, "GRAV-0 Share Card", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, payload.chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun drawCard(canvas: Canvas, payload: ShareCardPayload) {
        val w = CARD_WIDTH.toFloat()
        val h = CARD_HEIGHT.toFloat()

        // 1. Deep-space background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f,
                h * 0.36f,
                h * 0.78f,
                intArrayOf(
                    Color.rgb(18, 33, 63),
                    Color.rgb(9, 16, 34),
                    Color.rgb(5, 9, 19)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle deterministic starfield
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(payload.score * 31 + payload.level.id * 997)
        for (i in 0 until 78) {
            val sx = rng.nextFloat() * w
            val sy = rng.nextFloat() * h
            val sr = 1.0f + rng.nextFloat() * 2.4f
            val alpha = 45 + rng.nextInt(125)
            starPaint.color = if (i % 7 == 0) {
                Color.argb(alpha, 56, 189, 248)
            } else {
                Color.argb(alpha, 241, 245, 249)
            }
            canvas.drawCircle(sx, sy, sr, starPaint)
        }

        // Outer neon frame
        val frameRect = RectF(34f, 34f, w - 34f, h - 34f)
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(150, 34, 211, 238)
        }
        canvas.drawRoundRect(frameRect, 42f, 42f, framePaint)

        // 2. Brand Header
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 250, 252)
            textSize = 68f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
        }
        canvas.drawText("GRAV-0", w * 0.5f, 128f, titlePaint)

        // Mode badge pill
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 211, 238)
            textSize = 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val safeMode = payload.modeBadge.take(36)
        val badgeW = (badgeTextPaint.measureText(safeMode) + 64f).coerceIn(240f, w - 180f)
        val badgeRect = RectF(w * 0.5f - badgeW * 0.5f, 152f, w * 0.5f + badgeW * 0.5f, 210f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 10, 22, 42)
        }
        val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(180, 34, 211, 238)
        }
        canvas.drawRoundRect(badgeRect, 29f, 29f, badgeBgPaint)
        canvas.drawRoundRect(badgeRect, 29f, 29f, badgeStrokePaint)
        canvas.drawText(safeMode, w * 0.5f, 191f, badgeTextPaint)

        // 3. Mini Orbital Trajectory Snapshot Frame
        val mapRect = RectF(104f, 248f, w - 104f, 902f)
        val mapBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 6, 12, 26)
        }
        val mapBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.argb(145, 56, 189, 248)
        }
        canvas.drawRoundRect(mapRect, 30f, 30f, mapBgPaint)
        canvas.drawRoundRect(mapRect, 30f, 30f, mapBorderPaint)

        val projection = ThumbnailProjection(
            worldWidth = WorldConfig.WIDTH,
            worldHeight = WorldConfig.HEIGHT,
            targetRect = RectBounds(mapRect.left, mapRect.top, mapRect.right, mapRect.bottom),
            padding = 34f
        )

        canvas.save()
        val clipPath = Path().apply { addRoundRect(mapRect, 30f, 30f, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // World boundary hairline inside snapshot
        val worldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = Color.argb(55, 34, 211, 238)
        }
        canvas.drawRect(
            projection.offsetX,
            projection.offsetY,
            projection.offsetX + projection.viewportWidth,
            projection.offsetY + projection.viewportHeight,
            worldBorderPaint
        )

        drawMiniOrbits(canvas, payload.level, projection)
        drawMiniPortals(canvas, payload.level, projection)
        drawMiniBarriers(canvas, payload.level, projection)
        drawMiniBodies(canvas, payload.level, payload.simTimeAtEnd, projection)
        drawMiniTrajectory(
            canvas = canvas,
            points = payload.winningPath,
            projection = projection,
            trailPrimaryArgb = payload.trailPrimaryArgb,
            trailGlowArgb = payload.trailGlowArgb,
            trailCoreArgb = payload.trailCoreArgb
        )
        drawMiniLauncherAndTarget(canvas, payload, projection)
        canvas.restore()

        // 4. 3 Volumetric Stars
        drawStarsRow(canvas, w * 0.5f, 976f, payload.stars.coerceIn(0, 3))

        // 5. Score Readout
        val scoreLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.16f
        }
        canvas.drawText(payload.scoreLabel, w * 0.5f, 1068f, scoreLabelPaint)

        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w * 0.28f,
                1080f,
                w * 0.72f,
                1140f,
                intArrayOf(Color.rgb(56, 189, 248), Color.rgb(248, 250, 252), Color.rgb(52, 211, 153)),
                null,
                Shader.TileMode.CLAMP
            )
            textSize = 76f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(payload.score.toString(), w * 0.5f, 1146f, scorePaint)

        // 6. Combo / Graze / Bounce Pills
        val pills = ArrayList<Pair<String, Int>>()
        if (payload.grazeCount > 0) {
            pills.add("${payload.grazeLabel} ×${payload.grazeCount}" to Color.rgb(251, 191, 36))
        }
        if (payload.bounceCount > 0) {
            pills.add("${payload.bounceLabel} ×${payload.bounceCount}" to Color.rgb(34, 211, 238))
        }
        if (payload.multiplier > 1f) {
            val mult = "×${String.format(Locale.US, "%.2f", payload.multiplier).trimEnd('0').trimEnd('.')}"
            pills.add("${payload.comboLabel} $mult" to Color.rgb(251, 146, 60))
        }
        if (pills.isNotEmpty()) {
            drawMetricPills(canvas, w * 0.5f, 1206f, pills)
        }

        // 7. Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 148, 163, 184)
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            letterSpacing = 0.08f
        }
        canvas.drawText(payload.footerText, w * 0.5f, 1282f, footerPaint)
    }

    private fun drawMiniOrbits(
        canvas: Canvas,
        level: LevelDefinition,
        projection: ThumbnailProjection
    ) {
        val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(85, 251, 191, 36)
            pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
        }
        for (body in level.bodies) {
            val orbit = body.orbit ?: continue
            val pivot = projection.map(orbit.pivot)
            val rad = projection.scaleLength(orbit.radius)
            if (rad > 1f) {
                canvas.drawCircle(pivot.x, pivot.y, rad, orbitPaint)
            }
        }
    }

    private fun drawMiniPortals(
        canvas: Canvas,
        level: LevelDefinition,
        projection: ThumbnailProjection
    ) {
        val tetherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(75, 45, 212, 191)
            pathEffect = DashPathEffect(floatArrayOf(8f, 10f), 0f)
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(4, 9, 20)
        }

        for (portal in level.portals) {
            val a = projection.map(portal.centerA)
            val b = projection.map(portal.centerB)
            val r = projection.scaleLength(portal.radius).coerceAtLeast(10f)
            canvas.drawLine(a.x, a.y, b.x, b.y, tetherPaint)
            for (pt in listOf(a, b)) {
                canvas.drawCircle(pt.x, pt.y, r * 0.55f, voidPaint)
                ringPaint.color = portal.colorHex.toInt()
                canvas.drawCircle(pt.x, pt.y, r, ringPaint)
                ringPaint.color = portal.secondaryHex.toInt()
                ringPaint.strokeWidth = 2.2f
                canvas.drawCircle(pt.x, pt.y, r * 0.68f, ringPaint)
                ringPaint.strokeWidth = 3.5f
            }
        }
    }

    private fun drawMiniBarriers(
        canvas: Canvas,
        level: LevelDefinition,
        projection: ThumbnailProjection
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
        }
        for (wall in level.walls) {
            val s = projection.map(wall.start)
            val e = projection.map(wall.end)
            paint.strokeWidth = projection.scaleLength(wall.thickness).coerceAtLeast(4f)
            paint.color = if (wall.reflective) Color.rgb(34, 211, 238) else Color.rgb(251, 113, 133)
            canvas.drawLine(s.x, s.y, e.x, e.y, paint)
        }
    }

    private fun drawMiniBodies(
        canvas: Canvas,
        level: LevelDefinition,
        simTime: Float,
        projection: ThumbnailProjection
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        for (body in level.bodies) {
            val pos = GravityPhysicsEngine.bodyPositionAt(body, simTime)
            val mapped = projection.map(pos)
            val r = projection.scaleLength(body.radius).coerceAtLeast(9f)
            when (body.type) {
                BodyType.REPULSOR -> {
                    fillPaint.color = Color.argb(65, 236, 72, 153)
                    canvas.drawCircle(mapped.x, mapped.y, r * 1.65f, fillPaint)
                    fillPaint.color = Color.rgb(127, 29, 29)
                    canvas.drawCircle(mapped.x, mapped.y, r, fillPaint)
                    strokePaint.color = Color.rgb(244, 63, 94)
                    canvas.drawCircle(mapped.x, mapped.y, r, strokePaint)
                }
                BodyType.BLACK_HOLE -> {
                    fillPaint.color = Color.argb(75, 251, 113, 133)
                    canvas.drawCircle(mapped.x, mapped.y, r * 1.7f, fillPaint)
                    fillPaint.color = Color.rgb(2, 4, 10)
                    canvas.drawCircle(mapped.x, mapped.y, r, fillPaint)
                    strokePaint.color = Color.rgb(251, 113, 133)
                    canvas.drawCircle(mapped.x, mapped.y, r, strokePaint)
                }
                BodyType.PLANET -> {
                    fillPaint.color = Color.argb(60, 251, 191, 36)
                    canvas.drawCircle(mapped.x, mapped.y, r * 1.55f, fillPaint)
                    fillPaint.color = Color.rgb(20, 32, 56)
                    canvas.drawCircle(mapped.x, mapped.y, r, fillPaint)
                    strokePaint.color = Color.rgb(251, 191, 36)
                    canvas.drawCircle(mapped.x, mapped.y, r, strokePaint)
                }
            }
        }
    }

    private fun drawMiniTrajectory(
        canvas: Canvas,
        points: List<TrailPoint>,
        projection: ThumbnailProjection,
        trailPrimaryArgb: Int,
        trailGlowArgb: Int,
        trailCoreArgb: Int
    ) {
        val segments = projection.buildPathSegments(points)
        if (segments.isEmpty()) return

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(115, Color.red(trailGlowArgb), Color.green(trailGlowArgb), Color.blue(trailGlowArgb))
        }
        val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(235, Color.red(trailPrimaryArgb), Color.green(trailPrimaryArgb), Color.blue(trailPrimaryArgb))
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = trailCoreArgb
        }

        val path = Path()
        for (segment in segments) {
            if (segment.size < 2) continue
            path.reset()
            for (i in segment.indices) {
                val p = segment[i]
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            canvas.drawPath(path, glowPaint)
            canvas.drawPath(path, midPaint)
            canvas.drawPath(path, corePaint)
        }
    }

    private fun drawMiniLauncherAndTarget(
        canvas: Canvas,
        payload: ShareCardPayload,
        projection: ThumbnailProjection
    ) {
        val launchPt = projection.map(payload.level.launchPosition)
        val launchR = projection.scaleLength(24f).coerceAtLeast(8f)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.rgb(34, 211, 238)
        }
        canvas.drawCircle(launchPt.x, launchPt.y, launchR, strokePaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 250, 252)
        }
        canvas.drawCircle(launchPt.x, launchPt.y, launchR * 0.42f, dotPaint)

        val targetPt = projection.map(payload.targetPositionAtEnd)
        val targetR = projection.scaleLength(payload.level.target.radius).coerceAtLeast(11f)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 52, 211, 153)
        }
        canvas.drawCircle(targetPt.x, targetPt.y, targetR * 1.75f, haloPaint)
        strokePaint.color = Color.rgb(52, 211, 153)
        strokePaint.strokeWidth = 3.5f
        canvas.drawCircle(targetPt.x, targetPt.y, targetR, strokePaint)
        canvas.drawCircle(targetPt.x, targetPt.y, targetR * 0.25f, dotPaint)
    }

    private fun drawStarsRow(canvas: Canvas, centerX: Float, centerY: Float, earnedStars: Int) {
        val gap = 104f
        val starPath = Path()
        for (i in 0 until 3) {
            val isCenter = i == 1
            val cx = centerX + (i - 1) * gap
            val cy = centerY + if (isCenter) -12f else 4f
            val outerR = if (isCenter) 42f else 33f
            val innerR = outerR * 0.46f
            starPath.reset()
            for (v in 0 until 10) {
                val angle = (-PI / 2.0 + v * (PI / 5.0)).toFloat()
                val r = if (v % 2 == 0) outerR else innerR
                val px = cx + cos(angle) * r
                val py = cy + sin(angle) * r
                if (v == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
            }
            starPath.close()

            val filled = i < earnedStars
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                if (filled) {
                    shader = RadialGradient(
                        cx, cy, outerR,
                        intArrayOf(Color.rgb(255, 247, 205), Color.rgb(251, 191, 36), Color.rgb(234, 88, 12)),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    color = Color.rgb(14, 24, 43)
                }
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
                strokeJoin = Paint.Join.ROUND
                color = if (filled) Color.rgb(255, 247, 205) else Color.rgb(51, 65, 85)
            }
            canvas.drawPath(starPath, fillPaint)
            canvas.drawPath(starPath, borderPaint)
        }
    }

    private fun drawMetricPills(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        pills: List<Pair<String, Int>>
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val padH = 26f
        val gap = 16f
        val heights = 48f
        val widths = pills.map { textPaint.measureText(it.first) + padH * 2f }
        val totalW = widths.sum() + gap * (pills.size - 1)
        var cursorX = centerX - totalW * 0.5f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (i in pills.indices) {
            val (label, color) = pills[i]
            val pw = widths[i]
            val rect = RectF(cursorX, centerY - heights * 0.5f, cursorX + pw, centerY + heights * 0.5f)
            bgPaint.color = Color.argb(42, Color.red(color), Color.green(color), Color.blue(color))
            strokePaint.color = Color.argb(185, Color.red(color), Color.green(color), Color.blue(color))
            textPaint.color = color
            canvas.drawRoundRect(rect, 24f, 24f, bgPaint)
            canvas.drawRoundRect(rect, 24f, 24f, strokePaint)
            canvas.drawText(label, rect.centerX(), rect.centerY() + 8.5f, textPaint)
            cursorX += pw + gap
        }
    }
}
