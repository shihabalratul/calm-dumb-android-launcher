package app.calm.launcher

import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.EditText

private fun Activity.openSettings(action: String, withPackage: Boolean = false) {
    val i = Intent(action)
    try {
        startActivity(if (withPackage) Intent(i).setData(Uri.parse("package:$packageName")) else i)
    } catch (_: ActivityNotFoundException) { try { startActivity(i) } catch (_: ActivityNotFoundException) { } }
}

fun Activity.askForUsage() = sheet("Usage access", listOf(
    "Open usage access" to { openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS, true) },
    "Open app info" to { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true) }),
    "Turn this on for Calm Launcher to show Android's own figures. They stay on your phone." +
        if (Build.VERSION.SDK_INT >= 33) "\n\nIf the switch is greyed out, tap it once, then open app info, tap the three dots and choose Allow restricted settings. Some phones don't offer this." else "")

/** The phone's own screen time widgets, from Google's or Samsung's Digital Wellbeing. They need no usage access. */
fun Activity.wellbeingWidgets(): List<AppWidgetProviderInfo> = AppWidgetManager.getInstance(this).run {
    if (Store.slots.any { s -> s.items.any { it.id != CLOCK && isWellbeing(getAppWidgetInfo(it.id)) } }) emptyList() // already on home
    else installedProviders.filter(::isWellbeing).sortedByDescending { it.provider.className.contains("screentime", ignoreCase = true) }
}

private fun isWellbeing(w: AppWidgetProviderInfo?) =
    w?.provider?.packageName in setOf("com.google.android.apps.wellbeing", "com.samsung.android.forest")

fun android.content.Context.isHome(): Boolean = getSystemService(RoleManager::class.java).run { !isRoleAvailable(RoleManager.ROLE_HOME) || isRoleHeld(RoleManager.ROLE_HOME) }

/** Shows Android's own question. The caller passes the result on to [homeAnswered]. */
fun Activity.askToBeHome(request: Int) = try {
    @Suppress("DEPRECATION") startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME), request)
} catch (_: ActivityNotFoundException) { homeAnswered() }

/** Android stops asking after "Don't ask again", and some phones never ask, so offer the setting itself. */
fun Activity.homeAnswered() {
    if (!isHome()) sheet("Not your home screen yet", listOf("Open Android's home app setting" to { openSettings(Settings.ACTION_HOME_SETTINGS) }),
        "Choose Calm Launcher there. On some phones it's under Settings, Apps, Default apps, Home app.")
}

class SettingsActivity : Page() {
    override val heading = "Launcher settings"
    private var updateState = ""

    private fun chooseSource() {
        val own = wellbeingWidgets()
        val useAccess = { Store.screenTime = true; refresh(); askForUsage(); Unit }
        if (own.isEmpty()) return useAccess()
        sheet("Show screen time", own.map { w -> "Widget: ${w.loadLabel(packageManager)}" to { HomeActivity.wantsProvider = w; finish() } } +
            ("Text under the clock" to useAccess),
            "Your phone's Digital Wellbeing has its own widget, which needs no extra permission. The text under the clock needs usage access.")
    }

    private fun say(s: String) { updateState = s; if (!isDestroyed) refresh() }

    private fun offer(r: Release) {
        if (packageManager.canRequestPackageInstalls()) sheet("Update to ${r.version}", listOf("Download and install" to { say("Starting"); Updater.downloadAndInstall(this, r, ::say) }))
        else sheet("Allow updates", listOf("Open Android settings" to { openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, true) }),
            "Android needs your permission before the launcher can install its own updates.")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) { super.onActivityResult(request, result, data); homeAnswered() }

    override fun fill() {
        if (!isHome()) line("Use as home screen", "Set up") { askToBeHome(1) }
        line("Colours", if (Store.light) "Black on white" else "White on black") { Store.light = !Store.light; recreate() }

        section("Widgets")
        line("Add a widget") { HomeActivity.wantsWidget = true; finish() }
        line("Weather city", Store.place?.name ?: "Not set") { startActivity(Intent(this, PlaceActivity::class.java)) }
        line("Temperature", if (Store.fahrenheit) "Fahrenheit" else "Celsius") { Store.fahrenheit = !Store.fahrenheit; refresh() }

        section("Screen time")
        line("Show screen time", if (Store.screenTime) "On" else "Off", Store.screenTime) {
            if (Store.screenTime || AppUse.canSeeUsage(this)) { Store.screenTime = !Store.screenTime; refresh() } else chooseSource()
        }
        if (Store.screenTime && !AppUse.canSeeUsage(this)) line("Usage access", "Needed") { askForUsage() }
        note("Press and hold a widget to resize, move or remove it, or to change its colours.")

        section("Updates")
        line("Version", Updater.version(this))
        val found = Updater.available
        line(if (found == null) "Check for updates" else "Update to ${found.version}", updateState) {
            if (Updater.busy) return@line
            if (found == null) { say("Checking"); Updater.check(this) { say(if (Updater.available == null) it else "") } } else offer(found)
        }
        line("Check daily", if (Store.autoUpdate) "On" else "Off", Store.autoUpdate) { Store.autoUpdate = !Store.autoUpdate; refresh() }
        note("Updates come from this project's GitHub page. Android asks you before installing one.")
        note("Weather data by Open-Meteo.com, which is only sent your city. Tapping the weather opens the forecast on Yr.no.")
    }
}

class ScreenTimeActivity : Page() {
    override val heading = "Screen time"

    override fun fill() {
        if (!AppUse.canSeeUsage(this)) {
            note("The launcher needs usage access to show this.")
            line("Set up") { askForUsage() }
            return
        }
        val u = AppUse.usage(this)
        note(shortTime(u.total) + " today")
        for ((pkg, ms) in u.times.entries.sortedByDescending { it.value }.map { it.key to it.value }) {
            if (ms >= 60_000) line(Apps.nameOf(this, pkg), shortTime(ms))
        }
    }
}

class PlaceActivity : Page() {
    override val heading = "Weather city"
    private lateinit var box: EditText
    private var message = ""
    private var found: List<Place> = emptyList()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        box = EditText(this).apply {
            hint = "Type a city, then search"
            textSize = 20f
            setTextColor(fg)
            setHintTextColor(fg and 0x99FFFFFF.toInt())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ -> look(); true }
        }
        frame.addView(box, 1, lp(top = dp(8)))
        frame.addView(label("Search", 18f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48) }.tap { look() }, 2, lp(WRAP_CONTENT))
        box.requestFocus()
    }

    private fun look() {
        val name = box.text.toString().trim()
        if (name.length < 2) return
        message = "Searching"; found = emptyList(); refresh()
        WeatherSource.find(name) { list ->
            if (isDestroyed) return@find
            found = list ?: emptyList()
            message = if (list == null) "Couldn't reach the weather service. Check your connection and try again."
                else if (list.isEmpty()) "No place found with that name." else ""
            refresh()
        }
    }

    override fun fill() {
        if (message.isNotEmpty()) note(message)
        for (p in found) line(p.name) { Store.place = p; finish() }
        if (Store.place != null && found.isEmpty()) line("Stop showing weather") { Store.place = null; finish() }
        note("The name you type is sent to Open-Meteo.com, a free weather service. Your phone's location is never used.")
    }
}

class WidgetPickerActivity : Page() {
    override val heading = "Add a widget"

    override fun fill() {
        val manager = AppWidgetManager.getInstance(this)
        if (Store.slots.find(CLOCK) == null) {
            section("Calm Launcher")
            line("Clock and weather") { setResult(RESULT_OK, Intent()); finish() }
        }
        val pm = packageManager
        val groups = getSystemService(UserManager::class.java).userProfiles
            .flatMap { manager.getInstalledProvidersForProfile(it) }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .filter { it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
            .groupBy { Apps.nameOf(this, it.provider.packageName) }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
        if (groups.isEmpty()) note("None of your apps offer widgets.")
        for ((app, list) in groups) {
            section(app)
            val same = list.groupBy { it.loadLabel(pm) }.filterValues { it.size > 1 }.keys
            val d = resources.displayMetrics.density
            for (w in list) line(w.loadLabel(pm), if (w.loadLabel(pm) in same)
                "${cells((w.minWidth / d).toInt())} by ${cells((w.minHeight / d).toInt())}" else "") {
                setResult(RESULT_OK, Intent().putExtra(PROVIDER, w.provider).putExtra(USER, w.profile))
                finish()
            }
        }
    }

    companion object {
        const val PROVIDER = "provider"
        const val USER = "user"
    }
}
