package at.elitezettl.kanban.client.done

import at.elitezettl.kanban.client.Strings
import at.elitezettl.kanban.client.StringsEn
import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.CardDto
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.LaneDto
import at.elitezettl.kanban.client.board.failureText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Cards per page of the done cards view. */
const val DONE_PAGE_SIZE = 50

/**
 * The list of the done cards view: the cards loaded so far for [filters], newest finished first, and how many match
 * in all ([total]). [loading] while a page is on its way; [failed] when the first page could not be loaded.
 */
data class DoneList(
    val filters: DoneFilters,
    val cards: List<CardDto> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
) {
    val hasMore: Boolean get() = !loading && cards.size < total
}

/** A notice of the done cards view; [board] offers `Zum Board` for a card just reopened. */
data class DoneNotice(val text: String, val board: String? = null)

/**
 * The state of the done cards view. The server filters, orders and pages; this only keeps the pages loaded so far,
 * the boards and people for the filter menus, and reloads from the first page whenever the filters change.
 */
class DoneStore(
    private val api: KanbanApi,
    private val scope: CoroutineScope,
    /** The texts of the interface language, read when a notice is made. */
    private val texts: () -> Strings = { StringsEn },
) {
    private val _list = MutableStateFlow<DoneList?>(null)

    /** `null` until [open] is called. */
    val list: StateFlow<DoneList?> = _list.asStateFlow()

    private val _boards = MutableStateFlow<List<String>>(emptyList())

    /** The names of the boards with open cards, for the board filter. */
    val boards: StateFlow<List<String>> = _boards.asStateFlow()

    private val _people = MutableStateFlow<List<LaneDto>>(emptyList())

    /** The people of `GET /api/lanes` (without `Offen`), for the person filters. */
    val people: StateFlow<List<LaneDto>> = _people.asStateFlow()

    private val _notices = Channel<DoneNotice>(Channel.BUFFERED)
    val notices: Flow<DoneNotice> = _notices.receiveAsFlow()

    private var loader: Job? = null

    /**
     * Shows the done cards for [filters] from the first page; the same filters as shown already change nothing. The
     * first call also loads the boards and people for the filter menus.
     */
    fun open(filters: DoneFilters) {
        val current = _list.value
        if (current != null && current.filters == filters && !current.failed) return
        if (current == null) scope.launch { loadMenus() }
        reload(filters)
    }

    /** Loads the first page of [filters] again, dropping a page still on its way. */
    private fun reload(filters: DoneFilters) {
        loader?.cancel()
        if (filters.rangeInvalid) {
            _list.value = DoneList(filters, loading = false)
            return
        }
        _list.value = DoneList(filters)
        loader = scope.launch { loadPage(filters, offset = 0) }
    }

    /** Appends the next page; does nothing while a page is loading or when all cards are shown. */
    fun loadMore() {
        val current = _list.value ?: return
        if (!current.hasMore) return
        _list.value = current.copy(loading = true)
        loader = scope.launch { loadPage(current.filters, offset = current.cards.size) }
    }

    private suspend fun loadPage(filters: DoneFilters, offset: Int) {
        try {
            val page = api.doneCards(filters, DONE_PAGE_SIZE, offset)
            _list.update { list ->
                if (list?.filters != filters) list
                else list.copy(cards = list.cards + page.cards, total = page.total, loading = false, failed = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            notify(e)
            _list.update { list ->
                if (list?.filters != filters) list else list.copy(loading = false, failed = list.cards.isEmpty())
            }
        }
    }

    /**
     * Reopens [card] with the server's rule (the lane of its last assignee if active, else `Offen`): it leaves the
     * list and a notice offers its board. A failure is shown and the list is loaded again.
     */
    suspend fun reopen(card: CardDto) {
        try {
            api.reopen(card.id)
            _list.update { list ->
                list?.copy(cards = list.cards.filter { it.id != card.id }, total = (list.total - 1).coerceAtLeast(0))
            }
            _notices.trySend(DoneNotice("${texts().noticeReopened} ${card.title}", card.board))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            notify(e)
            _list.value?.let { reload(it.filters) }
        }
    }

    private suspend fun loadMenus() {
        try {
            _boards.value = api.boards().map { it.name }
            _people.value = api.lanes().filter { it.username != null && it.active }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiException) {
            // The filters still work with the values from the address
        }
    }

    private fun notify(e: ApiException) {
        val text = failureText(e, texts(), conflict = texts().noticeAlreadyOpen)
        if (text.isNotEmpty()) _notices.trySend(DoneNotice(text))
    }
}
