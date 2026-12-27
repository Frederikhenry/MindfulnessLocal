package android.net

import android.os.Parcel

/**
 * Pure-JVM implementation of [android.net.Uri] for unit tests that exercise
 * [bo.com.fdx.mindfulnesslocal.feature.legacyimport.LegacyImportViewModel.onPackageUriSelected]
 * without Android framework mocks.
 */
class TestSafUri private constructor(
    private val raw: String,
    private val schemeValue: String?,
    private val authorityValue: String?,
    private val pathValue: String?,
) : Uri() {

    override fun buildUpon(): Builder = Builder()
        .scheme(schemeValue)
        .encodedAuthority(authorityValue)
        .path(pathValue)

    override fun getAuthority(): String? = authorityValue

    override fun getEncodedAuthority(): String? = authorityValue

    override fun getEncodedFragment(): String? = null

    override fun getEncodedPath(): String? = pathValue

    override fun getEncodedQuery(): String? = null

    override fun getEncodedSchemeSpecificPart(): String = raw.substringAfter(':', "")

    override fun getEncodedUserInfo(): String? = null

    override fun getFragment(): String? = null

    override fun getHost(): String? = authorityValue

    override fun getLastPathSegment(): String? = pathValue
        ?.trimEnd('/')
        ?.substringAfterLast('/')
        ?.takeIf { it.isNotEmpty() }

    override fun getPath(): String? = pathValue

    override fun getPathSegments(): MutableList<String> = pathValue
        ?.split('/')
        ?.filter { it.isNotEmpty() }
        ?.toMutableList()
        ?: mutableListOf()

    override fun getPort(): Int = -1

    override fun getQuery(): String? = null

    override fun getScheme(): String? = schemeValue

    override fun getSchemeSpecificPart(): String = raw.substringAfter(':', "")

    override fun getUserInfo(): String? = null

    override fun isHierarchical(): Boolean = true

    override fun isRelative(): Boolean = schemeValue == null

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) = Unit

    override fun equals(other: Any?): Boolean = other is TestSafUri && other.raw == raw

    override fun hashCode(): Int = raw.hashCode()

    override fun toString(): String = raw

    companion object {
        fun of(raw: String): Uri {
            val scheme = raw.substringBefore("://", missingDelimiterValue = "").ifEmpty { null }
            val withoutScheme = if (scheme != null) raw.substringAfter("://") else raw
            val slashIdx = withoutScheme.indexOf('/')
            val authority = if (scheme != null) {
                if (slashIdx >= 0) withoutScheme.substring(0, slashIdx) else withoutScheme
            } else {
                null
            }
            val path = if (slashIdx >= 0) withoutScheme.substring(slashIdx) else ""
            return TestSafUri(
                raw = raw,
                schemeValue = scheme,
                authorityValue = authority,
                pathValue = path,
            )
        }
    }
}
