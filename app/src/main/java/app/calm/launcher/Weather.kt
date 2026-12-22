package app.calm.launcher

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class Place(val name: String, val lat: Float, val lon: Float)
data class Weather(val celsius: Float, val code: Int, val isDay: Boolean, val at: Long) {
    fun degrees(fahrenheit: Boolean) = "${(if (fahrenheit) celsius * 9 / 5 + 32 else celsius).roundToInt()}°${if (fahrenheit) "F" else "C"}"
}

/** Judged by the country at the end of the place name, not by the phone's language. */
fun usesFahrenheit(place: String?) = place?.substringAfterLast(", ") in
    setOf("United States", "Bahamas", "The Bahamas", "Belize", "Cayman Islands", "Liberia", "Palau")

enum class Sky(val words: String) {
    CLEAR("Clear"), PARTLY("Partly cloudy"), CLOUDY("Cloudy"), FOG("Fog"), RAIN("Rain"), SNOW("Snow"), STORM("Thunderstorm")
}

/** Turns a WMO weather code into one of the symbols. */
fun sky(code: Int) = when (code) {
    0 -> Sky.CLEAR
    1, 2 -> Sky.PARTLY
    45, 48 -> Sky.FOG
    in 51..67, in 80..82 -> Sky.RAIN
    in 71..77, 85, 86 -> Sky.SNOW
    in 95..99 -> Sky.STORM
    else -> Sky.CLOUDY
}

/** The detailed forecast page for [p] on Yr, the Norwegian weather service. */
fun forecastPage(p: Place) = String.format(Locale.ROOT, "https://www.yr.no/en/forecast/daily-table/%.2f,%.2f", p.lat, p.lon)

/** Talks to Open-Meteo. The only things sent are a typed place name and its rounded position. */
object WeatherSource {
    private const val FRESH_MS = 30 * 60_000L
    const val STALE_MS = 3 * 60 * 60_000L
    private val net = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun refresh(done: () -> Unit) {
        val place = Store.place ?: return
        val age = System.currentTimeMillis() - (Store.weather?.at ?: 0)
        if (age in 0 until FRESH_MS) return
        net.execute {
            val w = attempt {
                val where = String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", place.lat, place.lon)
                val now = JSONObject(get("https://api.open-meteo.com/v1/forecast?$where&current=temperature_2m,weather_code,is_day"))
                    .getJSONObject("current")
                Weather(now.getDouble("temperature_2m").toFloat(), now.getInt("weather_code"), now.getInt("is_day") == 1, System.currentTimeMillis())
            } ?: return@execute
            main.post { if (Store.place == place) { Store.weather = w; done() } }
        }
    }

    /** Null means the search itself failed. */
    fun find(name: String, done: (List<Place>?) -> Unit) = net.execute {
        val found = attempt {
            val q = URLEncoder.encode(name.take(80), "UTF-8")
            val list = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8")).optJSONArray("results")
            (0 until (list?.length() ?: 0)).map { i ->
                val r = list!!.getJSONObject(i)
                val full = listOf("name", "admin1", "country").map { r.optString(it) }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
                Place(full.take(120), r.getDouble("latitude").toFloat(), r.getDouble("longitude").toFloat())
            }
        }
        main.post { done(found) }
    }

    private fun <T> attempt(block: () -> T): T? = try { block() } catch (_: IOException) { null } catch (_: org.json.JSONException) { null }

    private fun get(url: String) = Net.text(url, setOf("api.open-meteo.com", "geocoding-api.open-meteo.com"))
}
