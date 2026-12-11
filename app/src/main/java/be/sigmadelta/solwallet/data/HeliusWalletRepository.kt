package be.sigmadelta.solwallet.data

import be.sigmadelta.solwallet.domain.Holding
import be.sigmadelta.solwallet.domain.Portfolio
import be.sigmadelta.solwallet.domain.SolanaAddress
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.WalletException
import be.sigmadelta.solwallet.domain.WalletRepository
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.math.BigDecimal
import java.security.GeneralSecurityException
import kotlin.coroutines.cancellation.CancellationException

private val FUNGIBLE_INTERFACES = setOf("FungibleToken", "FungibleAsset")
private const val LAMPORTS_PER_SOL_DECIMALS = 9
internal const val PAGE_LIMIT = 1000
internal const val MAX_PAGES = 5

class HeliusRpc(val method: String, val version: String, val requestId: String)

class HeliusReply(val status: Int, val body: String)

class HeliusWalletRepository(
    private val owner: SolanaAddress,
    private val openRpc: suspend () -> HeliusRpc,
    private val postJson: suspend (String) -> HeliusReply,
) : WalletRepository {
    private val json = heliusJson()

    override suspend fun loadPortfolio(): Result<Portfolio> = try {
        val rpc = openRpc()
        val first = fetchPage(1, rpc)
        val items = first.items.toMutableList()
        var last = first
        var page = 1
        while (last.items.size == PAGE_LIMIT && page < MAX_PAGES) {
            page++
            last = fetchPage(page, rpc)
            items += last.items
        }
        Result.success(toPortfolio(first.nativeBalance, items))
    } catch (e: CancellationException) {
        throw e
    } catch (e: WalletException) {
        Result.failure(e)
    } catch (e: GeneralSecurityException) {
        failure(WalletError.InvalidApiKey)
    } catch (e: HttpRequestTimeoutException) {
        failure(WalletError.Network)
    } catch (e: IOException) {
        failure(WalletError.Network)
    } catch (e: IllegalArgumentException) {

        failure(WalletError.Unexpected("Unreadable response from Helius"))
    }

    private fun failure(error: WalletError): Result<Portfolio> = Result.failure(WalletException(error))

    private suspend fun fetchPage(page: Int, rpc: HeliusRpc): AssetsPage {
        val request = RpcRequest(rpc.version, rpc.requestId, rpc.method, AssetsByOwnerParams(owner.value, page, PAGE_LIMIT))
        val response = postJson(json.encodeToString(RpcRequest.serializer(), request))
        val status = HttpStatusCode.fromValue(response.status)
        when (status) {
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> throw WalletException(WalletError.InvalidApiKey)
            HttpStatusCode.TooManyRequests -> throw WalletException(WalletError.RateLimited)
        }
        if (status != HttpStatusCode.OK) {
            throw WalletException(WalletError.Unexpected("Helius answered HTTP ${response.status}"))
        }
        val parsed = json.decodeFromString(RpcResponse.serializer(), response.body)
        parsed.error?.let { throw WalletException(WalletError.Rpc(it.message ?: "RPC error ${it.code}")) }
        return parsed.result ?: throw WalletException(WalletError.Unexpected("Helius sent no result"))
    }
}

internal fun toPortfolio(native: NativeBalanceDto?, items: List<AssetDto>): Portfolio {
    val sol = Holding(
        id = Holding.NATIVE_SOL_ID,
        symbol = "SOL",
        name = "Solana",
        amount = (native?.lamports ?: BigDecimal.ZERO).movePointLeft(LAMPORTS_PER_SOL_DECIMALS),
        usdValue = native?.totalPrice,
        imageUrl = null,
        isNative = true,
    )
    return Portfolio.of(listOf(sol) + items.mapNotNull(::toHolding))
}

internal fun toHolding(item: AssetDto): Holding? {
    if (item.assetInterface !in FUNGIBLE_INTERFACES) return null
    val info = item.tokenInfo ?: return null
    val rawBalance = info.balance ?: return null
    if (rawBalance.signum() == 0) return null
    val amount = rawBalance.movePointLeft(info.decimals ?: 0)
    val metadata = item.content?.metadata
    val symbol = metadata?.symbol.nonBlank() ?: info.symbol.nonBlank() ?: item.id.take(4)
    val price = info.priceInfo
    return Holding(
        id = item.id,
        symbol = symbol,
        name = metadata?.name.nonBlank() ?: symbol,
        amount = amount,
        usdValue = price?.totalPrice ?: price?.pricePerToken?.let { amount.multiply(it) },
        imageUrl = item.content?.imageUrl(),
        isNative = false,
    )
}

private fun ContentDto.imageUrl(): String? =
    files?.firstOrNull()?.cdnUri.nonBlank() ?: links?.image.nonBlank() ?: files?.firstOrNull()?.uri.nonBlank()

private fun String?.nonBlank(): String? = this?.takeIf { it.isNotBlank() }
