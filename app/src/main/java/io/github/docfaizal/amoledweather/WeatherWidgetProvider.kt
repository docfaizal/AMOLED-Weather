package io.github.docfaizal.amoledweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.concurrent.Executors

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        renderAll(context)
        RefreshJobService.syncSchedule(context)
    }

    override fun onEnabled(context: Context) {
        renderAll(context)
        RefreshJobService.syncSchedule(context)
    }

    override fun onDisabled(context: Context) {
        RefreshJobService.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH -> {
                val pending = goAsync()
                executor.execute {
                    try {
                        refreshSync(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> {
                // Zero-network local greeting update
                renderAll(context)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                renderAll(context)
                RefreshJobService.syncSchedule(context)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "io.github.docfaizal.amoledweather.ACTION_REFRESH"
        private val executor = Executors.newSingleThreadExecutor()

        fun refreshSync(context: Context): Boolean {
            val city = WeatherStore.getCity(context)
            if (city == null) {
                renderAll(context)
                return false
            }
            return try {
                val snap = OpenMeteoClient.fetchWeather(city)
                WeatherStore.saveSnapshot(context, snap)
                renderAll(context)
                true
            } catch (e: Exception) {
                WeatherStore.setLastError(context, e.message ?: "Network error")
                renderAll(context)
                false
            }
        }

        fun renderAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val snap = WeatherStore.getSnapshot(context)
            val city = WeatherStore.getCity(context)
            val useF = WeatherStore.useFahrenheit(context)
            val flat = WeatherStore.isFlatBlack(context)
            val greetingText = WeatherFormat.greeting(WeatherStore.getGreetingName(context))

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context, 10, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val refreshIntent = Intent(context, WeatherWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context, 11, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (id in ids) {
                val rv = RemoteViews(context.packageName, R.layout.widget_weather)
                rv.setInt(
                    R.id.widget_root,
                    "setBackgroundResource",
                    if (flat) R.drawable.bg_widget_flat else R.drawable.bg_widget_card
                )
                rv.setTextViewText(R.id.widget_greeting, greetingText)
                rv.setOnClickPendingIntent(R.id.widget_root, openPi)
                rv.setOnClickPendingIntent(R.id.widget_refresh, refreshPi)

                if (snap == null) {
                    rv.setTextViewText(R.id.widget_temp, "--°")
                    rv.setTextViewText(R.id.widget_city, city?.name ?: "Tap to pick city")
                    rv.setTextViewText(R.id.widget_condition, WeatherStore.getLastError(context) ?: "Waiting for sync")
                    rv.setTextViewText(R.id.widget_hi, "No GPS")
                    rv.setTextViewText(R.id.widget_lo, "·")
                    rv.setTextViewText(R.id.widget_feels, "Zero drain")
                    rv.setTextViewText(R.id.widget_updated, "")
                    rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_wx_partly_day)
                } else {
                    val temp = WeatherFormat.formatTemp(snap.tempC, useF)
                    val hi = WeatherFormat.formatTemp(snap.todayMaxC, useF)
                    val lo = WeatherFormat.formatTemp(snap.todayMinC, useF)
                    val feel = WeatherFormat.formatTemp(snap.apparentC, useF)
                    rv.setTextViewText(R.id.widget_temp, temp)
                    rv.setTextViewText(R.id.widget_city, snap.cityName)
                    rv.setTextViewText(R.id.widget_condition, WeatherFormat.conditionLabel(snap.weatherCode))
                    rv.setTextViewText(R.id.widget_hi, "↑ $hi")
                    rv.setTextViewText(R.id.widget_lo, "↓ $lo")
                    rv.setTextViewText(R.id.widget_feels, "Feels $feel")
                    val age = WeatherFormat.relativeAge(snap.fetchedAtMs)
                    val err = WeatherStore.getLastError(context)
                    rv.setTextViewText(R.id.widget_updated, if (err != null) "Offline · $age" else age)
                    rv.setImageViewResource(R.id.widget_icon, WeatherFormat.iconRes(snap.weatherCode, snap.isDay))
                }
                manager.updateAppWidget(id, rv)
            }
        }
    }
}
