package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.auth.Pkce
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PkceTest {

    @Test
    fun challengeMatchesRfc7636Example() = runTest {
        // RFC 7636, appendix B
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun verifiersAreLongEnoughAndRandom() {
        val first = Pkce.newVerifier()
        assertEquals(43, first.length)
        assertNotEquals(first, Pkce.newVerifier())
    }

    @Test
    fun stateMustMatch() {
        assertTrue(Pkce.stateMatches("abc", "abc"))
        assertFalse(Pkce.stateMatches("abc", "abd"))
        assertFalse(Pkce.stateMatches(null, "abc"))
        assertFalse(Pkce.stateMatches("", ""))
    }
}
