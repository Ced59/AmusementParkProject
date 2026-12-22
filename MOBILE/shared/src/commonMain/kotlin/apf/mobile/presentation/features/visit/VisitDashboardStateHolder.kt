package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.OfflineDownloads
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Field dashboard state (IMP-028): the shell-level owner of the single
 * [VisitSessionStateHolder] plus a local read of the installed pack
 * state. Hoisting the session holder here — instead of inside the
 * « Moi » screen as in IMP-027 — lets the home dashboard, the resume bar
 * on the other destinations and the downloads/catalogue surfaces all
 * consume the exact same instance, so their state can never diverge, and
 * lets a session be recovered at shell start (after a process kill,
 * MOB-APP-02) without opening any screen or pack first.
 *
 * The pack read of [load] is one-shot, but the pack can change during
 * the shell's lifetime (download, removal, expiry): [refreshPack]
 * re-reads it, and the dashboard panel calls it whenever the dashboard
 * becomes visible again, so returning Home never shows a stale pack
 * state.
 *
 * The session shown is always the one of THIS composition's verified
 * park ([parkName]): the active park of the visit, distinct from whatever
 * public park the user happens to browse in Explorer. Loading is local
 * reads only and creates nothing; navigation never touches the session.
 */
internal class VisitDashboardStateHolder(
    private val downloads: OfflineDownloads,
    private val scope: CoroutineScope,
) {
    val parkName: String get() = downloads.parkName

    /** The one session holder for the whole shell; null when the
     * composition supplies no visit port (production, non-pilot). */
    val sessionHolder: VisitSessionStateHolder? = downloads.visitSessions?.let { sessions ->
        VisitSessionStateHolder(sessions, VisitTarget.park(downloads.parkId), scope)
    }

    private val mutable = MutableStateFlow(VisitDashboardUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var closed = false

    fun load() {
        sessionHolder?.load()
        if (closed || !scope.isActive || state.value.packLoaded) return
        inspectPack()
    }

    /**
     * Re-reads the installed pack state even after a successful [load]
     * (IMP-028 review): a download, a removal or an expiry can happen
     * while the shell lives, and the dashboard must not keep showing
     * its startup snapshot. The dashboard panel calls this whenever it
     * becomes visible again; an inspection already in flight is not
     * duplicated. [load] itself keeps its one-shot contract.
     */
    fun refreshPack() {
        if (closed || !scope.isActive || job?.isActive == true) return
        inspectPack()
    }

    private fun inspectPack() {
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                when (val result = downloads.installed()) {
                    is CatalogResult.Data -> {
                        val copy = result.value
                        mutable.update {
                            it.copy(
                                packLoaded = true,
                                packExpiresAtUtc = copy?.expiresAtUtc,
                                packState = when {
                                    copy == null -> VisitPackState.ABSENT
                                    copy.usable && !copy.cleanupPending -> VisitPackState.READY
                                    else -> VisitPackState.UNAVAILABLE
                                },
                            )
                        }
                    }
                    else -> mutable.update { it.copy(packLoaded = true) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!closed) mutable.update { it.copy(packLoaded = true) }
            }
        }
    }

    fun close() {
        closed = true
        sessionHolder?.close()
        job?.cancel()
        mutable.value = VisitDashboardUiState()
    }
}
