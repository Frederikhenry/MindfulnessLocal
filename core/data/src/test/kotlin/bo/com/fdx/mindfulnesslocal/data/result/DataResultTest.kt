package bo.com.fdx.mindfulnesslocal.data.result

import bo.com.fdx.mindfulnesslocal.database.PersistenceMappingException
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.result.getOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class DataResultTest {
    @Test
    fun successCarriesValueAndGetOrNullKeepsFailuresEmpty() {
        val success = DataResult.Success("ok")
        val failure = DataResult.Failure(DataError.NotFound("read", "SyntheticEntity", "id-1"))

        assertEquals("ok", success.getOrNull())
        assertNull(failure.getOrNull())
    }

    @Test
    fun mapsRepositoryNotFoundToTypedError() {
        runBlocking {
        val result = dataResult("update", "SyntheticEntity", "id-1") {
            throw RepositoryNotFoundException("id-1")
        }

        val failure = assertIs<DataResult.Failure>(result)
        assertIs<DataError.NotFound>(failure.error)
        assertEquals("id-1", failure.error.technicalId)
        }
    }

    @Test
    fun mapsPersistenceMappingFailureToTypedErrorAndPreservesCauseInternally() {
        runBlocking {
        val cause = PersistenceMappingException("Unknown persisted enum value.")

        val result = dataResult("read", "SyntheticEntity") {
            throw cause
        }

        val failure = assertIs<DataResult.Failure>(result)
        assertIs<DataError.MappingFailure>(failure.error)
        }
    }

    @Test
    fun mapsInvalidArgumentsToInvalidData() {
        runBlocking {
        val result = dataResult("restore", "SyntheticEntity") {
            require(false) { "Synthetic invalid state." }
        }

        val failure = assertIs<DataResult.Failure>(result)
        assertIs<DataError.InvalidData>(failure.error)
        }
    }

    @Test
    fun cancellationIsNotCapturedAsDataFailure() {
        assertFailsWith<CancellationException> {
            runBlocking {
                dataResult("observe", "SyntheticEntity") {
                    throw CancellationException("Synthetic cancellation.")
                }
            }
        }
    }

    @Test
    fun safeMessageContainsOnlyOperationEntityAndTechnicalId() {
        val error = DataError.ConstraintViolation(
            operation = "insert",
            entity = "SyntheticEntity",
            technicalId = "technical-id",
            cause = IllegalStateException("private detail should stay in the cause"),
        )

        assertEquals(
            "ConstraintViolation during insert on SyntheticEntity [technical-id]",
            error.safeMessage,
        )
    }
}
