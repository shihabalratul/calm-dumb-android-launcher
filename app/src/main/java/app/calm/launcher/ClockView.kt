package app.calm.launcher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.text.format.DateFormat
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.Toast
import java.util.Locale

/** The built-in widget. Time and weather, then the date and, if it is on, today's screen time. */
class ClockView(ctx: Context, onTime: () -> Unit, onPlace: () -> Unit) : LinearLayout(ctx) {
    private val symbol = ImageView(ctx)
    private val degrees = ctx.label("", 26f, light = true)
    private val now = LinearLayout(ctx)
    val screenTime = ctx.label("", 15f).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = ctx.dp(28) }.tap { onTime() }
    private val openPlace = onPlace

    init {
        orientation = VERTICAL
        val time = TextClock(ctx).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"
            textSize = 46f; setTextColor(fg); includeFontPadding = false
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
        }
        val date = TextClock(ctx).apply {
            val f = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
            format12Hour = f; format24Hour = f; textSize = 15f; setTextColor(fg)
        }
        symbol.imageTintList = ColorStateList.valueOf(fg)
        now.gravity = Gravity.CENTER_VERTICAL
        now.addView(symbol, lp(ctx.dp(36), ctx.dp(36)))
        now.addView(degrees, lp(WRAP_CONTENT).apply { marginStart = ctx.dp(8) })
        fun line(left: android.view.View, right: android.view.View) = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(left, lp(0, WRAP_CONTENT, 1f)); addView(right, lp(WRAP_CONTENT))
        }
        addView(line(time, now)); addView(line(date, screenTime))
        showWeather()
    }

    private fun openForecast() {
        val page = Uri.parse(forecastPage(Store.place ?: return))
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, page).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "There's no browser to open the forecast", Toast.LENGTH_SHORT).show()
        }
    }

    fun showWeather() {
        val w = Store.weather?.takeIf { System.currentTimeMillis() - it.at < WeatherSource.STALE_MS }
        now.setOnClickListener(null); now.isClickable = false
        if (Store.place == null) {
            symbol.visibility = GONE
            degrees.text = "Set city"; degrees.textSize = 15f
            now.minimumHeight = context.dp(48)
            now.tap { openPlace() }
        } else {
            degrees.textSize = 26f
            symbol.visibility = if (w == null) GONE else VISIBLE
            degrees.text = w?.degrees(Store.fahrenheit) ?: ""
            if (w != null) {
                val s = sky(w.code)
                symbol.setImageResource(when (s) {
                    Sky.CLEAR -> if (w.isDay) R.drawable.sky_sun else R.drawable.sky_moon
                    Sky.PARTLY -> if (w.isDay) R.drawable.sky_partly else R.drawable.sky_partly_night
                    Sky.CLOUDY -> R.drawable.sky_cloud
                    Sky.FOG -> R.drawable.sky_fog
                    Sky.RAIN -> R.drawable.sky_rain
                    Sky.SNOW -> R.drawable.sky_snow
                    Sky.STORM -> R.drawable.sky_storm
                })
                symbol.contentDescription = s.words
                now.minimumHeight = context.dp(48)
                now.tap { openForecast() }
            }
        }
    }
}
