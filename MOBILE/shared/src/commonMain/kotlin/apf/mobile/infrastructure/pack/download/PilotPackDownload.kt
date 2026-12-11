package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.pack.local.LocalPackEvidence
import apf.mobile.infrastructure.pack.local.PreparedLocalPack

/** Verified during transport, not permission to commit or read the pack later. */
internal data class PilotPackDownload(val evidence: LocalPackEvidence, val prepared: PreparedLocalPack)
