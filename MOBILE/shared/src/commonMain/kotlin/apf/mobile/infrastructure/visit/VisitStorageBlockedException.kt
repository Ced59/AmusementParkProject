package apf.mobile.infrastructure.visit

import apf.mobile.application.VisitStorageBlockReason

/**
 * Thrown by [SqliteVisitSessionStore] at open when the durable session
 * database cannot be opened safely (IMP-032, MOB-VIS-08). The database
 * file has been left strictly untouched when this is thrown: the store
 * verifies identity, schema version and integrity with reads only, and
 * refuses BEFORE any write. The platform compositions catch this exact
 * exception and supply a [BlockedVisitSessions] port instead, so the
 * failure degrades the visit surface with an explanation instead of
 * crashing the whole composition at startup.
 */
internal class VisitStorageBlockedException(
    val reason: VisitStorageBlockReason,
) : Exception("visit_storage_blocked:${reason.name}")
