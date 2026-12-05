package at.elitezettl.kanban.client.season

/** `localStorage` key of the per-browser switch; [DECORATION_OFF] or absent (on). */
const val SEASON_DECORATION_KEY = "kanban.seasonDecoration"
const val DECORATION_OFF = "off"

/** `season=0` in the address: no decoration on this page, like `kiosk=1` / `kiosk=0`. */
const val SEASON_PARAMETER_OFF = "0"

/** What the address parameter `season` asks for; read from the address only, never stored. */
sealed interface SeasonOverride {
    /** No parameter, or an unknown id: the switch and the server decide. */
    data object None : SeasonOverride

    /** `season=0`: no decoration on this page. */
    data object Off : SeasonOverride

    /** `season=<id>`: this season's decoration whatever the server says. */
    data class Forced(val season: Season) : SeasonOverride
}

fun seasonOverride(query: Map<String, String>): SeasonOverride {
    val value = query["season"] ?: return SeasonOverride.None
    if (value == SEASON_PARAMETER_OFF) return SeasonOverride.Off
    return Season.fromId(value)?.let { SeasonOverride.Forced(it) } ?: SeasonOverride.None
}

/**
 * The season whose decoration the page shows: the address parameter first, then the switch ([decorationOn] false is
 * `Aus`), then today's season of the board view ([boardSeason], the server's id).
 */
fun effectiveSeason(override: SeasonOverride, decorationOn: Boolean, boardSeason: String?): Season? = when (override) {
    SeasonOverride.Off -> null
    is SeasonOverride.Forced -> override.season
    SeasonOverride.None -> if (decorationOn) Season.fromId(boardSeason) else null
}
