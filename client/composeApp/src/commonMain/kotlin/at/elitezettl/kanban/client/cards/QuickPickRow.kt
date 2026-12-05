package at.elitezettl.kanban.client.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.theme.laneColor

/** The lanes the server ranked for quick picking, in rank order; empty while [people] is not loaded. */
fun quickPicks(people: List<LaneDto>?): List<LaneDto> =
    people.orEmpty().filter { it.quickPickRank != null }.sortedBy { it.quickPickRank }

/**
 * One button per ranked lane, in the lane's colour; the button of [selected] (a user name) is filled. Shows nothing
 * while the lanes are loading or when none is ranked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickPickRow(
    people: List<LaneDto>?,
    selected: String?,
    enabled: Boolean,
    onPick: (LaneDto) -> Unit,
    modifier: Modifier = Modifier,
) {
    val picks = quickPicks(people)
    if (picks.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (lane in picks) {
            val color = laneColor(lane.colorIndex)
            val accent = color?.accent ?: MaterialTheme.colorScheme.primary
            if (lane.username == selected) {
                Button(
                    onClick = { onPick(lane) },
                    enabled = enabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = color?.onAccent ?: MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(strings.laneName(lane)) }
            } else {
                OutlinedButton(
                    onClick = { onPick(lane) },
                    enabled = enabled,
                    border = BorderStroke(1.dp, accent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                ) { Text(strings.laneName(lane)) }
            }
        }
    }
}
