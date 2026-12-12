package com.example.ui.tutorial

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class TutorialPdfExportResult(
    val file: File,
    val shareUri: Uri,
    val savedToDownloads: Boolean
)

object TutorialPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 44f

    suspend fun exportTutorialDeckPdf(
        context: Context,
        language: TutorialLanguage
    ): Result<TutorialPdfExportResult> = withContext(Dispatchers.IO) {
        val document = PdfDocument()
        try {
            val slides = TutorialDeckContent.slides
            slides.forEachIndexed { index, slide ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
                val page = document.startPage(pageInfo)
                drawSlidePage(
                    context = context,
                    canvas = page.canvas,
                    slide = slide,
                    slideNumber = index + 1,
                    totalSlides = slides.size,
                    language = language
                )
                document.finishPage(page)
            }

            val langCode = when (language) {
                TutorialLanguage.ENGLISH -> "en"
                TutorialLanguage.HINDI -> "hi"
                TutorialLanguage.MARATHI -> "mr"
            }
            val fileName = "YaadRakho_Guide_${langCode}.pdf"
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val cacheFile = File(pdfDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                document.writeTo(out)
            }

            val savedToDownloads = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToMediaStoreDownloads(context, cacheFile, fileName)
            } else {
                false
            }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )

            Result.success(
                TutorialPdfExportResult(
                    file = cacheFile,
                    shareUri = shareUri,
                    savedToDownloads = savedToDownloads
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            document.close()
        }
    }

    private fun saveToMediaStoreDownloads(
        context: Context,
        sourceFile: File,
        displayName: String
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false

            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: return@runCatching false

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }

    private fun drawSlidePage(
        context: Context,
        canvas: Canvas,
        slide: TutorialSlide,
        slideNumber: Int,
        totalSlides: Int,
        language: TutorialLanguage
    ) {
        val (accentColor, accentBgColor) = when (slide.accent) {
            TutorialAccent.GREEN -> Color.parseColor("#14532D") to Color.parseColor("#E8F5E9")
            TutorialAccent.BLUE -> Color.parseColor("#0D47A1") to Color.parseColor("#E3F2FD")
            TutorialAccent.SLATE -> Color.parseColor("#263238") to Color.parseColor("#ECEFF1")
        }
        val warmBg = Color.parseColor("#FAF7F0")
        val darkCharcoal = Color.parseColor("#1A1A1A")
        val crispBorder = Color.parseColor("#3F3B36")

        // Warm off-white background
        val bgPaint = Paint().apply { color = warmBg }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)

        // Header brand & page number
        var cursorY = 44f
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkCharcoal
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Yaad Rakho • Guide", MARGIN_X, cursorY + 18f, brandPaint)

        val pageNumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Slide $slideNumber of $totalSlides", PAGE_WIDTH - MARGIN_X, cursorY + 18f, pageNumPaint)
        cursorY += 38f

        // Step pill
        val stepText = slide.stepLabelFor(language)
        val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val pillWidth = pillTextPaint.measureText(stepText) + 28f
        val pillRect = RectF(MARGIN_X, cursorY, MARGIN_X + pillWidth, cursorY + 32f)
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentBgColor }
        canvas.drawRoundRect(pillRect, 12f, 12f, pillFill)
        canvas.drawText(stepText, MARGIN_X + 14f, cursorY + 21f, pillTextPaint)
        cursorY += 50f

        // Illustration image
        val drawableRes = when (slide.id) {
            "save_item" -> R.drawable.img_slide_save
            "find_item" -> R.drawable.img_slide_find
            "all_items" -> R.drawable.img_slide_browse
            else -> R.drawable.img_empty_items
        }
        val contentWidth = PAGE_WIDTH - (MARGIN_X * 2)
        val imgHeight = 250f
        val imgRect = RectF(MARGIN_X, cursorY, MARGIN_X + contentWidth, cursorY + imgHeight)
        val bitmap = BitmapFactory.decodeResource(context.resources, drawableRes)
        if (bitmap != null) {
            try {
                canvas.drawBitmap(bitmap, null, imgRect, Paint(Paint.FILTER_BITMAP_FLAG))
            } finally {
                bitmap.recycle()
            }
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = crispBorder
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(imgRect, 16f, 16f, borderPaint)
        cursorY += imgHeight + 28f

        // Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkCharcoal
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        cursorY = drawWrappedText(canvas, slide.titleFor(language), titlePaint, MARGIN_X, cursorY, contentWidth.toInt())
        cursorY += 18f

        // Body
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkCharcoal
            textSize = 18f
        }
        cursorY = drawWrappedText(canvas, slide.bodyFor(language), bodyPaint, MARGIN_X, cursorY, contentWidth.toInt())
        cursorY += 22f

        // Example tip box
        val tipPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tipLayout = StaticLayout.Builder
            .obtain(slide.exampleTipFor(language), 0, slide.exampleTipFor(language).length, tipPaint, (contentWidth - 28f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.15f)
            .build()
        val boxHeight = tipLayout.height + 28f
        val tipRect = RectF(MARGIN_X, cursorY, MARGIN_X + contentWidth, cursorY + boxHeight)
        canvas.drawRoundRect(tipRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentBgColor })
        canvas.drawRoundRect(
            tipRect,
            14f,
            14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
        )
        canvas.save()
        canvas.translate(MARGIN_X + 14f, cursorY + 14f)
        tipLayout.draw(canvas)
        canvas.restore()

        // Spotlight action callout if present
        val spotlight = slide.spotlightLabelFor(language)
        if (spotlight.isNotBlank()) {
            val footerY = PAGE_HEIGHT - 68f
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkCharcoal
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(spotlight, MARGIN_X, footerY, footerPaint)
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        widthPx: Int
    ): Float {
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.2f)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }
}
