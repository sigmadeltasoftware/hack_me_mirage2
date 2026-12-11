package be.sigmadelta.solwallet.ui

import be.sigmadelta.solwallet.domain.Portfolio
import be.sigmadelta.solwallet.domain.WalletError
import java.time.Instant

sealed interface HomeUiState {

    data object Loading : HomeUiState

    data class Content(
        val portfolio: Portfolio,
        val lastUpdated: Instant,
        val isRefreshing: Boolean,
        val transientError: WalletError?,
    ) : HomeUiState

    data class Error(val error: WalletError) : HomeUiState
}
