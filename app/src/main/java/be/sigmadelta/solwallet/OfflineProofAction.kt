package be.sigmadelta.solwallet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

@Composable
internal fun OfflineProofAction() {
    var visible by remember { mutableStateOf(false) }
    TextButton(onClick = { visible = true }, modifier = Modifier.navigationBarsPadding().fillMaxWidth()) {
        Text("Offline wallet proof")
    }
    if (!visible) return

    val scope = rememberCoroutineScope()
    var challenge by remember { mutableStateOf(ByteArray(32).also(SecureRandom()::nextBytes).hex()) }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val valid = challenge.length == 64 && challenge.all { it in "0123456789abcdefABCDEF" }
    fun sign(secondary: Boolean) {
        busy = true
        result = ""
        val request = challenge.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        scope.launch {
            try {
                val proof = withContext(Dispatchers.IO) { ProtectedWallet.proof(request, secondary) }
                result = if (proof == null || proof.size != 128) "Proof unavailable" else buildString {
                    appendLine(if (secondary) "Receipt signer · 2" else "Wallet signer · 1")
                    appendLine("Challenge  ${request.hex()}")
                    appendLine("Public key  ${proof.copyOfRange(0, 32).hex()}")
                    appendLine("Nonce  ${proof.copyOfRange(32, 64).hex()}")
                    append("Signature  ${proof.copyOfRange(64, 128).hex()}")
                }
            } catch (_: UnsatisfiedLinkError) {
                result = "Proof unavailable"
            } finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = { visible = false },
        title = { Text("Offline proof of possession") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = challenge, onValueChange = { challenge = it; result = "" },
                    label = { Text("32-byte challenge in hex") }, enabled = !busy)
                if (BuildConfig.HAS_RECEIPT_PROOF)
                    TextButton(onClick = { sign(true) }, enabled = valid && !busy) { Text("Sign with receipt key") }
                if (result.isNotEmpty()) SelectionContainer { Text(result, Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { TextButton(onClick = { sign(false) }, enabled = valid && !busy) { Text("Sign with wallet") } },
        dismissButton = { TextButton(onClick = { visible = false }) { Text("Close") } },
    )
}
