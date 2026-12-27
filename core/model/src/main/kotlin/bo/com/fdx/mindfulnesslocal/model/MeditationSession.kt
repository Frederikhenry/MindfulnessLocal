package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class MeditationSession(
    @SerialName("id")
    val id: MeditationSessionId,
    @Serializable(with = LocalDateIsoSerializer::class)
    @SerialName("localDate")
    val localDate: LocalDate,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("startedAt")
    val startedAt: Instant?,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("endedAt")
    val endedAt: Instant?,
    @SerialName("timePrecision")
    val timePrecision: TimePrecision,
    @Serializable(with = ZoneIdSerializer::class)
    @SerialName("zoneId")
    val zoneId: ZoneId,
    @SerialName("plannedDurationSeconds")
    val plannedDurationSeconds: Long?,
    @SerialName("actualDurationSeconds")
    val actualDurationSeconds: Long?,
    @SerialName("techniqueId")
    val techniqueId: CatalogItemId?,
    @SerialName("status")
    val status: SessionStatus,
    @SerialName("shortNote")
    val shortNote: String?,
    @SerialName("gratitudeText")
    val gratitudeText: String?,
    @SerialName("source")
    val source: RecordSource,
    @SerialName("sourceReference")
    val sourceReference: String?,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("createdAt")
    val createdAt: Instant,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("updatedAt")
    val updatedAt: Instant,
    @Serializable(with = InstantIsoSerializer::class)
    @SerialName("deletedAt")
    val deletedAt: Instant?,
    @SerialName("schemaVersion")
    val schemaVersion: DataContractVersion = DataContractVersion.Current,
) {
    init {
        requireNonNegative(plannedDurationSeconds, "plannedDurationSeconds")
        requireNonNegative(actualDurationSeconds, "actualDurationSeconds")
        requireDomain(timePrecision != TimePrecision.DATE_ONLY || (startedAt == null && endedAt == null)) {
            "DATE_ONLY sessions must not invent startedAt or endedAt values."
        }
        requireDomain(timePrecision != TimePrecision.DATE_TIME || startedAt != null) {
            "DATE_TIME sessions must preserve startedAt."
        }
        requireDomain(startedAt == null || endedAt == null || !endedAt.isBefore(startedAt)) {
            "endedAt must not be before startedAt."
        }
        requireDomain(startedAt == null || localDate == startedAt.atZone(zoneId).toLocalDate()) {
            "localDate must match startedAt interpreted with zoneId."
        }
        requireDomain(updatedAt >= createdAt) {
            "updatedAt must not be before createdAt."
        }
        requireDomain(status == SessionStatus.DELETED || deletedAt == null) {
            "deletedAt is only valid when status is DELETED."
        }
        requireDomain(status != SessionStatus.DELETED || deletedAt != null) {
            "DELETED sessions must preserve deletedAt."
        }
    }
}
