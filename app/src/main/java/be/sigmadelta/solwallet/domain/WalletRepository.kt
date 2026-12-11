package be.sigmadelta.solwallet.domain

sealed interface WalletError {

    data object Network : WalletError

    data object InvalidApiKey : WalletError

    data object RateLimited : WalletError

    data class Rpc(val message: String) : WalletError

    data class Unexpected(val message: String) : WalletError

    data object InvalidAddress : WalletError
}

val WalletError.isRetryable: Boolean
    get() = this != WalletError.InvalidApiKey && this != WalletError.InvalidAddress

class WalletException(val error: WalletError) : Exception(error.toString())

fun interface WalletRepository {
    suspend fun loadPortfolio(): Result<Portfolio>
}
