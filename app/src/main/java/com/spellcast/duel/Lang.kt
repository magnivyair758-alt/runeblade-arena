package com.spellcast.duel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.io.File
import java.util.Locale

/**
 * The app's language. All text lives in strings.xml (values = English, values-iw = Hebrew);
 * [tr] reads it in the chosen language. Hebrew stays the default, as the game always was.
 * Many texts are built once (spell, boss and combo tables), so changing the language restarts
 * the app.
 */
object Lang {
    enum class Code(val tag: String, val label: String) { HE("he", "עברית"), EN("en", "English") }

    @Volatile var current: Code = Code.HE
        private set
    @Volatile private var res: Resources? = null

    val isHebrew: Boolean get() = current == Code.HE

    private const val PREFS = "spellcast_lang"
    private const val KEY = "lang"

    fun saved(context: Context): Code {
        val tag = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return Code.entries.firstOrNull { it.tag == tag } ?: Code.HE
    }

    /** Called first thing when the app starts, before any text is built. */
    fun init(context: Context) {
        current = saved(context)
        res = localized(context, current).resources
    }

    /** For tests: switch the language without a restart. */
    fun setForTest(context: Context?, code: Code) {
        current = code
        res = context?.let { localized(it, code).resources }
    }

    fun localized(context: Context, code: Code): Context {
        val locale = Locale.forLanguageTag(code.tag)
        val conf = Configuration(context.resources.configuration)
        conf.setLocale(locale)
        conf.setLayoutDirection(locale)
        return context.createConfigurationContext(conf)
    }

    /** Saves [code], tells the system (per-app language) and restarts the app in it. */
    fun change(activity: Activity, code: Code) {
        if (code == current) return
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, code.tag).commit()
        try {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code.tag))
        } catch (_: Throwable) {
        }
        val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) activity.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    fun get(@StringRes id: Int): String = res?.getString(id) ?: Fallback.get(id)

    /**
     * Without Android resources (plain JVM unit tests) the Hebrew strings are read straight
     * from values-iw/strings.xml, so the game logic works the same there.
     */
    private object Fallback {
        private val byId: Map<Int, String> by lazy {
            val names = HashMap<String, String>()
            val file = listOf("src/main/res/values-iw/strings.xml", "app/src/main/res/values-iw/strings.xml").map(::File).firstOrNull { it.exists() }
            if (file != null) {
                val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                val nodes = doc.getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val n = nodes.item(i)
                    names[n.attributes.getNamedItem("name").nodeValue] = unescape(n.textContent)
                }
            }
            val out = HashMap<Int, String>()
            for (f in R.string::class.java.fields) {
                val v = names[f.name] ?: continue
                out[f.getInt(null)] = v
            }
            out
        }

        fun get(id: Int): String = byId[id] ?: "?"

        private fun unescape(raw: String): String {
            var s = raw
            if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length - 1)
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (val n = s[i + 1]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'u' -> { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                        else -> sb.append(n)
                    }
                    i += 2
                } else { sb.append(c); i++ }
            }
            return sb.toString()
        }
    }
}

/** A text in the chosen language; [args] fill its %1\$s, %2\$s… */
fun tr(@StringRes id: Int, vararg args: Any?): String {
    val s = Lang.get(id)
    return if (args.isEmpty()) s else String.format(Locale.ROOT, s, *args)
}
