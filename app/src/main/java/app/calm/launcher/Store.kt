package app.calm.launcher

import android.content.Context
import android.content.SharedPreferences

/** Everything the launcher remembers. It stays on the phone. */
object Store {
    private lateinit var p: SharedPreferences
    fun init(ctx: Context) { p = ctx.getSharedPreferences("calm", Context.MODE_PRIVATE) }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) = p.edit().apply(block).apply()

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

    /** Whether the phone's screen time widget was put on home, or offered and declined. It happens once. */
    var screenTimeWidgetOffered: Boolean
        get() = p.getBoolean("screenTimeWidgetOffered", false)
        set(v) = edit { putBoolean("screenTimeWidgetOffered", v) }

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
    /** Follows the weather city until the user chooses. */
    var fahrenheit: Boolean
        get() = p.getBoolean("fahrenheit", usesFahrenheit(place?.name))
        set(v) = edit { putBoolean("fahrenheit", v) }
    var weather: Weather?
        get() = p.getLong("skyAt", 0).takeIf { it > 0 }
            ?.let { Weather(p.getFloat("temp", 0f), p.getInt("code", 0), p.getBoolean("isDay", true), it) }
        set(v) = edit {
            if (v == null) remove("skyAt")
            else putFloat("temp", v.celsius).putInt("code", v.code).putBoolean("isDay", v.isDay).putLong("skyAt", v.at)
        }
}
