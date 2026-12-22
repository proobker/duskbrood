package com.duskbrood.sim

import kotlin.math.roundToInt

/** Index 0..5 = level 1..6, index 6 = evolved. [cd] is seconds between attacks (or damage ticks for HALO, rest time for RAVENS). */
internal class WeaponStats(
    val noun: String, val dmg: FloatArray, val count: IntArray, val size: FloatArray, val cd: FloatArray,
    val pierce: IntArray = IntArray(7),
) {
    /** What going from [level] - 1 to [level] changes, derived from the numbers so the card can never lie. */
    fun describe(level: Int): String {
        val a = level - 2; val b = level - 1
        val parts = ArrayList<String>(2)
        if (count[b] > count[a]) parts += "+${count[b] - count[a]} $noun"
        if (dmg[b] > dmg[a]) parts += "+${(dmg[b] - dmg[a]).roundToInt()} damage"
        if (size[b] > size[a]) parts += "+${((size[b] / size[a] - 1f) * 100).roundToInt()}% size"
        if (cd[b] < cd[a]) parts += "${((cd[a] / cd[b] - 1f) * 100).roundToInt()}% faster"
        if (pierce[b] > pierce[a]) parts += "+${pierce[b] - pierce[a]} pierce"
        return parts.joinToString(", ")
    }
}

private fun f(vararg v: Float) = v
private fun n(vararg v: Int) = v
internal const val ENDLESS = 9999

internal val STATS = arrayOf(
    // BOLT
    WeaponStats("bolt", f(12f, 12f, 17f, 17f, 23f, 23f, 30f), n(1, 2, 2, 3, 3, 4, 3),
        f(1f, 1f, 1f, 1f, 1.25f, 1.25f, 1.3f), f(.65f, .65f, .65f, .65f, .65f, .65f, .4f), n(0, 0, 1, 1, 1, 2, ENDLESS)),
    // SCYTHE
    WeaponStats("sweep", f(16f, 23f, 23f, 33f, 33f, 45f, 60f), n(2, 2, 2, 2, 2, 2, 2),
        f(1.3f, 1.3f, 1.5f, 1.5f, 1.7f, 1.7f, 1.65f), f(1.1f, 1.1f, 1.1f, 1.1f, 1.1f, .9f, .75f)),
    // HALO
    WeaponStats("", f(4f, 6f, 6f, 9f, 9f, 13f, 19f), n(1, 1, 1, 1, 1, 1, 1),
        f(.7f, .7f, .9f, .9f, 1.05f, 1.05f, 1.45f), f(.5f, .5f, .5f, .45f, .45f, .4f, .35f)),
    // RAVENS
    WeaponStats("raven", f(8f, 8f, 13f, 13f, 19f, 19f, 28f), n(2, 3, 3, 4, 4, 5, 6),
        f(1f, 1f, 1f, 1f, 1.2f, 1.2f, 1.3f), f(2.4f, 2.4f, 2.0f, 2.0f, 2.0f, 1.4f, 0f)),
    // THORNS
    WeaponStats("thorns", f(9f, 9f, 13f, 13f, 19f, 19f, 24f), n(6, 8, 8, 10, 10, 12, 14),
        f(1f, 1f, 1f, 1.2f, 1.2f, 1.2f, 1.2f), f(1.8f, 1.8f, 1.8f, 1.8f, 1.8f, 1.5f, 1.0f), n(1, 1, 1, 1, 2, 2, ENDLESS)),
    // STORM
    WeaponStats("strike", f(20f, 28f, 28f, 38f, 38f, 38f, 48f), n(2, 2, 3, 3, 4, 5, 5),
        f(1f, 1f, 1.2f, 1.2f, 1.2f, 1.4f, 1.6f), f(1.15f, 1.15f, 1.15f, 1.15f, 1.15f, 1.15f, 1f)),
    // FLASK
    WeaponStats("flask", f(6f, 6f, 9f, 9f, 13f, 13f, 19f), n(1, 1, 1, 2, 2, 3, 3),
        f(1.1f, 1.3f, 1.3f, 1.3f, 1.5f, 1.5f, 1.3f), f(2.1f, 2.1f, 1.9f, 1.9f, 1.9f, 1.9f, 1.9f)),
    // MOON
    WeaponStats("disc", f(13f, 13f, 19f, 19f, 27f, 27f, 36f), n(1, 2, 2, 3, 3, 4, 4),
        f(1f, 1f, 1f, 1f, 1.25f, 1.25f, 1.3f), f(1.7f, 1.7f, 1.7f, 1.7f, 1.7f, 1.4f, 1.2f)),
    // FROST
    WeaponStats("", f(12f, 18f, 18f, 26f, 26f, 36f, 48f), n(1, 1, 1, 1, 1, 1, 1),
        f(1.1f, 1.1f, 1.3f, 1.3f, 1.5f, 1.5f, 1.9f), f(1.9f, 1.9f, 1.9f, 1.7f, 1.7f, 1.5f, 1.3f)),
    // SOULS
    WeaponStats("spirit", f(14f, 14f, 21f, 21f, 30f, 30f, 38f), n(2, 3, 3, 4, 4, 5, 6),
        f(1f, 1f, 1f, 1f, 1.2f, 1.2f, 1.4f), f(1.3f, 1.3f, 1.3f, 1.3f, 1.3f, 1.1f, .9f), n(0, 0, 0, 0, 1, 1, 4)),
    // STAR
    WeaponStats("meteor", f(28f, 28f, 38f, 38f, 54f, 54f, 75f), n(1, 2, 2, 3, 3, 4, 6),
        f(1.2f, 1.2f, 1.2f, 1.3f, 1.3f, 1.4f, 1.5f), f(1.4f, 1.4f, 1.4f, 1.4f, 1.4f, 1.4f, 1.3f)),
    // TOTEM
    WeaponStats("totem", f(11f, 16f, 16f, 23f, 23f, 32f, 38f), n(1, 1, 2, 2, 2, 2, 3),
        f(1f, 1f, 1f, 1.2f, 1.2f, 1.2f, 1.4f), f(4.5f, 4.5f, 4.5f, 4.5f, 3.8f, 3.8f, 3.4f), n(0, 0, 0, 0, 1, 1, ENDLESS)),
)

internal class FoeStats(val hp: Float, val speed: Float, val dmg: Float, val r: Float, val xp: Int, /** how far hits push it */ val push: Float)

internal val FOES = arrayOf(
    FoeStats(6f, 44f, 6f, 6f, 1, 1.2f),       // BAT
    FoeStats(10f, 24f, 8f, 7f, 1, 1f),        // GHOUL
    FoeStats(20f, 28f, 10f, 7f, 2, .8f),      // SKELETON
    FoeStats(16f, 22f, 9f, 6f, 2, 1f),        // WISP
    FoeStats(26f, 26f, 11f, 7f, 2, .8f),      // SPIDER
    FoeStats(70f, 25f, 15f, 9f, 4, .1f),      // KNIGHT
    FoeStats(34f, 40f, 12f, 7f, 3, .9f),      // SHADE
    FoeStats(170f, 20f, 20f, 13f, 8, .25f),   // BRUTE
    FoeStats(950f, 30f, 15f, 18f, 60, 0f),   // STAG
    FoeStats(4500f, 26f, 20f, 19f, 100, 0f),  // WIDOW
    FoeStats(14000f, 24f, 24f, 24f, 0, 0f),   // BROOD
)

// --- The run, minute by minute (last row = final boss fight). Weights: bat ghoul skeleton wisp spider knight shade brute
internal val WAVES = arrayOf(
    n(3, 6, 0, 0, 0, 0, 0, 0),
    n(3, 3, 6, 0, 0, 0, 0, 0),
    n(2, 4, 5, 1, 0, 0, 0, 0),
    n(3, 2, 4, 1, 3, 0, 0, 0),
    n(3, 1, 4, 1, 4, 1, 0, 0),
    n(2, 0, 4, 1, 3, 2, 2, 0),
    n(2, 0, 3, 1, 4, 2, 3, 0),
    n(2, 0, 3, 1, 3, 3, 3, 1),
    n(2, 0, 2, 1, 3, 3, 4, 1),
    n(2, 0, 1, 1, 3, 4, 4, 2),
    n(3, 0, 3, 1, 3, 2, 2, 0),
)
internal val CROWD = f(12f, 32f, 52f, 70f, 90f, 115f, 140f, 170f, 200f, 230f, 130f)
internal val RATE = f(1.2f, 3f, 4.2f, 5.2f, 6.4f, 7.6f, 9f, 10.5f, 12f, 14f, 8f)

internal enum class Ev { HORDE, RING, ELITE, BOSS }
internal class Event(val t: Float, val kind: Ev, val foe: Foe, val n: Int, val text: String?)

internal val EVENTS = arrayOf(
    Event(48f, Ev.HORDE, Foe.BAT, 22, "A cloud of bats"),
    Event(68f, Ev.ELITE, Foe.SKELETON, 1, null),
    Event(86f, Ev.RING, Foe.GHOUL, 40, "Surrounded!"),
    Event(125f, Ev.HORDE, Foe.SKELETON, 24, "Horde incoming"),
    Event(155f, Ev.ELITE, Foe.WISP, 1, null),
    Event(200f, Ev.BOSS, Foe.STAG, 1, "The Hollow Stag"),
    Event(245f, Ev.ELITE, Foe.SPIDER, 1, null),
    Event(268f, Ev.HORDE, Foe.BAT, 50, "A cloud of bats"),
    Event(300f, Ev.RING, Foe.SKELETON, 36, "Surrounded!"),
    Event(325f, Ev.ELITE, Foe.KNIGHT, 1, null),
    Event(360f, Ev.HORDE, Foe.SPIDER, 34, "Horde incoming"),
    Event(400f, Ev.BOSS, Foe.WIDOW, 1, "The Pale Widow"),
    Event(440f, Ev.ELITE, Foe.SHADE, 1, null),
    Event(465f, Ev.RING, Foe.SKELETON, 48, "Surrounded!"),
    Event(500f, Ev.HORDE, Foe.SHADE, 40, "Horde incoming"),
    Event(520f, Ev.ELITE, Foe.BRUTE, 1, null),
    Event(555f, Ev.RING, Foe.KNIGHT, 32, "Surrounded!"),
    Event(600f, Ev.BOSS, Foe.BROOD, 1, "The Broodmother wakes"),
)
