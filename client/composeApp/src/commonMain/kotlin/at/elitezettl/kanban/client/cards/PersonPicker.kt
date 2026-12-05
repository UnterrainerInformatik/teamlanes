package at.elitezettl.kanban.client.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.restoreKeyboardFocus

/** Entries of [people] whose names or e-mail contain [query], in the server's order (`Offen` first). */
fun filterPeople(people: List<LaneDto>, query: String): List<LaneDto> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return people
    return people.filter { lane ->
        listOfNotNull(lane.displayName, lane.firstName, lane.lastName, lane.email, lane.username)
            .any { it.lowercase().contains(needle) }
    }
}

private val LIST_HEIGHT = 420.dp

/**
 * `Offen` and every person from `GET /api/lanes`, searchable by name; [onPick] gets the lane, closing the dialog
 * calls [onCancel] and sends nothing. [people] `null` while loading. The search field has the focus from the start.
 * `Esc` calls [onCancel] and is consumed, so a dialog behind the picker does not see it; the dialog's own
 * `onDismissRequest` does not fire for `Esc` on Compose/Wasm. Closing with `Esc` removes the focused search field
 * without a click, so [restoreKeyboardFocus] hands the keys back to the window.
 */
@Composable
fun PersonPicker(people: List<LaneDto>?, onPick: (LaneDto) -> Unit, onCancel: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { searchFocus.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                onCancel()
                restoreKeyboardFocus()
                true
            } else {
                false
            }
        },
        title = { Text(strings.pickerTitle) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(strings.pickerSearch) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                )
                // Fixed height, so the dialog does not shrink and jump while the user types
                Box(Modifier.fillMaxWidth().height(LIST_HEIGHT)) {
                    when {
                        people == null -> Text(strings.pickerLoading, Modifier.padding(top = 16.dp))
                        else -> {
                            val shown = filterPeople(people, query)
                            if (shown.isEmpty()) Text(strings.pickerEmpty, Modifier.padding(top = 16.dp))
                            LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
                                items(shown, key = { it.username ?: "" }) { lane ->
                                    Text(
                                        strings.laneName(lane),
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onPick(lane) }
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text(strings.cancel) } },
    )
}
