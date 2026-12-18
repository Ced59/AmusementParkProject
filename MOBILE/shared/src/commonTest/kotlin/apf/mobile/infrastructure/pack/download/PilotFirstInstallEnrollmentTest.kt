package apf.mobile.infrastructure.pack.download

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PilotFirstInstallEnrollmentTest {
    private class History {
        var bytes: ByteArray? = null
        var priorEvidence = false
        var initializeCalls = 0
        var initializeResult = true
        val enrollment = PilotFirstInstallEnrollment(
            readAuthenticated = { bytes?.copyOf() },
            initializeNewInstallation = {
                initializeCalls++
                if (initializeResult) bytes = byteArrayOf()
                initializeResult
            },
            hasPriorInstallationEvidence = { priorEvidence },
        )
    }

    @Test fun freshInstallationInitializesOnceAndIsIdempotent() = runTest {
        val history = History()
        assertTrue(history.enrollment.ensureWithdrawalHistory())
        assertEquals(1, history.initializeCalls)
        assertTrue(history.bytes!!.isEmpty())
        // Authenticated empty sentinel: enrolment again never reinitializes.
        assertTrue(history.enrollment.ensureWithdrawalHistory())
        assertEquals(1, history.initializeCalls)
    }

    @Test fun missingHistoryWithPriorEvidenceIsNeverReset() = runTest {
        val history = History()
        history.priorEvidence = true
        assertFalse(history.enrollment.ensureWithdrawalHistory())
        assertEquals(0, history.initializeCalls)
        assertNull(history.bytes)
    }

    @Test fun existingHistoryWithPriorEvidenceIsLeftUntouched() = runTest {
        val history = History()
        history.bytes = "receipt".encodeToByteArray()
        history.priorEvidence = true
        assertTrue(history.enrollment.ensureWithdrawalHistory())
        assertEquals(0, history.initializeCalls)
        assertEquals("receipt", history.bytes!!.decodeToString())
    }

    @Test fun failedOrUnprovenInitializationFailsClosed() = runTest {
        val history = History()
        history.initializeResult = false
        assertFalse(history.enrollment.ensureWithdrawalHistory())
        assertNull(history.bytes)
        // Initialization reporting success without an authenticated read
        // (e.g. locked keychain) is still unproven.
        val unproven = PilotFirstInstallEnrollment(
            readAuthenticated = { null },
            initializeNewInstallation = { true },
            hasPriorInstallationEvidence = { false },
        )
        assertFalse(unproven.ensureWithdrawalHistory())
    }

    @Test fun concurrentEnrolmentCommitIsAcceptedByAuthenticatedRead() = runTest {
        val history = History()
        val enrollment = PilotFirstInstallEnrollment(
            readAuthenticated = { history.bytes?.copyOf() },
            initializeNewInstallation = {
                history.bytes = byteArrayOf() // committed by the other enrolment
                false
            },
            hasPriorInstallationEvidence = { false },
        )
        assertTrue(enrollment.ensureWithdrawalHistory())
    }

    @Test fun enrolmentInitializesHistoryBeforeExposingAnyKey() = runTest {
        val history = History()
        val order = mutableListOf<String>()
        val androidLike = PilotEnrollment(PilotFirstInstallEnrollment(
            readAuthenticated = { history.bytes?.copyOf() },
            initializeNewInstallation = {
                order += "history"
                history.bytes = byteArrayOf()
                true
            },
            hasPriorInstallationEvidence = { false },
        )) { order += "key"; "public-key" }
        assertEquals("public-key", androidLike.enrollFirstInstallation())
        assertEquals(listOf("history", "key"), order)

        // iOS-like: no device key, enrolment only initializes the history.
        val iosHistory = History()
        assertNull(PilotEnrollment(iosHistory.enrollment).enrollFirstInstallation())
        assertEquals(1, iosHistory.initializeCalls)
    }

    @Test fun refusedEnrolmentNeverCreatesOrShowsAKey() = runTest {
        val history = History()
        history.priorEvidence = true
        var keyCalls = 0
        val enrollment = PilotEnrollment(history.enrollment) { keyCalls++; "public-key" }
        var failed = false
        try { enrollment.enrollFirstInstallation() }
        catch (_: IllegalStateException) { failed = true }
        assertTrue(failed)
        assertEquals(0, keyCalls)
        assertEquals(0, history.initializeCalls)
    }
}
