package app.calm.launcher

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/** Everything the launcher remembers. It stays on the phone. */
object Store {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.getSharedPreferences("calm", Context.MODE_PRIVATE) }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) = p.edit().apply(block).apply()
    val today get() = LocalDate.now().toEpochDay()

    var light: Boolean
        get() = p.getBoolean("light", false)
        set(v) = edit { putBoolean("light", v) }

    var bookmarks: List<String>
        get() = p.getString("bookmarks", "")!!.split("\n").filter { it.isNotEmpty() }
        set(v) = edit { putString("bookmarks", v.joinToString("\n")) }

    /** A fresh install starts with the clock and weather. */
    var slots: List<Slot>
        get() = p.getString("slots", null)?.let(::decodeSlots) ?: listOf(Slot(listOf(Item(CLOCK))))
        set(v) = edit { putString("slots", v.encode()) }

    var screenTime: Boolean
        get() = p.getBoolean("screenTime", false)
        set(v) = edit { putBoolean("screenTime", v) }

    /** Limits and locks. Turning them off while any rule is set waits for the next day. */
    val rulesOn get() = p.getBoolean("rules", false) && today < rulesOffDay
    val rulesEnding get() = rulesOn && rulesOffDay != NO_DAY
    private val rulesOffDay get() = p.getLong("rulesOffDay", NO_DAY)
    fun setRulesOn(on: Boolean) = edit {
        if (on) { putBoolean("rules", true); putLong("rulesOffDay", NO_DAY) }
        else if (ruledApps().any { rule(it).settle(today).isSet }) putLong("rulesOffDay", today + 1)
        else putBoolean("rules", false)
    }

    fun rule(pkg: String) = Rule.decode(p.getString("rule:$pkg", null))
    fun setRule(pkg: String, r: Rule) = edit { putString("rule:$pkg", r.encode()) }
    fun seen(pkg: String) = Seen.decode(p.getString("seen:$pkg", null))
    fun setSeen(pkg: String, s: Seen) { if (s != seen(pkg)) edit { putString("seen:$pkg", s.encode()) } }
    private fun ruledApps() = p.all.keys.filter { it.startsWith("rule:") }.map { it.removePrefix("rule:") }

    var autoUpdate: Boolean
        get() = p.getBoolean("autoUpdate", true)
        set(v) = edit { putBoolean("autoUpdate", v) }
    var updateCheckedAt: Long
        get() = p.getLong("updateCheckedAt", 0)
        set(v) = edit { putLong("updateCheckedAt", v) }

    var place: Place?
        get() = p.getString("placeName", null)?.let { Place(it, p.getFloat("lat", 0f), p.getFloat("lon", 0f)) }
        set(v) = edit {
            if (v == null) remove("placeName") else putString("placeName", v.name).putFloat("lat", v.lat).putFloat("lon", v.lon)
            remove("skyAt")
        }
    var fahrenheit: Boolean
        get() = p.getBoolean("fahrenheit", java.util.Locale.getDefault().country in setOf("US", "LR", "BS", "BZ", "KY", "PW"))
        set(v) = edit { putBoolean("fahrenheit", v) }
    var weather: Weather?
        get() = p.getLong("skyAt", 0).takeIf { it > 0 }
            ?.let { Weather(p.getFloat("temp", 0f), p.getInt("code", 0), p.getBoolean("isDay", true), it) }
        set(v) = edit {
            if (v == null) remove("skyAt")
            else putFloat("temp", v.celsius).putInt("code", v.code).putBoolean("isDay", v.isDay).putLong("skyAt", v.at)
        }
}
