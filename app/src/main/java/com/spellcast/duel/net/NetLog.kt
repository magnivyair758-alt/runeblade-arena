package com.spellcast.duel.net

/**
 * A small in-memory log of the local multiplayer link (state changes, resends, timeouts, errors),
 * copied to the clipboard by the "report a problem" button so a player can paste it in a message.
 * Keeps only the last [CAPACITY] lines; nothing is written to disk or sent anywhere.
 */
object NetLog {
    const val CAPACITY = 400
    private val lines = ArrayDeque<String>(CAPACITY)
    private var start = -1L
    /** Overridable clock (ms) so plain JVM tests need no Android. */
    var clock: () -> Long = { System.nanoTime() / 1_000_000 }

    @Synchronized
    fun log(tag: String, msg: String) {
        val now = clock()
        if (start < 0) start = now
        val t = now - start
        val line = "%6d.%03d %-6s %s".format(java.util.Locale.ROOT, t / 1000, t % 1000, tag, msg)
        if (lines.size >= CAPACITY) lines.removeFirst()
        lines.addLast(line)
    }

    @Synchronized
    fun lines(): List<String> = lines.toList()

    @Synchronized
    fun clear() { lines.clear(); start = -1 }

    /** The text that goes to the clipboard: a short header (app build, device) and the log. */
    fun dump(header: List<String>): String = buildString {
        appendLine("Spellcast multiplayer log")
        header.forEach { appendLine(it) }
        appendLine("---")
        val l = lines()
        if (l.isEmpty()) appendLine("(empty)")
        l.forEach { appendLine(it) }
    }
}
