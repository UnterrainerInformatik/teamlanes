package at.elitezettl.kanban.client

/** Small per-browser settings (the theme mode); `localStorage` in the browser. */
interface Preferences {
    fun get(key: String): String?
    fun set(key: String, value: String?)
}

class MemoryPreferences : Preferences {
    private val values = mutableMapOf<String, String>()
    override fun get(key: String): String? = values[key]
    override fun set(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}
