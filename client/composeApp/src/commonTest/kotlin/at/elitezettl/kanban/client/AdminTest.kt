package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.ApiException
import at.elitezettl.kanban.client.api.EventLoop
import at.elitezettl.kanban.client.api.KanbanApi
import at.elitezettl.kanban.client.api.SnapshotStream
import at.elitezettl.kanban.client.board.BoardStore
import at.elitezettl.kanban.client.board.SeasonSave
import at.elitezettl.kanban.client.board.TestMailResult
import at.elitezettl.kanban.client.board.testMailRefusal
import io.ktor.client.HttpClient
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `admin` from `GET /api/me`, the test mail and the refusals of administration tasks. */
class AdminTest {

    private fun TestScope.store(http: HttpClient, texts: Strings = StringsDe): BoardStore {
        val tokens = FakeTokens()
        val stream = SnapshotStream { _, _, _, _ -> awaitCancellation() }
        return BoardStore(KanbanApi(http, "http://host", tokens), EventLoop(stream, tokens), backgroundScope) { texts }
    }

    private fun error(status: Int, message: String) = """{"status":$status,"message":"$message"}"""

    @Test
    fun meCarriesAdmin() = runTest {
        val api = KanbanApi(mockClient { json("""{"username":"g","roles":[],"admin":true}""") }, "http://host", FakeTokens())
        assertTrue(api.me().admin)
    }

    @Test
    fun meWithoutAdminIsNoAdmin() = runTest {
        val api = KanbanApi(mockClient { json("""{"username":"g","roles":["admin"]}""") }, "http://host", FakeTokens())
        assertFalse(api.me().admin)
    }

    @Test
    fun testMailPostsTheAddress() = runTest {
        var method: HttpMethod? = null
        var path: String? = null
        var body: String? = null
        val store = store(
            mockClient {
                method = it.method
                path = it.url.encodedPath
                body = (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                json("""{"sent":true,"to":"georg.huber@cms-building.at"}""")
            },
        )

        val result = store.sendTestMail(" georg.huber@cms-building.at ")

        assertEquals(HttpMethod.Post, method)
        assertEquals("/api/admin/test-mail", path)
        assertEquals("""{"to":"georg.huber@cms-building.at"}""", body)
        assertEquals(TestMailResult.Sent("georg.huber@cms-building.at"), result)
        assertEquals("Testmail an georg.huber@cms-building.at verschickt.", StringsDe.testMailSent("georg.huber@cms-building.at"))
    }

    @Test
    fun invalidAddress() = runTest {
        val store = store(mockClient { json("""{"status":400,"message":"The request is invalid.","fields":{"to":"'nobody' is not one e-mail address"}}""", HttpStatusCode.BadRequest) })
        assertEquals(TestMailResult.Refused("Bitte genau eine E-Mail-Adresse eingeben."), store.sendTestMail("nobody"))
    }

    @Test
    fun noSmtpHost() = runTest {
        val store = store(mockClient { json(error(409, "Mail is not available: KANBAN_SMTP_HOST is not set."), HttpStatusCode.Conflict) })
        assertEquals(
            TestMailResult.Refused("Mail ist nicht verfügbar: KANBAN_SMTP_HOST ist nicht gesetzt."),
            store.sendTestMail("g@cms-building.at"),
        )
    }

    @Test
    fun openMode() = runTest {
        val store = store(mockClient { json(error(409, "Mail is not available in open mode."), HttpStatusCode.Conflict) }, StringsEn)
        assertEquals(TestMailResult.Refused("Without sign-in (open mode) there are no mails."), store.sendTestMail("g@x.at"))
    }

    @Test
    fun mailServerError() = runTest {
        val store = store(
            mockClient {
                json(error(502, "The mail server did not accept the test mail: 550 5.7.1 Sender address rejected"), HttpStatusCode.BadGateway)
            },
        )
        assertEquals(
            TestMailResult.Refused("Der Mailserver hat die Testmail nicht angenommen: 550 5.7.1 Sender address rejected"),
            store.sendTestMail("g@cms-building.at"),
        )
    }

    @Test
    fun notAnAdministrator() {
        assertEquals("Das dürfen nur Administratoren.", testMailRefusal(ApiException.Failed(403, "Only administrators may do this."), StringsDe))
    }

    @Test
    fun seasonDatesRefusedForANonAdmin() = runTest {
        val store = store(mockClient { json(error(403, "Only administrators may do this."), HttpStatusCode.Forbidden) })
        assertEquals(SeasonSave.Forbidden, store.setExtraDates("christmas", listOf("2026-12-04")))
        assertEquals("Das dürfen nur Administratoren.", StringsDe.notAdmin)
        assertEquals("Solo gli amministratori possono farlo.", StringsIt.notAdmin)
    }
}
