package com.prfinance.manager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.Executors

/** Local-only OCR bridge. Images and PDF pages are processed on this device. */
class BillScannerBridge(context: Context, webView: WebView) {
    private val appContext = context.applicationContext
    private val webViewRef = WeakReference(webView)
    private val executor = Executors.newSingleThreadExecutor()
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @JavascriptInterface
    fun recognizeImage(base64: String, requestId: String) {
        executor.execute {
            var bitmap: Bitmap? = null
            try {
                val bytes = decodePayload(base64, 18_000_000)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw IllegalArgumentException("Image file could not be decoded")
                }
                val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
                var sampleSize = 1
                while (maxDimension / sampleSize > 2600) sampleSize *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    ?: throw IllegalArgumentException("Image file could not be decoded")
                val oriented = applyExifOrientation(bytes, bitmap!!)
                if (oriented !== bitmap) {
                    bitmap?.recycle()
                    bitmap = oriented
                }
                val text = recognizeBest(bitmap!!)
                if (text.isBlank()) {
                    throw IllegalArgumentException("No text was detected. Retake the photo in good light and keep the full receipt in focus.")
                }
                deliver(requestId, text, null)
            } catch (e: OutOfMemoryError) {
                deliver(requestId, "", "This image is too large to process. Choose a smaller image or take a new photo.")
            } catch (e: Exception) {
                deliver(requestId, "", e.message ?: "Image OCR failed")
            } finally {
                bitmap?.recycle()
            }
        }
    }

    /** Try the untouched image first, then contrast-enhanced and rotated variants when OCR is weak. */
    private fun recognizeBest(source: Bitmap): String {
        var bestText = Tasks.await(recognizer.process(InputImage.fromBitmap(source, 0))).text
        var bestScore = scoreOcrText(bestText)
        if (bestScore >= 90 && bestText.length >= 45) return bestText

        var enhanced: Bitmap? = null
        try {
            val enhancedBitmap = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            enhanced = enhancedBitmap
            val canvas = Canvas(enhancedBitmap)
            val matrix = ColorMatrix().apply { setSaturation(0f) }
            val contrast = 1.28f
            val translate = -0.5f * 255f * (contrast - 1f)
            val contrastMatrix = ColorMatrix(floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            ))
            matrix.postConcat(contrastMatrix)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(matrix)
            }
            canvas.drawBitmap(source, 0f, 0f, paint)
            val enhancedText = Tasks.await(recognizer.process(InputImage.fromBitmap(enhancedBitmap, 0))).text
            val enhancedScore = scoreOcrText(enhancedText)
            if (enhancedScore > bestScore) {
                bestText = enhancedText
                bestScore = enhancedScore
            }
        } finally {
            enhanced?.recycle()
        }

        // Rotation fallback is intentionally limited to weak reads to keep normal scans fast.
        if (bestScore < 65) {
            for (degrees in listOf(90f, 270f, 180f)) {
                var rotated: Bitmap? = null
                try {
                    val rotation = Matrix().apply { postRotate(degrees) }
                    rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, rotation, true)
                    val rotatedText = Tasks.await(recognizer.process(InputImage.fromBitmap(rotated, 0))).text
                    val rotatedScore = scoreOcrText(rotatedText)
                    if (rotatedScore > bestScore) {
                        bestText = rotatedText
                        bestScore = rotatedScore
                    }
                    if (bestScore >= 90 && bestText.length >= 45) break
                } finally {
                    rotated?.recycle()
                }
            }
        }
        return bestText
    }

    private fun scoreOcrText(value: String): Int {
        if (value.isBlank()) return 0
        val useful = value.count { it.isLetterOrDigit() }
        val lower = value.lowercase()
        val terms = listOf(
            "total", "amount", "invoice", "receipt", "paid", "payment",
            "date", "gst", "upi", "card", "transaction", "merchant"
        )
        val termScore = terms.count { lower.contains(it) } * 8
        val numericScore = if (Regex("\\d{2,}").containsMatchIn(value)) 10 else 0
        return useful.coerceAtMost(120) + termScore + numericScore
    }

    private fun applyExifOrientation(bytes: ByteArray, source: Bitmap): Bitmap {
        val orientation = try {
            androidx.exifinterface.media.ExifInterface(bytes.inputStream())
                .getAttributeInt(
                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                    androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                )
        } catch (_: Exception) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix()
        when (orientation) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            else -> return source
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    @JavascriptInterface
    fun recognizePdf(base64: String, requestId: String) {
        executor.execute {
            var temp: File? = null
            try {
                val bytes = decodePayload(base64, 60_000_000)
                temp = File.createTempFile("finuniq-bill-", ".pdf", appContext.cacheDir)
                temp.writeBytes(bytes)
                val output = StringBuilder()
                var totalPageCount = 0
                var pageLimit = 0
                val pageTexts = mutableListOf<Pair<Int, String>>()
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        totalPageCount = renderer.pageCount
                        pageLimit = minOf(renderer.pageCount, 50)
                        for (index in 0 until pageLimit) {
                            renderer.openPage(index).use { page ->
                                val scale = minOf(2.2f, 2200f / page.width.coerceAtLeast(1))
                                val bitmap = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                try {
                                    val matrix = Matrix().apply { postScale(scale, scale) }
                                    page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    val pageText = recognizeBest(bitmap)
                                    if (pageText.isNotBlank()) {
                                        pageTexts.add(index + 1 to pageText)
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
                val rankedPages: List<Pair<Int, String>> = pageTexts
                    .sortedByDescending { entry: Pair<Int, String> ->
                        val lower: String = entry.second.lowercase()
                        val keywords: List<String> = listOf(
                            "grand total", "amount payable", "net payable", "total amount",
                            "invoice", "receipt", "bill no", "gstin", "date", "paid"
                        )
                        val keywordScore: Int = keywords.fold(0) { score: Int, keyword: String ->
                            score + if (lower.contains(keyword)) 3 else 0
                        }
                        keywordScore + if (
                            lower.contains("₹") || lower.contains("inr") || lower.contains("rs.")
                        ) 2 else 0
                    }
                    .take(8)
                    .sortedBy { entry: Pair<Int, String> -> entry.first }
                rankedPages.forEach { (pageNumber, pageText) ->
                    output.append("\n--- Page ").append(pageNumber).append(" ---\n")
                        .append(pageText.take(18_000)).append('\n')
                }
                if (output.isEmpty()) throw IllegalArgumentException("No readable text found in the first $pageLimit PDF pages")
                val note = if (totalPageCount > pageLimit) "\n[Only the first $pageLimit pages were scanned. Split the PDF to scan later pages.]" else ""
                deliver(requestId, output.toString() + note, null)
            } catch (e: Exception) {
                deliver(requestId, "", e.message ?: "PDF scan failed")
            } finally {
                temp?.delete()
            }
        }
    }

    private fun decodePayload(value: String, maxBytes: Int): ByteArray {
        val payload = value.substringAfter(",", value)
        if (payload.length > maxBytes * 2) throw IllegalArgumentException("File is too large for local scanning")
        val bytes = Base64.decode(payload, Base64.DEFAULT)
        if (bytes.size > maxBytes) throw IllegalArgumentException("File exceeds the local scanning size limit")
        return bytes
    }

    private fun deliver(requestId: String, text: String, error: String?) {
        val id = JSONObject.quote(requestId)
        val body = JSONObject.quote(text)
        val err = if (error == null) "null" else JSONObject.quote(error)
        val js = "window.FinUniQBillScanner&&window.FinUniQBillScanner.onNativeText($id,$body,$err);"
        webViewRef.get()?.post { webViewRef.get()?.evaluateJavascript(js, null) }
    }

    fun shutdown() {
        executor.shutdown()
        recognizer.close()
    }
}
