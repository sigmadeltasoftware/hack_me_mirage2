package be.sigmadelta.solwallet.data

import be.sigmadelta.solwallet.domain.SolanaAddress
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.ContentType
import io.ktor.http.contentType

const val TEST_OWNER = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"

fun fixture(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/helius/$name")) { "missing fixture $name" }.readText()

val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

class FixtureDestination(val endpoint: String, val query: String, val credential: String)

fun repositoryWith(
    open: suspend () -> HeliusRpc = { HeliusRpc("getAssetsByOwner", "2.0", "home") },
    authorize: suspend () -> FixtureDestination = { FixtureDestination("https://mainnet.helius-rpc.com/", "api-key", "test-key") },
    handler: MockRequestHandler,
): HeliusWalletRepository {
    val client = HttpClient(MockEngine(handler))
    return HeliusWalletRepository(
        openRpc = open,
        postJson = { body ->
            val destination = authorize()
            val reply = client.post(destination.endpoint) {
                parameter(destination.query, destination.credential)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            HeliusReply(reply.status.value, reply.bodyAsText())
        },
        owner = requireNotNull(SolanaAddress.parse(TEST_OWNER)),
    )
}

fun repositoryReturning(body: String): HeliusWalletRepository =
    repositoryWith { respond(body, HttpStatusCode.OK, jsonHeaders) }
