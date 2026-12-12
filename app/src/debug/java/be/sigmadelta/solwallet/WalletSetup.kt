package be.sigmadelta.solwallet

import androidx.compose.runtime.Composable

@Composable
internal fun WalletSetup(@Suppress("UNUSED_PARAMETER") address: String, content: @Composable () -> Unit) = content()
