package com.duskbrood.sim

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.sqrt

object NoEvents : WorldEvents

class Result(val time: Float, val won: Boolean, val level: Int, val gold: Int, val kills: Int, val evos: Int, val firstLevel: Float, val gold5: Int, val peak: Int, val hp: Float, val damage: Float)

/** Casual player: runs from the local crowd, drifts to gems, picks cards at random unless one helps an evolution. */
fun play(seed: Long, hero: Hero, stage: Stage, perks: IntArray, still: Boolean = false, limit: Float = 900f, ups: Int = 0): Result {
    val w = World(hero, stage, perks, seed, NoEvents, ups); val r = Random(seed)
    var steps = 0; var first = 0f; var gold5 = 0; var peak = 0
    while (w.phase != Phase.DEAD && w.phase != Phase.WON && steps < limit * 60) {
        when (w.phase) {
            Phase.LEVEL_UP -> {
                if (first == 0f) first = w.time
                val good = w.choices.indices.filter { val c = w.choices[it]
                    (c.passive != null && c.hint != null && c.nextLevel == 1) || (c.weapon != null && c.nextLevel > 1) }
                w.choose(if (good.isNotEmpty()) good[r.nextInt(good.size)] else r.nextInt(w.choices.size))
            }
            Phase.CHEST -> w.closeChest()
            else -> { if (!still && steps % 6 == 0) steer(w); if (!still && w.foeCount > 25) w.useSkill(); w.update(1f / 60f); steps++; if (steps == 18000) gold5 = w.gold; peak = maxOf(peak, w.foeCount) }
        }
    }
    return Result(steps / 60f, w.phase == Phase.WON, w.level, w.gold, w.kills, w.evolutions, first, gold5, peak, w.hp, w.damageBy.sum())
}

private fun steer(w: World) {
    var ax = 0f; var ay = 0f
    for (i in 0 until w.foeCount) {
        val dx = w.px - w.foeX[i]; val dy = w.py - w.foeY[i]; val reach = if (w.foeType[i].boss) 110f else 65f
        val d = sqrt(dx * dx + dy * dy) + .1f; if (d > reach) continue
        val k = (reach - d) / reach / d * (if (w.foeType[i].boss) 5f else 1f); ax += dx * k; ay += dy * k
    }
    for (i in 0 until w.shotCount) if (w.shotSpr[i] == Spr.S_ENEMY) {
        val dx = w.px - w.shotX[i]; val dy = w.py - w.shotY[i]; val d = sqrt(dx * dx + dy * dy) + .1f
        if (d < 40f) { ax += dx / d; ay += dy / d }
    }
    var best = -1; var bd = 200f
    for (i in 0 until w.dropCount) {
        val d = abs(w.px - w.dropX[i]) + abs(w.py - w.dropY[i]) - (if (w.dropSpr[i] == Spr.CHEST) 120f else 0f)
        if (d < bd) { bd = d; best = i }
    }
    if (best >= 0) {
        val dx = w.dropX[best] - w.px; val dy = w.dropY[best] - w.py; val d = sqrt(dx * dx + dy * dy) + .1f
        ax += dx / d * .7f; ay += dy / d * .7f
    }
    val l = sqrt(ax * ax + ay * ay)
    if (l > .15f) { w.moveX = ax / l; w.moveY = ay / l } else { w.moveX = 0f; w.moveY = 0f }
}

fun maxPerks() = IntArray(Perk.entries.size) { Perk.entries[it].max }
const val ALL_UPS = (1 shl 25) - 1
fun noPerks() = IntArray(Perk.entries.size)
fun median(a: List<Float>) = a.sorted()[a.size / 2]

class BotTest {
    private fun many(name: String, n: Int, hero: Hero?, stage: Stage, perks: IntArray, still: Boolean = false, ups: Int = 0): List<Result> {
        val rs = IntStream.range(0, n).parallel().mapToObj { play(1000L + it, hero ?: Hero.entries[it % Hero.entries.size], stage, perks, still, ups = ups) }.toList()
        val t = rs.map { it.time }.sorted()
        println("%-26s t10/50/90 %.0f/%.0f/%.0f win %d%% lvl %.0f gold %.0f gold@5m %.0f kills %.0f evo %.1f firstLvl %.1f peak %d".format(name, t[n / 10], t[n / 2], t[n * 9 / 10],
            rs.count { it.won } * 100 / n, median(rs.map { it.level.toFloat() }), median(rs.map { it.gold.toFloat() }),
            rs.filter { it.gold5 > 0 }.map { it.gold5 }.average(), median(rs.map { it.kills.toFloat() }), rs.map { it.evos }.average(), median(rs.map { it.firstLevel }), rs.maxOf { it.peak }))
        return rs
    }

    @Test fun balanceStaysInBand() {
        val fresh = many("WOODS warden zero", 24, Hero.WARDEN, Stage.WOODS, noPerks())
        val full = many("WOODS warden max", 24, Hero.WARDEN, Stage.WOODS, maxPerks())
        val still = many("WOODS warden still", 96, Hero.WARDEN, Stage.WOODS, noPerks(), true)
        assertTrue(median(fresh.map { it.time }) in 200f..440f)
        assertTrue(full.count { it.won } >= 10)
        assertTrue(median(still.map { it.time }) in 50f..140f)     // Frost and Souls defend an idle hero, but not for long
        assertTrue(median(fresh.map { it.firstLevel }) < 12f)
    }

    /** Every upgrade must do something for its hero, so none is a waste of gold. */
    @Test fun everyUpgradeChangesTheRun() {
        val dead = Hero.entries.parallelStream().map { h ->
            fun run(ups: Int, seed: Long) = play(seed, h, Stage.ASH, noPerks(), limit = 300f, ups = ups).let { listOf(it.time, it.gold, it.level, it.kills, it.hp, it.damage) }
            val plain = (1L..8L).map { run(0, it) }
            h.upgrades.indices.filter { i -> (1L..8L).all { run(1 shl i, it) == plain[it.toInt() - 1] } }.map { "$h ${h.upgrades[it].title}" }
        }.toList().flatten()
        assertTrue("no effect: $dead", dead.isEmpty())
    }

    /** DUSK_REPORT=all (or STAR,WITCH) ./gradlew :sim:test --rerun -i --tests '*BotTest.report' prints the balance table. */
    @Test fun report() {
        val which = System.getenv("DUSK_REPORT") ?: return
        for (h in Hero.entries) if (which == "all" || h.name in which.split(',')) { many("WOODS $h zero", 32, h, Stage.WOODS, noPerks()); many("WOODS $h max", 32, h, Stage.WOODS, maxPerks()); many("WOODS $h ups", 32, h, Stage.WOODS, noPerks(), ups = ALL_UPS); many("ASH $h max ups", 32, h, Stage.ASH, maxPerks(), ups = ALL_UPS); many("WOODS $h still", 16, h, Stage.WOODS, noPerks(), true) }
        if (which != "all") return
        many("CRYPT zero", 32, null, Stage.CRYPT, noPerks()); many("CRYPT max", 32, null, Stage.CRYPT, maxPerks())
        many("ASH zero", 32, null, Stage.ASH, noPerks()); many("ASH max", 32, null, Stage.ASH, maxPerks())
    }
}
