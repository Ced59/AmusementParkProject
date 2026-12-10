package apf.mobile.infrastructure.contract.pack

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Android elapsedRealtime includes deep sleep. BOOT_COUNT distinguishes OS
 * boots on the same device; never transfer anchors through backup or migration.
 * An unavailable platform counter fails closed. This is not a UTC time source.
 */
internal class AndroidPilotMonotonicSource(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    fun sample(): PilotMonotonicSample? = try {
        val boot = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT)
        val elapsed = SystemClock.elapsedRealtime()
        if (boot < 0 || elapsed < 0) null else PilotMonotonicSample("android:$boot", elapsed)
    } catch (_: Exception) {
        null
    }
}
