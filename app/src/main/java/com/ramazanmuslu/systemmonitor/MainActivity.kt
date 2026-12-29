package com.ramazanmuslu.systemmonitor

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val reqCodePermissions = 1001
    private val minDesktopWidthDp = 1280f

    private lateinit var webView: WebView
    private lateinit var targetUrl: String
    private lateinit var permissionGate: View
    private lateinit var tvPermissionDesc: TextView
    private lateinit var tvPermissionTitle: TextView
    private lateinit var btnGrantOrSettings: Button
    private lateinit var btnExitApp: Button

    private enum class GateAction {
        PERMISSION,
        SETTINGS,
        RETRY
    }

    private var gateAction = GateAction.PERMISSION

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SettingsPrefs.wrapContext(newBase))
    }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        enableImmersiveMode()
        if (result.resultCode == RESULT_OK) {
            val languageChanged = result.data?.getBooleanExtra(
                SettingsActivity.EXTRA_LANGUAGE_CHANGED,
                false
            ) == true
            if (languageChanged) {
                recreate()
                return@registerForActivityResult
            }
            targetUrl = SettingsPrefs.getTargetUrl(this)
            applyWebViewZoomSettings()
            if (targetUrl.isNotEmpty()) {
                hidePermissionGate()
                webView.loadUrl(targetUrl)
            }
        }
    }

    private fun showGate(
        message: String,
        openSettings: Boolean = false,
        title: String = getString(R.string.alert_title)
    ) {
        if (!::permissionGate.isInitialized) return
        gateAction = if (openSettings) GateAction.SETTINGS else GateAction.RETRY
        runOnUiThread {
            tvPermissionTitle.text = title
            tvPermissionDesc.text = message
            btnGrantOrSettings.text = getString(
                if (openSettings) R.string.btn_change_url else R.string.btn_retry
            )
            permissionGate.visibility = View.VISIBLE
            webView.visibility = View.GONE
        }
    }

    private fun openSettings() {
        settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
    }

    private fun applyWebViewZoomSettings() {
        val smallScreen = isSmallScreen()
        val userScalable = SettingsPrefs.isUserScalable(this)
        with(webView.settings) {
            loadWithOverviewMode = smallScreen
            useWideViewPort = smallScreen
            builtInZoomControls = smallScreen && userScalable
            displayZoomControls = false
            setSupportZoom(smallScreen && userScalable)
        }
    }

    private fun isSmallScreen(): Boolean {
        val dm = resources.displayMetrics
        val widthDp = dm.widthPixels / dm.density
        return widthDp < minDesktopWidthDp
    }

    private fun requiredRuntimePermissions(): Array<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += android.Manifest.permission.NEARBY_WIFI_DEVICES
        }
        return list.toTypedArray()
    }

    private fun hidePermissionGate() {
        permissionGate.visibility = View.GONE
        webView.visibility = View.VISIBLE
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != reqCodePermissions) return

        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            hidePermissionGate()
            if (targetUrl.isNotEmpty()) webView.loadUrl(targetUrl)
        } else {
            val permanentlyDenied = permissions.any {
                !ActivityCompat.shouldShowRequestPermissionRationale(this, it)
            }
            gateAction = GateAction.PERMISSION
            permissionGate.visibility = View.VISIBLE
            webView.visibility = View.GONE
            if (permanentlyDenied) {
                btnGrantOrSettings.text = getString(R.string.btn_open_settings)
                tvPermissionDesc.text = getString(R.string.permission_permanently_denied)
            } else {
                btnGrantOrSettings.text = getString(R.string.btn_grant_permission)
                tvPermissionDesc.text = getString(R.string.permission_request_rationale)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        setContentView(R.layout.activity_main)

        // 1. Bind all views first
        webView = findViewById(R.id.webView)
        permissionGate = findViewById(R.id.permissionGateLayout)
        tvPermissionTitle = findViewById(R.id.tvPermissionTitle)
        tvPermissionDesc = findViewById(R.id.tvPermissionDesc)
        btnGrantOrSettings = findViewById(R.id.btnGrantOrSettings)
        btnExitApp = findViewById(R.id.btnExitApp)
        val btnSettings: ImageButton = findViewById(R.id.btnSettings)
        val btnRefresh: ImageButton = findViewById(R.id.btnRefresh)

        targetUrl = SettingsPrefs.getTargetUrl(this)

        // 2. Button listeners
        btnSettings.setOnClickListener { openSettings() }
        btnRefresh.setOnClickListener {
            if (targetUrl.isNotEmpty()) webView.reload()
        }
        btnExitApp.setOnClickListener { finishAffinity() }

        btnGrantOrSettings.setOnClickListener {
            when (gateAction) {
                GateAction.SETTINGS -> {
                    openSettings()
                    return@setOnClickListener
                }
                GateAction.RETRY -> {
                    hidePermissionGate()
                    if (targetUrl.isNotEmpty()) webView.loadUrl(targetUrl) else webView.reload()
                    return@setOnClickListener
                }
                GateAction.PERMISSION -> Unit
            }

            val needed = requiredRuntimePermissions()
            val canAskAgain = needed.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
            if (canAskAgain) {
                ActivityCompat.requestPermissions(this, needed, reqCodePermissions)
            } else {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            }
        }

        // 3. WebView settings
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)
        }
        applyWebViewZoomSettings()
        webView.setInitialScale(0)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean = false

            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val targetHost = if (targetUrl.isNotEmpty()) Uri.parse(targetUrl).host else null
                    if (targetHost != null && request.origin?.host == targetHost) {
                        request.grant(request.resources)
                    } else {
                        request.deny()
                    }
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val host = request?.url?.host?.lowercase() ?: return true
                val baseHost = if (targetUrl.isNotEmpty()) Uri.parse(targetUrl).host?.lowercase() else null
                if (baseHost == null) return true
                val allowed = host == baseHost || host.endsWith(".$baseHost")
                return !allowed
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame != true) return
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) error?.errorCode ?: -1 else -1
                val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) error?.description?.toString().orEmpty() else ""

                if (desc.contains("LOCAL_NETWORK", ignoreCase = true)) {
                    showGate(getString(R.string.error_local_network_blocked))
                    return
                }

                showGate(getString(R.string.error_connection, code, desc))
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != "about:blank") {
                    view?.visibility = View.INVISIBLE
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (view == null || url == null || url == "about:blank") return

                view.evaluateJavascript(
                    "(function(){ var m = document.querySelector('meta[name=\"${getString(R.string.app_verify_tag)}\"]'); return m ? m.content : ''; })()"
                ) { result ->
                    val clean = result?.trim('"').orEmpty()
                    if (clean != getString(R.string.app_verify_value)) {
                        view.stopLoading()
                        view.loadUrl("about:blank")
                        showGate(
                            getString(R.string.error_invalid_interface),
                            openSettings = true
                        )
                        Log.d("VERIFY", "Tag: $clean")
                        return@evaluateJavascript
                    }

                    // Signature verified -> show page
                    hidePermissionGate()
                    view.visibility = View.VISIBLE

                    if (!isSmallScreen()) return@evaluateJavascript

                    val widthDp = view.width / resources.displayMetrics.density
                    val scale = (widthDp / 1280f).coerceIn(0.25f, 1.0f)
                    val scaleStr = String.format(Locale.US, "%.3f", scale)
                    val minScaleStr = SettingsPrefs.formatScale(SettingsPrefs.getMinScale(this@MainActivity))
                    val maxScaleStr = SettingsPrefs.formatScale(SettingsPrefs.getMaxScale(this@MainActivity))
                    val scalableStr = if (SettingsPrefs.isUserScalable(this@MainActivity)) "yes" else "no"
                    view.evaluateJavascript(
                        """
                        (function() {
                            var meta = document.querySelector('meta[name="viewport"]');
                            if (!meta) {
                                meta = document.createElement('meta');
                                meta.name = 'viewport';
                                document.head.appendChild(meta);
                            }
                            meta.content = 'width=1280, initial-scale=$scaleStr, minimum-scale=$minScaleStr, maximum-scale=$maxScaleStr, user-scalable=$scalableStr';
                            document.documentElement.style.zoom = '$scaleStr';
                        })();
                        """.trimIndent(),
                        null
                    )
                }
            }
        }

        // 4. Load URL once everything is ready
        if (targetUrl.isEmpty()) {
            showGate(getString(R.string.error_no_url_saved), openSettings = true)
        } else if (savedInstanceState == null) {
            webView.loadUrl(targetUrl)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun enableImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        webView.onResume()
        webView.resumeTimers()
    }

    override fun onPause() {
        webView.onPause()
        webView.pauseTimers()
        super.onPause()
    }

    override fun onDestroy() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }
}