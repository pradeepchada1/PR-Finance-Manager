
package com.prfinance.manager

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {

    private lateinit var webView: WebView
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var cameraOutputUri: Uri? = null
    private var lastDashboardBackPressTime = 0L
    private var isPickingFile = false

    private var hasAuthenticated = false
    private var isAuthenticating = false
    private var needsReauthentication = false
    private var backgroundTimeMillis = 0L
    private var notificationPermissionRequested = false
    private var billScannerBridge: BillScannerBridge? = null
    private var pendingSharedText: String? = null

    companion object {
        private const val FILE_PICKER_REQUEST = 1001
        private const val CAMERA_CAPTURE_REQUEST = 1003
        private const val NOTIFICATION_PERMISSION_REQUEST = 2001
        private const val BACKUP_CREATE_REQUEST = 1002
        private var pendingBackupContent: String? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingSharedText = extractSharedText(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleAppBackPress()
                }
            }
        )

        setupBiometricPrompt()
        authenticateUser()
    }

    override fun onStart() {
        super.onStart()

        if (
            hasAuthenticated &&
            needsReauthentication &&
            backgroundTimeMillis > 0L &&
            !isAuthenticating &&
            !isPickingFile &&
            !isFinishing
        ) {
            val elapsed =
                SystemClock.elapsedRealtime() - backgroundTimeMillis

            backgroundTimeMillis = 0L
            needsReauthentication = false

            if (elapsed >= 30_000L) {
                authenticateUser()
            }
        }
    }

    override fun onStop() {
        super.onStop()

        if (
            hasAuthenticated &&
            !isAuthenticating &&
            !isPickingFile &&
            !isFinishing
        ) {
            backgroundTimeMillis = SystemClock.elapsedRealtime()
            needsReauthentication = true
        }
    }

    private fun setupBiometricPrompt() {

        val executor = ContextCompat.getMainExecutor(this)

        biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {

                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    super.onAuthenticationSucceeded(result)

                    isAuthenticating = false
                    hasAuthenticated = true
                    needsReauthentication = false

                    openFinanceApp()
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    super.onAuthenticationError(errorCode, errString)

                    isAuthenticating = false

                    Toast.makeText(
                        this@MainActivity,
                        "Authentication required: $errString",
                        Toast.LENGTH_LONG
                    ).show()

                    finish()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()

                    Toast.makeText(
                        this@MainActivity,
                        "Biometric not recognized. Try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Fin UniQ")
            .setSubtitle(
                "Verify your identity to access your finances"
            )
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
    }

    private fun authenticateUser() {

        if (isAuthenticating) return

        val authenticators =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val result = BiometricManager.from(this)
            .canAuthenticate(authenticators)

        if (result == BiometricManager.BIOMETRIC_SUCCESS) {

            isAuthenticating = true
            biometricPrompt.authenticate(promptInfo)

        } else {

            Toast.makeText(
                this,
                "Set up a screen lock or biometric security on your phone first.",
                Toast.LENGTH_LONG
            ).show()

            finish()
        }
    }

    private fun openFinanceApp() {

        if (::webView.isInitialized) {
            return
        }

        webView = WebView(this)
        // Keep the launch transition on the app's lavender surface until local HTML is ready.
        webView.setBackgroundColor(Color.rgb(243, 239, 251))
        webView.visibility = View.INVISIBLE

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        // Local assets need file access; prevent local files from reaching other origins.
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true
        webView.settings.allowFileAccessFromFileURLs = false
        webView.settings.allowUniversalAccessFromFileURLs = false
        webView.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.setSupportMultipleWindows(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.settings.safeBrowsingEnabled = true
        }

        webView.webViewClient = object : WebViewClient() {

    private fun openExternalLink(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()

        if (scheme == "http" ||
            scheme == "https" ||
            scheme == "mailto") {

            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, uri)
                )
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Unable to open link",
                    Toast.LENGTH_SHORT
                ).show()
            }

            return true
        }

        return false
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
    ): Boolean {
        val uri = request?.url ?: return false
        return openExternalLink(uri)
    }

    @Suppress("DEPRECATION")
    override fun shouldOverrideUrlLoading(
        view: WebView?,
        url: String?
    ): Boolean {
        val uri = url?.let { Uri.parse(it) } ?: return false
        return openExternalLink(uri)
    }

    override fun onPageFinished(
        view: WebView?,
        url: String?
    ) {
        super.onPageFinished(view, url)
        webView.visibility = View.VISIBLE
        requestNotificationPermissionIfNeeded()
        injectBillScanner()
        deliverPendingSharedText()
    }
        }

        webView.webChromeClient = object : WebChromeClient() {

            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: WebChromeClient.FileChooserParams?
            ): Boolean {

                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                isPickingFile = true

                try {
                    if (params?.isCaptureEnabled == true) {
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, "FinUniQ-Bill-${System.currentTimeMillis()}.jpg")
                            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FinUniQ")
                            }
                        }
                        cameraOutputUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("Could not prepare camera photo")
                        val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                            putExtra(MediaStore.EXTRA_OUTPUT, cameraOutputUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        }
                        if (cameraIntent.resolveActivity(packageManager) == null) throw IllegalStateException("No camera app is available")
                        startActivityForResult(cameraIntent, CAMERA_CAPTURE_REQUEST)
                    } else {
                        val intent = params?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        startActivityForResult(intent, FILE_PICKER_REQUEST)
                    }
                } catch (e: Exception) {

                    fileCallback?.onReceiveValue(null)
                    fileCallback = null
                    isPickingFile = false

                    Toast.makeText(
                        this@MainActivity,
                        "Unable to open file picker",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                return true
            }

            override fun onConsoleMessage(
                consoleMessage: ConsoleMessage
            ): Boolean {

                val error =
                    "${consoleMessage.message()} (Line ${consoleMessage.lineNumber()})"

                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        error,
                        Toast.LENGTH_LONG
                    ).show()
                }

                return true
            }
        }

        webView.addJavascriptInterface(
            DownloadBridge(),
            "Android"
        )

        webView.addJavascriptInterface(
            PaymentBridge(),
            "FinUniQNotifications"
        )

        billScannerBridge = BillScannerBridge(this, webView)
        webView.addJavascriptInterface(
            billScannerBridge!!,
            "FinUniQBillScannerNative"
        )

        PaymentNotificationReceiver.createChannel(this)

        setContentView(webView)

        webView.loadUrl(
            "file:///android_asset/index.html"
        )
    }

    private fun extractSharedText(source: Intent?): String? {
        if (source?.action != Intent.ACTION_SEND || source.type != "text/plain") return null
        return source.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingSharedText = extractSharedText(intent)
        deliverPendingSharedText()
    }

    private fun deliverPendingSharedText() {
        val sharedText = pendingSharedText ?: return
        if (!::webView.isInitialized || webView.url == null) return
        val quoted = org.json.JSONObject.quote(sharedText)
        webView.evaluateJavascript(
            "if(window.FinUniQReceiveSharedText){window.FinUniQReceiveSharedText($quoted);true}else{false}"
        ) { result ->
            if (result == "true") pendingSharedText = null
        }
    }

    private fun injectBillScanner() {
        try {
            val script = assets.open("bill-scanner.js").bufferedReader().use { it.readText() }
            webView.evaluateJavascript(script, null)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Bill scanner could not be loaded: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {

        if (Build.VERSION.SDK_INT >= 33) {

            if (
                checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED &&
                !notificationPermissionRequested
            ) {

                notificationPermissionRequested = true

                requestPermissions(
                    arrayOf(
                        Manifest.permission.POST_NOTIFICATIONS
                    ),
                    NOTIFICATION_PERMISSION_REQUEST
                )
            }
        }
    }

    inner class PaymentBridge {

        @JavascriptInterface
        fun scheduleBirthdayReminder(id: Int, name: String, dob: String) {
            PaymentNotificationReceiver.scheduleBirthdayReminder(
                this@MainActivity,
                id,
                name,
                dob
            )
        }

        @JavascriptInterface
        fun cancelBirthdayReminder(id: Int) {
            PaymentNotificationReceiver.cancelBirthdayReminder(
                this@MainActivity,
                id
            )
        }

        @JavascriptInterface
        fun scheduleNotification(
            id: Int,
            title: String,
            message: String,
            triggerAtMillis: Long
        ) {
            if (triggerAtMillis <= System.currentTimeMillis()) {
                return
            }

            PaymentNotificationReceiver.schedule(
                this@MainActivity,
                id,
                title,
                message,
                triggerAtMillis
            )
        }

        @JavascriptInterface
fun scheduleLoanEmi(
    id: Int,
    title: String,
    message: String,
    triggerAtMillis: Long,
    loanId: String,
    loanName: String,
    amount: Double,
    dueDate: String,
    originalDueDay: Int
) {
    if (triggerAtMillis <= System.currentTimeMillis()) {
        return
    }

    PaymentNotificationReceiver.scheduleLoanEmi(
        this@MainActivity,
        id,
        title,
        message,
        triggerAtMillis,
        loanId,
        loanName,
        amount,
        dueDate,
        originalDueDay
    )
}

        @JavascriptInterface
fun cancelLoanEmi(id: Int) {
    PaymentNotificationReceiver.cancelLoanEmi(
        this@MainActivity,
        id
    )
}

@JavascriptInterface
fun scheduleLoanAdvanceReminder(
    id: Int,
    title: String,
    message: String,
    triggerAtMillis: Long
) {
    PaymentNotificationReceiver.scheduleLoanAdvanceReminder(
        this@MainActivity,
        id,
        title,
        message,
        triggerAtMillis
    )
}

@JavascriptInterface
fun cancelLoanAdvanceReminder(id: Int) {
    PaymentNotificationReceiver.cancelLoanAdvanceReminder(
        this@MainActivity,
        id
    )
}


@JavascriptInterface
fun cancelNotification(id: Int) {
    PaymentNotificationReceiver.cancelNotification(
        this@MainActivity,
        id
    )
}

        @JavascriptInterface
        fun scheduleMonthlyNotification(
            id: Int,
            title: String,
            message: String,
            triggerAtMillis: Long,
            offsetDays: Int,
            originalDueDay: Int
        ) {
            if (triggerAtMillis <= System.currentTimeMillis()) {
                return
            }

            PaymentNotificationReceiver.scheduleMonthly(
                this@MainActivity,
                id,
                title,
                message,
                triggerAtMillis,
                offsetDays,
                originalDueDay
            )
        }

        @JavascriptInterface
        fun cancelMonthlyNotification(id: Int) {

            PaymentNotificationReceiver.cancelMonthly(
                this@MainActivity,
                id
            )
        }

        @JavascriptInterface
        fun getPendingLoanEmis(): String {
            return PaymentNotificationReceiver.getPendingLoanEmis(
                this@MainActivity
            )
        }

        @JavascriptInterface
        fun acknowledgeLoanEmi(eventId: String) {
            PaymentNotificationReceiver.acknowledgeLoanEmi(
                this@MainActivity,
                eventId
            )
        }
        
@JavascriptInterface
fun scheduleBillAutoPayment(
    id: Int,
    billId: String,
    billName: String,
    amount: Double,
    dueDate: String,
    triggerAtMillis: Long
) {
    PaymentNotificationReceiver.scheduleBillAutoPayment(
        this@MainActivity,
        id,
        billId,
        billName,
        amount,
        dueDate,
        triggerAtMillis
    )
}

@JavascriptInterface
fun cancelBillAutoPayment(id: Int) {
    PaymentNotificationReceiver.cancelBillAutoPayment(
        this@MainActivity,
        id
    )
}

@JavascriptInterface
fun getPendingBillAutoPayments(): String {
    return PaymentNotificationReceiver.getPendingBillAutoPayments(
        this@MainActivity
    )
}

@JavascriptInterface
fun acknowledgeBillAutoPayment(eventId: String) {
    PaymentNotificationReceiver.acknowledgeBillAutoPayment(
        this@MainActivity,
        eventId
    )
}
    }

    
inner class DownloadBridge {

    @JavascriptInterface
    fun saveBackup(content: String) {

        runOnUiThread {

            try {
                pendingBackupContent = content
                isPickingFile = true

                val intent = Intent(
                    Intent.ACTION_CREATE_DOCUMENT
                ).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(
                        Intent.EXTRA_TITLE,
                        "Fin-UniQ-Backup.json"
                    )
                }

                startActivityForResult(
                    intent,
                    BACKUP_CREATE_REQUEST
                )

            } catch (e: Exception) {

                pendingBackupContent = null
                isPickingFile = false

                Toast.makeText(
                    this@MainActivity,
                    "Unable to create backup: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

@Deprecated("Deprecated in Android API")
override fun onActivityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?
) {
    super.onActivityResult(
        requestCode,
        resultCode,
        data
    )

    if (requestCode == CAMERA_CAPTURE_REQUEST) {
        val captured = if (resultCode == Activity.RESULT_OK) cameraOutputUri?.let { arrayOf(it) } else null
        if (captured == null) cameraOutputUri?.let { runCatching { contentResolver.delete(it, null, null) } }
        isPickingFile = false
        fileCallback?.onReceiveValue(captured)
        fileCallback = null
        cameraOutputUri = null
    }

    if (requestCode == FILE_PICKER_REQUEST) {
        val selectedUris = if (resultCode == Activity.RESULT_OK) {
            val clip = data?.clipData
            if (clip != null) Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
            else data?.data?.let { arrayOf(it) }
        } else null
        isPickingFile = false
        fileCallback?.onReceiveValue(selectedUris)
        fileCallback = null
    }

    if (requestCode == BACKUP_CREATE_REQUEST) {

        val selectedUri =
            if (resultCode == Activity.RESULT_OK) {
                data?.data
            } else {
                null
            }

        try {
            if (selectedUri != null) {

                val content = pendingBackupContent
                    ?: throw Exception("Backup data unavailable")

                contentResolver.openOutputStream(selectedUri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                } ?: throw Exception("Could not write backup")

                Toast.makeText(
                    this@MainActivity,
                    "Fin UniQ backup saved successfully",
                    Toast.LENGTH_LONG
                ).show()

            } else {
                Toast.makeText(
                    this@MainActivity,
                    "Backup cancelled",
                    Toast.LENGTH_SHORT
                ).show()
            }

        } catch (e: Exception) {

            Toast.makeText(
                this@MainActivity,
                "Backup failed: ${e.message}",
                Toast.LENGTH_LONG
            ).show()

        } finally {
            pendingBackupContent = null
            isPickingFile = false
        }
    }
}
    
private fun handleAppBackPress() {

    if (!::webView.isInitialized) {
        finish()
        return
    }

    val script = """
        (function() {

            const currentPage =
                document.querySelector('.page.active')?.id || 'dashboard';

            if (currentPage !== 'dashboard') {

                const parents = window.FinUniQPageParents || {};

                const parentPage = parents[currentPage] || 'dashboard';

                if (!document.getElementById(parentPage)) {
                    return 'error';
                }

                showPage(parentPage, null, true);

                return 'returned_previous_page';
            }

            return 'at_dashboard';

        })();
    """.trimIndent()

    webView.evaluateJavascript(script) { result ->

        if (result == "\"returned_previous_page\"") {

            lastDashboardBackPressTime = 0L

        } else if (result == "\"at_dashboard\"") {

            val currentTime = System.currentTimeMillis()

            if (
                lastDashboardBackPressTime != 0L &&
                currentTime - lastDashboardBackPressTime < 2000L
            ) {
                finish()
            } else {
                lastDashboardBackPressTime = currentTime

                Toast.makeText(
                    this,
                    "Press Back again to exit Fin UniQ",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

    override fun onDestroy() {

        fileCallback?.onReceiveValue(null)
        fileCallback = null

        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("Android")
            webView.removeJavascriptInterface("FinUniQNotifications")
            webView.removeJavascriptInterface("FinUniQBillScannerNative")
            billScannerBridge?.shutdown()
            billScannerBridge = null
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.removeAllViews()
            webView.destroy()
        }

        super.onDestroy()
    }
}
