package at.elitezettl.kanban.client.auth

import at.elitezettl.kanban.client.api.kanbanJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException

/** The access token in memory, [expiresAt] in epoch milliseconds. */
class AccessToken(val value: String, val expiresAt: Long) {
    override fun toString(): String = "AccessToken(expiresAt=$expiresAt)"
}

/** The token endpoint refused the grant (`invalid_grant` and friends): the stored session is worthless. */
class GrantRejected(val error: String) : Exception("token endpoint refused the grant: $error")

/** The token endpoint could not be reached or answered with a server error: try again later. */
class TokenEndpointUnavailable(cause: Throwable?) : Exception("token endpoint unavailable", cause)

/**
 * The OpenID Connect side of the public client [clientId] of the realm at [oidcUrl]: discovery, the authorization
 * URL with PKCE, the code exchange, refresh and the end-session URL. Platform neutral; the browser glue (redirects,
 * storage) lives in the platform source set.
 */
class OidcClient(
    http: HttpClient,
    private val oidcUrl: String,
    val clientId: String,
) {
    private val http = http.config {
        install(ContentNegotiation) { json(kanbanJson) }
        expectSuccess = false
    }
    private var discovery: OidcDiscovery? = null

    suspend fun discovery(): OidcDiscovery = discovery ?: http
        .get(oidcUrl.trimEnd('/') + "/.well-known/openid-configuration")
        .also { if (!it.status.isSuccess()) throw TokenEndpointUnavailable(null) }
        .body<OidcDiscovery>()
        .also { discovery = it }

    suspend fun authorizationUrl(redirectUri: String, pending: PendingSignIn): String =
        URLBuilder(discovery().authorizationEndpoint).apply {
            parameters.append("response_type", "code")
            parameters.append("client_id", clientId)
            parameters.append("redirect_uri", redirectUri)
            parameters.append("scope", "openid")
            parameters.append("state", pending.state)
            parameters.append("code_challenge", Pkce.challenge(pending.verifier))
            parameters.append("code_challenge_method", Pkce.METHOD)
        }.buildString()

    suspend fun exchangeCode(code: String, redirectUri: String, verifier: String): TokenResponse =
        token(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to redirectUri,
            "code_verifier" to verifier,
        )

    suspend fun refresh(refreshToken: String): TokenResponse =
        token("grant_type" to "refresh_token", "refresh_token" to refreshToken)

    /** `null` when the realm has no end-session endpoint. */
    suspend fun endSessionUrl(postLogoutRedirectUri: String, idToken: String?): String? {
        val endpoint = discovery().endSessionEndpoint ?: return null
        return URLBuilder(endpoint).apply {
            parameters.append("client_id", clientId)
            parameters.append("post_logout_redirect_uri", postLogoutRedirectUri)
            idToken?.let { parameters.append("id_token_hint", it) }
        }.buildString()
    }

    private suspend fun token(vararg form: Pair<String, String>): TokenResponse {
        val endpoint = try {
            discovery().tokenEndpoint
        } catch (e: CancellationException) {
            throw e
        } catch (e: TokenEndpointUnavailable) {
            throw e
        } catch (e: Exception) {
            throw TokenEndpointUnavailable(e)
        }
        val response = try {
            http.submitForm(endpoint, parameters {
                append("client_id", clientId)
                form.forEach { (name, value) -> append(name, value) }
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw TokenEndpointUnavailable(e)
        }
        if (response.status.value in 400..499) {
            val error = try {
                kanbanJson.decodeFromString(TokenError.serializer(), response.bodyAsText()).error
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "http_${response.status.value}"
            }
            throw GrantRejected(error)
        }
        if (!response.status.isSuccess()) throw TokenEndpointUnavailable(null)
        return response.body()
    }
}
