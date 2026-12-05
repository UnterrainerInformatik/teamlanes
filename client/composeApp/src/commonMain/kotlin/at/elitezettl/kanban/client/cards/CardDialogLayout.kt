package at.elitezettl.kanban.client.cards

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How the card dialog arranges its parts: one column (text, then the fields, the whole content scrolls) or two
 * columns side by side (text on the left, filling the height, fields on the right).
 */
enum class CardDialogLayout { ONE_COLUMN, TWO_COLUMNS }

/** Narrowest browser window that gets the two-column card dialog. */
val TWO_COLUMN_MIN_WIDTH = 960.dp

/** The layout of the card dialog in a browser window [windowWidth] wide. */
fun cardDialogLayout(windowWidth: Dp): CardDialogLayout =
    if (windowWidth >= TWO_COLUMN_MIN_WIDTH) CardDialogLayout.TWO_COLUMNS else CardDialogLayout.ONE_COLUMN
