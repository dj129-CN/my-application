package com.example.noteflow.network

import com.example.noteflow.util.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Fixed-city weather using wttr.in's public JSON endpoint. No API key is needed.
 * A failure is handled by WeatherStore's cached/simulated fallback.
 */
object WeatherApi {

    private const val CITY = "Hangzhou"
    private const val DISPLAY_CITY = "杭州"

    suspend fun fetch(): WeatherSnapshot = withContext(Dispatchers.IO) {
        val encodedCity = URLEncoder.encode(CITY, StandardCharsets.UTF_8.name())
        val connection = (URL("https://wttr.in/$encodedCity?format=j1")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NoteFlow-Android")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("Weather HTTP $status")
            val text = connection.inputStream.bufferedReader(StandardCharsets.UTF_8)
                .use { it.readText() }
            parse(JSONObject(text))
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(root: JSONObject): WeatherSnapshot {
        val current = root.getJSONArray("current_condition").getJSONObject(0)
        val conditionRaw = current.getJSONArray("weatherDesc").getJSONObject(0)
            .optString("value", "Unknown")
        val temperature = current.optString("temp_C").toIntOrNull()
            ?: error("Missing temperature")
        val humidity = current.optString("humidity").toIntOrNull() ?: 0
        val days = root.optJSONArray("weather") ?: JSONArray()
        val today = days.optJSONObject(0)
        val tomorrow = days.optJSONObject(1)
        val high = today?.optString("maxtempC")?.toIntOrNull() ?: temperature
        val low = today?.optString("mintempC")?.toIntOrNull() ?: temperature
        val tomorrowHigh = tomorrow?.optString("maxtempC")?.toIntOrNull() ?: high
        val tomorrowLow = tomorrow?.optString("mintempC")?.toIntOrNull() ?: low
        val todayCondition = conditionOf(today, conditionRaw)
        val tomorrowCondition = conditionOf(tomorrow, "多云")
        val condition = translate(conditionRaw)
        return WeatherSnapshot(
            city = DISPLAY_CITY,
            condition = condition,
            temperatureC = temperature,
            humidity = humidity,
            highC = high,
            lowC = low,
            forecast = "今天 $todayCondition $high°/$low° · 明天 $tomorrowCondition $tomorrowHigh°/$tomorrowLow°",
            summary = "$condition ${temperature}°C",
            source = "wttr.in",
            updatedAt = System.currentTimeMillis(),
        )
    }

    private fun conditionOf(day: JSONObject?, fallback: String): String {
        val hourly = day?.optJSONArray("hourly") ?: return translate(fallback)
        val noon = hourly.optJSONObject(minOf(4, hourly.length() - 1)) ?: return translate(fallback)
        val desc = noon.optJSONArray("weatherDesc")?.optJSONObject(0)
            ?.optString("value", fallback) ?: fallback
        return translate(desc)
    }

    private fun translate(raw: String): String {
        val value = raw.lowercase()
        return when {
            value.contains("thunder") -> "雷阵雨"
            value.contains("snow") || value.contains("sleet") -> "雪"
            value.contains("rain") || value.contains("drizzle") || value.contains("shower") -> "雨"
            value.contains("fog") || value.contains("mist") -> "雾"
            value.contains("haze") || value.contains("smoke") -> "霾"
            value.contains("overcast") -> "阴"
            value.contains("cloud") -> "多云"
            value.contains("sunny") || value.contains("clear") -> "晴"
            else -> "多云"
        }
    }
}
