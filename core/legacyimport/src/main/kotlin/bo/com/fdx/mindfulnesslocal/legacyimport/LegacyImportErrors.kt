package bo.com.fdx.mindfulnesslocal.legacyimport

enum class LegacyImportErrorCode {
    UnsupportedImportFormat,
    InvalidPackage,
    ChecksumMismatch,
    UnsafePackage,
    MissingRequiredFile,
    InvalidRecord,
    TooManyRows,
    FileTooLarge,
    InvalidTimezone,
    ReadFailure,
    StorageError,
    StalePlan,
    AmbiguousMidnight,
    MissingDuration,
    InvalidDuration,
    InvalidDate,
    UnmappedTechnique,
    UnmappedObservation,
    ConflictingDifficulty,
    DuplicateSourceReference,
    PotentialDuplicate,
    BatchAlreadyImported,
    StagingFailure,
    SafetyBackupFailure,
    ImportTransactionFailure,
}

class LegacyImportException(
    val code: LegacyImportErrorCode,
    message: String = "No se pudo leer el paquete.",
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)
