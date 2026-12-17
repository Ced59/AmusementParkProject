package apf.mobile.infrastructure.pack.local

import android.content.Context
import apf.mobile.infrastructure.contract.pack.*
import java.io.File

/** Android composition only. Durable lifecycle is shared with iOS. */
internal class AndroidPilotPackStore(
    context: Context,
    scope: PackChoiceScope,
    trust: () -> PackTrustSnapshot,
    policy: (Long) -> PackValidationContext,
    leasePolicy: ((Long, kotlin.time.Instant) -> PackValidationContext)? = null,
    leaseIssuance: (() -> Pair<kotlin.time.Instant, Long>?)? = null,
    deviceKeySha256: () -> String? = { null },
    anchoredNow: () -> PilotTrustedTime? = { null },
) : ManagedLocalPilotPackStore by androidPilotStore(context, scope, trust, policy, leasePolicy, leaseIssuance, deviceKeySha256, anchoredNow)

private fun androidPilotStore(context: Context, scope: PackChoiceScope, trust: () -> PackTrustSnapshot,
                              policy: (Long) -> PackValidationContext,
                              leasePolicy: ((Long, kotlin.time.Instant) -> PackValidationContext)?,
                              leaseIssuance: (() -> Pair<kotlin.time.Instant, Long>?)?,
                              deviceKeySha256: () -> String?,
                              anchoredNow: () -> PilotTrustedTime?): ManagedLocalPilotPackStore {
    val app = context.applicationContext
    require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    return DurablePilotPackStore(AndroidPilotPrivateFile(app.noBackupFilesDir.canonicalFile),
        scope, "android", trust, policy, ::AndroidPackSignatureVerifier, AndroidLocalPackGzipDecoder,
        { file, readOnly, registry ->
        if (registry) AndroidLocalPackSqliteConnection.openRegistry(File(file.path))
        else AndroidLocalPackSqliteConnection.open(File(file.path), readOnly)
        }, leasePolicy, leaseIssuance, deviceKeySha256, anchoredNow = anchoredNow)
}
