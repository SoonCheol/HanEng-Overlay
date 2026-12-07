package io.github.sooncheol.hanengoverlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.util.Log

/** No visible text. Both outlines remain visible across light/dark backgrounds. */
internal class FlagBadgeView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // CI prepares the exact crop as a lossless PNG. No runtime cropping or transformation.
    private val taegeuk: Bitmap? = try {
        val image = BitmapFactory.decodeResource(resources, R.drawable.taegeuk_badge,
            BitmapFactory.Options().apply { inScaled = false })
        if (image == null || image.width != 149 || image.height != 149) {
            image?.recycle()
            Log.e("HanEngOverlay", "Taegeuk resource missing or invalid")
            null
        } else image
    } catch (e: RuntimeException) {
        Log.e("HanEngOverlay", "Taegeuk resource could not be loaded", e)
        null
    }
    var korean: Boolean = false
        set(value) { if (field != value) { field = value; invalidate() } }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy)
        if (radius <= 0f) return
        // 60 dp diameter: 3 dp black + 3 dp white, 48 dp artwork.
        paint.color = Color.BLACK
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, radius * .9f, paint)
        val inner = radius * .8f
        if (korean) {
            val save = canvas.save()
            canvas.clipPath(Path().apply { addCircle(cx, cy, inner, Path.Direction.CW) })
            // On unexpected decode failure leave the white center empty; never invent a flag.
            taegeuk?.takeUnless { it.isRecycled }?.let {
                canvas.drawBitmap(it, null, RectF(cx-inner, cy-inner, cx+inner, cy+inner), paint)
            }
            canvas.restoreToCount(save)
        } else {
            // Union Flag, 2:1 source proportion, center-cropped to fill the circle.
            val save = canvas.save()
            canvas.clipPath(Path().apply { addCircle(cx, cy, inner, Path.Direction.CW) })
            val unit = 2f * inner / 30f
            canvas.translate(cx - 30f * unit, cy - 15f * unit)
            canvas.scale(unit, unit)
            paint.color = 0xFF012169.toInt()
            canvas.drawRect(0f, 0f, 60f, 30f, paint)
            fun diagonals(color: Int, thickness: Float) {
                paint.color = color
                paint.strokeWidth = thickness
                canvas.drawLine(0f, 0f, 60f, 30f, paint)
                canvas.drawLine(60f, 0f, 0f, 30f, paint)
            }
            diagonals(Color.WHITE, 6f)
            val redClip = canvas.save()
            val halves = Path().apply {
                moveTo(30f, 15f); lineTo(0f, 15f); lineTo(0f, 0f); close()
                moveTo(30f, 15f); lineTo(30f, 0f); lineTo(60f, 0f); close()
                moveTo(30f, 15f); lineTo(60f, 15f); lineTo(60f, 30f); close()
                moveTo(30f, 15f); lineTo(30f, 30f); lineTo(0f, 30f); close()
            }
            canvas.clipPath(halves)
            diagonals(0xFFC8102E.toInt(), 4f)
            canvas.restoreToCount(redClip)
            paint.color = Color.WHITE
            canvas.drawRect(25f, 0f, 35f, 30f, paint)
            canvas.drawRect(0f, 10f, 60f, 20f, paint)
            paint.color = 0xFFC8102E.toInt()
            canvas.drawRect(27f, 0f, 33f, 30f, paint)
            canvas.drawRect(0f, 12f, 60f, 18f, paint)
            canvas.restoreToCount(save)
        }
    }
}
