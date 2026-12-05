package at.elitezettl.kanban.client.api

/** A failed API call, typed by what the user interface does with it. */
sealed class ApiException(message: String) : Exception(message) {

    /** `400`: [fields] maps a request field (`text`, `dueDate`, `assignee`) to the server's message. */
    class Invalid(message: String, val fields: Map<String, String>) : ApiException(message)

    /** `404`: the card is gone. */
    class NotFound(message: String) : ApiException(message)

    /** `409`: the card is in the wrong state (done vs. open). */
    class Conflict(message: String) : ApiException(message)

    /** Any other answer the server sent, including `503`. */
    class Failed(val status: Int, message: String) : ApiException(message)

    /** The server could not be reached. */
    class Unreachable(cause: Throwable) : ApiException(cause.message ?: "unreachable")

    /** The token was refused twice (or could not be refreshed); a new sign-in has been started. */
    class SignInRequired : ApiException("sign-in required")

    companion object {
        fun of(body: ErrorBody?, status: Int): ApiException {
            val message = body?.message ?: "HTTP $status"
            return when (status) {
                400 -> Invalid(message, body?.fields.orEmpty())
                404 -> NotFound(message)
                409 -> Conflict(message)
                else -> Failed(status, message)
            }
        }
    }
}
