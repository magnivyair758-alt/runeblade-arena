package com.spellcast.duel.update

import org.json.JSONObject

/** What the "latest" GitHub Release offers. */
data class ReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
)

/**
 * Reads the GitHub API answer for the release tagged "latest".
 *
 * CI writes the build number into the release notes in two ways:
 * a hidden marker `<!-- spellcast-version-code: N -->` and a visible line `versionCode: N`.
 * Older releases only had "build N" in their title, which is the last fallback.
 */
object ReleaseParser {
    const val APK_NAME = "Spellcast.apk"
    const val API_URL = "https://api.github.com/repos/magnivyair758-alt/runeblade-arena/releases/tags/latest"

    private val marker = Regex("""spellcast-version-code:\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val visible = Regex("""versionCode\W{0,6}(\d+)""", RegexOption.IGNORE_CASE)
    private val build = Regex("""build\s*#?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val nameLine = Regex("""versionName\W{0,6}([0-9][0-9.]*[0-9])""", RegexOption.IGNORE_CASE)

    fun versionCodeOf(body: String, title: String): Int? =
        marker.find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: visible.find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: build.find(title)?.groupValues?.get(1)?.toIntOrNull()
            ?: build.find(body)?.groupValues?.get(1)?.toIntOrNull()

    /** Null when the answer is not a usable release (draft, no APK yet, no build number). */
    fun parse(json: String): ReleaseInfo? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft")) return null
        val body = o.optString("body", "")
        val title = o.optString("name", "")
        val code = versionCodeOf(body, title) ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        var url: String? = null
        var size = 0L
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") != APK_NAME) continue
            // The release is created first and the APK uploaded after: skip a half-made one.
            if (a.optString("state", "uploaded") != "uploaded") return null
            url = a.optString("browser_download_url").takeIf { it.startsWith("https://") }
            size = a.optLong("size", 0L)
        }
        ReleaseInfo(
            versionCode = code,
            versionName = nameLine.find(body)?.groupValues?.get(1) ?: "1.0.$code",
            notes = cleanNotes(body),
            apkUrl = url ?: return null,
            apkSize = size,
        )
    }.getOrNull()

    /** The release notes as plain text for the dialog: no markdown, no build bookkeeping. */
    fun cleanNotes(body: String): String {
        val noComments = body.replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")
        val lines = noComments.lines().mapNotNull { raw ->
            val l = raw.trim()
            when {
                l.startsWith("## Spellcast") -> null
                l.contains("versionCode", ignoreCase = true) || l.contains("versionName", ignoreCase = true) -> null
                l.startsWith("Commit:") -> null
                l.startsWith("Download **") || l.startsWith("Download Spellcast") -> null
                l.startsWith("Co-Authored-By:", ignoreCase = true) || l.startsWith("Claude-Session:") -> null
                l.startsWith("### ") && (l.contains("Commit message", true) || l.contains("What's new", true)) -> null
                else -> l.removePrefix("### ").removePrefix("## ").removePrefix("# ")
                    .replace("**", "").replace("`", "")
                    .let { if (it.startsWith("- ") || it.startsWith("* ")) "• " + it.drop(2) else it }
            }
        }
        // Collapse runs of blank lines and trim the ends.
        val out = StringBuilder()
        var blank = true
        for (l in lines) {
            if (l.isEmpty()) { if (!blank) out.append('\n'); blank = true; continue }
            out.append(l).append('\n')
            blank = false
        }
        return out.toString().trim().let { if (it.length > 1500) it.take(1500).trimEnd() + "…" else it }
    }
}
