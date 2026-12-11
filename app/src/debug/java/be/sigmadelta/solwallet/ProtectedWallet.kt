package be.sigmadelta.solwallet

import android.content.Context
import android.content.res.AssetManager
import be.sigmadelta.solwallet.data.HeliusReply
import be.sigmadelta.solwallet.data.HeliusRpc
import be.sigmadelta.solwallet.secrets.OfflineGroupKeys
import be.sigmadelta.solwallet.secrets.OperationStrings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType

internal object ProtectedWallet {
    fun initialize(@Suppress("UNUSED_PARAMETER") context: Context) = Unit

    val proofAvailable = false

    fun portfolio(assets: AssetManager): HeliusRpc {
        val fields = OperationStrings.readVault("portfolio",
            arrayOf("method", "version", "request"), assets::open, OfflineGroupKeys::get)
        return HeliusRpc(fields.getValue("method"), fields.getValue("version"), fields.getValue("request"))
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            followRedirects = false
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
            install(HttpTimeout) { requestTimeoutMillis = 15_000 }
        }
    }

    suspend fun post(assets: AssetManager, body: String): HeliusReply {
        val fields = OperationStrings.readVault("helius",
            arrayOf("endpoint", "query", "credential"), assets::open, OfflineGroupKeys::get)
        val reply = client.post(fields.getValue("endpoint")) {
            parameter(fields.getValue("query"), fields.getValue("credential"))
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        return HeliusReply(reply.status.value, if (reply.status.value == 200) reply.bodyAsText() else "")
    }

    @Suppress("UNUSED_PARAMETER")
    fun proof(challenge: ByteArray, secondary: Boolean): ByteArray? = null
}
