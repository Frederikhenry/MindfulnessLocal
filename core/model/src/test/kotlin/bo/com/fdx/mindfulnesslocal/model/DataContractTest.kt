package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class DataContractTest {
    private val validSessionGoldens = listOf(
        "meditation_session_date_only.json",
        "meditation_session_date_time.json",
        "meditation_session_incomplete.json",
        "meditation_session_nullable_fields.json",
    )

    @Test
    fun validGoldenFilesDeserialize() {
        validSessionGoldens.forEach { fileName ->
            DataContractJson.decode<MeditationSession>(golden(fileName))
        }
        DataContractJson.decode<SessionAssessment>(golden("assessment_before.json"))
        DataContractJson.decode<SessionAssessment>(golden("assessment_after.json"))
        DataContractJson.decode<CatalogItem>(golden("catalog_item.json"))
        DataContractJson.decode<Tag>(golden("tag.json"))
        goldenLines("session_observations.jsonl").forEach {
            DataContractJson.decode<SessionObservation>(it)
        }
    }

    @Test
    fun validGoldensRoundTripToCanonicalOutput() {
        validSessionGoldens.forEach { fileName ->
            assertEquals(golden(fileName), canonicalSession(fileName))
        }

        assertEquals(golden("assessment_before.json"), DataContractJson.encode(assessment("assessment_before.json")))
        assertEquals(golden("assessment_after.json"), DataContractJson.encode(assessment("assessment_after.json")))
        assertEquals(golden("catalog_item.json"), DataContractJson.encode(catalogItem()))
        assertEquals(golden("tag.json"), DataContractJson.encode(tag()))

        val canonicalJsonl = goldenLines("session_observations.jsonl")
            .map { DataContractJson.encode(DataContractJson.decode<SessionObservation>(it)) }
            .joinToString("\n")
        assertEquals(golden("session_observations.jsonl"), canonicalJsonl)
    }

    @Test
    fun stableFieldNamesAreExplicit() {
        val keys = DataContractJson.json.parseToJsonElement(
            golden("meditation_session_date_time.json"),
        ).jsonObject.keys

        assertEquals(
            setOf(
                "id",
                "localDate",
                "startedAt",
                "endedAt",
                "timePrecision",
                "zoneId",
                "plannedDurationSeconds",
                "actualDurationSeconds",
                "techniqueId",
                "status",
                "shortNote",
                "gratitudeText",
                "source",
                "sourceReference",
                "createdAt",
                "updatedAt",
                "deletedAt",
                "schemaVersion",
            ),
            keys,
        )
    }

    @Test
    fun enumWireNamesAreStableAndConceptualStatesAreAdmitted() {
        val session = DataContractJson.json.parseToJsonElement(
            golden("meditation_session_date_time.json"),
        ).jsonObject
        val before = DataContractJson.json.parseToJsonElement(golden("assessment_before.json")).jsonObject
        val catalog = DataContractJson.json.parseToJsonElement(golden("catalog_item.json")).jsonObject
        val observation = DataContractJson.json.parseToJsonElement(
            goldenLines("session_observations.jsonl").first(),
        ).jsonObject

        assertEquals("DATE_TIME", session.getValue("timePrecision").jsonPrimitive.content)
        assertEquals("COMPLETED", session.getValue("status").jsonPrimitive.content)
        assertEquals("SYNTHETIC_FIXTURE", session.getValue("source").jsonPrimitive.content)
        assertEquals("BEFORE", before.getValue("moment").jsonPrimitive.content)
        assertEquals("TECHNIQUE", catalog.getValue("category").jsonPrimitive.content)
        assertEquals("CONTEXT", observation.getValue("category").jsonPrimitive.content)
        assertEquals("FREE_TEXT", observation.getValue("source").jsonPrimitive.content)

        assertTrue(SessionStatus.entries.containsAll(
            listOf(
                SessionStatus.DRAFT,
                SessionStatus.RUNNING,
                SessionStatus.PAUSED,
                SessionStatus.COMPLETED,
                SessionStatus.INTERRUPTED,
                SessionStatus.CANCELLED,
                SessionStatus.INCOMPLETE,
            ),
        ))
    }

    @Test
    fun explicitNullsAreEncoded() {
        val jsonObject = DataContractJson.json.parseToJsonElement(
            golden("meditation_session_nullable_fields.json"),
        ).jsonObject
        val decoded = session("meditation_session_nullable_fields.json")

        assertEquals(JsonNull, jsonObject.getValue("plannedDurationSeconds"))
        assertEquals(JsonNull, jsonObject.getValue("actualDurationSeconds"))
        assertEquals(JsonNull, jsonObject.getValue("techniqueId"))
        assertEquals(JsonNull, jsonObject.getValue("shortNote"))
        assertEquals(JsonNull, jsonObject.getValue("gratitudeText"))
        assertEquals(JsonNull, jsonObject.getValue("sourceReference"))
        assertNull(decoded.techniqueId)
        assertNull(decoded.shortNote)
        assertNull(decoded.gratitudeText)
    }

    @Test
    fun datesInstantsUuidAndVersionUseStableTextFormats() {
        val jsonObject = DataContractJson.json.parseToJsonElement(
            golden("meditation_session_date_time.json"),
        ).jsonObject
        val decoded = session("meditation_session_date_time.json")

        assertEquals(JsonPrimitive(decoded.id.value), jsonObject.getValue("id"))
        UUID.fromString(decoded.id.value)
        assertEquals("2024-05-11", jsonObject.getValue("localDate").jsonPrimitive.content)
        assertEquals("2024-05-11T13:00:00Z", jsonObject.getValue("startedAt").jsonPrimitive.content)
        assertEquals("2024-05-11T13:15:00Z", jsonObject.getValue("endedAt").jsonPrimitive.content)
        assertEquals("America/La_Paz", jsonObject.getValue("zoneId").jsonPrimitive.content)
        assertEquals(DATA_CONTRACT_VERSION_TEXT, jsonObject.getValue("schemaVersion").jsonPrimitive.content)
        assertEquals(DataContractVersion.Current, decoded.schemaVersion)
    }

    @Test
    fun futureMinorUnknownFieldIsIgnored() {
        val decoded = DataContractJson.decode<MeditationSession>(
            golden("future_minor_unknown_field.json"),
        )

        assertEquals("10000000-0000-4000-8000-000000000005", decoded.id.value)
    }

    @Test
    fun unknownEnumValueIsRejected() {
        assertFailsWith<SerializationException> {
            DataContractJson.decode<MeditationSession>(golden("unknown_enum_value.json"))
        }
    }

    @Test
    fun malformedJsonIsRejected() {
        assertFailsWith<SerializationException> {
            DataContractJson.decode<MeditationSession>(golden("malformed.json"))
        }
    }

    @Test
    fun scoresOutsideRangeAreRejected() {
        assertFailsWith<DomainValidationException> {
            assessment("assessment_before.json").copy(moodScore = -1)
        }
        assertFailsWith<DomainValidationException> {
            assessment("assessment_before.json").copy(focusScore = 11)
        }
    }

    @Test
    fun validScoreBoundsAndNullsAreAccepted() {
        val before = assessment("assessment_before.json")
        val after = assessment("assessment_after.json")

        assertEquals(0, before.moodScore)
        assertEquals(10, before.stressScore)
        assertNull(before.anxietyScore)
        assertEquals(10, after.focusScore)
    }

    @Test
    fun negativeDurationIsRejectedAndNullDurationIsAccepted() {
        assertFailsWith<DomainValidationException> {
            session("meditation_session_date_time.json").copy(actualDurationSeconds = -1)
        }

        val nullable = session("meditation_session_nullable_fields.json")
        assertNull(nullable.plannedDurationSeconds)
        assertNull(nullable.actualDurationSeconds)
    }

    @Test
    fun dateOnlyRejectsStartedAtAndEndedAt() {
        val dateOnly = session("meditation_session_date_only.json")

        assertFailsWith<DomainValidationException> {
            dateOnly.copy(startedAt = Instant.parse("2024-05-10T12:00:00Z"))
        }
        assertFailsWith<DomainValidationException> {
            dateOnly.copy(endedAt = Instant.parse("2024-05-10T12:00:00Z"))
        }
    }

    @Test
    fun dateTimeRequiresStartedAt() {
        assertFailsWith<DomainValidationException> {
            session("meditation_session_date_time.json").copy(startedAt = null)
        }
    }

    @Test
    fun endedAtBeforeStartedAtIsRejected() {
        assertFailsWith<DomainValidationException> {
            session("meditation_session_date_time.json").copy(
                endedAt = Instant.parse("2024-05-11T12:59:59Z"),
            )
        }
    }

    @Test
    fun localDateMustMatchStartedAtInRecordZone() {
        assertFailsWith<DomainValidationException> {
            session("meditation_session_date_time.json").copy(
                localDate = LocalDate.parse("2024-05-12"),
            )
        }
    }

    @Test
    fun invalidZoneIdIsRejected() {
        val invalidZonePayload = golden("meditation_session_date_time.json")
            .replace("America/La_Paz", "Invalid Zone")

        assertFailsWith<Exception> {
            DataContractJson.decode<MeditationSession>(invalidZonePayload)
        }
    }

    @Test
    fun invalidIdentifiersAreRejected() {
        assertFailsWith<DomainValidationException> {
            MeditationSessionId("")
        }
        assertFailsWith<DomainValidationException> {
            MeditationSessionId("not-a-uuid")
        }
    }

    @Test
    fun coreModelHasNoAndroidOrRoomRuntimeDependency() {
        val classPath = System.getProperty("java.class.path").lowercase()

        assertFalse(runCatching { Class.forName("android.content.Context") }.isSuccess)
        assertFalse(runCatching { Class.forName("androidx.room.Room") }.isSuccess)
        assertFalse(classPath.contains("androidx.room"))
        assertFalse(classPath.contains("android.jar"))
    }

    private fun canonicalSession(fileName: String): String =
        DataContractJson.encode(session(fileName))

    private fun session(fileName: String): MeditationSession =
        DataContractJson.decode(golden(fileName))

    private fun assessment(fileName: String): SessionAssessment =
        DataContractJson.decode(golden(fileName))

    private fun catalogItem(): CatalogItem =
        DataContractJson.decode(golden("catalog_item.json"))

    private fun tag(): Tag =
        DataContractJson.decode(golden("tag.json"))

    private fun goldenLines(fileName: String): List<String> =
        golden(fileName).lines().filter { it.isNotBlank() }

    private fun golden(fileName: String): String =
        requireNotNull(javaClass.classLoader?.getResource("contract/v1/$fileName")) {
            "Missing golden file: $fileName"
        }.readText().trimEnd('\r', '\n')
}
