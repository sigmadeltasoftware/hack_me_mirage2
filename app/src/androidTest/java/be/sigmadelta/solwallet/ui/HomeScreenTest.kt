package be.sigmadelta.solwallet.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import be.sigmadelta.solwallet.domain.Holding
import be.sigmadelta.solwallet.domain.Portfolio
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.ui.theme.SolWalletTheme
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()

    private val address = "7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU"
    private val sol = Holding(Holding.NATIVE_SOL_ID, "SOL", "Solana", BigDecimal("1"), BigDecimal("10.00"), null, true)
    private val bonk = Holding("BonkMint1", "BONK", "Bonk", BigDecimal("12000000000"), null, null, false)
    private val jup = Holding("JupMint1", "JUP", "Jupiter", BigDecimal("5"), BigDecimal("2.50"), null, false)

    private fun show(state: HomeUiState, onRefresh: () -> Unit = {}) = rule.setContent {
        SolWalletTheme { HomeScreen(state, address, onRefresh = onRefresh, onTransientErrorShown = {}) }
    }

    private fun content(vararg holdings: Holding) =
        HomeUiState.Content(Portfolio.of(holdings.toList()), Instant.now(), isRefreshing = false, transientError = null)

    @Test fun publicWalletIsCopyableBeforeFirstBalance() {
        rule.setContent {
            SolWalletTheme { WalletPreview(address) { WalletLoading() } }
        }
        rule.onNodeWithText(address).assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithText("UPDATED").assertDoesNotExist()
        rule.onNodeWithText("PRICES").assertDoesNotExist()
    }

    @Test fun addressRemainsAvailableWhileLoading() {
        show(HomeUiState.Loading)
        rule.onNodeWithText(address).assertIsDisplayed().assertHasClickAction()
    }

    @Test fun contentShowsTotalAndUnpricedNote() {
        show(content(sol, jup, bonk))
        rule.onNodeWithText("$12.50").assertIsDisplayed()
        rule.onNodeWithText("Excludes 1 unpriced token").assertIsDisplayed()
    }

    @Test fun contentHidesNoteWhenAllPriced() {
        show(content(sol))
        rule.onNodeWithText("Excludes", substring = true).assertDoesNotExist()
    }

    @Test fun unpricedRowShowsNoPrice() {
        show(content(sol, bonk))
        rule.onNodeWithText("no price").assertIsDisplayed()
    }

    @Test fun retryableErrorShowsRetry() {
        var refreshed = 0
        show(HomeUiState.Error(WalletError.Network)) { refreshed++ }
        rule.onNodeWithText(address).assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithText("No connection").assertIsDisplayed()
        rule.onNodeWithText("Retry").performClick()
        assertEquals(1, refreshed)
    }

    @Test fun invalidApiKeyErrorHasNoRetry() {
        show(HomeUiState.Error(WalletError.InvalidApiKey))
        rule.onNodeWithText("Helius API key is wrong", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test fun footerShowsSigmaDelta() {
        show(content(sol, bonk))
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Built by Sigma Delta"))
        rule.onNodeWithText("Built by Sigma Delta").assertIsDisplayed()
    }

    @Test fun fullAddressIsShownWithoutTruncation() {
        rule.setContent {
            SolWalletTheme {

                Box(Modifier.width(280.dp)) {
                    HomeScreen(content(sol), address, onRefresh = {}, onTransientErrorShown = {})
                }
            }
        }
        rule.onNodeWithText(address).assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(address, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("the address is cut off", layouts.single().hasVisualOverflow)
    }

    @Test fun holdingsWithTheSameSymbolAndNameBothShow() {
        val a = Holding("MintA111", "RAP", "Raydium alpha", BigDecimal("1"), null, null, false)
        val b = Holding("MintB222", "RAP", "Raydium alpha", BigDecimal("2"), null, null, false)
        show(content(sol, a, b))
        rule.onAllNodesWithText("RAP").assertCountEquals(2)
    }

    @Test fun largeTotalStaysOnOneLineOnANarrowScreen() {
        val whale = Holding(Holding.NATIVE_SOL_ID, "SOL", "Solana", BigDecimal("8000"), BigDecimal("1234000.00"), null, true)
        val dust = Holding("JupMint1", "JUP", "Jupiter", BigDecimal("700"), BigDecimal("567.89"), null, false)
        rule.setContent {
            SolWalletTheme {
                Box(Modifier.width(280.dp)) {
                    HomeScreen(content(whale, dust), address, onRefresh = {}, onTransientErrorShown = {})
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("$1,234,567.89", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val total = layouts.single()
        assertEquals("the total wraps", 1, total.lineCount)
        assertFalse("the total is cut off", total.hasVisualOverflow)
    }

    @Test fun receiptLabelsStayOnOneLineAtLargeFontScale() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                SolWalletTheme { HomeScreen(content(sol), address, onRefresh = {}, onTransientErrorShown = {}) }
            }
        }
        for (label in listOf("UPDATED", "PRICES")) {
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("$label wraps", 1, layouts.single().lineCount)
        }
    }

    @Test fun receiptHasNoKeyPairRow() {
        show(content(sol))
        rule.onNodeWithText("KEY PAIR", substring = true).assertDoesNotExist()
    }
}
