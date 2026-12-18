package com.prfinance.manager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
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
            try {
                val bytes = decodePayload(base64, 18_000_000)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalArgumentException("Image file could not be decoded")
                try {
                    val text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text
                    deliver(requestId, text, null)
                } finally {
                    bitmap.recycle()
                }
            } catch (e: Exception) {
                deliver(requestId, "", e.message ?: "Image OCR failed")
            }
        }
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
                                    val pageText = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).text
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
