package bo.com.fdx.mindfulnesslocal.sync

data class SupabaseConfig(
    val url: String,
    val publishableKey: String,
    internal val allowInsecureForTests: Boolean = false,
) {
    val normalizedUrl: String
        get() = url.trim().trimEnd('/')

    val isConfigured: Boolean
        get() {
            val cleanUrl = normalizedUrl
            val validScheme = cleanUrl.startsWith("https://") ||
                (allowInsecureForTests && cleanUrl.startsWith("http://"))
            return validScheme && publishableKey.isNotBlank()
        }

    fun realtimeWebSocketUrl(): String {
        val wsBase = when {
            normalizedUrl.startsWith("https://") -> "wss://" + normalizedUrl.removePrefix("https://")
            normalizedUrl.startsWith("http://") -> "ws://" + normalizedUrl.removePrefix("http://")
            else -> normalizedUrl
        }
        return "$wsBase/realtime/v1/websocket?apikey=${publishableKey.trim()}&vsn=1.0.0"
    }
}
