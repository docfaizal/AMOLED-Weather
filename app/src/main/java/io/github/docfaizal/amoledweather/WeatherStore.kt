package io.github.docfaizal.amoledweather

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object WeatherStore {
    private const val PREFS = "amoled_weather_prefs"
    private const val KEY_CITY_NAME = "city_name"
    private const val KEY_CITY_REGION = "city_region"
    private const val KEY_LAT = "city_lat"
    private const val KEY_LON = "city_lon"
    private const val KEY_GREETING_NAME = "greeting_name"
    private const val KEY_USE_F = "use_fahrenheit"
    private const val KEY_REFRESH_2H = "refresh_2h_enabled"
    private const val KEY_FLAT_BG = "flat_black_bg"
    private const val KEY_SNAPSHOT = "cached_snapshot"
    private const val KEY_LAST_ERROR = "last_error"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun saveCity(ctx: Context, city: City) {
        prefs(ctx).edit()
            .putString(KEY_CITY_NAME, city.name)
            .putString(KEY_CITY_REGION, city.region)
            .putString(KEY_LAT, city.latitude.toString())
            .putString(KEY_LON, city.longitude.toString())
            .apply()
    }

    fun getCity(ctx: Context): City? {
        val p = prefs(ctx)
        val name = p.getString(KEY_CITY_NAME, null) ?: return null
        val lat = p.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = p.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
        val region = p.getString(KEY_CITY_REGION, "") ?: ""
        return City(name, region, lat, lon)
    }

    fun getGreetingName(ctx: Context): String =
        prefs(ctx).getString(KEY_GREETING_NAME, "Doc") ?: "Doc"

    fun setGreetingName(ctx: Context, name: String) {
        prefs(ctx).edit().putString(KEY_GREETING_NAME, name.trim()).apply()
    }

    fun useFahrenheit(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_USE_F, false)

    fun setUseFahrenheit(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_USE_F, v).apply()
    }

    fun isRefresh2hEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_REFRESH_2H, false)

    fun setRefresh2hEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_REFRESH_2H, enabled).apply()
    }

    fun isFlatBlack(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_FLAT_BG, false)

    fun setFlatBlack(ctx: Context, flat: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_FLAT_BG, flat).apply()
    }

    fun setLastError(ctx: Context, err: String?) {
        prefs(ctx).edit().putString(KEY_LAST_ERROR, err).apply()
    }

    fun getLastError(ctx: Context): String? = prefs(ctx).getString(KEY_LAST_ERROR, null)

    fun saveSnapshot(ctx: Context, s: WeatherSnapshot) {
        val hourlyArr = JSONArray()
        for (h in s.hourly) {
            hourlyArr.put(
                JSONObject()
                    .put("t", h.timeLabel)
                    .put("c", h.tempC)
                    .put("w", h.weatherCode)
            )
        }
        val dailyArr = JSONArray()
        for (d in s.daily) {
            dailyArr.put(
                JSONObject()
                    .put("d", d.dayLabel)
                    .put("min", d.minC)
                    .put("max", d.maxC)
                    .put("w", d.weatherCode)
            )
        }
        val obj = JSONObject()
            .put("city", s.cityName)
            .put("tempC", s.tempC)
            .put("appC", s.apparentC)
            .put("hum", s.humidity)
            .put("code", s.weatherCode)
            .put("isDay", s.isDay)
            .put("tMin", s.todayMinC)
            .put("tMax", s.todayMaxC)
            .put("at", s.fetchedAtMs)
            .put("hourly", hourlyArr)
            .put("daily", dailyArr)
        prefs(ctx).edit()
            .putString(KEY_SNAPSHOT, obj.toString())
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun getSnapshot(ctx: Context): WeatherSnapshot? {
        val raw = prefs(ctx).getString(KEY_SNAPSHOT, null) ?: return null
        return try {
            val o = JSONObject(raw)
            val hourlyArr = o.optJSONArray("hourly") ?: JSONArray()
            val hourly = buildList(hourlyArr.length()) {
                for (i in 0 until hourlyArr.length()) {
                    val h = hourlyArr.getJSONObject(i)
                    add(HourlyPoint(h.getString("t"), h.getDouble("c"), h.getInt("w")))
                }
            }
            val dailyArr = o.optJSONArray("daily") ?: JSONArray()
            val daily = buildList(dailyArr.length()) {
                for (i in 0 until dailyArr.length()) {
                    val d = dailyArr.getJSONObject(i)
                    add(DailyPoint(d.getString("d"), d.getDouble("min"), d.getDouble("max"), d.getInt("w")))
                }
            }
            WeatherSnapshot(
                cityName = o.getString("city"),
                tempC = o.getDouble("tempC"),
                apparentC = o.getDouble("appC"),
                humidity = o.getInt("hum"),
                weatherCode = o.getInt("code"),
                isDay = o.getBoolean("isDay"),
                todayMinC = o.getDouble("tMin"),
                todayMaxC = o.getDouble("tMax"),
                fetchedAtMs = o.getLong("at"),
                hourly = hourly,
                daily = daily,
            )
        } catch (_: Exception) {
            null
        }
    }
}
