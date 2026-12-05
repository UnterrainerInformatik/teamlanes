package at.elitezettl.kanban.client.season

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.CalendarDay
import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.SeasonDto
import at.elitezettl.kanban.client.api.SeasonsDto
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.SeasonSave
import at.elitezettl.kanban.client.localToday
import at.elitezettl.kanban.client.parseDueDate
import kotlinx.coroutines.launch

/**
 * `Termine …`: every season with its calendar window and extra dates, today's season marked. Adding a date (preset to
 * today) or removing one is saved at once; a refusal (also a `403` when the admin role was taken away meanwhile) is
 * shown at the season in the interface language and the list stays as it was.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeasonDatesDialog(store: BoardStore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val texts = strings
    val today = remember { localToday() }
    var seasons by remember { mutableStateOf<SeasonsDto?>(null) }
    var failed by remember { mutableStateOf(false) }
    val inputs = remember { mutableStateMapOf<String, String>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        val loaded = store.loadSeasons()
        if (loaded == null) failed = true else seasons = loaded
    }

    LaunchedEffect(store) { reload() }

    fun save(season: SeasonDto, dates: List<String>, added: CalendarDay?) {
        busy = true
        scope.launch {
            when (val result = store.setExtraDates(season.id, dates)) {
                is SeasonSave.Saved -> {
                    // A saved change may have resolved a refusal at another season too
                    errors.clear()
                    inputs.remove(season.id)
                    reload()
                }
                is SeasonSave.Refused -> errors[season.id] = refusal(seasons, season, added, result.message, texts)
                SeasonSave.Forbidden -> errors[season.id] = texts.notAdmin
                SeasonSave.Failed -> {}
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(strings.seasonDatesTitle) },
        confirmButton = { TextButton(onClick = onClose) { Text(strings.close) } },
        text = {
            Column(
                Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(strings.seasonDatesHint, style = MaterialTheme.typography.bodyMedium)
                val list = seasons
                when {
                    list != null -> list.seasons.forEach { season ->
                        HorizontalDivider()
                        SeasonEntry(
                            season = season,
                            current = season.id == list.current,
                            input = inputs[season.id] ?: today.display(),
                            error = errors[season.id],
                            enabled = !busy,
                            onInput = {
                                inputs[season.id] = it
                                errors.remove(season.id)
                            },
                            onAdd = {
                                val date = parseDueDate(inputs[season.id] ?: today.display(), today).getOrNull()
                                if (date == null) {
                                    errors[season.id] = texts.seasonInvalidDate
                                } else {
                                    save(season, (season.extraDates + date.iso()).distinct(), date)
                                }
                            },
                            onRemove = { iso -> save(season, season.extraDates - iso, null) },
                        )
                    }
                    failed -> Text(strings.seasonLoadFailed, color = MaterialTheme.colorScheme.error)
                    else -> Text(strings.seasonLoading)
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonEntry(
    season: SeasonDto,
    current: Boolean,
    input: String,
    error: String?,
    enabled: Boolean,
    onInput: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.seasonName(season.id, season.label), style = MaterialTheme.typography.titleMedium)
            if (current) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                    Text(
                        strings.seasonToday,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        season.nextWindow?.let { window ->
            Text(
                strings.seasonWindow(display(window.from), display(window.to)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (season.extraDates.isEmpty()) {
            Text(strings.seasonNoExtra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                season.extraDates.forEach { iso ->
                    InputChip(
                        selected = false,
                        enabled = enabled,
                        onClick = { onRemove(iso) },
                        label = { Text(display(iso)) },
                        trailingIcon = {
                            Icon(
                                at.elitezettl.kanban.client.theme.Icons.Close,
                                contentDescription = "${strings.seasonRemove} ${display(iso)}",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInput,
                label = { Text(strings.seasonDate) },
                singleLine = true,
                isError = error != null,
                modifier = Modifier.width(170.dp),
            )
            OutlinedButton(onClick = onAdd, enabled = enabled) { Text(strings.seasonAdd) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** `DD.MM.YYYY` of an ISO date, the ISO text itself when it cannot be read. */
private fun display(iso: String): String = CalendarDay.parseIso(iso)?.display() ?: iso

/**
 * The refusal in the language of [strings]: for a date that is an extra date of another season, names that season from the list the
 * dialog shows; otherwise the server's sentence.
 */
internal fun refusal(seasons: SeasonsDto?, season: SeasonDto, added: CalendarDay?, message: String, strings: Strings): String {
    val iso = added?.iso() ?: return message
    val owner = seasons?.seasons?.firstOrNull { it.id != season.id && iso in it.extraDates }
    return if (owner != null) strings.seasonDateTaken(added.display(), strings.seasonName(owner.id, owner.label)) else message
}
