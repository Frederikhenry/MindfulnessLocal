package bo.com.fdx.mindfulnesslocal.backup

enum class BackupErrorCode {
    UnsupportedFormat, UnsupportedContract, UnsupportedSchema, CorruptArchive,
    ChecksumMismatch, MissingRequiredFile, UnexpectedFile, InvalidJson,
    InvalidRecord, DuplicateIdentity, BrokenReference, LimitExceeded,
    DestinationWriteFailure, SourceReadFailure, InsufficientStorage, StagingFailure, RestoreFailure,
}

class PortableBackupException(
    val code: BackupErrorCode,
    val safeMessage: String,
    cause: Throwable? = null,
) : IllegalArgumentException(safeMessage, cause)

fun backupFailure(code: BackupErrorCode, safeMessage: String, cause: Throwable? = null): Nothing =
    throw PortableBackupException(code, safeMessage, cause)
