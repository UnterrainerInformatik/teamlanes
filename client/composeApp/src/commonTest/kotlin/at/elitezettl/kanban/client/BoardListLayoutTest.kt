package at.elitezettl.kanban.client

import androidx.compose.ui.unit.dp
import at.elitezettl.kanban.client.board.BoardListLayout
import at.elitezettl.kanban.client.board.boardListLayout
import at.elitezettl.kanban.client.board.columnsThatFit
import at.elitezettl.kanban.client.board.rowsThatFit
import kotlin.test.Test
import kotlin.test.assertEquals

/** The column layout of the board list at `/`. */
class BoardListLayoutTest {

    @Test
    fun fewBoardsStandInOneColumn() {
        assertEquals(BoardListLayout(columns = 1, rows = 12), boardListLayout(5, rowsThatFit = 12, maxColumns = 4))
    }

    @Test
    fun moreBoardsThanFitFillColumnsTopToBottom() {
        val layout = boardListLayout(30, rowsThatFit = 12, maxColumns = 4)

        assertEquals(BoardListLayout(columns = 3, rows = 12), layout)
        assertEquals(listOf(12, 12, 6), (1..30).chunked(layout.rows).map { it.size })
    }

    @Test
    fun theWidthCapsTheColumnsAndTheListGrowsTaller() {
        assertEquals(BoardListLayout(columns = 2, rows = 15), boardListLayout(30, rowsThatFit = 12, maxColumns = 2))
    }

    @Test
    fun anEmptyListAndATinyWindowStillHaveOneColumn() {
        assertEquals(BoardListLayout(columns = 1, rows = 1), boardListLayout(0, rowsThatFit = 0, maxColumns = 0))
        assertEquals(BoardListLayout(columns = 1, rows = 3), boardListLayout(3, rowsThatFit = 0, maxColumns = 1))
    }

    @Test
    fun rowsFromTheHeight() {
        assertEquals(12, rowsThatFit(712.dp, entry = 52.dp, gap = 8.dp))
        assertEquals(11, rowsThatFit(711.dp, entry = 52.dp, gap = 8.dp))
        assertEquals(1, rowsThatFit(10.dp))
    }

    @Test
    fun columnsFromTheWidth() {
        assertEquals(3, columnsThatFit(1000.dp, column = 280.dp, gap = 8.dp))
        assertEquals(2, columnsThatFit(855.dp, column = 280.dp, gap = 8.dp))
        assertEquals(1, columnsThatFit(599.dp))
    }
}
