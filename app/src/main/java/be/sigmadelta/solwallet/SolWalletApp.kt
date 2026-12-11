package be.sigmadelta.solwallet

import android.app.Application
import android.content.res.AssetManager
import be.sigmadelta.solwallet.data.HeliusWalletRepository
import be.sigmadelta.solwallet.domain.SolanaAddress
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.WalletException
import be.sigmadelta.solwallet.domain.WalletRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException

class SolWalletApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ProtectedWallet.initialize(this)
    }

    val walletAddress: String get() = BuildConfig.SOL_WALLET_ADDRESS

    val repository: WalletRepository by lazy {
        val owner = SolanaAddress.parse(walletAddress)
            ?: return@lazy WalletRepository { Result.failure(WalletException(WalletError.InvalidAddress)) }
        HeliusWalletRepository(owner,
            openRpc = { openOnWorker(ProtectedWallet::portfolio) },
            postJson = { body -> withContext(Dispatchers.IO) { ProtectedWallet.post(assets, body) } },
        )
    }

    private suspend fun <T> openOnWorker(read: (AssetManager) -> T): T = withContext(Dispatchers.IO) {
        try {
            read(assets)
        } catch (_: GeneralSecurityException) {
            throw WalletException(WalletError.InvalidApiKey)
        } catch (_: IOException) {
            throw WalletException(WalletError.Unexpected("Portfolio configuration is unavailable"))
        }
    }
}
