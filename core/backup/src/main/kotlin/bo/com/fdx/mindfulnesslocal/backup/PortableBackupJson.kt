package bo.com.fdx.mindfulnesslocal.backup

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
internal val portableBackupJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = false
    isLenient = false
    coerceInputValues = false
    prettyPrint = false
}

internal inline fun <reified T> encodePortable(value: T): String = portableBackupJson.encodeToString(value)
internal inline fun <reified T> decodePortable(value: String): T = portableBackupJson.decodeFromString(value)
