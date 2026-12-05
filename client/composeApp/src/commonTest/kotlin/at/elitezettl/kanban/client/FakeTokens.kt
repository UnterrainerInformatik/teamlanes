package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.TokenSource

/** Hands out `token-1`, `token-2`, … ; [refreshes] counts the refreshes, [signIns] the started sign-ins. */
class FakeTokens(private val canRefresh: Boolean = true) : TokenSource {
    var current = "token-1"
    var refreshes = 0
    var signIns = 0

    override suspend fun accessToken(): String = current

    override suspend fun refreshAfterRejection(rejected: String?): String? {
        if (!canRefresh) return null
        refreshes++
        current = "token-${refreshes + 1}"
        return current
    }

    override fun requireSignIn() {
        signIns++
    }
}
