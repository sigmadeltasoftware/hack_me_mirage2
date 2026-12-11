package be.sigmadelta.solwallet.data

import be.sigmadelta.solwallet.domain.Holding
import be.sigmadelta.solwallet.domain.Portfolio
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeliusMappingTest {
    private fun load(name: String): Portfolio = kotlinx.coroutines.runBlocking {
        repositoryReturning(fixture(name)).loadPortfolio().getOrThrow()
    }

    private fun Portfolio.bySymbol(symbol: String): Holding = holdings.single { it.symbol == symbol }

    private fun assertDecimal(expected: String, actual: BigDecimal?) =
        assertEquals("expected $expected but was $actual", 0, BigDecimal(expected).compareTo(actual))

    @Test fun liveFixtureParsesWithSolFirst() {
        val p = load("live_wallet.json")
        assertTrue(p.holdings.first().isNative)
        assertEquals(11, p.holdings.size)
        assertTrue(p.holdings.first().usdValue != null)
    }

    @Test fun nftsZeroBalancesAndItemsWithoutTokenInfoAreDropped() {
        val symbols = load("mixed_wallet.json").holdings.map { it.symbol }.toSet()
        assertEquals(setOf("SOL", "JitoSOL", "PPT", "NOPE", "NODEC", "TISYM"), symbols)
    }

    @Test fun nativeLamportsBecomeSol() {
        val sol = load("mixed_wallet.json").bySymbol("SOL")
        assertDecimal("1.5", sol.amount)
        assertDecimal("105.0", sol.usdValue)
        assertEquals("Solana", sol.name)
    }

    @Test fun tokenAmountUsesDecimals() =
        assertDecimal("35.688813508", load("mixed_wallet.json").bySymbol("JitoSOL").amount)

    @Test fun missingDecimalsReadsAsZero() =
        assertDecimal("42", load("mixed_wallet.json").bySymbol("NODEC").amount)

    @Test fun totalPriceMissingUsesAmountTimesPricePerToken() =
        assertDecimal("5.0", load("mixed_wallet.json").bySymbol("PPT").usdValue)

    @Test fun missingPriceInfoGivesNullUsd() {
        val p = load("mixed_wallet.json")
        assertNull(p.bySymbol("NOPE").usdValue)
        assertEquals(3, p.unpricedCount)
        assertDecimal("2125.6838854339217", p.totalUsd)
    }

    @Test fun emptyWalletGivesZeroSolAndZeroTotal() {
        val p = load("empty_wallet.json")
        val sol = p.holdings.single()
        assertTrue(sol.isNative)
        assertDecimal("0", sol.amount)
        assertDecimal("0", p.totalUsd)
    }

    @Test fun symbolFallsBackToTokenInfoThenMint() {
        val p = load("mixed_wallet.json")
        assertEquals("Token Info Symbol", p.bySymbol("TISYM").name)
        val noSymbols = """
            {"jsonrpc":"2.0","id":"home","result":{"total":1,"limit":1000,"page":1,"items":[
              {"interface":"FungibleToken","id":"MintAbc111","content":{"metadata":{}},
               "token_info":{"balance":5,"decimals":0}}]}}
        """.trimIndent()
        val token = kotlinx.coroutines.runBlocking { repositoryReturning(noSymbols).loadPortfolio().getOrThrow() }
            .holdings.single { !it.isNative }
        assertEquals("Mint", token.symbol)
        assertEquals("Mint", token.name)
    }

    @Test fun requestBodyHasOwnerLimitAndOptions() = runTest {
        var body = ""
        var url = ""
        val repo = repositoryWith { request ->
            body = request.body.toByteArray().decodeToString()
            url = request.url.toString()
            respond(fixture("empty_wallet.json"), HttpStatusCode.OK, jsonHeaders)
        }
        repo.loadPortfolio().getOrThrow()
        val root = Json.parseToJsonElement(body).jsonObject
        assertEquals("getAssetsByOwner", root["method"]!!.jsonPrimitive.content)
        val params = root["params"]!!.jsonObject
        assertEquals(TEST_OWNER, params["ownerAddress"]!!.jsonPrimitive.content)
        assertEquals(1000, params["limit"]!!.jsonPrimitive.int)
        assertEquals(1, params["page"]!!.jsonPrimitive.int)
        val options = params["options"]!!.jsonObject
        assertTrue(options["showFungible"]!!.jsonPrimitive.boolean)
        assertTrue(options["showNativeBalance"]!!.jsonPrimitive.boolean)
        assertTrue(url.startsWith("https://mainnet.helius-rpc.com/"))
        assertTrue(url.contains("api-key=test-key"))
        assertFalse(body.contains("test-key"))
    }

    @Test fun sharedMetadataKeepsEachMintAsItsOwnHolding() {
        val body = """
            {"jsonrpc":"2.0","id":"home","result":{"items":[
              {"interface":"FungibleToken","id":"MintA111","content":{"metadata":{"symbol":"RAP","name":"Raydium alpha"}},"token_info":{"balance":1,"decimals":0}},
              {"interface":"FungibleToken","id":"MintB222","content":{"metadata":{"symbol":"RAP","name":"Raydium alpha"}},"token_info":{"balance":2,"decimals":0}}]}}
        """.trimIndent()
        val p = kotlinx.coroutines.runBlocking { repositoryReturning(body).loadPortfolio().getOrThrow() }
        assertEquals(listOf("MintA111", "MintB222"), p.holdings.filter { it.symbol == "RAP" }.map { it.id }.sorted())
        assertEquals("every holding id is unique", p.holdings.size, p.holdings.map { it.id }.toSet().size)
        assertEquals(Holding.NATIVE_SOL_ID, p.holdings.first().id)
    }

    @Test fun sameAssetTwiceIsCountedOnce() {
        val item = """{"interface":"FungibleToken","id":"MintA111","content":{"metadata":{"symbol":"USDC","name":"USD Coin"}},""" +
            """"token_info":{"balance":5,"decimals":0,"price_info":{"price_per_token":1,"total_price":5}}}"""
        val body = """{"jsonrpc":"2.0","id":"home","result":{"items":[$item,$item]}}"""
        val p = kotlinx.coroutines.runBlocking { repositoryReturning(body).loadPortfolio().getOrThrow() }
        assertEquals(1, p.holdings.count { it.id == "MintA111" })
        assertDecimal("5", p.totalUsd)
    }
}
