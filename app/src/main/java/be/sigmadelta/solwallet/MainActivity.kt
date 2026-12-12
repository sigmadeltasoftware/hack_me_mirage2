package be.sigmadelta.solwallet

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import be.sigmadelta.solwallet.ui.ChallengeHeading
import be.sigmadelta.solwallet.ui.HomeScreen
import be.sigmadelta.solwallet.ui.HomeViewModel
import be.sigmadelta.solwallet.ui.theme.SolWalletTheme

class MainActivity : ComponentActivity() {
    private val app get() = application as SolWalletApp

    private val viewModel: HomeViewModel by viewModels {
        viewModelFactory { initializer { HomeViewModel(app.repository) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            SolWalletTheme {
                Column(Modifier.fillMaxSize()) {
                    ChallengeHeading()
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
                    ) {
                        WalletSetup(app.walletAddress) {
                            val state by viewModel.state.collectAsStateWithLifecycle()
                            HomeScreen(
                                state = state,
                                address = app.walletAddress,
                                onRefresh = viewModel::refresh,
                                onTransientErrorShown = viewModel::onTransientErrorShown,
                                proofAction = { if (ProtectedWallet.proofAvailable) OfflineProofAction() },
                            )
                        }
                    }
                }
            }
        }
    }
}
