package app.calm.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs

class HomeActivity : Activity(), SlotView.Events {
    private lateinit var home: LinearLayout
    private lateinit var widgets: LinearLayout
    private lateinit var loneTime: TextView
    private lateinit var listBox: FrameLayout
    private lateinit var update: View
    private lateinit var beHome: View
    private lateinit var names: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private lateinit var results: ListView
    private var found: List<App> = emptyList()

    private lateinit var manager: AppWidgetManager
    private lateinit var host: CalmWidgetHost
    private val hostViews = HashMap<Int, CalmWidgetView>()
    private var clock: ClockView? = null
    private var slots: List<Slot> = emptyList()
    private var sizing = -1
    private var pending = -1 // a widget being set up, not on home yet
    private var placeItself = false // it was not picked by the user, so don't ask where it goes
    private var open: Dialog? = null
    private var builtLight = false

    private val background = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val appChanges = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String, u: UserHandle) = reload()
        override fun onPackageAdded(p: String, u: UserHandle) = reload()
        override fun onPackageChanged(p: String, u: UserHandle) = reload()
        override fun onPackagesAvailable(p: Array<String>, u: UserHandle, r: Boolean) = reload()
        override fun onPackagesUnavailable(p: Array<String>, u: UserHandle, r: Boolean) = reload()
    }

    // ---- Life of the screen

    override fun onCreate(state: Bundle?) {
        builtLight = Store.light
        if (builtLight) setTheme(R.style.CalmLight)
        super.onCreate(state)
        dressWindow()
        manager = AppWidgetManager.getInstance(this)
        host = CalmWidgetHost(this) { id -> main.post { forget(id) } }
        pending = state?.getInt("pending", -1) ?: -1
        Apps.load(this)
        build()
        getSystemService(LauncherApps::class.java).registerCallback(appChanges, main)
        host.appWidgetIds.filter { it != pending && Store.slots.find(it) == null }.forEach(host::deleteAppWidgetId)
        showNames()
        showWidgets()
    }

    override fun onStart() {
        super.onStart()
        try { host.startListening() } catch (_: RuntimeException) { } // too much widget data at once, it catches up later
    }

    override fun onResume() {
        super.onResume()
        if (builtLight != Store.light) return recreate()
        showNames()
        if (slots != Store.slots) showWidgets()
        clock?.showWeather()
        WeatherSource.refresh { clock?.showWeather() }
        showTime()
        beHome.visibility = if (isHome()) View.GONE else View.VISIBLE
        fun showUpdate() { update.visibility = if (Updater.available != null && isHome()) View.VISIBLE else View.GONE }
        showUpdate()
        Updater.checkDaily(this, ::showUpdate)
        if (wantsWidget) { wantsWidget = false; pickWidget() }
        home.post { offerScreenTime() }
        wantsProvider?.let { wantsProvider = null; addWidget(it.provider, it.profile) }
    }

    override fun onStop() {
        super.onStop()
        try { host.stopListening() } catch (_: RuntimeException) { }
        closeDrawer()
    }

    override fun onDestroy() {
        getSystemService(LauncherApps::class.java).unregisterCallback(appChanges)
        open?.dismiss()
        background.shutdown()
        super.onDestroy()
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("pending", pending) }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        open?.dismiss()
        closeDrawer()
        if (sizing != -1) doneResizing()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (sizing != -1) doneResizing() else closeDrawer() }

    private fun reload() {
        if (background.isShutdown) return
        background.execute { Apps.load(this); main.post { showNames(); filter() } }
    }

    // ---- Layout

    @SuppressLint("ClickableViewAccessibility")
    private fun build() {
        val edge = dp(14)
        home = column().apply { padForBars(dp(14), keyboard = false) }
        loneTime = label("", 15f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(44); setPadding(edge, 0, edge, 0) }.tap { openTime() }
        widgets = column()
        names = column()
        listBox = FrameLayout(this)
        listBox.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(names) },
            FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        home.addView(loneTime, lp(WRAP_CONTENT, top = dp(12)))
        home.addView(widgets, lp(top = dp(16)))
        home.addView(listBox, lp(MATCH_PARENT, 0, 1f, dp(8)))
        fun foot(s: String, act: () -> Unit) = label(s, 14f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(52); setPadding(edge, 0, edge, 0) }.tap { act() }
        update = foot("Update available") { startActivity(Intent(this, SettingsActivity::class.java)) }
        beHome = foot("Set as home screen") { askToBeHome(BE_HOME) }
        val foot = LinearLayout(this)
        foot.addView(foot("All apps") { openDrawer() }, lp(WRAP_CONTENT))
        foot.addView(View(this), lp(0, 1, 1f))
        foot.addView(beHome, lp(WRAP_CONTENT))
        foot.addView(update, lp(WRAP_CONTENT))
        home.addView(foot, lp(top = dp(8)))
        for (v in listOf(home, listBox)) v.setOnLongClickListener { homeOptions(); true }

        drawer = column().apply { padForBars(dp(28)); setBackgroundColor(bg); isClickable = true; visibility = View.GONE }
        search = EditText(this).apply {
            hint = "Search"
            textSize = 22f
            setTextColor(fg)
            setHintTextColor(fg and 0x99FFFFFF.toInt())
            background = null
            setPadding(0, dp(8), 0, dp(10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filter()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            setOnEditorActionListener { _, _, _ ->
                if (text.isNotBlank()) found.firstOrNull()?.let { Apps.open(this@HomeActivity, it) }
                true
            }
        }
        drawer.addView(search, lp(top = dp(16)))
        drawer.addView(View(this).apply { setBackgroundColor(fg) }, lp(MATCH_PARENT, dp(1)))
        results = ListView(this).apply {
            divider = null
            isVerticalScrollBarEnabled = false
            adapter = rows
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView, s: Int) { if (s != AbsListView.OnScrollListener.SCROLL_STATE_IDLE) keyboard(false) }
                override fun onScroll(v: AbsListView, a: Int, b: Int, c: Int) {}
            })
        }
        val empty = label("No app with that name", 16f).apply { setPadding(0, dp(16), 0, 0) }
        val box = FrameLayout(this).apply { addView(results); addView(empty) }
        results.emptyView = empty
        drawer.addView(box, lp(MATCH_PARENT, 0, 1f, dp(8)))

        setContentView(SwipeUp(this) { if (sizing == -1 && drawer.visibility != View.VISIBLE) openDrawer() }
            .apply { addView(home); addView(drawer) })
    }

    private val rows = object : BaseAdapter() {
        override fun getCount() = found.size
        override fun getItem(i: Int) = found[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup) = nameRow(found[i], 0)
    }

    private fun nameRow(app: App, side: Int): View = label(app.name, 22f).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(49)
        setPadding(side, 0, side, 0)
        layoutParams = AbsListView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }.tap { Apps.open(this, app) }.also { it.setOnLongClickListener { appOptions(app); true } }

    /** Opens the app list on an upward swipe, unless what is under the finger can scroll. */
    @SuppressLint("ViewConstructor")
    private class SwipeUp(ctx: Context, val act: () -> Unit) : FrameLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop * 2
        private var x = 0f
        private var y = 0f
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { x = e.x; y = e.y }
            if (e.actionMasked != MotionEvent.ACTION_MOVE) return false
            val up = y - e.y
            if (up < slop || up < 1.2f * abs(e.x - x) || scrollsAt(x, y) { it.canScrollVertically(1) }) return false
            act()
            return true
        }
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent) = true
    }

    // ---- Names and the app list

    private fun showNames() {
        names.removeAllViews()
        val byKey = Apps.all.associateBy { it.key }
        val shown = Store.bookmarks.mapNotNull { byKey[it] }
        shown.forEach { names.addView(nameRow(it, dp(14)), lp()) }
        if (shown.isEmpty()) names.addView(label("Press and hold a name in All apps to put it here.\n\nPress and hold an empty spot for widgets and settings.", 16f).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12)) })
    }

    private fun filter() { found = search(Apps.all, search.text.toString()) { it.name }; rows.notifyDataSetChanged() }

    private fun openDrawer() {
        search.setText("")
        filter()
        results.setSelection(0)
        drawer.visibility = View.VISIBLE
        home.visibility = View.INVISIBLE
        search.requestFocus()
        keyboard(true)
    }

    private fun closeDrawer() {
        if (drawer.visibility != View.VISIBLE) return
        keyboard(false)
        search.clearFocus()
        drawer.visibility = View.GONE
        home.visibility = View.VISIBLE
    }

    private fun keyboard(show: Boolean) = getSystemService(InputMethodManager::class.java).run {
        if (show) showSoftInput(search, InputMethodManager.SHOW_IMPLICIT) else hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun appOptions(app: App) {
        val marks = Store.bookmarks
        val at = marks.indexOf(app.key)
        val does = ArrayList<Pair<String, () -> Unit>>()
        fun save(l: List<String>) { Store.bookmarks = l; showNames() }
        does += if (at < 0) "Add to home" to { save(marks + app.key) } else "Remove from home" to { save(marks - app.key) }
        if (at > 0) does += "Move up" to { save(marks.toMutableList().apply { add(at - 1, removeAt(at)) }) }
        does += "App info" to { Apps.info(this, app) }
        open = sheet(app.name, does)
    }

    private fun homeOptions() {
        open = sheet("Home", listOf(
            "Add a widget" to { pickWidget() },
            "Launcher settings" to { startActivity(Intent(this, SettingsActivity::class.java)) }))
    }

    // ---- Screen time

    private fun openTime() = startActivity(Intent(this, ScreenTimeActivity::class.java))

    private fun showTime() {
        val show = Store.screenTime && AppUse.canSeeUsage(this)
        val onClock = show && slots.any { it.current.id == CLOCK }
        clock?.screenTime?.visibility = if (onClock) View.VISIBLE else View.GONE
        loneTime.visibility = if (show && !onClock) View.VISIBLE else View.GONE
        if (!show || background.isShutdown) return
        background.execute {
            val text = shortTime(AppUse.usage(this).total) + " today"
            main.post { clock?.screenTime?.text = text; loneTime.text = text }
        }
    }

    // ---- Widgets

    private fun save(next: List<Slot>) { Store.slots = next; showWidgets(); showTime() }

    private fun showWidgets() {
        val gone = Store.slots.flatMap { it.items }.filter { it.id != CLOCK && manager.getAppWidgetInfo(it.id) == null }
        if (gone.isNotEmpty()) Store.slots = gone.fold(Store.slots) { s, i -> s.without(i.id) }
        slots = Store.slots
        widgets.removeAllViews()
        clock = null
        slots.forEach { slot ->
            val views = slot.items.map { item ->
                val v = if (item.id == CLOCK) ClockView(this, ::openTime) { startActivity(Intent(this, PlaceActivity::class.java)) }.also { clock = it }
                else hostViews.getOrPut(item.id) { host.createView(this, item.id, manager.getAppWidgetInfo(item.id)) as CalmWidgetView }
                    .also { it.item = item; it.foreground = null; it.alpha = 1f }
                (v.parent as? ViewGroup)?.removeView(v)
                v
            }
            widgets.addView(SlotView(this, slot, views, this).apply {
                if (sizing == slot.current.id) startSizing(manager.getAppWidgetInfo(sizing))
            }, lp().apply { bottomMargin = dp(8) })
        }
        hostViews.keys.retainAll(slots.flatMap { s -> s.items.map { it.id } }.toSet())
    }

    private fun forget(id: Int) {
        if (id != CLOCK) host.deleteAppWidgetId(id)
        hostViews.remove(id)
        save(Store.slots.without(id))
    }

    private fun title(id: Int) = if (id == CLOCK) "Clock and weather" else manager.getAppWidgetInfo(id)?.loadLabel(packageManager) ?: "Widget"
    private fun title(s: Slot) = s.items.joinToString(" and ") { title(it.id) }

    override fun turned(slot: Slot) {
        val same = slot.items.first().id
        Store.slots = Store.slots.map { if (it.items.first().id == same) slot else it }
        slots = Store.slots
        showTime()
    }
    override fun resized(item: Item) { Store.slots = Store.slots.updated(item); slots = Store.slots }
    override fun doneResizing() { sizing = -1; showWidgets(); showTime() }
    override fun freeHeight() = (listBox.height - names.height).coerceAtLeast(0)

    override fun options(id: Int) {
        val item = slots.find(id) ?: return
        val info = if (id == CLOCK) null else manager.getAppWidgetInfo(id)
        val shared = slots.first { s -> s.items.any { it.id == id } }.items.size > 1
        val height = if (item.heightDp == 0) dp(96) else dp(item.heightDp)
        val room = shared && freeHeight() >= height + dp(8)
        val does = ArrayList<Pair<String, () -> Unit>>()
        if (room) does += "Give it its own space" to { save(Store.slots.withOwnPlace(item)) }
        slots.filter { s -> s.items.none { it.id == id } }.forEach { s ->
            does += "Move to the same place as ${title(s)}" to { save(Store.slots.sharing(item, s.items.first().id)) }
        }
        val at = slots.indexOfFirst { s -> s.items.any { it.id == id } }
        if (at > 0) does += "Move up" to { save(Store.slots.toMutableList().apply { add(at - 1, removeAt(at)) }) }
        if (id == CLOCK) does += "Weather city" to { startActivity(Intent(this, PlaceActivity::class.java)) }
        if (info != null) {
            if (info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE) does += "Resize" to { sizing = id; showWidgets(); showTime() }
            if (info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0)
                does += "Widget settings" to { configure(id, RECONFIGURE); Unit }
            does += (if (item.original) "Make greyscale" else "Show original colours") to { save(Store.slots.updated(item.copy(original = !item.original))) }
            if (!item.original) does += "Swap light and dark" to { save(Store.slots.updated(item.copy(swap = !item.swap))) }
        }
        does += "Remove from home" to { forget(id) }
        open = sheet(title(id), does, if (shared && !room) "There's no room to give it its own space." else null)
    }

    /** Puts the phone's own screen time widget on home once, when the launcher first becomes the home screen. */
    private fun offerScreenTime() {
        if (Store.screenTimeWidgetOffered || pending != -1 || isDestroyed || !isHome()) return
        Store.screenTimeWidgetOffered = true
        val w = wellbeingWidgets().firstOrNull() ?: return
        placeItself = true
        addWidget(w.provider, w.profile)
    }

    private fun pickWidget() =
        startActivityForResult(Intent(this, WidgetPickerActivity::class.java), PICK)

    private fun addWidget(provider: ComponentName, user: UserHandle) {
        pending = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(pending, user, provider, null)) return setUp()
        startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, user), BIND)
    }

    /** Runs the provider's own setup screen first, if it needs one. */
    private fun setUp() {
        val info = manager.getAppWidgetInfo(pending) ?: return drop()
        val optional = Build.VERSION.SDK_INT >= 31 && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) return choosePlace(newItem(pending, info))
        if (!configure(pending, CONFIGURE)) drop()
    }

    private fun configure(id: Int, request: Int): Boolean = try {
        val how = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
        host.startAppWidgetConfigureActivityForResult(this, id, 0, request, how)
        true
    } catch (_: ActivityNotFoundException) { couldNot() } catch (_: SecurityException) { couldNot() }

    private fun couldNot(): Boolean { Toast.makeText(this, "This widget's setup screen can't be opened", Toast.LENGTH_LONG).show(); return false }

    private fun drop() { if (pending != -1) host.deleteAppWidgetId(pending); pending = -1; placeItself = false }

    private fun newItem(id: Int, info: AppWidgetProviderInfo): Item {
        val d = resources.displayMetrics.density
        val target = Build.VERSION.SDK_INT >= 31
        val down = if (target && info.targetCellHeight > 0) info.targetCellHeight else cells((info.minHeight / d).toInt())
        val across = if (target && info.targetCellWidth > 0) info.targetCellWidth else cells((info.minWidth / d).toInt())
        val most = (home.height / d / 2).toInt().coerceAtLeast(80)
        val height = (down * 80).coerceAtLeast((info.minHeight / d).toInt()).coerceAtMost(most)
        val full = widgets.width / d
        val width = if (across >= 4 || info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0) 0
            else (full * across / 4).toInt().coerceAtLeast((info.minWidth / d).toInt())
        return Item(id, if (width >= full) 0 else width, height)
    }

    private fun choosePlace(item: Item) {
        fun put(next: List<Slot>) { pending = -1; save(next) }
        val now = Store.slots
        if (placeItself) {
            placeItself = false
            val info = manager.getAppWidgetInfo(item.id)
            val least = if (info != null && info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0 && info.minResizeHeight > 0)
                (info.minResizeHeight / resources.displayMetrics.density).toInt().coerceAtLeast(88) else item.heightDp
            val small = item.copy(heightDp = minOf(least, item.heightDp))
            if (freeHeight() >= dp(small.heightDp) + dp(8)) return put(now.withOwnPlace(small))
        }
        if (now.isEmpty()) return put(now.withOwnPlace(item))
        val room = freeHeight() >= dp(if (item.heightDp == 0) 96 else item.heightDp) + dp(8)
        val does = ArrayList<Pair<String, () -> Unit>>()
        if (room) does += "In its own space" to { put(now.withOwnPlace(item)) }
        now.forEach { s -> does += "Same place as ${title(s)}" to { put(now.sharing(item, s.items.first().id)) } }
        open = sheet(if (room) "Where should ${title(item.id)} go?" else title(item.id), does,
            if (room) "Widgets in the same place are switched by swiping." else "There's no free space left, but it can share a place. Swipe to switch.") {
            if (item.id != CLOCK) drop()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        val ok = result == RESULT_OK
        when (request) {
            PICK -> if (ok && data != null) {
                @Suppress("DEPRECATION") val provider = data.getParcelableExtra<ComponentName>(WidgetPickerActivity.PROVIDER)
                @Suppress("DEPRECATION") val user = data.getParcelableExtra<UserHandle>(WidgetPickerActivity.USER)
                if (provider == null || user == null) choosePlace(Item(CLOCK)) else addWidget(provider, user)
            }
            BE_HOME -> homeAnswered()
            BIND -> if (ok) setUp() else drop()
            CONFIGURE -> {
                val info = if (pending == -1) null else manager.getAppWidgetInfo(pending)
                if (ok && info != null) choosePlace(newItem(pending, info)) else drop()
            }
        }
    }

    companion object {
        private const val PICK = 1
        private const val BIND = 2
        private const val CONFIGURE = 3
        private const val RECONFIGURE = 4
        private const val BE_HOME = 5
        /** Set by the settings page, so home opens the widget list when it is next shown. */
        var wantsWidget = false
        /** The same, for one particular widget. */
        var wantsProvider: AppWidgetProviderInfo? = null
    }
}
