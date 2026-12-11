package be.sigmadelta.solwallet.data

import java.math.BigDecimal
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

fun heliusJson(): Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

object BigDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("BigDecimal", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): BigDecimal =
        BigDecimal((decoder as JsonDecoder).decodeJsonElement().jsonPrimitive.content)
    override fun serialize(encoder: Encoder, value: BigDecimal) = encoder.encodeString(value.toPlainString())
}

private typealias Decimal = @Serializable(with = BigDecimalSerializer::class) BigDecimal

@Serializable
data class RpcRequest(
    val jsonrpc: String,
    val id: String,
    val method: String,
    val params: AssetsByOwnerParams,
)

@Serializable
data class AssetsByOwnerParams(
    val ownerAddress: String,
    val page: Int,
    val limit: Int,
    val options: DisplayOptions = DisplayOptions(),
)

@Serializable
data class DisplayOptions(
    val showFungible: Boolean = true,
    val showNativeBalance: Boolean = true,
)

@Serializable
data class RpcResponse(
    val result: AssetsPage? = null,
    val error: RpcErrorDto? = null,
)

@Serializable
data class RpcErrorDto(val code: Int? = null, val message: String? = null)

@Serializable
data class AssetsPage(
    val items: List<AssetDto> = emptyList(),
    val nativeBalance: NativeBalanceDto? = null,
)

@Serializable
data class NativeBalanceDto(
    val lamports: Decimal? = null,
    @SerialName("total_price") val totalPrice: Decimal? = null,
)

@Serializable
data class AssetDto(
    @SerialName("interface") val assetInterface: String,
    val id: String,
    val content: ContentDto? = null,
    @SerialName("token_info") val tokenInfo: TokenInfoDto? = null,
)

@Serializable
data class ContentDto(
    val metadata: MetadataDto? = null,
    val links: LinksDto? = null,
    val files: List<FileDto>? = null,
)

@Serializable
data class MetadataDto(val name: String? = null, val symbol: String? = null)

@Serializable
data class LinksDto(val image: String? = null)

@Serializable
data class FileDto(val uri: String? = null, @SerialName("cdn_uri") val cdnUri: String? = null)

@Serializable
data class TokenInfoDto(
    val symbol: String? = null,
    val balance: Decimal? = null,
    val decimals: Int? = null,
    @SerialName("price_info") val priceInfo: PriceInfoDto? = null,
)

@Serializable
data class PriceInfoDto(
    @SerialName("price_per_token") val pricePerToken: Decimal? = null,
    @SerialName("total_price") val totalPrice: Decimal? = null,
)
