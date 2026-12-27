package bo.com.fdx.mindfulnesslocal.feature.continuity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuityPoliciesTest {
    @Test
    fun revisionOnlyMovesForwardAndHandlesOverflow() {
        assertEquals(1L, ContinuityRevisionPolicy.next(0L))
        assertNull(ContinuityRevisionPolicy.next(Long.MAX_VALUE))
        assertTrue(ContinuityRevisionPolicy.hasPendingChanges(2L, 1L))
        assertFalse(ContinuityRevisionPolicy.hasPendingChanges(2L, 2L))
    }

    @Test
    fun retentionKeepsFiveNewestAndReturnsOnlyValidatedOlderBackups() {
        val candidates = (0..5).map { index ->
            AutomaticBackupCandidate(
                documentId = "doc-$index",
                displayName = "Ancla-auto-$index.zip",
                createdAt = "2026-08-0${6 - index}T12:00:00Z",
                byteSize = 100L + index,
                sha256 = "hash-$index",
                activeSessions = index,
                trashedSessions = 0,
            )
        }
        assertEquals(listOf("doc-5"), ContinuityRetentionPolicy.deletions(candidates, 5).map { it.documentId })
        assertTrue(ContinuityRetentionPolicy.deletions(candidates.take(5), 5).isEmpty())
    }
}
