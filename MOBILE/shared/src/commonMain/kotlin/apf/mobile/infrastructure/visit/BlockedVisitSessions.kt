package apf.mobile.infrastructure.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitClock
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.application.VisitSessions
import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitTarget
import kotlin.time.Instant

/**
 * [VisitSessions] supplied when the durable session database could not
 * be opened safely (IMP-032, MOB-VIS-08): written by a newer build, or
 * damaged. Every read and mutation refuses and NOTHING is ever written —
 * the stored visits stay exactly as they are on the device, never an
 * automatic reset — while [storageBlockReason] lets presentation explain
 * the state and its recovery path (update the app for a newer schema;
 * preserved data for a damaged file) instead of the visit surface
 * silently vanishing. The clock still answers, so date derivations keep
 * one source; it is never used to stamp a write, since there are none.
 */
internal class BlockedVisitSessions(
    private val clock: VisitClock,
    private val reason: VisitStorageBlockReason,
) : VisitSessions {
    override fun storageBlockReason(): VisitStorageBlockReason = reason

    override suspend fun current(): CatalogResult<VisitSession?> = CatalogResult.InvalidResponse

    override suspend fun start(target: VisitTarget): CatalogResult<VisitSession> =
        CatalogResult.InvalidResponse

    override suspend fun pause(sessionId: String): CatalogResult<VisitSession> =
        CatalogResult.InvalidResponse

    override suspend fun resume(sessionId: String): CatalogResult<VisitSession> =
        CatalogResult.InvalidResponse

    override suspend fun finish(sessionId: String): CatalogResult<VisitSession> =
        CatalogResult.InvalidResponse

    override suspend fun reopen(sessionId: String): CatalogResult<VisitSession> =
        CatalogResult.InvalidResponse

    override suspend fun finishedSessions(): CatalogResult<List<VisitSession>> =
        CatalogResult.InvalidResponse

    override fun now(): Instant = clock.now()

    override suspend fun recordEntry(sessionId: String, itemId: String, itemName: String,
                                     kind: VisitEntryKind,
                                     gestureId: String): CatalogResult<VisitJournalEntry> =
        CatalogResult.InvalidResponse

    override suspend fun removeEntry(entryId: String): CatalogResult<VisitJournalEntry> =
        CatalogResult.InvalidResponse

    override suspend fun correctEntryTime(entryId: String, hour: Int,
                                          minute: Int): VisitCorrectionResult =
        VisitCorrectionResult.Refused

    override suspend fun entries(sessionId: String): CatalogResult<List<VisitJournalEntry>> =
        CatalogResult.InvalidResponse

    override fun localUtcOffsetMinutesAt(instant: Instant): Int = clock.utcOffsetMinutesAt(instant)
}
