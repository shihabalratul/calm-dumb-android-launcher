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

fun Activity.askForUsage() = sheet("Usage access", listOf("Open Android settings" to { openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS, true) }),
    "Android keeps track of how long each app is open. Turn on access for Calm Launcher so it can show this. It stays on your phone.")

fun Activity.askForBlocking() = sheet("Closing apps for you", buildList {
    add("Open Android settings" to { openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) })
    if (Build.VERSION.SDK_INT >= 33) add("Open app info" to { openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true) })
}, "To close an app opened from a notification or from recent apps, the launcher needs Android's accessibility permission. " +
    "It only sees which app is open. It can't read what's on your screen." +
    if (Build.VERSION.SDK_INT >= 33) "\n\nIf Android says the setting is restricted, open app info, tap the three dots, then Allow restricted settings." else "")

class SettingsActivity : Page() {
    override val heading = "Launcher settings"
    private var updateState = ""

    private fun say(s: String) { updateState = s; if (!isDestroyed) refresh() }

    private fun offer(r: Release) {
        if (packageManager.canRequestPackageInstalls()) sheet("Update to ${r.version}", listOf("Download and install" to { say("Starting"); Updater.downloadAndInstall(this, r, ::say) }))
        else sheet("Allow updates", listOf("Open Android settings" to { openSettings(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, true) }),
            "Android needs your permission before the launcher can install its own updates.")
    }

    override fun fill() {
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) line("Use as home screen", "Set up") {
            @Suppress("DEPRECATION") startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
        }
        line("Colours", if (Store.light) "Black on white" else "White on black") { Store.light = !Store.light; recreate() }

        section("Widgets")
        line("Add a widget") { HomeActivity.wantsWidget = true; finish() }
        line("Weather city", Store.place?.name ?: "Not set") { startActivity(Intent(this, PlaceActivity::class.java)) }
        line("Temperature", if (Store.fahrenheit) "Fahrenheit" else "Celsius") { Store.fahrenheit = !Store.fahrenheit; refresh() }

        section("Screen time")
        line("Show screen time", if (Store.screenTime) "On" else "Off", Store.screenTime) {
            Store.screenTime = !Store.screenTime
            refresh()
            if (Store.screenTime && !Blocker.canSeeUsage(this)) askForUsage()
        }
        line("Limits and locks", if (Store.rulesEnding) "Off from tomorrow" else if (Store.rulesOn) "On" else "Off", Store.rulesOn) {
            val turnOn = !Store.rulesOn || Store.rulesEnding
            Store.setRulesOn(turnOn)
            refresh()
            if (turnOn && !Blocker.canBlock(this)) askForBlocking()
        }
        val needsUsage = (Store.screenTime || Store.rulesOn) && !Blocker.canSeeUsage(this)
        if (needsUsage) line("Usage access", "Needed") { askForUsage() }
        if (Store.rulesOn && !Blocker.canBlock(this)) line("Accessibility permission", "Needed") { askForBlocking() }
        note(if (Store.rulesOn) "To limit or lock an app, press and hold its name." else "Limits and locks let you set a daily time for an app, or close it completely.")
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
        if (!Blocker.canSeeUsage(this)) {
            note("The launcher needs usage access to show this.")
            line("Set up", "") { askForUsage() }
            return
        }
        val u = Blocker.usage(this)
        note(shortTime(u.total) + " today")
        for ((pkg, ms) in u.times.entries.sortedByDescending { it.value }.map { it.key to it.value }) {
            if (ms < 60_000) continue
            val rule = if (Store.rulesOn) Store.rule(pkg).settle(Store.today) else Rule()
            val state = when {
                rule.locked -> ", locked"
                rule.limitMin > 0 -> " of " + shortTime(rule.limitMin * 60_000L)
                else -> ""
            }
            val can = Store.rulesOn && !Apps.isProtected(this, pkg)
            line(Apps.nameOf(this, pkg), shortTime(ms) + state, act = if (can) ({ RuleActivity.show(this, pkg) }) else null)
        }
    }
}

class RuleActivity : Page() {
    private val pkg by lazy { intent.getStringExtra("pkg") ?: "" }
    override val heading get() = Apps.nameOf(this, pkg)

    private fun save(r: Rule) {
        val first = !Store.rule(pkg).isSet && r.isSet
        Store.setRule(pkg, r)
        refresh()
        if (first && r.limitMin > 0 && !Blocker.canSeeUsage(this)) askForUsage()
        else if (first && !Blocker.canBlock(this)) askForBlocking()
    }

    override fun fill() {
        val today = Store.today
        val r = Store.rule(pkg).settle(today)
        val seen = Blocker.canSeeUsage(this)
        if (seen) note(shortTime(Blocker.used(this, pkg)) + " today")
        section("Daily limit")
        for (m in listOf(0, 15, 30, 60, 120)) line(
            if (m == 0) "No limit" else shortTime(m * 60_000L),
            if (r.limitMin == m) "Today" else if (r.nextLimitDay != NO_DAY && r.nextLimitMin == m) "From tomorrow" else "",
            r.limitMin == m) { save(r.withLimit(m, today)) }
        note("A higher limit starts tomorrow. When time runs out you can have 5 more minutes, once a day.")
        section("Lock")
        val ending = r.unlockDay != NO_DAY
        line("Lock this app", if (ending) "Unlocks tomorrow" else if (r.locked) "On" else "Off", r.locked) {
            save(if (r.locked && !ending) r.unlock(today) else r.lock(today))
        }
        note(if (ending) "Tap again to keep it locked." else "A locked app stays closed. Turning the lock off takes effect the next day.")
        if (r.limitMin > 0 && !seen) line("Usage access", "Needed") { askForUsage() }
        if (r.isSet && !Blocker.canBlock(this)) line("Accessibility permission", "Needed") { askForBlocking() }
    }

    companion object {
        fun show(from: Activity, pkg: String) = from.startActivity(Intent(from, RuleActivity::class.java).putExtra("pkg", pkg))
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
