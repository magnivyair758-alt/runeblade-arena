package com.spellcast.duel.game

import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * "שמור ויצא": a boss fight frozen so it can go on later. It holds both wizards (HP, mana,
 * cooldowns and every effect on them), the fight clock, the boss's phase and its mechanic's own
 * state (timers, counters, twin HP...), the shared boss visuals (darkness, tentacles, copies) and
 * the triple combos already used. Spells in mid-air and a special being charged are not kept: the
 * fight goes on after a short countdown.
 *
 * Fields are read by reflection, so new effects and new bosses are saved without extra code. Only
 * numbers, booleans, enums and number arrays are kept; anything else starts fresh. A field that a
 * later version renamed or removed is skipped, so an old save still loads.
 */
object FightSave {
    const val VERSION = 1

    /** What the campaign map shows about a saved fight, without rebuilding it. */
    data class Summary(
        val boss: Boss, val difficulty: BossDifficulty,
        val myHp: Float, val bossHp: Float, val phase: Int, val fightTime: Float,
    )

    /** The fight as JSON text. */
    fun capture(engine: DuelEngine, brain: BossBrain): String {
        val o = JSONObject()
        o.put("v", VERSION)
        o.put("boss", brain.boss.name)
        o.put("difficulty", brain.difficulty.name)
        o.put("time", engine.time.toDouble())
        o.put("me", fieldsOf(engine.me, Wizard::class.java))
        o.put("foe", fieldsOf(engine.foe, Wizard::class.java))
        o.put("meExtra", extra(engine.me))
        o.put("foeExtra", extra(engine.foe))
        o.put("brainState", fieldsOf(brain, BossBrain::class.java, BRAIN_FIELDS))
        o.put("brain", JSONObject().apply {
            put("fightTime", brain.fightTime.toDouble())
            put("dragonPhase", brain.dragonPhase)
            put("altitude", brain.altitude.toDouble())
            put("signaturesUsed", brain.signaturesUsed)
            put("phase", brain.phase)
        })
        brain.mech?.let { o.put("mech", fieldsOf(it, BossMech::class.java)) }
        o.put("visuals", fieldsOf(brain.visuals, BossVisuals::class.java))
        o.put("tentacles", JSONArray().apply {
            for (t in brain.visuals.tentacles) put(JSONObject().put("lane", t.lane.toDouble()).put("max", t.maxHp.toDouble()).put("hp", t.hp.toDouble()))
        })
        o.put("figures", JSONArray().apply {
            for (f in brain.figures) put(JSONObject().put("lane", f.lane.toDouble()).put("real", f.real).put("alive", f.alive))
        })
        o.put("summary", JSONObject().apply {
            put("myHp", (engine.me.hp / engine.me.maxHp).toDouble())
            put("bossHp", (engine.foe.hp / engine.foe.maxHp).toDouble())
        })
        return o.toString()
    }

    /** Reads only what the map needs; null for a missing or broken save. */
    fun summary(json: String?): Summary? = runCatching {
        if (json.isNullOrBlank()) return null
        val o = JSONObject(json)
        val s = o.getJSONObject("summary")
        val b = o.getJSONObject("brain")
        Summary(
            Boss.valueOf(o.getString("boss")), BossDifficulty.valueOf(o.getString("difficulty")),
            s.getDouble("myHp").toFloat(), s.getDouble("bossHp").toFloat(), b.optInt("phase", 1), b.optDouble("fightTime", 0.0).toFloat(),
        )
    }.getOrNull()

    /**
     * Puts a saved fight into a freshly made [engine] and [brain] for the same boss. The engine
     * stays in its countdown, so the player gets ready before it goes on. Returns false (and
     * changes nothing that matters) if the save doesn't fit this fight.
     */
    fun restore(json: String, engine: DuelEngine, brain: BossBrain): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (o.optString("boss") != brain.boss.name || o.optString("difficulty") != brain.difficulty.name) return false
        return runCatching {
            engine.time = o.optDouble("time", 0.0).toFloat()
            apply(engine.me, Wizard::class.java, o.optJSONObject("me"))
            apply(engine.foe, Wizard::class.java, o.optJSONObject("foe"))
            applyExtra(engine.me, o.optJSONObject("meExtra"))
            applyExtra(engine.foe, o.optJSONObject("foeExtra"))
            o.optJSONObject("brain")?.let { b ->
                brain.fightTime = b.optDouble("fightTime", 0.0).toFloat()
                brain.dragonPhase = b.optInt("dragonPhase", 1)
                brain.altitude = b.optDouble("altitude", 0.0).toFloat()
                brain.signaturesUsed = b.optInt("signaturesUsed", 0)
            }
            apply(brain, BossBrain::class.java, o.optJSONObject("brainState"), BRAIN_FIELDS)
            brain.mech?.let { apply(it, BossMech::class.java, o.optJSONObject("mech")) }
            apply(brain.visuals, BossVisuals::class.java, o.optJSONObject("visuals"))
            brain.visuals.tentacles.clear()
            o.optJSONArray("tentacles")?.let { a ->
                for (i in 0 until a.length()) {
                    val t = a.getJSONObject(i)
                    brain.visuals.tentacles.add(Tentacle(t.getDouble("lane").toFloat(), t.getDouble("max").toFloat()).also {
                        it.hp = t.getDouble("hp").toFloat(); it.appear = 1f
                    })
                }
            }
            brain.figures.clear()
            o.optJSONArray("figures")?.let { a ->
                for (i in 0 until a.length()) {
                    val f = a.getJSONObject(i)
                    brain.figures.add(BossFigure(f.getDouble("lane").toFloat(), f.getBoolean("real")).also { it.alive = f.getBoolean("alive"); it.appear = 1f })
                }
            }
            // The bars start where the fight was, not sliding down from full.
            engine.me.ghostHp = engine.me.hp
            engine.foe.ghostHp = engine.foe.hp
            true
        }.getOrDefault(false)
    }

    /** The brain's own pacing kept across a save (its special in progress is not). */
    private val BRAIN_FIELDS = setOf(
        "attackTimer", "specialTimer", "attacksSinceSignature", "saidLowHp", "ritualHp",
        "lineCooldown", "hintTimer", "landedTimer", "flyTimer", "mirrored",
    )

    // ------------------------------------------------------------------

    private fun extra(w: Wizard) = JSONObject().apply {
        put("usedTriples", JSONArray(w.usedTriples.map { it.name }))
        w.sealedSpell?.let { put("sealedSpell", it.name) }
    }

    private fun applyExtra(w: Wizard, o: JSONObject?) {
        o ?: return
        w.usedTriples.clear()
        o.optJSONArray("usedTriples")?.let { a ->
            for (i in 0 until a.length()) Combo.entries.firstOrNull { it.name == a.getString(i) }?.let { w.usedTriples.add(it) }
        }
        w.sealedSpell = o.optString("sealedSpell").takeIf { it.isNotEmpty() }?.let { n -> Spell.entries.firstOrNull { it.name == n } }
        if (w.sealedSpell == null) w.sealed = 0f
    }

    /** Fields of [obj]'s class and its superclasses down to (and including) [base]. */
    private fun fields(obj: Any, base: Class<*>, only: Set<String>? = null): List<Field> {
        val out = ArrayList<Field>()
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.isSynthetic) continue
                if (keep(f) && (only == null || f.name in only)) out.add(f)
            }
            if (c == base) break
            c = c.superclass
        }
        return out
    }

    private fun keep(f: Field): Boolean {
        val t = f.type
        val final = Modifier.isFinal(f.modifiers)
        return when {
            t == java.lang.Float.TYPE || t == Integer.TYPE || t == java.lang.Boolean.TYPE -> !final
            t == FloatArray::class.java || t == IntArray::class.java || t == BooleanArray::class.java -> true
            t.isEnum -> !final
            else -> false
        }
    }

    /** Names are class-qualified, so a subclass field never clashes with one of its parent's. */
    private fun key(f: Field) = f.declaringClass.simpleName + "." + f.name

    private fun fieldsOf(obj: Any, base: Class<*>, only: Set<String>? = null): JSONObject {
        val o = JSONObject()
        for (f in fields(obj, base, only)) {
            f.isAccessible = true
            val v = f.get(obj)
            o.put(key(f), when (v) {
                null -> JSONObject.NULL
                is Float -> if (v.isFinite()) v.toDouble() else 0.0
                is Int, is Boolean -> v
                is Enum<*> -> v.name
                is FloatArray -> JSONArray().apply { v.forEach { put(if (it.isFinite()) it.toDouble() else 0.0) } }
                is IntArray -> JSONArray().apply { v.forEach { put(it) } }
                is BooleanArray -> JSONArray().apply { v.forEach { put(it) } }
                else -> continue
            })
        }
        return o
    }

    @Suppress("UNCHECKED_CAST")
    private fun apply(obj: Any, base: Class<*>, o: JSONObject?, only: Set<String>? = null) {
        o ?: return
        for (f in fields(obj, base, only)) {
            val k = key(f)
            if (!o.has(k)) continue
            f.isAccessible = true
            val t = f.type
            runCatching {
                when {
                    t == java.lang.Float.TYPE -> f.setFloat(obj, o.getDouble(k).toFloat())
                    t == Integer.TYPE -> f.setInt(obj, o.getInt(k))
                    t == java.lang.Boolean.TYPE -> f.setBoolean(obj, o.getBoolean(k))
                    t.isEnum -> f.set(obj, if (o.isNull(k)) null else (t.enumConstants as Array<Enum<*>>).firstOrNull { it.name == o.getString(k) } ?: return@runCatching)
                    t == FloatArray::class.java -> {
                        val a = o.getJSONArray(k); val dst = f.get(obj) as FloatArray
                        for (i in 0 until minOf(a.length(), dst.size)) dst[i] = a.getDouble(i).toFloat()
                    }
                    t == IntArray::class.java -> {
                        val a = o.getJSONArray(k); val dst = f.get(obj) as IntArray
                        for (i in 0 until minOf(a.length(), dst.size)) dst[i] = a.getInt(i)
                    }
                    t == BooleanArray::class.java -> {
                        val a = o.getJSONArray(k); val dst = f.get(obj) as BooleanArray
                        for (i in 0 until minOf(a.length(), dst.size)) dst[i] = a.getBoolean(i)
                    }
                }
            }
        }
    }
}
