package at.elitezettl.kanban.client

/** The wall screen opens the client with `?kiosk=1`; the flag is read from the address only, never stored. */
fun isKioskMode(query: Map<String, String>): Boolean = query["kiosk"] == "1"
