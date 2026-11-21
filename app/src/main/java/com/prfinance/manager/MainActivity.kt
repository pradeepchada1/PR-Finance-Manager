
package com.prfinance.manager

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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
    private var lastDashboardBackPressTime = 0L
    private var isPickingFile = false

    private var hasAuthenticated = false
    private var isAuthenticating = false
    private var needsReauthentication = false
    private var notificationPermissionRequested = false

    companion object {
        private const val FILE_PICKER_REQUEST = 1001
        private const val NOTIFICATION_PERMISSION_REQUEST = 2001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    onBackPressedDispatcher.addCallback(
        this,
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {

    Toast.makeText(
        this@MainActivity,
        "One Fin Back Handler Activated",
        Toast.LENGTH_SHORT
    ).show()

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
!isAuthenticating &&
!isPickingFile &&
!isFinishing
        ) {
            needsReauthentication = false
            authenticateUser()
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
            .setTitle("One Fin Secure")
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

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true

        webView.webViewClient = object : WebViewClient() {

            override fun onPageFinished(
                view: WebView?,
                url: String?
            ) {
                super.onPageFinished(view, url)

                requestNotificationPermissionIfNeeded()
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

                val intent = Intent(
                    Intent.ACTION_OPEN_DOCUMENT
                ).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }

                try {

                    startActivityForResult(
                        intent,
                        FILE_PICKER_REQUEST
                    )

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

            // Display JavaScript errors for troubleshooting.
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
            "OneFinNotifications"
        )

        PaymentNotificationReceiver.createChannel(this)

        setContentView(webView)

        webView.loadUrl(
            "file:///android_asset/index.html"
        )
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
        fun cancelNotification(id: Int) {

            val intent = Intent(
                this@MainActivity,
                PaymentNotificationReceiver::class.java
            )

            val pendingIntent = PendingIntent.getBroadcast(
                this@MainActivity,
                id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

            val alarmManager = getSystemService(
                Context.ALARM_SERVICE
            ) as AlarmManager

            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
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
    }

    inner class DownloadBridge {

        @JavascriptInterface
        fun saveBackup(content: String) {

            try {

                val values = ContentValues().apply {

                    put(
                        MediaStore.Downloads.DISPLAY_NAME,
                        "PR-Finance-Manager-Backup.json"
                    )

                    put(
                        MediaStore.Downloads.MIME_TYPE,
                        "application/json"
                    )

                    put(
                        MediaStore.Downloads.IS_PENDING,
                        1
                    )
                }

                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw Exception(
                    "Could not create backup"
                )

                contentResolver.openOutputStream(uri)?.use {
                    it.write(
                        content.toByteArray(Charsets.UTF_8)
                    )
                } ?: throw Exception(
                    "Could not write backup"
                )

                values.clear()

                values.put(
                    MediaStore.Downloads.IS_PENDING,
                    0
                )

                contentResolver.update(
                    uri,
                    values,
                    null,
                    null
                )

                runOnUiThread {

                    Toast.makeText(
                        this@MainActivity,
                        "Backup saved in Downloads",
                        Toast.LENGTH_LONG
                    ).show()
                }

            } catch (e: Exception) {

                runOnUiThread {

                    Toast.makeText(
                        this@MainActivity,
                        "Backup failed: ${e.message}",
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

        if (requestCode == FILE_PICKER_REQUEST) {

    val selectedUri =
        if (resultCode == Activity.RESULT_OK) {
            data?.data
        } else {
            null
        }

    isPickingFile = false

    fileCallback?.onReceiveValue(
        if (selectedUri != null) {
            arrayOf(selectedUri)
        } else {
            null
        }
    )

    fileCallback = null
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

            let history = [];

            try {
                history = JSON.parse(
                    sessionStorage.getItem('oneFinPageHistory') || '[]'
                );

                if (!Array.isArray(history)) history = [];
            } catch(e) {
                history = [];
            }

            while (history.length > 0) {
                const previousPage = history.pop();
                const page = document.getElementById(previousPage);

                if (page && page.classList.contains('page')) {
                    sessionStorage.setItem(
                        'oneFinPageHistory',
                        JSON.stringify(history)
                    );

                    showPage(previousPage, null, true);
                    return 'navigated';
                }
            }

            sessionStorage.setItem(
                'oneFinPageHistory',
                JSON.stringify([])
            );

            if (currentPage !== 'dashboard') {
                showPage('dashboard', null, true);
                return 'returned_dashboard';
            }

            return 'at_dashboard';
        })();
    """.trimIndent()

    webView.evaluateJavascript(script) { result ->

        if (
            result == "\"navigated\"" ||
            result == "\"returned_dashboard\""
        ) {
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
                    "Press Back again to exit One Fin",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
    override fun onDestroy() {

        fileCallback?.onReceiveValue(null)
        fileCallback = null

        super.onDestroy()
    }
}
