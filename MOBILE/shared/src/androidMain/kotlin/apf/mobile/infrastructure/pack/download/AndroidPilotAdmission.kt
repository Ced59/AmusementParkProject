package apf.mobile.infrastructure.pack.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import apf.mobile.infrastructure.pack.local.PackNetwork

/** Synchronous bounded reads for the existing per-chunk admission callback.
 * Only Dev can use this adapter. No network request, background monitoring,
 * location, SSID, carrier identity or new runtime permission prompt.
 */
internal class AndroidPilotAdmission(context: Context) {
    private val app = context.applicationContext

    init {
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    }

    fun sample(allowMetered: Boolean): PilotPackAdmission {
        val network = try {
            val manager = app.getSystemService(ConnectivityManager::class.java)
            if (manager == null) PackNetwork.UNKNOWN else {
                val active = manager.activeNetwork
                if (active == null) PackNetwork.OFFLINE else {
                    val caps = manager.getNetworkCapabilities(active)
                    // Never use stale capabilities if default network changed while reading.
                    classifyPilotNetwork(true,
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                        manager.activeNetwork == active)
                }
            }
        } catch (_: Exception) {
            PackNetwork.UNKNOWN
        }
        val free = try {
            // Same private filesystem as DurablePilotPackStore and staging.
            StatFs(app.noBackupFilesDir.canonicalPath).availableBytes.takeIf { it >= 0L }
        } catch (_: Exception) {
            null
        }
        return PilotPackAdmission(network, allowMetered, free)
    }
}

/** Android capability classification, separate from the OS call for unit tests.
 * Unknown is never promoted to Wi-Fi or unmetered; transport type is insufficient.
 */
internal fun classifyPilotNetwork(
    hasActive: Boolean,
    validatedInternet: Boolean,
    notMetered: Boolean?,
    sameNetwork: Boolean,
): PackNetwork = when {
    !sameNetwork -> PackNetwork.UNKNOWN
    !hasActive -> PackNetwork.OFFLINE
    !validatedInternet || notMetered == null -> PackNetwork.UNKNOWN
    notMetered -> PackNetwork.UNMETERED
    else -> PackNetwork.METERED
}
