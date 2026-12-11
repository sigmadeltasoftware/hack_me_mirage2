package be.sigmadelta.solwallet.ui

import app.cash.turbine.test
import be.sigmadelta.solwallet.domain.Holding
import be.sigmadelta.solwallet.domain.Portfolio
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.WalletException
import be.sigmadelta.solwallet.domain.WalletRepository
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val now = Instant.parse("2026-11-28T12:00:00Z")
    private val portfolio = Portfolio.of(listOf(Holding(Holding.NATIVE_SOL_ID, "SOL", "Solana", BigDecimal.ONE, BigDecimal("70"), null, true)))

    private fun fail(error: WalletError) = Result.failure<Portfolio>(WalletException(error))

    private class QueueRepository(results: List<Result<Portfolio>>) : WalletRepository {
        private val queue = ArrayDeque(results)
        var calls = 0
        override suspend fun loadPortfolio(): Result<Portfolio> { calls++; return queue.removeFirst() }
    }

    private class GatedRepository(private val result: Result<Portfolio>) : WalletRepository {
        var gate = CompletableDeferred<Unit>()
        var calls = 0
        override suspend fun loadPortfolio(): Result<Portfolio> { calls++; gate.await(); return result }
    }

    private fun content(isRefreshing: Boolean = false, transientError: WalletError? = null) =
        HomeUiState.Content(portfolio, now, isRefreshing, transientError)

    private object UnreachableRepository : WalletRepository {
        var calls = 0
        override suspend fun loadPortfolio(): Result<Portfolio> { calls++; error("a refused capsule must not load anything") }
    }

    @Test fun refusedDeviceMutesBeforeAnyLoadAndStaysMuted() = runTest(main.dispatcher) {
        val vm = HomeViewModel(UnreachableRepository, capsuleAdmits = { false }) { now }
        vm.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(HomeUiState.Error(WalletError.Unexpected(HomeViewModel.CAPSULE_REFUSED_MESSAGE)), awaitItem())
        }
        advanceUntilIdle()
        assertEquals(0, UnreachableRepository.calls)

        vm.refresh()
        advanceUntilIdle()
        assertEquals(HomeUiState.Error(WalletError.Unexpected(HomeViewModel.CAPSULE_REFUSED_MESSAGE)), vm.state.value)
        assertEquals(0, UnreachableRepository.calls)
    }

    @Test fun admittedDeviceLoads() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio))), capsuleAdmits = { true }) { now }
        vm.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(content(), awaitItem())
        }
    }

    @Test fun initLoadsThenShowsContent() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio)))) { now }
        vm.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(content(), awaitItem())
        }
    }

    @Test fun initFailureShowsError() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(fail(WalletError.Network)))) { now }
        vm.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(HomeUiState.Error(WalletError.Network), awaitItem())
        }
    }

    @Test fun retryFromErrorGoesLoadingThenContent() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(fail(WalletError.Network), Result.success(portfolio)))) { now }
        vm.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(HomeUiState.Error(WalletError.Network), awaitItem())
            vm.refresh()
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(content(), awaitItem())
        }
    }

    @Test fun failedRefreshKeepsDataAndSetsTransientError() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio), fail(WalletError.RateLimited)))) { now }
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(content(transientError = WalletError.RateLimited), vm.state.value)
    }

    @Test fun refreshShowsIsRefreshingWhileLoading() = runTest(main.dispatcher) {
        val repo = GatedRepository(Result.success(portfolio))
        val vm = HomeViewModel(repo) { now }
        repo.gate.complete(Unit)
        advanceUntilIdle()
        repo.gate = CompletableDeferred()
        vm.state.test {
            assertEquals(content(), awaitItem())
            vm.refresh()
            assertEquals(content(isRefreshing = true), awaitItem())
            repo.gate.complete(Unit)
            assertEquals(content(), awaitItem())
        }
    }

    @Test fun secondRefreshDuringLoadIsIgnored() = runTest(main.dispatcher) {
        val repo = GatedRepository(Result.success(portfolio))
        val vm = HomeViewModel(repo) { now }
        repo.gate.complete(Unit)
        advanceUntilIdle()
        repo.gate = CompletableDeferred()
        vm.refresh()
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        repo.gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, repo.calls)
    }

    @Test fun onTransientErrorShownClearsIt() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio), fail(WalletError.Network)))) { now }
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        vm.onTransientErrorShown()
        assertEquals(content(), vm.state.value)
    }

    @Test fun lastUpdatedComesFromClock() = runTest(main.dispatcher) {
        val later = Instant.parse("2026-11-28T13:45:00Z")
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio)))) { later }
        advanceUntilIdle()
        assertEquals(later, (vm.state.value as HomeUiState.Content).lastUpdated)
    }

    @Test fun aTableThatAsksForRefreshOverNothingMutesInsteadOfCrashing() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(Result.success(portfolio))), decide = { _, _, _, _ -> HOME_STATE_REFRESHING }) { now }
        advanceUntilIdle()
        assertEquals(HomeUiState.Error(WalletError.Unexpected(HomeViewModel.CAPSULE_REFUSED_MESSAGE)), vm.state.value)
    }

    @Test fun aLoadedCodeWithoutAResultMutesInsteadOfCrashing() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(fail(WalletError.Network))), decide = { _, loaded, _, _ -> if (loaded) HOME_STATE_LOADED else HOME_STATE_LOADING }) { now }
        advanceUntilIdle()
        assertEquals(HomeUiState.Error(WalletError.Unexpected(HomeViewModel.CAPSULE_REFUSED_MESSAGE)), vm.state.value)
    }

    @Test fun aKeptCodeOverNothingMutesInsteadOfCrashing() = runTest(main.dispatcher) {
        val vm = HomeViewModel(QueueRepository(listOf(fail(WalletError.Network))), decide = { _, loaded, _, _ -> if (loaded) HOME_KEPT_WITH_ERROR else HOME_STATE_LOADING }) { now }
        advanceUntilIdle()
        assertEquals(HomeUiState.Error(WalletError.Unexpected(HomeViewModel.CAPSULE_REFUSED_MESSAGE)), vm.state.value)
    }
}
