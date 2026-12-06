package at.elitezettl.kanban.client

import at.elitezettl.kanban.client.api.BoardDto
import at.elitezettl.kanban.client.api.SeasonDto
import at.elitezettl.kanban.client.api.SeasonsDto
import at.elitezettl.kanban.client.api.kanbanJson
import at.elitezettl.kanban.client.season.Season
import at.elitezettl.kanban.client.season.SeasonOverride
import at.elitezettl.kanban.client.season.effectiveSeason
import at.elitezettl.kanban.client.season.refusal
import at.elitezettl.kanban.client.season.seasonOverride
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeasonTest {

    @Test
    fun idsOfTheServer() {
        assertEquals(Season.NEW_YEAR, Season.fromId("new-year"))
        assertEquals(Season.CHRISTMAS, Season.fromId("christmas"))
        assertEquals(
            listOf("valentine", "carnival", "easter", "halloween", "christmas", "new-year"),
            Season.entries.map { it.id },
        )
    }

    @Test
    fun unknownIdsShowNoDecoration() {
        assertNull(Season.fromId("summer"))
        assertNull(Season.fromId(null))
        assertNull(Season.fromId("CHRISTMAS"))
    }

    @Test
    fun boardViewCarriesTheSeason() {
        val board = kanbanJson.decodeFromString(BoardDto.serializer(), """{"board": "cms", "lanes": [], "season": "christmas"}""")
        assertEquals(Season.CHRISTMAS, Season.fromId(board.season))
        assertNull(kanbanJson.decodeFromString(BoardDto.serializer(), """{"board": "cms", "lanes": []}""").season)
        assertNull(kanbanJson.decodeFromString(BoardDto.serializer(), """{"board": "cms", "lanes": [], "season": null}""").season)
    }

    @Test
    fun addressParameter() {
        assertEquals(SeasonOverride.None, seasonOverride(emptyMap()))
        assertEquals(SeasonOverride.Off, seasonOverride(mapOf("season" to "0")))
        assertEquals(SeasonOverride.None, seasonOverride(mapOf("season" to "off")))
        assertEquals(SeasonOverride.Forced(Season.EASTER), seasonOverride(mapOf("season" to "easter")))
        assertEquals(SeasonOverride.None, seasonOverride(mapOf("season" to "summer")))
    }

    @Test
    fun routeTakesTheParameter() {
        assertEquals(
            Resolved(Route.Board("cms", kiosk = true, SeasonOverride.Off)),
            resolve("/cms", mapOf("kiosk" to "1", "season" to "0"), "cms"),
        )
        assertEquals(
            Resolved(Route.Board("cms", kiosk = false, SeasonOverride.Forced(Season.EASTER))),
            resolve("/cms", mapOf("season" to "easter"), "cms"),
        )
    }

    @Test
    fun precedenceAddressThenSwitchThenServer() {
        val forced = SeasonOverride.Forced(Season.EASTER)
        assertEquals(Season.EASTER, effectiveSeason(forced, decorationOn = false, boardSeason = "christmas"))
        assertEquals(Season.EASTER, effectiveSeason(forced, decorationOn = true, boardSeason = null))
        assertNull(effectiveSeason(SeasonOverride.Off, decorationOn = true, boardSeason = "christmas"))
        assertNull(effectiveSeason(SeasonOverride.None, decorationOn = false, boardSeason = "christmas"))
        assertEquals(Season.CHRISTMAS, effectiveSeason(SeasonOverride.None, decorationOn = true, boardSeason = "christmas"))
        assertNull(effectiveSeason(SeasonOverride.None, decorationOn = true, boardSeason = null))
        assertNull(effectiveSeason(SeasonOverride.None, decorationOn = true, boardSeason = "summer"))
    }

    @Test
    fun takenDateNamesTheOtherSeasonInGerman() {
        val carnival = SeasonDto("carnival", "Fasching", extraDates = listOf("2027-03-01"))
        val easter = SeasonDto("easter", "Ostern")
        val seasons = SeasonsDto(null, listOf(carnival, easter))

        assertEquals(
            "Der 01.03.2027 gehört schon zu Fasching.",
            refusal(seasons, easter, CalendarDay(2027, 3, 1), "2027-03-01 is already an extra date of Fasching", StringsDe),
        )
        assertEquals("too many", refusal(seasons, easter, CalendarDay(2027, 3, 2), "too many", StringsDe))
        assertEquals("too many", refusal(seasons, easter, null, "too many", StringsDe))
    }
}
