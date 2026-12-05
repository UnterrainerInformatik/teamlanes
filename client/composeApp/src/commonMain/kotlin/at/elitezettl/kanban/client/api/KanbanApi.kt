package at.elitezettl.kanban.client.api

import at.elitezettl.kanban.client.done.DoneFilters
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.formUrlEncode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The REST API of `docs/rest-api.md`. Every request carries the bearer token from [tokens] (none in open
 * mode) and the chosen person as `X-Kanban-Person` when there is one; a `401` is answered with one shared refresh and
 * one retry, a second `401` starts a new sign-in. Every request names the interface language as `Accept-Language`
 * ([language]), not the browser's own, so names the server creates follow a language chosen in the menu.
 *
 * @param baseUrl the page's origin; `/api` is appended
 * @param language the code of the interface language at the time of the request, `null` to send none
 */
class KanbanApi(
    http: HttpClient,
    private val baseUrl: String,
    private val tokens: TokenSource,
    private val language: () -> String? = { null },
) {
    internal val http = http.config {
        install(ContentNegotiation) { json(kanbanJson) }
        expectSuccess = false
    }

    suspend fun board(view: BoardView): BoardDto = call(HttpMethod.Get, "/api/board?${view.query()}").body()

    suspend fun boards(): List<BoardSummaryDto> = call(HttpMethod.Get, "/api/boards").body()

    /** Deletes a board without open cards (`204`); `409` while it has open cards. */
    suspend fun deleteBoard(name: String) {
        call(HttpMethod.Delete, "/api/boards/${name.encodeURLPathPart()}")
    }

    /** Stores a board without cards (`201`, or `200` when it exists already). */
    suspend fun createBoard(name: String) {
        call(HttpMethod.Put, "/api/boards/${name.encodeURLPathPart()}")
    }

    suspend fun boardAccess(name: String): BoardAccessDto =
        call(HttpMethod.Get, "/api/boards/${name.encodeURLPathPart()}/access").body()

    /** Protects the board with [role], or makes it public with `null` (sent as an explicit `null`). */
    suspend fun setBoardAccess(name: String, role: String?): BoardAccessDto =
        call(HttpMethod.Put, "/api/boards/${name.encodeURLPathPart()}/access") {
            jsonBody(buildJsonObject { put("role", role) })
        }.body()

    suspend fun lanes(): List<LaneDto> = call(HttpMethod.Get, "/api/lanes").body()

    suspend fun me(): MeDto = call(HttpMethod.Get, "/api/me").body()

    suspend fun card(id: Long): CardDto = call(HttpMethod.Get, "/api/cards/$id").body()

    /** One page of done cards matching [filters], [limit] at a time from [offset]. */
    suspend fun doneCards(filters: DoneFilters, limit: Int, offset: Int): DoneCardsDto {
        val query = filters.parameters() + listOf("limit" to limit.toString(), "offset" to offset.toString())
        return call(HttpMethod.Get, "/api/cards/done?${query.formUrlEncode()}").body()
    }

    suspend fun create(request: CreateCardRequest): CardDto = call(HttpMethod.Post, "/api/cards") {
        jsonBody(request)
    }.body()

    suspend fun update(id: Long, request: UpdateCardRequest): CardDto =
        call(HttpMethod.Patch, "/api/cards/$id") { jsonBody(updateBody(request)) }.body()

    suspend fun move(id: Long, request: MoveRequest): BoardDto =
        call(HttpMethod.Post, "/api/cards/$id/move") { jsonBody(moveBody(request)) }.body()

    suspend fun done(id: Long): CardDto = call(HttpMethod.Post, "/api/cards/$id/done").body()

    suspend fun reopen(id: Long): CardDto = call(HttpMethod.Post, "/api/cards/$id/reopen").body()

    /** Marks the card read for the signed-in person (`204`). */
    suspend fun markRead(id: Long) {
        call(HttpMethod.Post, "/api/cards/$id/read")
    }

    /** Adds a person (open mode) and answers with the lane. */
    suspend fun addPerson(displayName: String): LaneDto = call(HttpMethod.Post, "/api/people") {
        jsonBody(PersonRequest(displayName))
    }.body()

    /** Renames a person (open mode); the `username` stays. */
    suspend fun renamePerson(username: String, displayName: String): LaneDto =
        call(HttpMethod.Patch, "/api/people/${username.encodeURLPathPart()}") { jsonBody(PersonRequest(displayName)) }.body()

    /** Removes a person (open mode): the lane keeps its open cards and takes no new ones. */
    suspend fun removePerson(username: String) {
        call(HttpMethod.Delete, "/api/people/${username.encodeURLPathPart()}")
    }

    /** The caller's e-mail notification switch; the request's `Accept-Language` sets the language of the mails. */
    suspend fun notifications(): NotificationSettingDto = call(HttpMethod.Get, "/api/me/notifications").body()

    suspend fun setNotifications(enabled: Boolean): NotificationSettingDto =
        call(HttpMethod.Put, "/api/me/notifications") { jsonBody(NotificationSettingRequest(enabled)) }.body()

    suspend fun seasons(): SeasonsDto = call(HttpMethod.Get, "/api/seasons").body()

    /** Replaces the extra dates of season [id] with [dates] (ISO dates) and answers with the season. */
    suspend fun setExtraDates(id: String, dates: List<String>): SeasonDto =
        call(HttpMethod.Put, "/api/seasons/$id/extra-dates") { jsonBody(dates) }.body()

    /** Sends a test mail to [to] through the server's SMTP server (administrators only). */
    suspend fun testMail(to: String): TestMailDto =
        call(HttpMethod.Post, "/api/admin/test-mail") { jsonBody(TestMailRequest(to)) }.body()

    suspend fun delete(id: Long) {
        call(HttpMethod.Delete, "/api/cards/$id")
    }

    /** The caller's personal board, limited to [board] when given; the first call creates the default lanes. */
    suspend fun personalBoard(board: String?): PersonalBoardDto =
        call(HttpMethod.Get, "/api/me/board" + personalQuery(board)).body()

    /** Moves a card on the personal board; answers with the personal board limited to [board]. */
    suspend fun place(id: Long, request: PlaceRequest, board: String?): PersonalBoardDto =
        call(HttpMethod.Post, "/api/me/cards/$id/place" + personalQuery(board)) { jsonBody(request) }.body()

    suspend fun addPersonalLane(name: String, board: String?): PersonalBoardDto =
        call(HttpMethod.Post, "/api/me/lanes" + personalQuery(board)) { jsonBody(PersonalLaneRequest(name = name)) }.body()

    /** Renames ([PersonalLaneRequest.name]) and/or moves ([PersonalLaneRequest.position]) a personal lane. */
    suspend fun patchPersonalLane(id: Long, request: PersonalLaneRequest, board: String?): PersonalBoardDto =
        call(HttpMethod.Patch, "/api/me/lanes/$id" + personalQuery(board)) { jsonBody(request) }.body()

    /** Deletes a personal lane; its cards go to the end of the first remaining lane. */
    suspend fun deletePersonalLane(id: Long, board: String?): PersonalBoardDto =
        call(HttpMethod.Delete, "/api/me/lanes/$id" + personalQuery(board)).body()

    /**
     * Sends a request with the bearer header; on `401` refreshes once and repeats once. Returns the successful
     * response or throws an [ApiException].
     */
    internal suspend fun call(
        method: HttpMethod,
        path: String,
        block: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        var token = tokens.accessToken()
        var response = send(method, path, token, block)
        if (response.status == HttpStatusCode.Unauthorized) {
            token = tokens.refreshAfterRejection(token)
            if (token == null) throw signInRequired()
            response = send(method, path, token, block)
            if (response.status == HttpStatusCode.Unauthorized) throw signInRequired()
        }
        if (!response.status.isSuccess()) throw ApiException.of(errorBody(response), response.status.value)
        return response
    }

    private fun signInRequired(): ApiException {
        tokens.requireSignIn()
        return ApiException.SignInRequired()
    }

    private suspend fun send(
        method: HttpMethod,
        path: String,
        token: String?,
        block: HttpRequestBuilder.() -> Unit,
    ): HttpResponse = try {
        http.request(baseUrl.trimEnd('/') + path) {
            this.method = method
            identify(token, tokens.person())
            language()?.let { header(HttpHeaders.AcceptLanguage, it) }
            block()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // The browser engine reports a failed fetch (offline, refused) as kotlin.Error, not as an Exception
        throw ApiException.Unreachable(e)
    }

    private suspend fun errorBody(response: HttpResponse): ErrorBody? = try {
        kanbanJson.decodeFromString(ErrorBody.serializer(), response.bodyAsText())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private inline fun <reified T> HttpRequestBuilder.jsonBody(value: T) {
        contentType(ContentType.Application.Json)
        setBody(value)
    }
}

/** `?board=` of the personal board's filter, or nothing for all boards. */
internal fun personalQuery(board: String?): String = board?.let { "?board=$it" } ?: ""

/** The caller's headers: the bearer [token] (Keycloak mode) and the chosen [person] (open mode), each when present. */
internal fun HttpRequestBuilder.identify(token: String?, person: String?) {
    token?.let { bearerAuth(it) }
    person?.let { header(PERSON_HEADER, it) }
}
