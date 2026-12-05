package at.elitezettl.kanban.client.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.strings
import at.elitezettl.kanban.client.cards.DragState
import at.elitezettl.kanban.client.cards.DropTarget
import at.elitezettl.kanban.client.theme.Icons

/** The `Erledigt` and `Zuweisen` targets at the bottom, shown while a card is dragged. */
@Composable
fun DropBar(drag: DragState, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DropZone(drag, DropTarget.Done, strings.dropDone, Icons.Check, Color(0xFF2E7D32), Modifier.weight(1f))
        DropZone(drag, DropTarget.Assign, strings.dropAssign, Icons.PersonAdd, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
    }
}

@Composable
private fun DropZone(
    drag: DragState,
    target: DropTarget,
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier,
) {
    DisposableEffect(target) { onDispose { drag.forgetTarget(target) } }
    val active = drag.target == target
    Surface(
        modifier = modifier.height(88.dp).onGloballyPositioned { drag.targetBounds(target, it.boundsInRoot()) },
        shape = RoundedCornerShape(16.dp),
        color = if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (active) Color.White else accent,
        border = BorderStroke(3.dp, accent),
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.titleLarge)
        }
    }
}
