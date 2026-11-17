
package com.prfinance.manager

import android.os.Bundle
import android.os.Build
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.content.ContentValues
import android.provider.MediaStore
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import java.util.concurrent.Executor

class MainActivity : FragmentActivity() {

    private lateinit var webView: WebView
    private lateinit var biometricPrompt: BiometricPrompt

    private var needsAuthentication = true
    private var authenticationInProgress = false
    private var pageLoaded = false
    private var authenticated = false

    private val executor = Executor { command ->
        runOnUiThread(command)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        webView = WebView(this)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true

        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(DownloadBridge(), "Android")

        webView.visibility = View.INVISIBLE
        setContentView(webView)

        setupBiometric()
    }

    private fun setupBiometric() {

        biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {

                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    super.onAuthenticationSucceeded(result)

                    authenticationInProgress = false
                    authenticated = true
                    needsAuthentication = false

                    webView.visibility = View.VISIBLE

                    if (!pageLoaded) {
                        pageLoaded = true
                        webView.loadUrl("file:///android_asset/index.html")
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()

                    Toast.makeText(
                        this@MainActivity,
                        "Authentication not recognized. Try again.",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    super.onAuthenticationError(errorCode, errString)

                    authenticationInProgress = false

                    Toast.makeText(
                        this@MainActivity,
                        "Authentication required to open PR Finance Manager",
                        Toast.LENGTH_LONG
                    ).show()

                    finish()
                }
            }
        )
    }

    private fun authenticateUser() {

        if (authenticationInProgress) return

        val manager = BiometricManager.from(this)

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("PR Finance Manager")
            .setSubtitle("Authenticate to access your financial information")
            .setDescription("Use your fingerprint, supported face unlock or phone screen lock.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promptInfo.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            promptInfo.setDeviceCredentialAllowed(true)
        }

        val info = promptInfo.build()

        val availability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
        }

        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(
                this,
                "Please set up a supported biometric or phone screen lock in Android Settings.",
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }

        authenticationInProgress = true
        biometricPrompt.authenticate(info)
    }

    override fun onResume() {
        super.onResume()

        if (needsAuthentication && !authenticationInProgress) {
            authenticateUser()
        }
    }

    override fun onStop() {
        if (authenticated) {
            needsAuthentication = true
            webView.visibility = View.INVISIBLE
        }

        super.onStop()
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
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw Exception("Could not create backup")

                contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                } ?: throw Exception("Could not write backup")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)

                contentResolver.update(uri, values, null, null)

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
}
