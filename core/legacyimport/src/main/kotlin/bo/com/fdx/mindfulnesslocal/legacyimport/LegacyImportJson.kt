package bo.com.fdx.mindfulnesslocal.legacyimport

import kotlinx.serialization.json.Json

val LegacyImportJson: Json = Json {
    ignoreUnknownKeys = false
    explicitNulls = true
    encodeDefaults = true
}
