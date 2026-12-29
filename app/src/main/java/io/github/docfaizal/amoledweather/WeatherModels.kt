package io.github.docfaizal.amoledweather

import java.util.Calendar
import kotlin.math.roundToInt

data class City(
    val name: String,
    val region: String,
    val latitude: Double,
    val longitude: Double,
) {
    val displayLabel: String
        get() = if (region.isNotBlank()) "$name, $region" else name
}

data class HourlyPoint(
    val timeLabel: String,
    val tempC: Double,
    val weatherCode: Int,
)

data class DailyPoint(
    val dayLabel: String,
    val minC: Double,
    val maxC: Double,
    val weatherCode: Int,
)

data class WeatherSnapshot(
    val cityName: String,
    val tempC: Double,
    val apparentC: Double,
    val humidity: Int,
    val weatherCode: Int,
    val isDay: Boolean,
    val todayMinC: Double,
    val todayMaxC: Double,
    val fetchedAtMs: Long,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
)

object WeatherFormat {
    fun formatTemp(tempC: Double, useFahrenheit: Boolean): String {
        val v = if (useFahrenheit) tempC * 9.0 / 5.0 + 32.0 else tempC
        return "${v.roundToInt()}°"
    }

    fun greeting(name: String, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        val salutation = when (hourOfDay) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
        val cleanName = name.trim()
        return if (cleanName.isNotEmpty()) "$salutation, $cleanName" else salutation
    }

    fun relativeAge(fetchedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (fetchedAtMs <= 0L) return "Not synced"
        val mins = ((nowMs - fetchedAtMs).coerceAtLeast(0L)) / 60_000L
        return when {
            mins < 1L -> "Just now"
            mins < 60L -> "${mins}m ago"
            mins < 1440L -> "${mins / 60L}h ago"
            else -> "${mins / 1440L}d ago"
        }
    }

    fun conditionLabel(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        56, 57 -> "Freezing drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Storm & hail"
        else -> "Unknown"
    }

    fun iconRes(code: Int, isDay: Boolean): Int = when (code) {
        0, 1 -> if (isDay) R.drawable.ic_wx_sun else R.drawable.ic_wx_moon
        2 -> if (isDay) R.drawable.ic_wx_partly_day else R.drawable.ic_wx_partly_night
        3 -> R.drawable.ic_wx_cloud
        45, 48 -> R.drawable.ic_wx_fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_wx_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_wx_snow
        95, 96, 99 -> R.drawable.ic_wx_storm
        else -> R.drawable.ic_wx_cloud
    }
}
