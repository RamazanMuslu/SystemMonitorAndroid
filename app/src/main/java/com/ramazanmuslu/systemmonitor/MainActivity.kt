package com.ramazanmuslu.systemmonitor

import android.annotation.SuppressLint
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
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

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

    private val prefsName = "kiosk_prefs"
    private val keyTargetUrl = "target_url"

    private var gateOpensSettings = false

    private fun showGate(message: String, openSettings: Boolean = false, title: String = "Uyarı") {
        if (!::permissionGate.isInitialized) return
        gateOpensSettings = openSettings
        runOnUiThread {
            tvPermissionTitle.text = title
            tvPermissionDesc.text = message
            btnGrantOrSettings.text = if (openSettings) "URL Değiştir" else "Tekrar Dene"
            permissionGate.visibility = View.VISIBLE
            webView.visibility = View.GONE
        }
    }

    private fun getSavedTargetUrl(): String {
        val prefs = getSharedPreferences(prefsName, MODE_PRIVATE)
        val saved = prefs.getString(keyTargetUrl, null)?.trim()
        if (!saved.isNullOrEmpty() && isValidHttpUrl(saved)) {
            return saved
        }
        return ""
    }

    private fun saveTargetUrl(url: String) {
        getSharedPreferences(prefsName, MODE_PRIVATE)
            .edit()
            .putString(keyTargetUrl, url.trim())
            .commit()
    }

    private fun isValidHttpUrl(url: String): Boolean {
        val uri = Uri.parse(url.trim())
        return (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
    }

    private fun showSettingsDialog() {
        val input = EditText(this).apply {
            setText(targetUrl)
            hint = "http://192.168.1.245:8844/"
            setSingleLine(true)
            setSelection(text.length)
        }

        AlertDialog.Builder(this)
            .setTitle("Web Adresi Ayarı")
            .setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                val raw = input.text.toString().trim()
                if (isValidHttpUrl(raw)) {
                    saveTargetUrl(raw)
                    targetUrl = raw
                    hidePermissionGate()
                    webView.loadUrl(targetUrl)
                } else {
                    Toast.makeText(
                        this,
                        "Geçerli bir http:// veya https:// adresi gir",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("İptal", null)
            .setOnDismissListener { enableImmersiveMode() }
            .show()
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
            permissionGate.visibility = View.VISIBLE
            webView.visibility = View.GONE
            if (permanentlyDenied) {
                btnGrantOrSettings.text = "Ayarları Aç"
                tvPermissionDesc.text = "İzin daha önce reddedildi. Ayarlar ekranından verip geri dönün."
            } else {
                btnGrantOrSettings.text = "İzin Ver"
                tvPermissionDesc.text = "Devam etmek için gerekli izinleri onaylayın."
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        setContentView(R.layout.activity_main)

        // 1. Önce tüm view'ları bağla
        webView = findViewById(R.id.webView)
        permissionGate = findViewById(R.id.permissionGateLayout)
        tvPermissionTitle = findViewById(R.id.tvPermissionTitle)
        tvPermissionDesc = findViewById(R.id.tvPermissionDesc)
        btnGrantOrSettings = findViewById(R.id.btnGrantOrSettings)
        btnExitApp = findViewById(R.id.btnExitApp)
        val btnSettings: ImageButton = findViewById(R.id.btnSettings)
        val btnRefresh: ImageButton = findViewById(R.id.btnRefresh)

        targetUrl = getSavedTargetUrl()

        // 2. Buton listener'ları
        btnSettings.setOnClickListener { showSettingsDialog() }
        btnRefresh.setOnClickListener {
            if (targetUrl.isNotEmpty()) webView.reload()
        }
        btnExitApp.setOnClickListener { finishAffinity() }

        btnGrantOrSettings.setOnClickListener {
            if (gateOpensSettings) {
                showSettingsDialog()
                return@setOnClickListener
            }
            if (btnGrantOrSettings.text == "Tekrar Dene") {
                hidePermissionGate()
                if (targetUrl.isNotEmpty()) webView.loadUrl(targetUrl) else webView.reload()
                return@setOnClickListener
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

        // 3. WebView ayarları
        val smallScreen = isSmallScreen()

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)

            loadWithOverviewMode = smallScreen
            useWideViewPort = smallScreen
            builtInZoomControls = smallScreen
            displayZoomControls = false
            setSupportZoom(smallScreen)
        }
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
                    showGate("Yerel ağ izni engellendi. targetSdk'yı 34 yap veya adresi HTTPS/proxy üzerinden ver.")
                    return
                }

                showGate("Bağlantı hatası ($code): $desc")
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
                            "Bu adres geçerli bir System Monitor arayüzü değil. Lütfen URL'yi değiştirin.",
                            openSettings = true
                        )
                        Log.d("VERIFY", "Tag: $clean")
                        return@evaluateJavascript
                    }

                    // İmza doğrulandı -> sayfayı göster
                    hidePermissionGate()
                    view.visibility = View.VISIBLE

                    if (!smallScreen) return@evaluateJavascript

                    val widthDp = view.width / resources.displayMetrics.density
                    val scale = (widthDp / 1280f).coerceIn(0.25f, 1.0f)
                    view.evaluateJavascript(
                        """
                        (function() {
                            var meta = document.querySelector('meta[name="viewport"]');
                            if (!meta) {
                                meta = document.createElement('meta');
                                meta.name = 'viewport';
                                document.head.appendChild(meta);
                            }
                            meta.content = 'width=1280, initial-scale=${"%.3f".format(scale)}, minimum-scale=0.75, maximum-scale=3.0, user-scalable=yes';
                            document.documentElement.style.zoom = '${"%.3f".format(scale)}';
                        })();
                        """.trimIndent(),
                        null
                    )
                }
            }
        }

        // 4. Her şey hazır olduktan sonra URL'yi yükle
        if (targetUrl.isEmpty()) {
            showGate("Henüz bir web adresi kaydedilmedi. Lütfen URL girin.", openSettings = true)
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