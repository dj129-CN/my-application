package com.example.noteflow.data.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.noteflow.provider.TodoContentProvider
import com.example.noteflow.util.WeatherStore
import kotlinx.coroutines.CancellationException

class WeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            WeatherStore.refresh(applicationContext)
            TodoContentProvider.notifyWeatherChanged(applicationContext)
            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Log.w(TAG, "Weather refresh failed; keeping cached fallback", throwable)
            Result.success()
        }
    }

    private companion object {
        const val TAG = "WeatherSyncWorker"
    }
}
