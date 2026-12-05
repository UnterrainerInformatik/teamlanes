package at.elitezettl.kanban.client.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.TestMailResult
import at.elitezettl.kanban.client.strings
import kotlinx.coroutines.launch

/**
 * `Test-Mail …`: an address field prefilled with [initialAddress], `Senden` (enabled for a non-empty field, with a
 * progress indicator while the server waits for the mail server) and `Schließen`. The result or the refusal is shown
 * in the dialog, which stays open for another try.
 */
@Composable
fun TestMailDialog(store: BoardStore, initialAddress: String?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf(initialAddress.orEmpty()) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TestMailResult?>(null) }

    fun send() {
        if (address.isBlank() || sending) return
        sending = true
        result = null
        scope.launch {
            result = store.sendTestMail(address)
            sending = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.testMailTitle) },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (sending) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Button(onClick = ::send, enabled = address.isNotBlank() && !sending) { Text(strings.testMailSend) }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(strings.close) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings.testMailHint, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        result = null
                    },
                    label = { Text(strings.testMailAddress) },
                    singleLine = true,
                    enabled = !sending,
                    isError = result is TestMailResult.Refused,
                    modifier = Modifier.fillMaxWidth(),
                )
                when (val shown = result) {
                    is TestMailResult.Sent -> Text(
                        strings.testMailSent(shown.to),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is TestMailResult.Refused -> Text(
                        shown.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    null -> {}
                }
            }
        },
    )
}
