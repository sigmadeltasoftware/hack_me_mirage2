package be.sigmadelta.solwallet

import android.content.Context
import android.content.res.AssetManager
import be.sigmadelta.solwallet.data.HeliusReply
import be.sigmadelta.solwallet.data.HeliusRpc
import be.sigmadelta.solwallet.mirage.OfflineDeviceAdmission
import be.sigmadelta.solwallet.mirage.OfflineOperations
import java.security.GeneralSecurityException
import java.io.IOException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal object ProtectedWallet {
    fun initialize(context: Context) = OfflineDeviceAdmission.initialize(context)

    val proofAvailable = true

    @Suppress("UNUSED_PARAMETER")
    fun portfolio(assets: AssetManager): HeliusRpc {
        val fields = OfflineOperations.readGroup("portfolio") ?: throw GeneralSecurityException()
        return HeliusRpc(fields.required("method"), fields.required("version"), fields.required("request"))
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun post(assets: AssetManager, body: String): HeliusReply {
        val call = OfflineOperations.prepareJsonPost("helius") ?: throw GeneralSecurityException()
        return call.use {
            withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine { continuation ->
                    continuation.invokeOnCancellation { call.close() }
                    if (continuation.isActive) continuation.resumeWith(runCatching {
                        val reply = call.execute(body.toByteArray(Charsets.UTF_8))
                        HeliusReply(reply.status, reply.body)
                    })
                }
            } ?: throw IOException("Helius request timed out")
        }
    }

    private fun Map<String, String>.required(name: String): String =
        get(name)?.takeIf(String::isNotEmpty) ?: throw GeneralSecurityException()

    fun proof(challenge: ByteArray, secondary: Boolean): ByteArray? =
        OfflineOperations.signProof(if (secondary) "receipt" else "wallet", challenge)
}
