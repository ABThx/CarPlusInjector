package top.workbuddy.carplusinjector

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import top.workbuddy.carplusinjector.model.AppInfo
import top.workbuddy.carplusinjector.util.SPUtils
import android.util.Log as AndroidLog

/**
 * Module UI — framework-widgets rebuild (material/appcompat/recyclerview dropped for size).
 *
 * Top bar (fixed brand color, extends under the status bar):
 *   collapsed: [title] ... [search icon]
 *   search mode: [magnifier icon at far left + full-width EditText] [stop-Car+ icon]
 * Back key exits search mode (first press closes the IME).
 * Below: hide-launcher-icon row (desktop alias .DeskIcon is disabled, MainActivity itself
 * stays enabled so the LSPosed manager "设置" entry always works), then the dense
 * third-party app list. Switch state is stored in Remote Preferences (LSPosed database)
 * through SPUtils and read back by MainHook.
 */
class MainActivity : Activity(), AppListAdapter.OnSwitchChangedListener {

    private val tag = "CarPlusInjector"
    private val deskIconComponent = ComponentName("top.workbuddy.carplusinjector", "top.workbuddy.carplusinjector.DeskIcon")

    private lateinit var adapter: AppListAdapter
    private var originalApps: List<AppInfo> = emptyList()
    private lateinit var listView: ListView
    private lateinit var searchBar: View
    private lateinit var searchInput: EditText
    private lateinit var headerTitle: View
    private lateinit var searchIconButton: ImageButton
    private lateinit var stopButton: TextView
    private lateinit var topBarSpacer: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SPUtils.init(this)
        setContentView(R.layout.activity_main)

        val topBar = findViewById<View>(R.id.top_bar)
        headerTitle = findViewById(R.id.header_title)
        searchIconButton = findViewById(R.id.search_icon_button)
        stopButton = findViewById(R.id.stop_button)
        searchBar = findViewById(R.id.search_bar)
        searchInput = findViewById(R.id.search_input)
        topBarSpacer = findViewById(R.id.top_bar_spacer)

        topBar.setOnApplyWindowInsetsListener { v, insets ->
            val top = insets.getInsets(WindowInsets.Type.statusBars()).top
            v.setPadding(v.paddingLeft, top, v.paddingRight, v.paddingBottom)
            insets
        }

        val swipeContainer = findViewById<View>(R.id.swipe_container)
        swipeContainer.setOnApplyWindowInsetsListener { v, insets ->
            val bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            v.setPadding(0, 0, 0, bottom)
            insets
        }

        listView = findViewById(R.id.list_view)
        setupPullToRefresh()

        searchIconButton.setOnClickListener { enterSearchMode() }
        stopButton.setOnClickListener { stopCarPlus() }

        setupHideIconSwitch()
        setupSearchInput()

        loadApps()
    }

    private fun enterSearchMode() {
        headerTitle.visibility = View.GONE
        searchIconButton.visibility = View.GONE
        topBarSpacer.visibility = View.GONE
        searchBar.visibility = View.VISIBLE
        searchInput.setText("")
        searchInput.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun exitSearchMode() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
        searchBar.visibility = View.GONE
        topBarSpacer.visibility = View.VISIBLE
        headerTitle.visibility = View.VISIBLE
        searchIconButton.visibility = View.VISIBLE
        filterApps("")
    }

    @Deprecated("framework back-key path is fine for this single-screen app")
    override fun onBackPressed() {
        if (searchBar.visibility == View.VISIBLE) {
            exitSearchMode()
        } else {
            super.onBackPressed()
        }
    }

    private fun setupSearchInput() {
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                filterApps(s?.toString()?.lowercase() ?: "")
            }
        })
        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
                searchInput.clearFocus()
                true
            } else false
        }
        searchBar.setOnClickListener { searchInput.requestFocus() }
    }

    private fun filterApps(query: String) {
        if (!::adapter.isInitialized) return
        val filteredList = ArrayList<AppInfo>()
        for (app in originalApps) {
            if (app.appName.lowercase().contains(query)) filteredList.add(app)
        }
        adapter.updateList(filteredList)
    }

    private var refreshIndicator: View? = null
    private var pulling = false
    private var pullStartY = 0f

    private fun setupPullToRefresh() {
        refreshIndicator = findViewById(R.id.refresh_indicator)
        val threshold = (resources.displayMetrics.density * 64f).toInt()
        listView.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (listView.firstVisiblePosition == 0 && (listView.getChildAt(0)?.top ?: 0) >= 0) {
                        pulling = true
                        pullStartY = ev.rawY
                    }
                    false
                }
                MotionEvent.ACTION_MOVE ->
                    if (pulling && ev.rawY - pullStartY >= threshold) {
                        refreshIndicator?.visibility = View.VISIBLE
                        true
                    } else false
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (pulling) {
                        pulling = false
                        if (ev.rawY - pullStartY >= threshold) loadApps()
                        else refreshIndicator?.visibility = View.GONE
                    }
                    false
                }
                else -> false
            }
        }
    }

    private fun loadApps() {
        refreshIndicator?.visibility = View.VISIBLE
        Thread {
            val appList = getInstalledApps()
            originalApps = appList
            runOnUiThread {
                adapter = AppListAdapter(appList, this)
                listView.adapter = adapter
                refreshIndicator?.visibility = View.GONE
            }
        }.start()
    }

    private fun getInstalledApps(): List<AppInfo> {
        val apps = ArrayList<AppInfo>()
        val pm = packageManager
        val packages = pm.getInstalledPackages(PackageManager.GET_META_DATA)
        for (pkg in packages) {
            val appInfo = pkg.applicationInfo ?: continue
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                val enabled = SPUtils.getBoolean(appInfo.packageName, false)
                if (enabled) AndroidLog.d(tag, String.format("包名：%s 状态：%s", appInfo.packageName, enabled))
                apps.add(
                    AppInfo(
                        packageName = appInfo.packageName,
                        appName = pm.getApplicationLabel(appInfo).toString(),
                        versionName = pkg.versionName ?: "N/A",
                        icon = appInfo.loadIcon(pm),
                        isEnabled = enabled
                    )
                )
            }
        }
        apps.sortWith(compareByDescending<AppInfo> { it.isEnabled }.thenBy { it.appName })
        return apps
    }

    private fun stopCarPlus() {
        try {
            val process = Runtime.getRuntime().exec("su")
            process.outputStream.write("am force-stop com.oplus.ocar\n".toByteArray())
            process.outputStream.flush()
            process.outputStream.close()
            process.waitFor()
            Toast.makeText(this, "已停止 Car+", Toast.LENGTH_SHORT).show()
            showStopHelpOnce()
        } catch (e: Exception) {
            Toast.makeText(this, "停止失败,请添加ROOT权限支持", Toast.LENGTH_SHORT).show()
            AndroidLog.e(tag, "force-stop failed", e)
        }
    }

    private fun showStopHelpOnce() {
        val uiPrefs = getSharedPreferences("carplus_injector_ui", MODE_PRIVATE)
        if (uiPrefs.getBoolean("stop_help_shown", false)) return
        uiPrefs.edit().putBoolean("stop_help_shown", true).apply()
        AlertDialog.Builder(this)
            .setTitle(R.string.stop_car_dialog_title)
            .setMessage(R.string.stop_car_dialog_msg)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun setupHideIconSwitch() {
        val hideIconSwitch = findViewById<Switch>(R.id.hide_icon_switch)
        hideIconSwitch.isChecked = packageManager.getComponentEnabledSetting(deskIconComponent) ==
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        hideIconSwitch.setOnCheckedChangeListener { _, checked ->
            val state = if (checked) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            packageManager.setComponentEnabledSetting(deskIconComponent, state, PackageManager.DONT_KILL_APP)
            if (checked) {
                AlertDialog.Builder(this)
                    .setTitle(R.string.hide_icon_dialog_title)
                    .setMessage(R.string.hide_icon_dialog_msg)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            } else {
                Toast.makeText(this, R.string.hide_icon_notice, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onSwitchChanged(packageName: String, isChecked: Boolean) {
        AndroidLog.d(tag, "onSwitchChanged")
        AndroidLog.d(tag, packageName)
        AndroidLog.d(tag, isChecked.toString())
        SPUtils.setBoolean(packageName, isChecked)
    }
}
