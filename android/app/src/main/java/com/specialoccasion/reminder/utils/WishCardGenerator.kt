package com.specialoccasion.reminder.utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import com.specialoccasion.reminder.data.local.entity.EventEntity
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object WishCardGenerator {

    private const val BASE_WIDTH = 1080
    private const val BASE_HEIGHT = 1350

    fun generateWishBitmap(event: EventEntity): Bitmap {
        val personPhoto = decodeOriginalPhoto(event.photoBase64)

        val cardWidth = if (personPhoto != null) max(BASE_WIDTH, personPhoto.width + 200) else BASE_WIDTH
        val extraPhotoHeight = personPhoto?.height?.plus(60) ?: 0
        val cardHeight = if (personPhoto != null) max(BASE_HEIGHT, 820 + extraPhotoHeight) else BASE_HEIGHT

        val bitmap = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawBackground(canvas, cardWidth, cardHeight)
        drawConfetti(canvas, cardWidth, cardHeight)
        drawFlower(canvas, 150f, 170f, 62f, Color.parseColor("#FF758F"), Color.parseColor("#FFD166"))
        drawFlower(canvas, 250f, 115f, 38f, Color.parseColor("#B388EB"), Color.parseColor("#FFE066"))
        drawFlower(canvas, cardWidth - 150f, 170f, 62f, Color.parseColor("#FF8FA3"), Color.parseColor("#FFD166"))
        drawFlower(canvas, cardWidth - 250f, 115f, 38f, Color.parseColor("#72EFDD"), Color.parseColor("#FFE066"))

        drawCategoryPill(canvas, cardWidth, event.category.uppercase(Locale.getDefault()), 210f)

        var cursorY = 310f
        if (personPhoto != null) {
            // Draw the uploaded person photo at its exact original pixel dimensions (no scaling)
            val photoLeft = (cardWidth - personPhoto.width) / 2f
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 8f
                color = Color.parseColor("#FFD166")
            }
            canvas.drawRect(
                photoLeft - 6f,
                cursorY - 6f,
                photoLeft + personPhoto.width + 6f,
                cursorY + personPhoto.height + 6f,
                framePaint
            )
            canvas.drawBitmap(personPhoto, photoLeft, cursorY, null)
            cursorY += personPhoto.height + 44f
        }

        val titleBottom = drawCenteredText(
            canvas = canvas,
            cardWidth = cardWidth,
            text = event.title,
            topY = cursorY,
            maxWidth = cardWidth - 180,
            textSize = 64f,
            color = Color.parseColor("#1E2235"),
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        )

        val wishMessage = event.description.ifBlank { defaultWishForCategory(event.category) }
        val wishBottom = drawCenteredText(
            canvas = canvas,
            cardWidth = cardWidth,
            text = "\"$wishMessage\"",
            topY = titleBottom + 36f,
            maxWidth = cardWidth - 200,
            textSize = 40f,
            color = Color.parseColor("#4A4E69"),
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        )

        drawCenteredText(
            canvas = canvas,
            cardWidth = cardWidth,
            text = "Celebrating on ${event.eventDate}",
            topY = (wishBottom + 36f).coerceAtMost(cardHeight - 330f),
            maxWidth = cardWidth - 200,
            textSize = 32f,
            color = Color.parseColor("#FF6B6B"),
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        )

        val cakeBaseY = cardHeight - 130f
        drawCelebrationCake(canvas, cardWidth / 2f, cakeBaseY)
        drawFlower(canvas, 175f, cakeBaseY - 10f, 44f, Color.parseColor("#FF758F"), Color.parseColor("#FFD166"))
        drawFlower(canvas, cardWidth - 175f, cakeBaseY - 10f, 44f, Color.parseColor("#B388EB"), Color.parseColor("#FFD166"))

        return bitmap
    }

    private fun decodeOriginalPhoto(photoBase64: String?): Bitmap? {
        if (photoBase64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(photoBase64, Base64.DEFAULT)
            val options = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String): Uri? {
        val safeName = title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "occasion" }
        val fileName = "Wish_${safeName}_${System.currentTimeMillis()}.png"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/SpecialOccasionWishes"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "SpecialOccasionWishes"
            )
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
            Uri.fromFile(file)
        }
    }

    private fun drawBackground(canvas: Canvas, cardWidth: Int, cardHeight: Int) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, cardWidth.toFloat(), cardHeight.toFloat(),
                intArrayOf(
                    Color.parseColor("#FFEAF2"),
                    Color.parseColor("#FFF8EE"),
                    Color.parseColor("#F1EEFD")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, cardWidth.toFloat(), cardHeight.toFloat(), bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            color = Color.parseColor("#D8C9FF")
        }
        canvas.drawRoundRect(RectF(42f, 42f, cardWidth - 42f, cardHeight - 42f), 48f, 48f, borderPaint)

        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#FFB3C6")
        }
        canvas.drawRoundRect(RectF(62f, 62f, cardWidth - 62f, cardHeight - 62f), 36f, 36f, innerBorderPaint)
    }

    private fun drawConfetti(canvas: Canvas, cardWidth: Int, cardHeight: Int) {
        val colors = intArrayOf(
            Color.parseColor("#55FF6B8B"),
            Color.parseColor("#55FFB347"),
            Color.parseColor("#559D7BFF"),
            Color.parseColor("#5572EFDD")
        )
        val spots = listOf(
            cardWidth * 0.35f to 135f,
            cardWidth * 0.50f to 110f,
            cardWidth * 0.65f to 140f,
            130f to cardHeight * 0.38f,
            cardWidth - 130f to cardHeight * 0.37f,
            150f to cardHeight * 0.62f,
            cardWidth - 150f to cardHeight * 0.63f,
            cardWidth * 0.30f to cardHeight - 270f,
            cardWidth * 0.70f to cardHeight - 280f
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        spots.forEachIndexed { idx, (x, y) ->
            paint.color = colors[idx % colors.size]
            canvas.drawCircle(x, y, if (idx % 2 == 0) 11f else 8f, paint)
        }
    }

    private fun drawFlower(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        petalColor: Int,
        centerColor: Int
    ) {
        val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#74C69D")
        }
        canvas.save()
        canvas.rotate(-30f, cx, cy)
        canvas.drawOval(RectF(cx - radius * 1.15f, cy - radius * 0.28f, cx - radius * 0.1f, cy + radius * 0.28f), leafPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(30f, cx, cy)
        canvas.drawOval(RectF(cx + radius * 0.1f, cy - radius * 0.28f, cx + radius * 1.15f, cy + radius * 0.28f), leafPaint)
        canvas.restore()

        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = petalColor }
        val petalCount = 6
        val petalRadius = radius * 0.42f
        val orbit = radius * 0.46f
        for (i in 0 until petalCount) {
            val angle = Math.toRadians((i * 360.0) / petalCount)
            val px = cx + (orbit * cos(angle)).toFloat()
            val py = cy + (orbit * sin(angle)).toFloat()
            canvas.drawCircle(px, py, petalRadius, petalPaint)
        }

        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = centerColor }
        canvas.drawCircle(cx, cy, radius * 0.28f, centerPaint)
    }

    private fun drawCategoryPill(canvas: Canvas, cardWidth: Int, label: String, topY: Float) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val textWidth = textPaint.measureText(label)
        val pillWidth = textWidth + 96f
        val pillHeight = 68f
        val left = (cardWidth - pillWidth) / 2f
        val rect = RectF(left, topY, left + pillWidth, topY + pillHeight)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5B4BDB")
        }
        canvas.drawRoundRect(rect, 34f, 34f, pillPaint)

        val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, rect.centerX() - textWidth / 2f, baseline, textPaint)
    }

    private fun drawCenteredText(
        canvas: Canvas,
        cardWidth: Int,
        text: String,
        topY: Float,
        maxWidth: Int,
        textSize: Float,
        color: Int,
        typeface: Typeface
    ): Float {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            this.typeface = typeface
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(8f, 1.05f)
            .build()

        canvas.save()
        canvas.translate((cardWidth - maxWidth) / 2f, topY)
        layout.draw(canvas)
        canvas.restore()
        return topY + layout.height
    }

    private fun drawCelebrationCake(canvas: Canvas, cx: Float, baseY: Float) {
        val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D8C9FF") }
        canvas.drawRoundRect(RectF(cx - 170f, baseY, cx + 170f, baseY + 18f), 9f, 9f, platePaint)

        val bottomTierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF8FA3") }
        canvas.drawRoundRect(RectF(cx - 135f, baseY - 90f, cx + 135f, baseY), 16f, 16f, bottomTierPaint)

        val topTierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD166") }
        canvas.drawRoundRect(RectF(cx - 95f, baseY - 165f, cx + 95f, baseY - 88f), 16f, 16f, topTierPaint)

        val frostingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val path = Path().apply {
            moveTo(cx - 95f, baseY - 155f)
            lineTo(cx + 95f, baseY - 155f)
            lineTo(cx + 95f, baseY - 135f)
            quadTo(cx + 65f, baseY - 115f, cx + 35f, baseY - 135f)
            quadTo(cx, baseY - 115f, cx - 35f, baseY - 135f)
            quadTo(cx - 65f, baseY - 115f, cx - 95f, baseY - 135f)
            close()
        }
        canvas.drawPath(path, frostingPaint)

        val candlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5B4BDB") }
        canvas.drawRoundRect(RectF(cx - 10f, baseY - 220f, cx + 10f, baseY - 165f), 5f, 5f, candlePaint)

        val flamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9F1C") }
        val flamePath = Path().apply {
            moveTo(cx, baseY - 255f)
            quadTo(cx + 20f, baseY - 230f, cx, baseY - 220f)
            quadTo(cx - 20f, baseY - 230f, cx, baseY - 255f)
            close()
        }
        canvas.drawPath(flamePath, flamePaint)
    }

    private fun defaultWishForCategory(category: String): String {
        return when (category.lowercase(Locale.getDefault())) {
            "birthday" -> "Wishing you a joyful Birthday filled with love, laughter, and sweet memories!"
            "anniversary" -> "Happy Anniversary! Wishing you many more wonderful years together."
            "wedding" -> "Congratulations on your Wedding! Wishing you a lifetime of love and happiness."
            "graduation" -> "Congratulations on your Graduation! Wishing you bright success ahead."
            else -> "Sending warm wishes on your special occasion! May your day be truly memorable."
        }
    }
}
