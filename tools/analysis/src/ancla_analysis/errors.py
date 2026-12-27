"""Typed errors for strictly read-only isolated Ancla usage analysis."""


class AnalysisError(Exception):
    """Base error raised by read-only Ancla usage analysis."""


class SchemaValidationError(AnalysisError):
    """Raised when an isolated database violates Room Schema v2 or integrity constraints."""


class BackupValidationError(AnalysisError):
    """Raised when a portable backup archive violates D7 v1 format or Data Contract 1.0.0."""


class PrivacyViolationError(AnalysisError):
    """Raised if an output designated as sanitized retains disallowed private tokens."""
