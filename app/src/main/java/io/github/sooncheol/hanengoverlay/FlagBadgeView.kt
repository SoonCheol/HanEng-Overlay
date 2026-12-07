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
import kotlin.math.cos
import kotlin.math.sin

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
            // US flag, original 1:1.9 aspect ratio, clipped to the circle.
            // Center the canton boundary so the stars and stripes are both recognizable.
            val h = 2f * inner
            val save = canvas.save()
            canvas.clipPath(Path().apply { addCircle(cx, cy, inner, Path.Direction.CW) })
            canvas.translate(cx - .76f * h, cy - inner)
            canvas.scale(h, h)
            for (i in 0..12) {
                paint.color = if (i % 2 == 0) 0xFFB31942.toInt() else Color.WHITE
                canvas.drawRect(0f, i / 13f, 1.9f, (i+1) / 13f, paint)
            }
            paint.color = 0xFF0A3161.toInt()
            canvas.drawRect(0f, 0f, .76f, 7f / 13f, paint)
            paint.color = Color.WHITE
            val star = Path()
            for (row in 0..8) {
                val count = if (row % 2 == 0) 6 else 5
                for (col in 0 until count) {
                    val x = .76f * (if (row % 2 == 0) col * 2 + 1 else col * 2 + 2) / 12f
                    val y = (7f / 13f) * (row + 1) / 10f
                    star.reset()
                    for (n in 0..9) {
                        val a = -Math.PI / 2 + n * Math.PI / 5
                        val r = .0308f * if (n % 2 == 0) 1f else .381966f
                        val sx = x + r * cos(a).toFloat()
                        val sy = y + r * sin(a).toFloat()
                        if (n == 0) star.moveTo(sx, sy) else star.lineTo(sx, sy)
                    }
                    star.close()
                    canvas.drawPath(star, paint)
                }
            }
            canvas.restoreToCount(save)
        }
    }
}
