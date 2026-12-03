package com.ardyproject.aryoutube

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ardyproject.aryoutube.databinding.ActivityMainBinding
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val blockedCounter = AtomicInteger(0)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var splashDismissed = false

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    companion object {
        private const val PREFS_NAME = "aryoutube_prefs"
        private const val KEY_SKIP_DEV_POPUP = "skip_dev_popup_forever"
        // Piped frontend — no YouTube ads. Playback goes through PlayerActivity + Piped API.
        private const val PIPED_WEB = "https://piped.video"
        private const val HOME_URL = "$PIPED_WEB/"
        private const val EXPLORE_URL = "$PIPED_WEB/trending"
        private const val SHORTS_URL = "$PIPED_WEB/trending"
        private const val SUBS_URL = "$PIPED_WEB/feed"
        private const val LIBRARY_URL = "$PIPED_WEB/"
    }

    private fun openNativePlayer(videoId: String, title: String? = null) {
        val i = Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_VIDEO_ID, videoId)
            if (!title.isNullOrBlank()) putExtra(PlayerActivity.EXTRA_TITLE, title)
        }
        startActivity(i)
    }

    private fun tryHandleVideoUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val id = PipedClient.extractVideoId(url) ?: return false
        // Only intercept explicit watch / youtube links — let Piped browse pages load normally
        val lower = url.lowercase()
        val isWatch = lower.contains("/watch") ||
            lower.contains("youtu.be/") ||
            lower.contains("/shorts/") ||
            lower.contains("youtube.com/watch") ||
            lower.contains("m.youtube.com/watch")
        if (!isWatch) return false
        openNativePlayer(id)
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvLoadingVersion.text = "v${BuildConfig.VERSION_NAME} • ArdyProject"

        setupWebView()
        setupCustomTopBar()
        setupCategoryChips()
        setupFloatingNavDock()
        setupBackNavigation()

        val startUrl = intent?.data?.toString() ?: HOME_URL
        if (!tryHandleVideoUrl(startUrl)) {
            binding.webView.loadUrl(startUrl)
        }

        mainHandler.postDelayed({ dismissLoadingScreen() }, 1700L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.toString()?.let { url ->
            if (!tryHandleVideoUrl(url)) {
                binding.webView.loadUrl(url)
            }
        }
    }

    private fun dismissLoadingScreen() {
        if (splashDismissed) return
        splashDismissed = true
        binding.loadingOverlay.animate()
            .alpha(0f)
            .setDuration(350L)
            .withEndAction {
                binding.loadingOverlay.visibility = View.GONE
                maybeShowDeveloperPopup(forceShow = false)
            }
            .start()
    }

    private fun maybeShowDeveloperPopup(forceShow: Boolean) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val skipForever = prefs.getBoolean(KEY_SKIP_DEV_POPUP, false)
        if (!forceShow && skipForever) return

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_developer_info)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.90).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val cbSkip = dialog.findViewById<CheckBox>(R.id.cbSkipForever)
        val btnClose = dialog.findViewById<Button>(R.id.btnCloseDevDialog)
        cbSkip.isChecked = skipForever

        btnClose.setOnClickListener {
            prefs.edit().putBoolean(KEY_SKIP_DEV_POPUP, cbSkip.isChecked).apply()
            dialog.dismiss()
        }

        dialog.setOnCancelListener {
            prefs.edit().putBoolean(KEY_SKIP_DEV_POPUP, cbSkip.isChecked).apply()
        }

        dialog.show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(binding.webView, true)

        // Hardware layer is critical for HTML5 video surface (prevents black screen)
        binding.webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        binding.webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowContentAccess = true
            allowFileAccess = true
            // Recent Chrome mobile UA — older Chrome/126 often causes YouTube player black screen
            userAgentString =
                "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }

        binding.webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun onAdBlocked() {
                val total = blockedCounter.incrementAndGet()
                mainHandler.post {
                    binding.tvBlockedCount.text = total.toString()
                }
            }
        }, "AryoutubeBridge")

        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.accent_crimson),
            ContextCompat.getColor(this, R.color.accent_cyan)
        )
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(
            ContextCompat.getColor(this, R.color.bg_card)
        )
        binding.swipeRefresh.setOnRefreshListener {
            binding.webView.reload()
        }

        binding.webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString()
                if (tryHandleVideoUrl(url)) return true
                return false
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (tryHandleVideoUrl(url)) return true
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val uri = request?.url ?: return super.shouldInterceptRequest(view, request)
                if (AdBlockEngine.isAdRequest(uri)) {
                    val total = blockedCounter.incrementAndGet()
                    mainHandler.post {
                        binding.tvBlockedCount.text = total.toString()
                    }
                    return AdBlockEngine.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                binding.webProgressBar.visibility = View.VISIBLE
                // If Piped navigated to a watch page without full URL override, catch it
                if (tryHandleVideoUrl(url)) {
                    view?.stopLoading()
                    return
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                binding.webProgressBar.visibility = View.GONE
                binding.swipeRefresh.isRefreshing = false
                view?.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                dismissLoadingScreen()
            }
        }

        binding.webView.webChromeClient = object : WebChromeClient() {
            // Solid black poster avoids transparent 1x1 which causes black surface on some devices
            override fun getDefaultVideoPoster(): Bitmap {
                return Bitmap.createBitmap(16, 16, Bitmap.Config.RGB_565).also {
                    it.eraseColor(Color.BLACK)
                }
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                binding.webProgressBar.progress = newProgress
                if (newProgress >= 50) {
                    view?.evaluateJavascript(AdBlockEngine.INJECTION_SCRIPT, null)
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                // Disable swipe while fullscreen video is active
                binding.swipeRefresh.isEnabled = false
                binding.mainContentLayout.visibility = View.GONE
                binding.fullscreenContainer.visibility = View.VISIBLE
                binding.fullscreenContainer.addView(
                    view,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                setSystemBarsVisible(false)
            }

            override fun onHideCustomView() {
                if (customView == null) return
                binding.fullscreenContainer.removeView(customView)
                binding.fullscreenContainer.visibility = View.GONE
                binding.mainContentLayout.visibility = View.VISIBLE
                binding.swipeRefresh.isEnabled = true
                customViewCallback?.onCustomViewHidden()
                customView = null
                customViewCallback = null
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                setSystemBarsVisible(true)
            }
        }
    }

    private fun setSystemBarsVisible(visible: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun setupCustomTopBar() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(binding.etSearch.text.toString())
                true
            } else {
                false
            }
        }

        binding.btnClearSearch.setOnClickListener {
            binding.etSearch.setText("")
        }

        binding.badgeAdShield.setOnClickListener {
            Toast.makeText(
                this,
                "ArShield Aktif: ${blockedCounter.get()} iklan & pelacak diblokir",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnBgPlay.setOnClickListener {
            val enabled = !binding.webView.keepBackgroundAudio
            binding.webView.keepBackgroundAudio = enabled
            val tintColor = if (enabled) R.color.accent_cyan else R.color.text_muted
            binding.btnBgPlay.setColorFilter(ContextCompat.getColor(this, tintColor))
            Toast.makeText(
                this,
                if (enabled) "Audio Latar Belakang: AKTIF" else "Audio Latar Belakang: NONAKTIF",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnDevInfo.setOnClickListener {
            maybeShowDeveloperPopup(forceShow = true)
        }
    }

    private fun performSearch(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return
        hideKeyboard()
        val encoded = URLEncoder.encode(query, "UTF-8")
        // Search via Piped (ad-free)
        binding.webView.loadUrl("$PIPED_WEB/results?search_query=$encoded")
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
        binding.etSearch.clearFocus()
    }

    private fun setupCategoryChips() {
        val chips = listOf(
            binding.chipAll to HOME_URL,
            binding.chipMusic to "$PIPED_WEB/results?search_query=musik+terbaru",
            binding.chipGaming to "$PIPED_WEB/results?search_query=gaming",
            binding.chipTech to "$PIPED_WEB/results?search_query=teknologi+gadget",
            binding.chipNews to "$PIPED_WEB/results?search_query=berita+terkini",
            binding.chipLive to "$PIPED_WEB/results?search_query=live+streaming"
        )

        chips.forEach { (chipView, targetUrl) ->
            chipView.setOnClickListener {
                chips.forEach { (otherChip, _) ->
                    otherChip.setBackgroundResource(R.drawable.bg_chip_normal)
                    otherChip.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }
                chipView.setBackgroundResource(R.drawable.bg_chip_active)
                chipView.setTextColor(ContextCompat.getColor(this, R.color.white))
                binding.webView.loadUrl(targetUrl)
            }
        }
    }

    private fun setupFloatingNavDock() {
        data class NavItem(
            val container: View,
            val icon: ImageView,
            val label: TextView,
            val url: String
        )

        val navItems = listOf(
            NavItem(binding.navHome, binding.ivNavHome, binding.tvNavHome, HOME_URL),
            NavItem(binding.navExplore, binding.ivNavExplore, binding.tvNavExplore, EXPLORE_URL),
            NavItem(binding.navShorts, binding.ivNavShorts, binding.tvNavShorts, SHORTS_URL),
            NavItem(binding.navSubs, binding.ivNavSubs, binding.tvNavSubs, SUBS_URL),
            NavItem(binding.navLibrary, binding.ivNavLibrary, binding.tvNavLibrary, LIBRARY_URL)
        )

        navItems.forEach { item ->
            item.container.setOnClickListener {
                navItems.forEach { other ->
                    val inactive = ContextCompat.getColor(this, R.color.text_secondary)
                    other.icon.setColorFilter(inactive)
                    other.label.setTextColor(inactive)
                }
                val active = ContextCompat.getColor(this, R.color.accent_crimson)
                item.icon.setColorFilter(active)
                item.label.setTextColor(active)
                binding.webView.loadUrl(item.url)
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    binding.webView.webChromeClient?.onHideCustomView()
                } else if (binding.webView.canGoBack()) {
                    binding.webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }
}
