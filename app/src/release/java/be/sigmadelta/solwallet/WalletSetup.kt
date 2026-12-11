package be.sigmadelta.solwallet

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import be.sigmadelta.solwallet.mirage.VaultEnrollment
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SetupState { Checking, NeedsCode, Retry, Ready }

private class SetupCodeRequired : Exception()

private suspend fun prepareVault(context: Context, code: String?): SetupState = withContext(Dispatchers.IO) {
    try {
        val endpoint = URI(BuildConfig.VAULT_ENROLLMENT_URL).toURL()
        val authority = VaultEnrollment.https(endpoint) { code ?: throw SetupCodeRequired() }
        if (code == null) VaultEnrollment.ensure(context, authority)
        else VaultEnrollment.reEnroll(context, authority)
        SetupState.Ready
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: SetupCodeRequired) {
        SetupState.NeedsCode
    } catch (_: Exception) {
        SetupState.Retry
    }
}

@Composable
internal fun WalletSetup(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(SetupState.Checking) }
    var code by remember { mutableStateOf("") }
    LaunchedEffect(context) { state = prepareVault(context, null) }

    if (state == SetupState.Ready) {
        content()
        return
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state == SetupState.Checking) {
            CircularProgressIndicator()
            Text("Checking wallet setup…")
        } else {
            Text(if (state == SetupState.Retry) "Wallet setup didn’t finish. Try again online." else "Set up this wallet")
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.take(8192) },
                label = { Text("Setup code") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
            )
            Button(enabled = code.isNotBlank(), onClick = {
                val submitted = code.trim()
                code = ""
                state = SetupState.Checking
                scope.launch { state = prepareVault(context, submitted) }
            }) {
                Text("Set up wallet")
            }
        }
    }
}
