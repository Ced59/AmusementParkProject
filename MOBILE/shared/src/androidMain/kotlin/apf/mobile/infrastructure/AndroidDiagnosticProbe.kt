package apf.mobile.infrastructure

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.DiagnosticDeviceProfile
import apf.mobile.application.DiagnosticExitCounts
import apf.mobile.application.DiagnosticFrameSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Only invoked after explicit local Dev profiling consent. No logs, trace files or permissions. */
class AndroidDiagnosticProbe(private val activity: Activity) : DiagnosticDeviceProbe {
    override suspend fun profile(): DiagnosticDeviceProfile {
        val (pss, exits) = withContext(Dispatchers.IO) {
            val pss = try { Debug.getPss().takeIf { it > 0 } } catch (_: RuntimeException) { null }
            pss to historicalExits()
        }
        return DiagnosticDeviceProfile(pss, exits, sampleWindow())
    }

    private fun historicalExits(): DiagnosticExitCounts? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val manager = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val records = manager.getHistoricalProcessExitReasons(activity.packageName, 0, 16).take(16)
            DiagnosticExitCounts(records.size, records.count {
                it.reason == ApplicationExitInfo.REASON_CRASH || it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
            }, records.count { it.reason == ApplicationExitInfo.REASON_ANR })
        } catch (_: RuntimeException) {
            null
        }
    }

    /** At most ten seconds, 512 durations, no retention of FrameMetrics or view content. */
    private suspend fun sampleWindow(): DiagnosticFrameSummary? = withContext(Dispatchers.Main.immediate) {
        if (!activity.hasWindowFocus() || activity.isFinishing || activity.isDestroyed) return@withContext null
        val durations = ArrayList<Long>(512)
        var dropped = 0L
        var capped = false
        var focusLost = false
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropCount ->
            if (!activity.hasWindowFocus()) focusLost = true
            if (!focusLost) {
                dropped += dropCount.coerceAtLeast(0)
                val nanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (nanos >= 0) {
                    if (durations.size < 512) durations.add(nanos / 1_000)
                    else capped = true
                }
            }
        }
        val window = activity.window
        try {
            window.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
        } catch (_: RuntimeException) {
            return@withContext null
        }
        try {
            repeat(20) {
                delay(500)
                if (!activity.hasWindowFocus() || activity.isFinishing || activity.isDestroyed) focusLost = true
            }
        } finally {
            window.removeOnFrameMetricsAvailableListener(listener)
        }
        if (focusLost) null else DiagnosticFrameSummary.fromWindowSamples(durations, dropped, capped)
    }
}
