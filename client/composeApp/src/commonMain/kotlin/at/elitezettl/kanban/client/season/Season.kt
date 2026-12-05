package at.elitezettl.kanban.client.season

/**
 * The festive looks the server knows, by the ids of `GET /api/seasons`. A newer server may send an id this client
 * does not know; [fromId] maps it to `null`, so it shows no decoration instead of failing.
 */
enum class Season(val id: String) {
    VALENTINE("valentine"),
    CARNIVAL("carnival"),
    EASTER("easter"),
    HALLOWEEN("halloween"),
    CHRISTMAS("christmas"),
    NEW_YEAR("new-year"),
    ;

    companion object {
        fun fromId(id: String?): Season? = entries.firstOrNull { it.id == id }
    }
}
