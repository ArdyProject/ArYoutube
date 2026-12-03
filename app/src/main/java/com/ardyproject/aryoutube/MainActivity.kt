package com.ardyproject.aryoutube

import android.app.Dialog
import android.content.Context
import android.content.Intent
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
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ardyproject.aryoutube.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: VideoAdapter
    private val mainHandler = Handler(Looper.getMainLooper())
    private var splashDismissed = false

    companion object {
        private const val PREFS_NAME = "aryoutube_prefs"
        private const val KEY_SKIP_DEV_POPUP = "skip_dev_popup_forever"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvLoadingVersion.text = "v${BuildConfig.VERSION_NAME} • Piped Zero-Ads"

        adapter = VideoAdapter { item ->
            openNativePlayer(item.videoId, item.title)
        }
        binding.rvVideos.layoutManager = LinearLayoutManager(this)
        binding.rvVideos.adapter = adapter

        setupTopBar()
        setupCategoryChips()
        setupFloatingNavDock()
        setupBackNavigation()

        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.accent_crimson),
            ContextCompat.getColor(this, R.color.accent_cyan)
        )
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(
            ContextCompat.getColor(this, R.color.bg_card)
        )
        binding.swipeRefresh.setOnRefreshListener { loadTrending() }

        // Deep link youtube URL → play
        val deep = intent?.data?.toString()
        val deepId = deep?.let { PipedClient.extractVideoId(it) }
        if (deepId != null) {
            openNativePlayer(deepId)
        } else {
            loadTrending()
        }

        mainHandler.postDelayed({ dismissLoadingScreen() }, 1200L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.data?.toString()?.let { url ->
            PipedClient.extractVideoId(url)?.let { openNativePlayer(it) }
        }
    }

    private fun openNativePlayer(videoId: String, title: String? = null) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_VIDEO_ID, videoId)
            if (!title.isNullOrBlank()) putExtra(PlayerActivity.EXTRA_TITLE, title)
        })
    }

    private fun dismissLoadingScreen() {
        if (splashDismissed) return
        splashDismissed = true
        binding.loadingOverlay.animate()
            .alpha(0f)
            .setDuration(300L)
            .withEndAction {
                binding.loadingOverlay.visibility = View.GONE
                maybeShowDeveloperPopup(false)
            }
            .start()
    }

    private fun setLoading(loading: Boolean, error: String? = null) {
        binding.listLoading.visibility = if (loading) View.VISIBLE else View.GONE
        binding.tvListError.visibility = if (error != null) View.VISIBLE else View.GONE
        if (error != null) binding.tvListError.text = error
        if (!loading) binding.swipeRefresh.isRefreshing = false
    }

    private fun loadTrending() {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    try {
                        PipedClient.trending("ID")
                    } catch (_: Exception) {
                        PipedClient.trending("US")
                    }
                }
                adapter.submit(list)
                setLoading(false)
                if (list.isEmpty()) setLoading(false, "Tidak ada video. Coba pull-to-refresh.")
            } catch (e: Exception) {
                setLoading(false, "Gagal load: ${e.message}\nCoba lagi / cek internet.")
            }
        }
    }

    private fun loadSearch(query: String) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    PipedClient.search(query, "all")
                }
                adapter.submit(list)
                setLoading(false)
                if (list.isEmpty()) setLoading(false, "Tidak ada hasil untuk \"$query\"")
            } catch (e: Exception) {
                setLoading(false, "Search gagal: ${e.message}")
            }
        }
    }

    private fun setupTopBar() {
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
            } else false
        }

        binding.btnClearSearch.setOnClickListener {
            binding.etSearch.setText("")
            loadTrending()
        }

        binding.badgeAdShield.setOnClickListener {
            Toast.makeText(this, "Mode Piped: zero ads (stream via API)", Toast.LENGTH_SHORT).show()
        }
        binding.tvBlockedCount.text = "∞"

        binding.btnBgPlay.setOnClickListener {
            Toast.makeText(this, "Audio background: gunakan player native", Toast.LENGTH_SHORT).show()
        }

        binding.btnDevInfo.setOnClickListener { maybeShowDeveloperPopup(true) }
    }

    private fun performSearch(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            loadTrending()
            return
        }
        hideKeyboard()
        loadSearch(query)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
        binding.etSearch.clearFocus()
    }

    private fun setupCategoryChips() {
        val chips = listOf(
            binding.chipAll to null,
            binding.chipMusic to "musik terbaru",
            binding.chipGaming to "gaming",
            binding.chipTech to "teknologi gadget",
            binding.chipNews to "berita terkini",
            binding.chipLive to "live streaming"
        )
        chips.forEach { (chipView, query) ->
            chipView.setOnClickListener {
                chips.forEach { (other, _) ->
                    other.setBackgroundResource(R.drawable.bg_chip_normal)
                    other.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }
                chipView.setBackgroundResource(R.drawable.bg_chip_active)
                chipView.setTextColor(ContextCompat.getColor(this, R.color.white))
                if (query == null) loadTrending() else {
                    binding.etSearch.setText(query)
                    loadSearch(query)
                }
            }
        }
    }

    private fun setupFloatingNavDock() {
        data class NavItem(val container: View, val icon: ImageView, val label: TextView, val action: () -> Unit)
        val navItems = listOf(
            NavItem(binding.navHome, binding.ivNavHome, binding.tvNavHome) { loadTrending() },
            NavItem(binding.navExplore, binding.ivNavExplore, binding.tvNavExplore) {
                loadSearch("trending indonesia")
            },
            NavItem(binding.navShorts, binding.ivNavShorts, binding.tvNavShorts) {
                loadSearch("shorts")
            },
            NavItem(binding.navSubs, binding.ivNavSubs, binding.tvNavSubs) {
                Toast.makeText(this, "Langganan butuh akun — pakai search channel dulu", Toast.LENGTH_SHORT).show()
            },
            NavItem(binding.navLibrary, binding.ivNavLibrary, binding.tvNavLibrary) {
                Toast.makeText(this, "Koleksi lokal belum tersedia di v2", Toast.LENGTH_SHORT).show()
            }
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
                item.action()
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        })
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
}
