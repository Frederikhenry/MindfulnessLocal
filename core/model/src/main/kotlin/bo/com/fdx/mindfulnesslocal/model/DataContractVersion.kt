package bo.com.fdx.mindfulnesslocal.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class DataContractVersion(
    @SerialName("value")
    val value: String,
) {
    init {
        require(value.matches(SemanticVersionPattern)) {
            "Data contract version must use MAJOR.MINOR.PATCH format."
        }
    }

    override fun toString(): String = value

    companion object {
        val Current: DataContractVersion = DataContractVersion("1.0.0")
    }
}

const val DATA_CONTRACT_VERSION_TEXT: String = "1.0.0"

private val SemanticVersionPattern = Regex("""\d+\.\d+\.\d+""")
