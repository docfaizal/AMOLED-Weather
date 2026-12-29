package io.github.docfaizal.amoledweather

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val io = Executors.newSingleThreadExecutor()

    private lateinit var tvGreeting: TextView
    private lateinit var tvTemp: TextView
    private lateinit var tvCity: TextView
    private lateinit var tvCondition: TextView
    private lateinit var tvMeta: TextView
    private lateinit var ivIcon: ImageView
    private lateinit var llHourly: LinearLayout
    private lateinit var llDaily: LinearLayout
    private lateinit var etGreetingName: EditText
    private lateinit var swFahrenheit: Switch
    private lateinit var swRefresh2h: Switch
    private lateinit var swFlatBg: Switch
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        setContentView(R.layout.activity_main)

        tvGreeting = findViewById(R.id.tv_greeting)
        tvTemp = findViewById(R.id.tv_temp)
        tvCity = findViewById(R.id.tv_city)
        tvCondition = findViewById(R.id.tv_condition)
        tvMeta = findViewById(R.id.tv_meta)
        ivIcon = findViewById(R.id.iv_icon)
        llHourly = findViewById(R.id.ll_hourly)
        llDaily = findViewById(R.id.ll_daily)
        etGreetingName = findViewById(R.id.et_greeting_name)
        swFahrenheit = findViewById(R.id.sw_fahrenheit)
        swRefresh2h = findViewById(R.id.sw_refresh_2h)
        swFlatBg = findViewById(R.id.sw_flat_bg)
        tvStatus = findViewById(R.id.tv_status)

        etGreetingName.setText(WeatherStore.getGreetingName(this))
        swFahrenheit.isChecked = WeatherStore.useFahrenheit(this)
        swRefresh2h.isChecked = WeatherStore.isRefresh2hEnabled(this)
        swFlatBg.isChecked = WeatherStore.isFlatBlack(this)

        findViewById<Button>(R.id.btn_pick_city).setOnClickListener { showCitySearchDialog() }
        findViewById<Button>(R.id.btn_refresh).setOnClickListener { refreshNow() }
        findViewById<Button>(R.id.btn_save_name).setOnClickListener {
            WeatherStore.setGreetingName(this, etGreetingName.text.toString())
            renderUi()
            WeatherWidgetProvider.renderAll(this)
            toast("Greeting saved")
        }

        swFahrenheit.setOnCheckedChangeListener { _, checked ->
            WeatherStore.setUseFahrenheit(this, checked)
            renderUi()
            WeatherWidgetProvider.renderAll(this)
        }
        swRefresh2h.setOnCheckedChangeListener { _, checked ->
            WeatherStore.setRefresh2hEnabled(this, checked)
            RefreshJobService.syncSchedule(this)
            toast(if (checked) "Smart 2h refresh ON (battery-friendly)" else "Manual refresh only (0 bg wakeups)")
        }
        swFlatBg.setOnCheckedChangeListener { _, checked ->
            WeatherStore.setFlatBlack(this, checked)
            WeatherWidgetProvider.renderAll(this)
        }

        renderUi()
        val snap = WeatherStore.getSnapshot(this)
        if (WeatherStore.getCity(this) != null &&
            (snap == null || System.currentTimeMillis() - snap.fetchedAtMs > 30 * 60_000L)
        ) {
            refreshNow()
        }
    }

    private fun refreshNow() {
        val city = WeatherStore.getCity(this)
        if (city == null) {
            tvStatus.text = "Pick a city first."
            showCitySearchDialog()
            return
        }
        tvStatus.text = "Fetching ${city.name}…"
        io.execute {
            val ok = WeatherWidgetProvider.refreshSync(applicationContext)
            runOnUiThread {
                renderUi()
                tvStatus.text = if (ok) {
                    "Updated via Open-Meteo (zero GPS)"
                } else {
                    "Failed: ${WeatherStore.getLastError(this) ?: "Unknown error"}"
                }
            }
        }
    }

    private fun showCitySearchDialog() {
        val input = EditText(this).apply {
            hint = "e.g. Mumbai, Bengaluru, Delhi"
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF777777.toInt())
            setSingleLine(true)
            setPadding(48, 32, 48, 32)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Search city (no GPS)")
            .setView(input)
            .setPositiveButton("Search") { _, _ ->
                val q = input.text.toString().trim()
                if (q.length < 2) {
                    toast("Type at least 2 letters")
                    return@setPositiveButton
                }
                tvStatus.text = "Searching \"$q\"…"
                io.execute {
                    try {
                        val results = OpenMeteoClient.searchCities(q)
                        runOnUiThread {
                            if (results.isEmpty()) {
                                tvStatus.text = "No matching cities found."
                                toast("No cities found")
                            } else {
                                showCityPicker(results)
                            }
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            tvStatus.text = "Search error: ${e.message}"
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCityPicker(cities: List<City>) {
        val labels = cities.map { it.displayLabel }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Select city")
            .setItems(labels) { _, which ->
                val chosen = cities[which]
                WeatherStore.saveCity(this, chosen)
                RefreshJobService.syncSchedule(this)
                refreshNow()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderUi() {
        val useF = WeatherStore.useFahrenheit(this)
        tvGreeting.text = WeatherFormat.greeting(WeatherStore.getGreetingName(this))
        val snap = WeatherStore.getSnapshot(this)
        val city = WeatherStore.getCity(this)

        if (snap == null) {
            tvTemp.text = "--°"
            tvCity.text = city?.displayLabel ?: "No city selected"
            tvCondition.text = "Tap \"Pick City\" to begin"
            tvMeta.text = "Free Open-Meteo · No GPS · Zero ads"
            ivIcon.setImageResource(R.drawable.ic_wx_partly_day)
            llHourly.removeAllViews()
            llDaily.removeAllViews()
            return
        }

        tvTemp.text = WeatherFormat.formatTemp(snap.tempC, useF)
        tvCity.text = snap.cityName
        tvCondition.text = WeatherFormat.conditionLabel(snap.weatherCode)
        val hi = WeatherFormat.formatTemp(snap.todayMaxC, useF)
        val lo = WeatherFormat.formatTemp(snap.todayMinC, useF)
        val feel = WeatherFormat.formatTemp(snap.apparentC, useF)
        val age = WeatherFormat.relativeAge(snap.fetchedAtMs)
        tvMeta.text = "H:$hi  L:$lo  ·  Feels $feel  ·  ${snap.humidity}% RH  ·  $age"
        ivIcon.setImageResource(WeatherFormat.iconRes(snap.weatherCode, snap.isDay))

        // Hourly strip
        llHourly.removeAllViews()
        for (h in snap.hourly.take(18)) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
            }
            val tTime = TextView(this).apply {
                text = h.timeLabel
                textSize = 11f
                setTextColor(0xFF999999.toInt())
                gravity = Gravity.CENTER
            }
            val iv = ImageView(this).apply {
                setImageResource(WeatherFormat.iconRes(h.weatherCode, true))
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                    topMargin = dp(6)
                    bottomMargin = dp(6)
                }
            }
            val tTemp = TextView(this).apply {
                text = WeatherFormat.formatTemp(h.tempC, useF)
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }
            col.addView(tTime)
            col.addView(iv)
            col.addView(tTemp)
            llHourly.addView(col)
        }

        // 7-day rows
        llDaily.removeAllViews()
        for ((idx, d) in snap.daily.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(10))
            }
            val tDay = TextView(this).apply {
                text = d.dayLabel
                textSize = 14f
                setTextColor(if (idx == 0) Color.WHITE else 0xFFCCCCCC.toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
            }
            val iv = ImageView(this).apply {
                setImageResource(WeatherFormat.iconRes(d.weatherCode, true))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            }
            val tCond = TextView(this).apply {
                text = WeatherFormat.conditionLabel(d.weatherCode)
                textSize = 12f
                setTextColor(0xFF888888.toInt())
                setPadding(dp(10), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.8f)
            }
            val tRange = TextView(this).apply {
                text = "${WeatherFormat.formatTemp(d.minC, useF)}  /  ${WeatherFormat.formatTemp(d.maxC, useF)}"
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.END
            }
            row.addView(tDay)
            row.addView(iv)
            row.addView(tCond)
            row.addView(tRange)
            llDaily.addView(row)

            if (idx < snap.daily.lastIndex) {
                llDaily.addView(View(this).apply {
                    setBackgroundColor(0xFF1A1A1A.toInt())
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                })
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
