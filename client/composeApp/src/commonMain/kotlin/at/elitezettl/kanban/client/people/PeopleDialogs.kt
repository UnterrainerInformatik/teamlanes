package at.elitezettl.kanban.client.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.api.LaneKind
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.PeopleChange
import kotlinx.coroutines.launch

/** The active people of `GET /api/lanes`, in lane order. */
private fun List<LaneDto>.activePeople(): List<LaneDto> = filter { it.kind == LaneKind.PERSON && it.active }

/**
 * `Ich bin …` (open mode): the active people plus `Niemand (Gast)`, the current choice marked. Choosing one stores it
 * in this browser and closes the dialog.
 */
@Composable
fun ChoosePersonDialog(store: BoardStore, onClose: () -> Unit) {
    val people by store.people.collectAsState()
    val me by store.me.collectAsState()
    LaunchedEffect(store) { store.loadPeople() }
    fun choose(username: String?) {
        store.choosePerson(username)
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.choosePersonTitle) },
        confirmButton = { TextButton(onClick = onClose) { Text(strings.cancel) } },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(strings.choosePersonHint, style = MaterialTheme.typography.bodyMedium)
                val list = people
                if (list == null) {
                    Text(strings.peopleLoading, Modifier.padding(top = 12.dp))
                } else {
                    ChoiceRow(strings.nobodyGuest, me?.username == null) { choose(null) }
                    list.activePeople().forEach { person ->
                        ChoiceRow(person.displayName, me?.username == person.username) { choose(person.username) }
                    }
                }
            }
        },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

/**
 * `Personen verwalten …` (open mode): the active people with `Umbenennen` and `Entfernen` (with a confirmation naming
 * the open cards that stay), and a field with `Hinzufügen`. Refusals of the server are shown in German; changes reach
 * every open board through the live updates.
 */
@Composable
fun PeopleDialog(store: BoardStore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val people by store.people.collectAsState()
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<LaneDto?>(null) }
    var renameText by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<LaneDto?>(null) }
    LaunchedEffect(store) { store.loadPeople() }

    fun run(change: suspend () -> PeopleChange, onDone: () -> Unit) {
        busy = true
        error = null
        scope.launch {
            when (val result = change()) {
                PeopleChange.Done -> onDone()
                is PeopleChange.Refused -> error = result.message
                PeopleChange.Failed -> {}
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.peopleTitle) },
        confirmButton = { TextButton(onClick = onClose) { Text(strings.close) } },
        text = {
            Column(
                Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            error = null
                        },
                        label = { Text(strings.peopleNewName) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = { run({ store.addPerson(newName) }) { newName = "" } },
                        enabled = !busy,
                    ) { Text(strings.peopleAdd) }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                val list = people?.activePeople()
                when {
                    list == null -> Text(strings.peopleLoading)
                    list.isEmpty() -> Text(strings.peopleEmpty)
                    else -> list.forEach { person ->
                        HorizontalDivider()
                        if (renaming?.username == person.username) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = renameText,
                                    onValueChange = {
                                        renameText = it
                                        error = null
                                    },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        run({ store.renamePerson(person.username!!, renameText) }) { renaming = null }
                                    },
                                    enabled = !busy,
                                ) { Text(strings.peopleRename) }
                                TextButton(onClick = { renaming = null }) { Text(strings.cancel) }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(person.displayName, Modifier.weight(1f))
                                TextButton(
                                    onClick = {
                                        renaming = person
                                        renameText = person.displayName
                                        error = null
                                    },
                                    enabled = !busy,
                                ) { Text(strings.peopleRename) }
                                TextButton(onClick = { removing = person }, enabled = !busy) {
                                    Text(strings.peopleRemove)
                                }
                            }
                        }
                    }
                }
            }
        },
    )

    removing?.let { person ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(strings.peopleRemoveTitle) },
            text = { Text(strings.removePersonText(person.displayName, person.openCardCount)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    run({ store.removePerson(person.username!!) }) {}
                }) { Text(strings.peopleRemove) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(strings.cancel) } },
        )
    }
}
