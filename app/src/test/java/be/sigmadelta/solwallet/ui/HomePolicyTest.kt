package be.sigmadelta.solwallet.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HomePolicyTest {
    private val inputs = listOf(false, true).flatMap { admitted ->
        listOf(false, true).flatMap { loaded ->
            listOf(false, true).flatMap { hasContent ->
                listOf(false, true).map { succeeded -> Quad(admitted, loaded, hasContent, succeeded) }
            }
        }
    }

    @Test
    fun refusalComesFirstWhateverElseIsTrue() {
        inputs.filter { !it.admitted }.forEach { input ->
            assertEquals(input.toString(), HOME_STATE_REFUSED, home_next_state(input.admitted, input.loaded, input.hasContent, input.succeeded))
        }
    }

    @Test
    fun beforeTheLoadTheScreenShowsLoadingOrRefreshingOverContent() {
        for (input in inputs.filter { it.admitted && !it.loaded }) {
            val expected = if (input.hasContent) HOME_STATE_REFRESHING else HOME_STATE_LOADING
            assertEquals(input.toString(), expected, home_next_state(input.admitted, input.loaded, input.hasContent, input.succeeded))
        }
    }

    @Test
    fun afterTheLoadSuccessIsContentAndFailureKeepsOrDropsContent() {
        for (input in inputs.filter { it.admitted && it.loaded }) {
            val expected = when {
                input.succeeded -> HOME_STATE_LOADED
                input.hasContent -> HOME_KEPT_WITH_ERROR
                else -> HOME_STATE_FAILED
            }
            assertEquals(input.toString(), expected, home_next_state(input.admitted, input.loaded, input.hasContent, input.succeeded))
        }
    }

    @Test
    fun everyCodeIsKnownToTheTable() {
        val codes = inputs.map { home_next_state(it.admitted, it.loaded, it.hasContent, it.succeeded) }.toSet()
        assertEquals(setOf(HOME_STATE_REFUSED, HOME_STATE_LOADING, HOME_STATE_REFRESHING, HOME_STATE_LOADED, HOME_KEPT_WITH_ERROR, HOME_STATE_FAILED), codes)
    }

    @Test
    fun aRefusingOrUnboundCapsuleIsARefusalNotACrash() {
        assertEquals(HOME_STATE_REFUSED, sealedDecision { throw IllegalStateException("MIRAGE_CAPSULE[E_DISPATCH]") })
        assertEquals(HOME_STATE_REFUSED, sealedDecision { throw UnsatisfiedLinkError("unbound") })
        assertEquals(HOME_STATE_LOADED, sealedDecision { HOME_STATE_LOADED })
    }

    private data class Quad(val admitted: Boolean, val loaded: Boolean, val hasContent: Boolean, val succeeded: Boolean)
}
