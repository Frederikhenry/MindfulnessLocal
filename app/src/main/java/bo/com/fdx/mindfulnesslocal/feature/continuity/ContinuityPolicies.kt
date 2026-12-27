package bo.com.fdx.mindfulnesslocal.feature.continuity

object ContinuityRevisionPolicy {
    fun next(current: Long): Long? = if (current == Long.MAX_VALUE) null else current + 1L

    fun hasPendingChanges(dataRevision: Long, lastBackedUpRevision: Long): Boolean =
        dataRevision > lastBackedUpRevision
}

object ContinuityRetentionPolicy {
    fun deletions(
        validBackupsNewestFirst: List<AutomaticBackupCandidate>,
        retentionCount: Int,
    ): List<AutomaticBackupCandidate> =
        if (validBackupsNewestFirst.size <= retentionCount.coerceIn(1, 5)) {
            emptyList()
        } else {
            validBackupsNewestFirst.drop(retentionCount.coerceIn(1, 5))
        }
}
