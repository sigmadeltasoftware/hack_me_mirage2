package be.sigmadelta.solwallet.data

import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.WalletException
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeliusErrorsAndPagingTest {
    private suspend fun errorFor(repo: HeliusWalletRepository): WalletError {
        val failure = repo.loadPortfolio().exceptionOrNull()
        assertTrue("expected a WalletException, got $failure", failure is WalletException)
        return (failure as WalletException).error
    }

    private suspend fun errorForStatus(status: HttpStatusCode, body: String = "{}") =
        errorFor(repositoryWith { respond(body, status, jsonHeaders) })

    @Test fun http401IsInvalidApiKey() = runTest {
        assertEquals(WalletError.InvalidApiKey, errorForStatus(HttpStatusCode.Unauthorized))
    }

    @Test fun http403IsInvalidApiKey() = runTest {
        assertEquals(WalletError.InvalidApiKey, errorForStatus(HttpStatusCode.Forbidden))
    }

    @Test fun http429IsRateLimited() = runTest {
        assertEquals(WalletError.RateLimited, errorForStatus(HttpStatusCode.TooManyRequests))
    }

    @Test fun http500IsUnexpected() = runTest {
        assertTrue(errorForStatus(HttpStatusCode.InternalServerError) is WalletError.Unexpected)
    }

    @Test fun htmlBodyOn200IsUnexpected() = runTest {
        val repo = repositoryWith {
            respond("<html>oops</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
        }
        assertTrue(errorFor(repo) is WalletError.Unexpected)
    }

    @Test fun jsonRpcErrorIsRpcWithMessage() = runTest {
        val body = """{"jsonrpc":"2.0","id":"home","error":{"code":-32602,"message":"Invalid owner"}}"""
        assertEquals(WalletError.Rpc("Invalid owner"), errorForStatus(HttpStatusCode.OK, body))
    }

    @Test fun ioExceptionIsNetwork() = runTest {
        assertEquals(WalletError.Network, errorFor(repositoryWith { throw IOException("offline") }))
    }

    @Test fun timeoutIsNetwork() = runTest {
        assertEquals(WalletError.Network, errorFor(repositoryWith { throw HttpRequestTimeoutException(it.url.toString(), 15_000) }))
    }

    private fun pageBody(page: Int, count: Int): String {
        val items = (0 until count).joinToString(",") { i ->
            """{"interface":"FungibleToken","id":"P${page}Mint$i","content":{"metadata":{"symbol":"T$i","name":"Token $i"}},"token_info":{"balance":1,"decimals":0}}"""
        }
        return """{"jsonrpc":"2.0","id":"home","result":{"items":[$items],"nativeBalance":{"lamports":1000000000}}}"""
    }

    private fun pagedRepository(pages: MutableList<Int>, sizeForPage: (Int) -> Int) = repositoryWith { request ->
        val body = request.body.toByteArray().decodeToString()
        val page = Json.parseToJsonElement(body).jsonObject["params"]!!.jsonObject["page"]!!.jsonPrimitive.int
        pages += page
        respond(pageBody(page, sizeForPage(page)), HttpStatusCode.OK, jsonHeaders)
    }

    @Test fun fullPageLoadsNextPage() = runTest {
        val pages = mutableListOf<Int>()
        val portfolio = pagedRepository(pages) { if (it == 1) 1000 else 3 }.loadPortfolio().getOrThrow()
        assertEquals(listOf(1, 2), pages)
        assertEquals(1004, portfolio.holdings.size)
        assertEquals(1, portfolio.holdings.count { it.isNative })
    }

    @Test fun eachPageUsesANewCredentialOperation() = runTest {
        var opens = 0
        var authorizations = 0
        var pages = 0
        val repository = repositoryWith(open = {
            opens++
            HeliusRpc("lookup", "2.0", "batch")
        }, authorize = {
            authorizations++
            FixtureDestination("https://test.invalid/", "access", "credential-$authorizations")
        }) { call ->
            pages++
            assertEquals("credential-$pages", call.url.parameters["access"])
            assertEquals("test.invalid", call.url.host)
            val body = Json.parseToJsonElement(call.body.toByteArray().decodeToString()).jsonObject
            assertEquals("lookup", body["method"]!!.jsonPrimitive.content)
            assertEquals("batch", body["id"]!!.jsonPrimitive.content)
            val page = body["params"]!!.jsonObject["page"]!!.jsonPrimitive.int
            respond(pageBody(page, if (page == 1) PAGE_LIMIT else 0), HttpStatusCode.OK, jsonHeaders)
        }
        repeat(2) { repository.loadPortfolio().getOrThrow() }
        assertEquals(2, opens)
        assertEquals(4, authorizations)
        assertEquals(4, pages)
    }

    @Test fun refusedGroupDoesNotIssueHttp() = runTest {
        val repository = repositoryWith(
            open = { throw WalletException(WalletError.InvalidApiKey) },
            authorize = { error("Opened credential after metadata refusal") },
        ) {
            error("Request sent after group refusal")
        }
        assertEquals(WalletError.InvalidApiKey, errorFor(repository))
    }

    @Test fun refusedCredentialDoesNotIssueHttp() = runTest {
        val repository = repositoryWith(authorize = { throw WalletException(WalletError.InvalidApiKey) }) {
            error("Request sent after credential refusal")
        }
        assertEquals(WalletError.InvalidApiKey, errorFor(repository))
    }

    @Test fun pagingStopsAtFivePages() = runTest {
        val pages = mutableListOf<Int>()
        pagedRepository(pages) { 1000 }.loadPortfolio().getOrThrow()
        assertEquals(listOf(1, 2, 3, 4, 5), pages)
    }
}
