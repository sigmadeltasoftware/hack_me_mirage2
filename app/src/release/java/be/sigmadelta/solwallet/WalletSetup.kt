package be.sigmadelta.solwallet

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import be.sigmadelta.solwallet.mirage.BackgroundEnrollment
import be.sigmadelta.solwallet.mirage.BackgroundEnrollment.State
import be.sigmadelta.solwallet.mirage.VaultEnrollment
import be.sigmadelta.solwallet.ui.WalletLoading
import be.sigmadelta.solwallet.ui.WalletPreview
import be.sigmadelta.solwallet.ui.theme.Film
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private fun fetchTicket(endpoint: URL): String {
    val request = endpoint.openConnection() as HttpsURLConnection
    try {
        request.instanceFollowRedirects = false
        request.useCaches = false
        request.connectTimeout = 5_000
        request.readTimeout = 10_000
        val status = request.responseCode
        if (status != 200) throw VaultEnrollment.HttpFailure(status)
        return DataInputStream(request.inputStream).use { input ->
            val bytes = ByteArray(64)
            input.readFully(bytes)
            val ticket = bytes.toString(Charsets.US_ASCII)
            check(input.read() == -1 && ticket.matches(Regex("[0-9a-f]{64}")))
            ticket
        }
    } finally {
        request.disconnect()
    }
}

// A ticket is shared by the two requests of one attempt, never by retries.
private fun newAuthority(): VaultEnrollment.Authority {
    val endpoint = URI(BuildConfig.VAULT_ENROLLMENT_URL).toURL()
    val ticket by lazy { fetchTicket(endpoint) }
    return VaultEnrollment.https(endpoint) { ticket }
}

internal class WalletEnrollmentModel(application: Application) : AndroidViewModel(application) {
    private val status = MutableStateFlow(State.CHECKING)
    val state = status.asStateFlow()
    private val session = BackgroundEnrollment.start(application, ::newAuthority) { status.value = it }

    fun retry() = session.retry()
    fun recover() = session.recover()
    override fun onCleared() = session.close()
}

@Composable
internal fun WalletSetup(address: String, content: @Composable () -> Unit) {
    val enrollment = viewModel<WalletEnrollmentModel>()
    val state by enrollment.state.collectAsStateWithLifecycle()
    if (state == State.READY) {
        content()
        return
    }

    WalletPreview(address) {
        if (state == State.CHECKING) {
            WalletLoading()
        } else {
            Column(
                Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (state) {
                    State.WAITING_FOR_NETWORK -> {
                        Text("Balances and signing will resume when you’re online.", color = Film.Paper)
                        Button(onClick = enrollment::retry) { Text("Retry") }
                    }
                    State.UNAVAILABLE -> {
                        Text("Balances and signing are unavailable. Check your connection and try again.", color = Film.Paper)
                        Button(onClick = enrollment::retry) { Text("Retry") }
                    }
                    State.RECOVERY_REQUIRED -> {
                        Text("This phone couldn’t read the saved wallet key. Connect to restore balances and signing.", color = Film.Paper)
                        Button(onClick = enrollment::recover) { Text("Restore access") }
                    }
                    State.UNSUPPORTED -> Text(
                        "Balances and signing need Android Remote Key Provisioning (RKP). This phone supplied a factory certificate.",
                        color = Film.Paper,
                    )
                    State.CHECKING, State.READY -> Unit
                }
            }
        }
    }
}
