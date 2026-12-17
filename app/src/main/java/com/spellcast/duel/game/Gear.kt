package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/**
 * Wizard gear ("ארון הבגדים"): hats, robes and staffs, all drawn procedurally.
 * Each item's [GearItem.id] is its save value and its network value, so ids never change; new
 * items get new ids at the end. Gear is purely cosmetic: it never changes a fight.
 */
enum class GearSlot(val hebrewName: String, val emoji: String) {
    HAT(tr(R.string.gear_hats), "🎩"),
    ROBE(tr(R.string.gear_robes), "🧥"),
    STAFF(tr(R.string.gear_staffs), "🪄"),
}

/** How rare an item is; each tier is drawn more richly than the last. */
enum class Rarity(val hebrewName: String, val color: Int, val stars: Int) {
    COMMON(tr(R.string.gear_rarity_common), 0xFFB8C0CC.toInt(), 1),
    RARE(tr(R.string.gear_rarity_rare), 0xFF4FA8FF.toInt(), 2),
    EPIC(tr(R.string.gear_rarity_epic), 0xFFB45CFF.toInt(), 3),
    LEGENDARY(tr(R.string.gear_rarity_legendary), 0xFFFFB02E.toInt(), 4),
}

/** Hard goals that give the best legendary items. */
enum class GearFeat(val hebrew: String) {
    HARD_CLASSIC(tr(R.string.gear_feat_hard_classic)),
    HARD_FULL(tr(R.string.gear_feat_hard_full)),
    RUSH_FULL(tr(R.string.gear_feat_rush_full)),
    MEGA_SLAYER(tr(R.string.gear_feat_mega_slayer)),
}

/** How an item is earned. */
sealed class GearUnlock {
    object Free : GearUnlock()
    data class Level(val level: Int) : GearUnlock()
    data class BossWin(val boss: Boss) : GearUnlock()
    data class Streak(val days: Int) : GearUnlock()
    data class SurvivalWave(val wave: Int) : GearUnlock()
    /** Bought in the Magic Shop for [price] magic points. */
    data class Shop(val price: Int) : GearUnlock()
    /** The chapter's final boss beaten. */
    data class ChapterDone(val chapter: Chapter) : GearUnlock()
    /** Three stars on [count] bosses. */
    data class ThreeStars(val count: Int) : GearUnlock()
    data class Feat(val feat: GearFeat) : GearUnlock()
    /** Bought for [price] gold coins: exclusive items no other way gives. */
    data class Coins(val price: Int) : GearUnlock()

    /** The condition, in Hebrew, for a locked item. */
    val hebrew: String get() = when (this) {
        Free -> tr(R.string.gear_open_from_the_start)
        is Level -> tr(R.string.gear_reach_level_x, level)
        is BossWin -> tr(R.string.gear_beat_x, boss.hebrewName)
        is Streak -> tr(R.string.gear_x_days_in_a_row_in_the_daily_challen, days)
        is SurvivalWave -> tr(R.string.gear_reach_wave_x_in_survival, wave)
        is Shop -> tr(R.string.gear_buy_in_the_shop_x, price)
        is ChapterDone -> tr(R.string.gear_finish_chapter_x, chapter.hebrewName)
        is ThreeStars -> tr(R.string.gear_three_stars_on_x_bosses, count)
        is Feat -> feat.hebrew
        is Coins -> tr(R.string.gear_buy_with_coins, price)
    }

    val emoji: String get() = when (this) {
        Free -> "✨"
        is Level -> "⬆"
        is BossWin -> "👑"
        is Streak -> "🔥"
        is SurvivalWave -> "🛡"
        is Shop -> "🛒"
        is ChapterDone -> "📜"
        is ThreeStars -> "⭐"
        is Feat -> "🏆"
        is Coins -> "💰"
    }

    /** Earned by playing (everything but the shops). */
    val isProgress: Boolean get() = this !is Shop && this !is Coins
}

/** What a player's progress looks like to the unlock rules (kept apart from the Profile class). */
interface GearProgress {
    val gearLevel: Int
    fun gearBossBeaten(b: Boss): Boolean
    val gearBestStreak: Int
    val gearBestWave: Int
    fun gearChapterDone(c: Chapter): Boolean = false
    val gearThreeStars: Int get() = 0
    fun gearFeat(f: GearFeat): Boolean = false
    /** Bought in the shop ("h17", "r16", "s18"). */
    fun gearOwned(key: String): Boolean = false
}

/** A matching set: wearing all three pieces adds a special aura. */
enum class GearSet(val hebrewName: String, val aura: Int, val aura2: Int) {
    FIRE(tr(R.string.gear_set_fire), 0xFFFF6A1A.toInt(), 0xFFFFD060.toInt()),
    ICE(tr(R.string.gear_set_ice), 0xFF9FF4FF.toInt(), 0xFFFFFFFF.toInt()),
    SHADOW(tr(R.string.gear_set_shadow), 0xFF8A5CC8.toInt(), 0xFF1A0A2A.toInt()),
    DRAGON(tr(R.string.gear_set_dragon), 0xFFFF3A2A.toInt(), 0xFFFFC040.toInt()),
    SEA(tr(R.string.gear_set_sea), 0xFF3FA8FF.toInt(), 0xFF7FFFE0.toInt()),
    FOREST(tr(R.string.gear_set_forest), 0xFF7BE05A.toInt(), 0xFFE0FF9A.toInt()),
    STARS(tr(R.string.gear_set_stars), 0xFFB08CFF.toInt(), 0xFFFFF0A0.toInt()),
    DESERT(tr(R.string.gear_set_desert), 0xFFFFC85A.toInt(), 0xFF40E0D0.toInt()),
    MOON(tr(R.string.gear_set_moon), 0xFFCFE0FF.toInt(), 0xFF8AA0FF.toInt()),
    STORM(tr(R.string.gear_set_storm), 0xFF8FD8FF.toInt(), 0xFFFFFFFF.toInt()),
    PHOENIX(tr(R.string.gear_set_phoenix), 0xFFFF8A20.toInt(), 0xFFFFF0A0.toInt()),
    ARCHMAGE(tr(R.string.gear_set_archmage), 0xFFB46CFF.toInt(), 0xFFFFD27A.toInt()),
    /** Sold only for gold coins. */
    SUN(tr(R.string.gear_set_sun), 0xFFFFD050.toInt(), 0xFFFFFFE0.toInt()),
    AURORA(tr(R.string.gear_set_aurora), 0xFF5AFFC8.toInt(), 0xFFB08CFF.toInt()),
    ;

    val hat: Hat get() = Hat.entries.first { it.set == this }
    val robe: RobeStyle get() = RobeStyle.entries.first { it.set == this }
    val staff: Staff get() = Staff.entries.first { it.set == this }
}

/** Any wardrobe item, whatever its slot. */
interface GearItem {
    val slot: GearSlot
    val id: Int
    val hebrewName: String
    val unlock: GearUnlock
    val rarity: Rarity
    val set: GearSet?
    /** The save / shop key: "h3", "r1", "s7". */
    val key: String get() = when (slot) { GearSlot.HAT -> "h"; GearSlot.ROBE -> "r"; GearSlot.STAFF -> "s" } + id
}


enum class Hat(override val id: Int, override val hebrewName: String, override val unlock: GearUnlock, override val rarity: Rarity, override val set: GearSet? = null) : GearItem {
    CLASSIC(0, tr(R.string.gear_wizard_hat), GearUnlock.Free, Rarity.COMMON),
    APPRENTICE(1, tr(R.string.gear_apprentice_hat), GearUnlock.Level(2), Rarity.COMMON),
    HOOD(2, tr(R.string.gear_wanderer_s_hood), GearUnlock.Level(5), Rarity.COMMON),
    WIDE(3, tr(R.string.gear_wide_cap), GearUnlock.Level(9), Rarity.COMMON),
    STARRY(4, tr(R.string.gear_star_hat), GearUnlock.Level(14), Rarity.RARE, GearSet.STARS),
    DRAGON_CROWN(5, tr(R.string.gear_dragon_crown), GearUnlock.BossWin(Boss.DRAGON), Rarity.EPIC, GearSet.DRAGON),
    HORNS(6, tr(R.string.gear_shadow_horns), GearUnlock.BossWin(Boss.SHADOW_LORD), Rarity.EPIC, GearSet.SHADOW),
    ICE_CROWN(7, tr(R.string.gear_ice_crown), GearUnlock.BossWin(Boss.FROZEN_KRAKEN), Rarity.EPIC, GearSet.ICE),
    NEMES(8, tr(R.string.gear_pharaoh_s_headdress), GearUnlock.BossWin(Boss.PHARAOH), Rarity.EPIC, GearSet.DESERT),
    FLAME(9, tr(R.string.gear_flame_crown), GearUnlock.Streak(7), Rarity.RARE, GearSet.FIRE),
    LEAVES(10, tr(R.string.gear_leaf_wreath), GearUnlock.BossWin(Boss.FOREST_SPIRIT), Rarity.RARE, GearSet.FOREST),
    HALO(11, tr(R.string.gear_halo_of_light), GearUnlock.SurvivalWave(15), Rarity.EPIC),
    FEATHER(12, tr(R.string.gear_feather_hat), GearUnlock.Level(25), Rarity.RARE),
    VOID_CROWN(13, tr(R.string.gear_void_crown), GearUnlock.BossWin(Boss.THE_VOID), Rarity.LEGENDARY),
    TITAN_CROWN(14, tr(R.string.gear_titan_crown), GearUnlock.BossWin(Boss.MEGA_TITAN), Rarity.LEGENDARY),
    SPHINX_EYE(15, tr(R.string.gear_sphinx_eye), GearUnlock.BossWin(Boss.MEGA_SPHINX), Rarity.LEGENDARY),
    TWILIGHT_CROWN(16, tr(R.string.gear_twilight_crown), GearUnlock.BossWin(Boss.MEGA_TWILIGHT), Rarity.LEGENDARY),
    PLUMED_BERET(17, tr(R.string.gear_plumed_beret), GearUnlock.Shop(GearPrices.COMMON), Rarity.COMMON),
    SCHOLAR_CAP(18, tr(R.string.gear_scholar_s_cap), GearUnlock.Shop(GearPrices.COMMON), Rarity.COMMON),
    CORAL_CROWN(19, tr(R.string.gear_coral_crown), GearUnlock.Shop(GearPrices.RARE), Rarity.RARE, GearSet.SEA),
    MOON_CIRCLET(20, tr(R.string.gear_moon_circlet), GearUnlock.Shop(GearPrices.EPIC), Rarity.EPIC, GearSet.MOON),
    STORM_HOOD(21, tr(R.string.gear_storm_hood), GearUnlock.ThreeStars(15), Rarity.EPIC, GearSet.STORM),
    PHOENIX_CROWN(22, tr(R.string.gear_phoenix_crown), GearUnlock.Feat(GearFeat.HARD_CLASSIC), Rarity.LEGENDARY, GearSet.PHOENIX),
    ARCHMAGE(23, tr(R.string.gear_archmage_s_hat), GearUnlock.Feat(GearFeat.MEGA_SLAYER), Rarity.LEGENDARY, GearSet.ARCHMAGE),
    SUN_CROWN(24, tr(R.string.gear_sun_crown), GearUnlock.Coins(1200), Rarity.LEGENDARY, GearSet.SUN),
    AURORA_HOOD(25, tr(R.string.gear_aurora_hood), GearUnlock.Coins(800), Rarity.EPIC, GearSet.AURORA),
    ;

    override val slot get() = GearSlot.HAT

    companion object {
        fun byId(id: Int): Hat = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class RobeStyle(override val id: Int, override val hebrewName: String, override val unlock: GearUnlock, override val rarity: Rarity, override val set: GearSet? = null) : GearItem {
    CLASSIC(0, tr(R.string.gear_classic_robe), GearUnlock.Free, Rarity.COMMON),
    SHORT(1, tr(R.string.gear_apprentice_robe), GearUnlock.Level(3), Rarity.COMMON),
    CAPE(2, tr(R.string.gear_robe_and_cape), GearUnlock.Level(7), Rarity.COMMON),
    ARMORED(3, tr(R.string.gear_warrior_robe), GearUnlock.Level(12), Rarity.RARE),
    STARS(4, tr(R.string.gear_star_robe), GearUnlock.Level(18), Rarity.RARE, GearSet.STARS),
    RUNES(5, tr(R.string.gear_rune_robe), GearUnlock.BossWin(Boss.NECROMANCER), Rarity.RARE),
    FUR(6, tr(R.string.gear_fur_robe), GearUnlock.BossWin(Boss.FROST_WOLF), Rarity.RARE, GearSet.ICE),
    DESERT(7, tr(R.string.gear_desert_robe), GearUnlock.BossWin(Boss.MUMMY), Rarity.RARE, GearSet.DESERT),
    FLAME(8, tr(R.string.gear_fire_robe), GearUnlock.BossWin(Boss.LAVA_DEMON), Rarity.RARE, GearSet.FIRE),
    ROYAL(9, tr(R.string.gear_royal_robe), GearUnlock.Streak(14), Rarity.EPIC),
    SHADOW(10, tr(R.string.gear_shadow_robe), GearUnlock.SurvivalWave(25), Rarity.EPIC, GearSet.SHADOW),
    TIDE(11, tr(R.string.gear_sea_robe), GearUnlock.BossWin(Boss.LEVIATHAN), Rarity.EPIC, GearSet.SEA),
    COSMIC(12, tr(R.string.gear_cosmic_robe), GearUnlock.BossWin(Boss.NEWBORN_STAR), Rarity.EPIC),
    ENDLESS_NIGHT(13, tr(R.string.gear_robe_of_endless_night), GearUnlock.BossWin(Boss.MEGA_NIGHT), Rarity.LEGENDARY),
    CHAOS_HEART(14, tr(R.string.gear_robe_of_the_chaos_heart), GearUnlock.BossWin(Boss.MEGA_HEART), Rarity.LEGENDARY),
    SERPENT_SCALES(15, tr(R.string.gear_scale_robe), GearUnlock.BossWin(Boss.MEGA_SERPENT), Rarity.LEGENDARY),
    TRAVELER(16, tr(R.string.gear_traveler_s_robe), GearUnlock.Shop(GearPrices.COMMON), Rarity.COMMON),
    SCHOLAR(17, tr(R.string.gear_scholar_s_robe), GearUnlock.Shop(GearPrices.COMMON), Rarity.COMMON),
    FOREST(18, tr(R.string.gear_forest_robe), GearUnlock.Shop(GearPrices.RARE), Rarity.RARE, GearSet.FOREST),
    MOON(19, tr(R.string.gear_moon_robe), GearUnlock.Shop(GearPrices.EPIC), Rarity.EPIC, GearSet.MOON),
    DRAGON_SCALE(20, tr(R.string.gear_dragon_scale_robe), GearUnlock.ThreeStars(8), Rarity.EPIC, GearSet.DRAGON),
    STORM(21, tr(R.string.gear_storm_robe), GearUnlock.SurvivalWave(35), Rarity.EPIC, GearSet.STORM),
    PHOENIX(22, tr(R.string.gear_phoenix_robe), GearUnlock.Feat(GearFeat.HARD_FULL), Rarity.LEGENDARY, GearSet.PHOENIX),
    ARCHMAGE(23, tr(R.string.gear_archmage_s_robe), GearUnlock.Feat(GearFeat.RUSH_FULL), Rarity.LEGENDARY, GearSet.ARCHMAGE),
    SUN(24, tr(R.string.gear_sun_robe), GearUnlock.Coins(1500), Rarity.LEGENDARY, GearSet.SUN),
    AURORA(25, tr(R.string.gear_aurora_robe), GearUnlock.Coins(1000), Rarity.EPIC, GearSet.AURORA),
    ;

    override val slot get() = GearSlot.ROBE

    companion object {
        fun byId(id: Int): RobeStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class Staff(
    override val id: Int, override val hebrewName: String, override val unlock: GearUnlock, override val rarity: Rarity,
    override val set: GearSet? = null,
    /** The glow at the tip while casting, and the sparkle it leaves in the spell's trail. */
    val tip: Int = 0xFFFFE08A.toInt(),
    val sparkle: Sparkle = Sparkle.DOTS,
) : GearItem {
    CLASSIC(0, tr(R.string.gear_wooden_staff), GearUnlock.Free, Rarity.COMMON),
    WAND(1, tr(R.string.gear_short_wand), GearUnlock.Level(4), Rarity.COMMON, tip = 0xFFFFFFFF.toInt()),
    CRYSTAL(2, tr(R.string.gear_crystal_staff), GearUnlock.Level(8), Rarity.RARE, tip = 0xFF9FE8FF.toInt(), sparkle = Sparkle.DIAMONDS),
    TWISTED(3, tr(R.string.gear_twisted_staff), GearUnlock.Level(11), Rarity.COMMON, tip = 0xFF9AE07A.toInt()),
    SCEPTER(4, tr(R.string.gear_royal_scepter), GearUnlock.Level(20), Rarity.RARE, tip = 0xFFFFD040.toInt(), sparkle = Sparkle.STARS),
    SKULL(5, tr(R.string.gear_skull_staff), GearUnlock.BossWin(Boss.VAMPIRE), Rarity.RARE, GearSet.SHADOW, tip = 0xFF7AFF8A.toInt(), sparkle = Sparkle.WISPS),
    ICE(6, tr(R.string.gear_ice_staff), GearUnlock.BossWin(Boss.ICE_WITCH), Rarity.RARE, GearSet.ICE, tip = 0xFFBFF6FF.toInt(), sparkle = Sparkle.SNOW),
    SNAKE(7, tr(R.string.gear_serpent_staff), GearUnlock.BossWin(Boss.GIANT_SCORPION), Rarity.RARE, GearSet.DESERT, tip = 0xFF40E0A0.toInt(), sparkle = Sparkle.WISPS),
    TRIDENT(8, tr(R.string.gear_sea_trident), GearUnlock.BossWin(Boss.CRAB_KING), Rarity.RARE, GearSet.SEA, tip = 0xFF5AC8FF.toInt(), sparkle = Sparkle.BUBBLES),
    BRANCH(9, tr(R.string.gear_living_branch), GearUnlock.BossWin(Boss.DRYAD), Rarity.RARE, GearSet.FOREST, tip = 0xFF8AFF6A.toInt(), sparkle = Sparkle.LEAVES),
    KEY(10, tr(R.string.gear_key_staff), GearUnlock.BossWin(Boss.GATEKEEPER), Rarity.EPIC, tip = 0xFFFFE070.toInt(), sparkle = Sparkle.STARS),
    HOURGLASS(11, tr(R.string.gear_time_staff), GearUnlock.BossWin(Boss.CHRONOMANCER), Rarity.EPIC, tip = 0xFFFFD27A.toInt(), sparkle = Sparkle.SAND),
    STORM(12, tr(R.string.gear_storm_staff), GearUnlock.SurvivalWave(8), Rarity.RARE, GearSet.STORM, tip = 0xFFBFE8FF.toInt(), sparkle = Sparkle.ZAPS),
    STAR(13, tr(R.string.gear_star_staff), GearUnlock.Streak(30), Rarity.EPIC, GearSet.STARS, tip = 0xFFFFF4B0.toInt(), sparkle = Sparkle.STARS),
    EMBER(14, tr(R.string.gear_ember_staff), GearUnlock.Streak(3), Rarity.COMMON, GearSet.FIRE, tip = 0xFFFF8A2A.toInt(), sparkle = Sparkle.EMBERS),
    WINTER(15, tr(R.string.gear_staff_of_eternal_winter), GearUnlock.BossWin(Boss.MEGA_WINTER), Rarity.LEGENDARY, tip = 0xFFE8FBFF.toInt(), sparkle = Sparkle.SNOW),
    WORLD_TREE(16, tr(R.string.gear_world_tree_staff), GearUnlock.BossWin(Boss.MEGA_WORLD_TREE), Rarity.LEGENDARY, tip = 0xFFB0FF7A.toInt(), sparkle = Sparkle.LEAVES),
    COLOSSUS(17, tr(R.string.gear_giant_s_hammer), GearUnlock.BossWin(Boss.MEGA_COLOSSUS), Rarity.LEGENDARY, tip = 0xFFFFB050.toInt(), sparkle = Sparkle.EMBERS),
    BIRCH(18, tr(R.string.gear_birch_staff), GearUnlock.Shop(GearPrices.COMMON), Rarity.COMMON, tip = 0xFFF0F0E0.toInt()),
    GLASS(19, tr(R.string.gear_glass_wand), GearUnlock.Shop(GearPrices.RARE), Rarity.RARE, tip = 0xFFE0D0FF.toInt(), sparkle = Sparkle.DIAMONDS),
    MOON(20, tr(R.string.gear_moon_staff), GearUnlock.Shop(GearPrices.EPIC), Rarity.EPIC, GearSet.MOON, tip = 0xFFDDE8FF.toInt(), sparkle = Sparkle.STARS),
    DRAGON_FANG(21, tr(R.string.gear_dragon_fang_staff), GearUnlock.ChapterDone(Chapter.CHAOS), Rarity.EPIC, GearSet.DRAGON, tip = 0xFFFF5030.toInt(), sparkle = Sparkle.EMBERS),
    PHOENIX(22, tr(R.string.gear_phoenix_staff), GearUnlock.Streak(45), Rarity.LEGENDARY, GearSet.PHOENIX, tip = 0xFFFFB040.toInt(), sparkle = Sparkle.FEATHERS),
    ARCHMAGE(23, tr(R.string.gear_archmage_s_staff), GearUnlock.ChapterDone(Chapter.STARS), Rarity.LEGENDARY, GearSet.ARCHMAGE, tip = 0xFFD08CFF.toInt(), sparkle = Sparkle.RUNES),
    SUN(24, tr(R.string.gear_sun_staff), GearUnlock.Coins(1400), Rarity.LEGENDARY, GearSet.SUN, tip = 0xFFFFE070.toInt(), sparkle = Sparkle.STARS),
    AURORA(25, tr(R.string.gear_aurora_staff), GearUnlock.Coins(900), Rarity.EPIC, GearSet.AURORA, tip = 0xFF7AFFC8.toInt(), sparkle = Sparkle.WISPS),
    COMET(26, tr(R.string.gear_comet_staff), GearUnlock.Coins(2200), Rarity.LEGENDARY, tip = 0xFFBFE0FF.toInt(), sparkle = Sparkle.STARS),
    PRISM(27, tr(R.string.gear_prism_staff), GearUnlock.Coins(2600), Rarity.LEGENDARY, tip = 0xFFFFFFFF.toInt(), sparkle = Sparkle.DIAMONDS),
    ;

    override val slot get() = GearSlot.STAFF

    /** The little shape a staff adds to the trail of every spell it casts. */
    enum class Sparkle { DOTS, DIAMONDS, STARS, WISPS, SNOW, BUBBLES, LEAVES, SAND, ZAPS, EMBERS, FEATHERS, RUNES }

    companion object {
        fun byId(id: Int): Staff = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/**
 * Shop prices by rarity, in magic points. Weighed against spell upgrades (100 × 1.3^level): a
 * common item costs about a level-5 upgrade, a rare one a level-9, an epic one a level-12. The
 * best legendary items are never sold.
 */
object GearPrices {
    const val COMMON = 400
    const val RARE = 1200
    const val EPIC = 3000

    fun of(r: Rarity): Int = when (r) {
        Rarity.COMMON -> COMMON
        Rarity.RARE -> RARE
        Rarity.EPIC -> EPIC
        Rarity.LEGENDARY -> 8000
    }
}

/** One wizard's outfit. */
data class Gear(val hat: Hat = Hat.CLASSIC, val robe: RobeStyle = RobeStyle.CLASSIC, val staff: Staff = Staff.CLASSIC) {
    /** The set this outfit completes, if all three pieces match. */
    val fullSet: GearSet? get() = hat.set?.takeIf { it == robe.set && it == staff.set }

    /** This outfit with [item] put on in its slot. */
    fun with(item: GearItem): Gear = when (item) {
        is Hat -> copy(hat = item)
        is RobeStyle -> copy(robe = item)
        is Staff -> copy(staff = item)
        else -> this
    }

    /** The rarest piece worn (legendary pieces bring their own particles). */
    val topRarity: Rarity get() = maxOf(hat.rarity, robe.rarity, staff.rarity)

    companion object {
        val DEFAULT = Gear()

        fun of(hat: Int, robe: Int, staff: Int) = Gear(Hat.byId(hat), RobeStyle.byId(robe), Staff.byId(staff))

        /** Every item, hats first. */
        val all: List<GearItem> get() = Hat.entries + RobeStyle.entries + Staff.entries

        fun byKey(key: String): GearItem? = all.firstOrNull { it.key == key }

        /** The items sold in the shop. */
        val shopItems: List<GearItem> get() = all.filter { it.unlock is GearUnlock.Shop }

        /** The exclusive items sold for gold coins. */
        val coinItems: List<GearItem> get() = all.filter { it.unlock is GearUnlock.Coins }

        fun unlocked(item: GearItem, p: GearProgress): Boolean =
            unlocked(item.unlock, p) || ((item.unlock is GearUnlock.Shop || item.unlock is GearUnlock.Coins) && p.gearOwned(item.key))

        fun unlocked(u: GearUnlock, p: GearProgress): Boolean = when (u) {
            GearUnlock.Free -> true
            is GearUnlock.Level -> p.gearLevel >= u.level
            is GearUnlock.BossWin -> p.gearBossBeaten(u.boss)
            is GearUnlock.Streak -> p.gearBestStreak >= u.days
            is GearUnlock.SurvivalWave -> p.gearBestWave >= u.wave
            is GearUnlock.Shop -> false
            is GearUnlock.ChapterDone -> p.gearChapterDone(u.chapter)
            is GearUnlock.ThreeStars -> p.gearThreeStars >= u.count
            is GearUnlock.Feat -> p.gearFeat(u.feat)
            is GearUnlock.Coins -> false
        }

        /** Every item a boss's first victory gives, as (slot, Hebrew name). */
        fun rewardsOf(b: Boss): List<Pair<GearSlot, String>> =
            all.filter { (it.unlock as? GearUnlock.BossWin)?.boss == b || (it.unlock as? GearUnlock.ChapterDone)?.chapter?.finalBoss == b }
                .map { it.slot to it.hebrewName }

        /**
         * Today's three shop items at a discount ("מבצע יומי"): the same for everyone on a given
         * day, different every day. Returns (item, sale price).
         */
        fun dailyDeals(day: Long): List<Pair<GearItem, Int>> {
            val shop = shopItems
            val rnd = kotlin.random.Random(day * 7919 + 17)
            return shop.shuffled(rnd).take(3).map { item ->
                val price = (item.unlock as GearUnlock.Shop).price
                val off = listOf(25, 30, 40, 50)[rnd.nextInt(4)]
                item to (price * (100 - off) / 100 / 10 * 10)
            }
        }

        /** A random outfit for an AI opponent, fancier at higher [tier] (0..3). */
        fun randomFor(tier: Int, rnd: kotlin.random.Random = kotlin.random.Random): Gear {
            fun <T : GearItem> pick(items: List<T>): T {
                // Coin items stay exclusive to players who bought them.
                val ok = items.filter { it.rarity.ordinal <= tier && it.unlock !is GearUnlock.Coins }
                return ok[rnd.nextInt(ok.size)]
            }
            return Gear(pick(Hat.entries), pick(RobeStyle.entries), pick(Staff.entries))
        }
    }
}
