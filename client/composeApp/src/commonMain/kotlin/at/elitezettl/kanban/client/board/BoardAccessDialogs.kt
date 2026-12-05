package at.elitezettl.kanban.client.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.boardPath
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.theme.Icons
import kotlinx.coroutines.launch

/**
 * The mark of a protected board: a lock and its [role], heard by screen readers as `Nur für Rolle <role>`. Used in the
 * board list and after the board name in the header.
 */
@Composable
fun RoleMark(
    role: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    iconSize: Dp = 16.dp,
    color: Color = LocalContentColor.current,
) {
    val label = strings.onlyForRoleNamed(role)
    Row(
        modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.Lock, contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
        Text(role, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** `Alle` (`null`) and every one of [roles], one radio button each; [selected] is the chosen one. */
@Composable
private fun RoleChoice(roles: List<String>, selected: String?, enabled: Boolean, onSelect: (String?) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Text(strings.onlyForRole, style = MaterialTheme.typography.labelLarge)
        (listOf<String?>(null) + roles).forEach { role ->
            Row(
                Modifier.fillMaxWidth().selectable(
                    selected = role == selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = { onSelect(role) },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = role == selected, onClick = null, enabled = enabled)
                if (role == null) {
                    Text(strings.everyone, Modifier.padding(start = 8.dp))
                } else {
                    RoleMark(role, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/**
 * `Neues Board …`: `Name` (lowercased while typing) and `Nur für Rolle` with `Alle` and every role of [roles].
 * `Anlegen` stores the board, protected by the chosen role, and calls [onOpen] with its address; a refusal stays in
 * the dialog in the interface language.
 */
@Composable
fun NewBoardDialog(store: BoardStore, roles: List<String>, onOpen: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refusal by remember { mutableStateOf<String?>(null) }

    fun create() {
        val board = name.trim()
        if (board.isEmpty() || busy) return
        busy = true
        refusal = null
        scope.launch {
            when (val result = store.createBoard(board, role)) {
                AccessChange.Done -> {
                    onClose()
                    onOpen(boardPath(board))
                }
                is AccessChange.Refused -> refusal = result.message
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.newBoardTitle) },
        confirmButton = {
            Button(onClick = ::create, enabled = name.isNotBlank() && !busy) { Text(strings.create) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(strings.cancel) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.lowercase()
                        refusal = null
                    },
                    label = { Text(strings.boardNameLabel) },
                    placeholder = { Text(strings.openBoardHint) },
                    singleLine = true,
                    enabled = !busy,
                    isError = refusal != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                RoleChoice(roles, role, enabled = !busy) {
                    role = it
                    refusal = null
                }
                refusal?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
    )
}

/**
 * `Zugriff …` of board [board], protected by [current] (`null`: public): `Alle` or one of [roles]; `Speichern` sets
 * it and closes the dialog, the header follows with the next snapshot. A refusal stays in the dialog.
 */
@Composable
fun BoardAccessDialog(
    store: BoardStore,
    board: String,
    current: String?,
    roles: List<String>,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var role by remember { mutableStateOf(current) }
    var busy by remember { mutableStateOf(false) }
    var refusal by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (busy) return
        busy = true
        refusal = null
        scope.launch {
            when (val result = store.setAccess(board, role)) {
                AccessChange.Done -> onClose()
                is AccessChange.Refused -> refusal = result.message
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.boardAccessTitle(board)) },
        confirmButton = {
            Button(onClick = ::save, enabled = role != current && !busy) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(strings.cancel) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RoleChoice((roles + listOfNotNull(current)).distinct().sorted(), role, enabled = !busy) {
                    role = it
                    refusal = null
                }
                refusal?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
    )
}
