package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*

/** iOS composition of the same durable lifecycle; only the private file and
 * SQLite adapters differ from Android. No production trust or UI wiring yet.
 */
internal class IosPilotPackStore(
    scope: PackChoiceScope,
    trust: () -> PackTrustSnapshot,
    policy: (Long) -> PackValidationContext,
) : ManagedLocalPilotPackStore by DurablePilotPackStore(IosPilotPrivateFile.devBase(), scope, "ios",
    trust, policy, ::IosPackSignatureVerifier, IosLocalPackGzipDecoder,
    { file, readOnly, _ -> IosLocalPackSqliteConnection.open(file.path, readOnly) })
