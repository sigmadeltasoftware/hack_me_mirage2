package be.sigmadelta.solwallet.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import be.sigmadelta.solwallet.domain.Portfolio
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.WalletException
import be.sigmadelta.solwallet.domain.WalletRepository
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repository: WalletRepository,

    private val capsuleAdmits: suspend () -> Boolean = { true },

    private val decide: (admitted: Boolean, loaded: Boolean, hasContent: Boolean, succeeded: Boolean) -> Int =
        { admitted, loaded, hasContent, succeeded -> sealedDecision { home_next_state(admitted, loaded, hasContent, succeeded) } },
    private val clock: () -> Instant = Instant::now,
) : ViewModel() {
    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {

            val admitted = capsuleAdmits()
            _state.update { current ->
                when (decide(admitted, false, current is HomeUiState.Content, false)) {

                    HOME_STATE_REFRESHING -> (current as? HomeUiState.Content)?.copy(isRefreshing = true) ?: refused()
                    HOME_STATE_LOADING -> HomeUiState.Loading
                    else -> refused()
                }
            }
            if (_state.value is HomeUiState.Error) return@launch
            val result = repository.loadPortfolio()
            _state.update { current ->
                when (decide(admitted, true, current is HomeUiState.Content, result.isSuccess)) {
                    HOME_STATE_LOADED -> result.getOrNull()?.let { HomeUiState.Content(it, clock(), isRefreshing = false, transientError = null) } ?: refused()
                    HOME_KEPT_WITH_ERROR -> (current as? HomeUiState.Content)?.copy(isRefreshing = false, transientError = failure(result)) ?: refused()
                    HOME_STATE_FAILED -> HomeUiState.Error(failure(result))
                    else -> refused()
                }
            }
        }
    }

    companion object {

        const val CAPSULE_REFUSED_MESSAGE = "Something went wrong. Please try again later."
    }

    private fun refused() = HomeUiState.Error(WalletError.Unexpected(CAPSULE_REFUSED_MESSAGE))

    private fun failure(result: Result<Portfolio>): WalletError {
        val thrown = result.exceptionOrNull()
        return (thrown as? WalletException)?.error
            ?: WalletError.Unexpected(thrown?.message ?: thrown?.javaClass?.simpleName ?: "Unknown error")
    }

    fun onTransientErrorShown() {
        _state.update { if (it is HomeUiState.Content) it.copy(transientError = null) else it }
    }
}
