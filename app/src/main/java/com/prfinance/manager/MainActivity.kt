
package com.prfinance.manager

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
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
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    private var backgroundTimeMillis = 0L
    private var notificationPermissionRequested = false
    private var financeAppFirstFrameShown = false
    private var androidBottomInsetDp = 0

    companion object {
        private const val FILE_PICKER_REQUEST = 1001
        private const val NOTIFICATION_PERMISSION_REQUEST = 2001
        private const val BACKUP_CREATE_REQUEST = 1002
        private var pendingBackupContent: String? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Draw edge-to-edge, but keep the WebView content inside the system-bar
        // safe area so Android's real time, battery and network indicators remain visible.
        val launchSurface = Color.WHITE
        window.setBackgroundDrawable(ColorDrawable(launchSurface))
        window.decorView.setBackgroundColor(launchSurface)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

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

                    if (::webView.isInitialized) {
                        refreshAndRevealExistingWebView()
                    } else {
                        openFinanceApp()
                    }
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

        // Never leave a stale WebView frame visible behind the biometric prompt.
        if (::webView.isInitialized) {
            webView.visibility = View.INVISIBLE
        }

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

    private fun refreshAndRevealExistingWebView() {
        if (!::webView.isInitialized || isFinishing || isDestroyed) return

        // Keep the existing WebView hidden while its resumed dashboard is
        // normalized and freshly rendered. Do not trust readiness flags left
        // over from the previous foreground session.
        webView.alpha = 0f
        webView.visibility = View.VISIBLE
        webView.evaluateJavascript(
            """
            (function() {
                var attempts = 0;
                var stableFrames = 0;
                var maxAttempts = 240;

                function closeDrawer() {
                    if (typeof window.toggleFinUniQDrawer === 'function') {
                        window.toggleFinUniQDrawer(false);
                        return;
                    }

                    var drawer = document.getElementById('fuq-navigation-drawer');
                    var backdrop = document.getElementById('fuq-navigation-backdrop');
                    var trigger = document.getElementById('fuq-hamburger-button');

                    if (drawer) {
                        drawer.classList.remove('is-open');
                        drawer.setAttribute('aria-hidden', 'true');
                    }
                    if (backdrop) {
                        backdrop.classList.remove('is-open');
                        backdrop.setAttribute('aria-hidden', 'true');
                    }
                    if (trigger) {
                        trigger.classList.remove('is-active');
                        trigger.setAttribute('aria-expanded', 'false');
                    }
                    if (document.body) {
                        document.body.classList.remove('fuq-drawer-open');
                    }
                }

                function dashboardIsReady() {
                    return document.documentElement.classList.contains('fuq-dashboard-render-ready') &&
                        window.__fuqDashboardRenderCompleted === true &&
                        window.__fuqBootScriptsPending === false &&
                        window.__fuqDashboardRenderInProgress !== true;
                }

                // Reset any drawer state that may have been left open when
                // Android sent the app to the background for authentication.
                closeDrawer();

                // The previous session's ready flag is stale after background
                // activity. Invalidate it and run a fresh synchronous dashboard
                // render before allowing any frame to become visible.
                document.documentElement.classList.remove('fuq-dashboard-render-ready');
                window.__fuqDashboardRenderCompleted = false;

                try {
                    if (typeof window.render !== 'function') {
                        throw new Error('Dashboard renderer is unavailable');
                    }
                    window.render();
                } catch (error) {
                    console.error('Fin UniQ dashboard resume render failed:', error);
                }

                function revealWhenStable() {
                    if (dashboardIsReady()) {
                        stableFrames += 1;
                        if (stableFrames >= 3) {
                            closeDrawer();
                            if (window.Android &&
                                typeof window.Android.onResumeRenderReady === 'function') {
                                window.Android.onResumeRenderReady();
                            }
                            return;
                        }
                        requestAnimationFrame(revealWhenStable);
                        return;
                    }

                    stableFrames = 0;
                    attempts += 1;
                    if (attempts < maxAttempts) {
                        window.setTimeout(revealWhenStable, 50);
                    } else {
                        console.error(
                            'Fin UniQ dashboard did not become ready after biometric unlock; keeping the incomplete frame hidden.'
                        );
                    }
                }

                revealWhenStable();
            })();
            """.trimIndent(),
            null
        )
    }

    private fun openFinanceApp() {

        if (::webView.isInitialized) {
            refreshAndRevealExistingWebView()
            return
        }

        webView = WebView(this)
        // No native splash or loading-cover view is created.
        webView.setBackgroundColor(Color.WHITE)
        webView.visibility = View.INVISIBLE

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        // Local assets need file access; prevent local files from reaching other origins.
        webView.settings.allowFileAccess = true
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

    private var dashboardReadyPollAttempts = 0

    private fun waitForDashboardReadyThenReveal() {
        if (isFinishing || isDestroyed || financeAppFirstFrameShown || !::webView.isInitialized) return

        // onPageFinished means HTML parsing ended; it does NOT mean the app's
        // final data-driven dashboard render and chart gate have completed.
        // Keep the WebView itself invisible until the HTML explicitly confirms
        // the final render and boot scripts are complete.
        webView.evaluateJavascript(
            "(function(){return document.documentElement.classList.contains('fuq-dashboard-render-ready') && window.__fuqDashboardRenderCompleted === true && window.__fuqBootScriptsPending === false;})()"
        ) { result ->
            if (isFinishing || isDestroyed || financeAppFirstFrameShown) return@evaluateJavascript

            if (result == "true") {
                webView.postVisualStateCallback(
                    SystemClock.uptimeMillis(),
                    object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) {
                            if (isFinishing || isDestroyed || financeAppFirstFrameShown) return
                            financeAppFirstFrameShown = true
                            webView.evaluateJavascript(
                                "document.documentElement.style.setProperty('--fuq-android-bottom-inset', '${androidBottomInsetDp}px')",
                                null
                            )
                            webView.visibility = View.VISIBLE
                            requestNotificationPermissionIfNeeded()
                        }
                    }
                )
            } else if (dashboardReadyPollAttempts++ < 160) {
                webView.postDelayed({ waitForDashboardReadyThenReveal() }, 50L)
            } else {
                android.util.Log.e(
                    "FinUniQWebView",
                    "Dashboard boot did not report ready; keeping incomplete UI hidden."
                )
            }
        }
    }

    override fun onPageFinished(
        view: WebView?,
        url: String?
    ) {
        super.onPageFinished(view, url)

        if (
            !financeAppFirstFrameShown &&
            url == "file:///android_asset/index.html" &&
            view === webView
        ) {
            dashboardReadyPollAttempts = 0
            waitForDashboardReadyThenReveal()
        }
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

            override fun onConsoleMessage(
                consoleMessage: ConsoleMessage
            ): Boolean {
                // Keep WebView diagnostics in Logcat. Showing every JavaScript
                // warning/error as a Toast causes repeated overlays during startup.
                val message =
                    "${consoleMessage.message()} (Line ${consoleMessage.lineNumber()})"

                if (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    android.util.Log.e("FinUniQWebView", message)
                } else {
                    android.util.Log.d("FinUniQWebView", message)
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

        PaymentNotificationReceiver.createChannel(this)

        // A padded native root handles Android 15/16 enforced edge-to-edge insets.
        // This prevents the HTML header and fixed bottom controls from drawing
        // underneath the status and navigation bars.
        val appRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
                val systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout()
                )
                // Let the WebView extend to the physical bottom edge. The HTML
                // navigation uses this inset for safe button placement.
                androidBottomInsetDp = (systemBars.bottom / resources.displayMetrics.density).toInt()
                view.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
                if (::webView.isInitialized) {
                    webView.evaluateJavascript(
                        "document.documentElement.style.setProperty('--fuq-android-bottom-inset', '${androidBottomInsetDp}px')",
                        null
                    )
                }
                insets
            }
            addView(
                webView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        setContentView(appRoot)
        ViewCompat.requestApplyInsets(appRoot)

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
    fun onResumeRenderReady() {
        runOnUiThread {
            if (!::webView.isInitialized || isFinishing || isDestroyed) return@runOnUiThread
            webView.postVisualStateCallback(
                SystemClock.uptimeMillis(),
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        if (!isFinishing && !isDestroyed && ::webView.isInitialized) {
                            webView.alpha = 1f
                        }
                    }
                }
            )
        }
    }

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
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.removeAllViews()
            webView.destroy()
        }

        super.onDestroy()
    }
}
