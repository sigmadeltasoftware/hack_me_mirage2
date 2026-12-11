package be.sigmadelta.solwallet.ui

import com.libmorgana.mirage.annotations.MirageSealedOperation

internal const val HOME_STATE_REFUSED = 0

internal const val HOME_STATE_LOADING = 1

internal const val HOME_STATE_REFRESHING = 2

internal const val HOME_STATE_LOADED = 3

internal const val HOME_KEPT_WITH_ERROR = 4

internal const val HOME_STATE_FAILED = 5

internal val HOME_STATES = setOf(HOME_STATE_REFUSED, HOME_STATE_LOADING, HOME_STATE_REFRESHING, HOME_STATE_LOADED, HOME_KEPT_WITH_ERROR, HOME_STATE_FAILED)

internal fun sealedDecision(call: () -> Int): Int = try {
    call()
} catch (refused: Exception) {
    HOME_STATE_REFUSED
} catch (unbound: LinkageError) {
    HOME_STATE_REFUSED
}

@MirageSealedOperation
internal fun home_next_state(admitted: Boolean, loaded: Boolean, has_content: Boolean, succeeded: Boolean): Int = when {
    !admitted -> HOME_STATE_REFUSED
    !loaded -> if (has_content) HOME_STATE_REFRESHING else HOME_STATE_LOADING
    succeeded -> HOME_STATE_LOADED
    has_content -> HOME_KEPT_WITH_ERROR
    else -> HOME_STATE_FAILED
}
