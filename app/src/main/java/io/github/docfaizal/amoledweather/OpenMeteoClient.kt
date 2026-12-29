package io.github.docfaizal.amoledweather

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

object OpenMeteoClient {
    private const val TIMEOUT_MS = 8000

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            useCaches = false
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun searchCities(query: String): List<City> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json"
        val json = JSONObject(httpGet(url))
        val arr = json.optJSONArray("results") ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val admin = o.optString("admin1", "")
                val country = o.optString("country_code", "")
                val region = listOf(admin, country).filter { it.isNotBlank() }.joinToString(", ")
                add(
                    City(
                        name = o.getString("name"),
                        region = region,
                        latitude = o.getDouble("latitude"),
                        longitude = o.getDouble("longitude"),
                    )
                )
            }
        }
    }

    fun fetchWeather(city: City): WeatherSnapshot {
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(city.latitude)
            append("&longitude=").append(city.longitude)
            append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day")
            append("&hourly=temperature_2m,weather_code")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min")
            append("&forecast_days=7&timezone=auto")
        }
        val root = JSONObject(httpGet(url))
        val cur = root.getJSONObject("current")
        val curTimeStr = cur.optString("time", "") // e.g. 2026-12-30T00:45

        val hourlyObj = root.getJSONObject("hourly")
        val hTimes = hourlyObj.getJSONArray("time")
        val hTemps = hourlyObj.getJSONArray("temperature_2m")
        val hCodes = hourlyObj.getJSONArray("weather_code")

        var startIdx = 0
        if (curTimeStr.length >= 13) {
            val prefix = curTimeStr.substring(0, 13)
            for (i in 0 until hTimes.length()) {
                if (hTimes.getString(i).startsWith(prefix)) {
                    startIdx = i
                    break
                }
            }
        }
        val hourly = buildList(24) {
            val end = (startIdx + 24).coerceAtMost(hTimes.length())
            for (i in startIdx until end) {
                val t = hTimes.getString(i)
                val label = if (i == startIdx) "Now" else t.substringAfter("T", t).take(5)
                add(HourlyPoint(label, hTemps.getDouble(i), hCodes.getInt(i)))
            }
        }

        val dailyObj = root.getJSONObject("daily")
        val dTimes = dailyObj.getJSONArray("time")
        val dMax = dailyObj.getJSONArray("temperature_2m_max")
        val dMin = dailyObj.getJSONArray("temperature_2m_min")
        val dCode = dailyObj.getJSONArray("weather_code")
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE", Locale.US)

        val daily = buildList(dTimes.length()) {
            for (i in 0 until dTimes.length()) {
                val rawDate = dTimes.getString(i)
                val label = if (i == 0) {
                    "Today"
                } else {
                    try {
                        outFmt.format(inFmt.parse(rawDate)!!)
                    } catch (_: Exception) {
                        rawDate
                    }
                }
                add(DailyPoint(label, dMin.getDouble(i), dMax.getDouble(i), dCode.getInt(i)))
            }
        }

        val todayMin = daily.firstOrNull()?.minC ?: cur.getDouble("temperature_2m")
        val todayMax = daily.firstOrNull()?.maxC ?: cur.getDouble("temperature_2m")

        return WeatherSnapshot(
            cityName = city.name,
            tempC = cur.getDouble("temperature_2m"),
            apparentC = cur.getDouble("apparent_temperature"),
            humidity = cur.getInt("relative_humidity_2m"),
            weatherCode = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            todayMinC = todayMin,
            todayMaxC = todayMax,
            fetchedAtMs = System.currentTimeMillis(),
            hourly = hourly,
            daily = daily,
        )
    }
}
