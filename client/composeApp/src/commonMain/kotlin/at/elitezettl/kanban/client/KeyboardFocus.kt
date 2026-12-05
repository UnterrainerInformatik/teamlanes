package at.elitezettl.kanban.client

/**
 * Gives the keyboard back to the app after a focused text field was removed by a key press (a dialog closed with
 * `Esc`). On the web the browser then moves its focus to the page body, where Compose gets no key events, until the
 * next click; this puts it back on the Compose canvas once the removal is drawn. Does nothing if something else has
 * the focus by then.
 */
expect fun restoreKeyboardFocus()
