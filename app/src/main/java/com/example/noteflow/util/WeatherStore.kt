package com.example.noteflow.util

import android.content.Context
import com.example.noteflow.network.WeatherApi
import java.time.LocalDate
import java.time.ZoneId

data class WeatherSnapshot(
    val city: String,
    val condition: String,
    val temperatureC: Int,
    val humidity: Int,
    val highC: Int,
    val lowC: Int,
    val forecast: String,
    val summary: String,
    val source: String,
    val updatedAt: Long,
)

/**
 * Main-app weather cache. Network fetching happens in WeatherApi/Worker; the
 * provider only reads this cache. If the network is unavailable we retain the
 * last network snapshot, or use a deterministic simulated fallback.
 */
object WeatherStore {

    private const val PREFS_NAME = "main_weather"

    suspend fun refresh(context: Context): WeatherSnapshot {
        val fresh = runCatching { WeatherApi.fetch() }.getOrNull()
        if (fresh != null) {
            save(context, fresh)
            return fresh
        }
        return snapshot(context)
    }

    fun snapshot(context: Context): WeatherSnapshot {
        val preferences = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preferences.getLong(KEY_UPDATED_AT, 0L) > 0L) {
            return WeatherSnapshot(
                city = preferences.getString(KEY_CITY, null) ?: "杭州",
                condition = preferences.getString(KEY_CONDITION, null) ?: "多云",
                temperatureC = preferences.getInt(KEY_TEMPERATURE, 20),
                humidity = preferences.getInt(KEY_HUMIDITY, 60),
                highC = preferences.getInt(KEY_HIGH, 24),
                lowC = preferences.getInt(KEY_LOW, 15),
                forecast = preferences.getString(KEY_FORECAST, null).orEmpty(),
                summary = preferences.getString(KEY_SUMMARY, null).orEmpty(),
                source = preferences.getString(KEY_SOURCE, null) ?: "cache",
                updatedAt = preferences.getLong(KEY_UPDATED_AT, 0L),
            )
        }
        return fallback()
    }

    private fun save(context: Context, weather: WeatherSnapshot) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CITY, weather.city)
            .putString(KEY_CONDITION, weather.condition)
            .putInt(KEY_TEMPERATURE, weather.temperatureC)
            .putInt(KEY_HUMIDITY, weather.humidity)
            .putInt(KEY_HIGH, weather.highC)
            .putInt(KEY_LOW, weather.lowC)
            .putString(KEY_FORECAST, weather.forecast)
            .putString(KEY_SUMMARY, weather.summary)
            .putString(KEY_SOURCE, weather.source)
            .putLong(KEY_UPDATED_AT, weather.updatedAt)
            .apply()
    }

    private fun fallback(): WeatherSnapshot {
        val today = LocalDate.now()
        val conditions = listOf("晴", "多云", "小雨", "阴")
        val condition = conditions[(today.dayOfYear - 1) % conditions.size]
        val temperature = 18 + (today.dayOfYear * 3) % 12
        val high = temperature + 4
        val low = temperature - 4
        return WeatherSnapshot(
            city = "杭州",
            condition = condition,
            temperatureC = temperature,
            humidity = 45 + (today.dayOfYear * 7) % 30,
            highC = high,
            lowC = low,
            forecast = "今天 $condition $high°/$low°",
            summary = "$condition ${temperature}°C",
            source = "fallback",
            updatedAt = today.atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli(),
        )
    }

    private const val KEY_CITY = "city"
    private const val KEY_CONDITION = "condition"
    private const val KEY_TEMPERATURE = "temperature"
    private const val KEY_HUMIDITY = "humidity"
    private const val KEY_HIGH = "high"
    private const val KEY_LOW = "low"
    private const val KEY_FORECAST = "forecast"
    private const val KEY_SUMMARY = "summary"
    private const val KEY_SOURCE = "source"
    private const val KEY_UPDATED_AT = "updated_at"
}
