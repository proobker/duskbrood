package com.duskbrood.sim

import org.junit.Assert.*
import org.junit.Test

private const val DT = 1f / 60f

class WorldTest {
    private fun world(seed: Long = 7, hero: Hero = Hero.WARDEN, perks: IntArray = noPerks(), ev: WorldEvents = NoEvents) = World(hero, Stage.WOODS, perks, seed, ev)

    /** Steps until PLAYING ends or [n] steps pass, resolving menus with the first card. */
    private fun World.run(n: Int) { repeat(n) { when (phase) { Phase.LEVEL_UP -> choose(0); Phase.CHEST -> closeChest(); else -> update(DT) } } }
    private fun World.levelUp() { xp = xpNeed; update(DT); assertEquals(Phase.LEVEL_UP, phase) }
    private fun World.chest() { dropForTest(Spr.CHEST, px, py, 0); update(DT); assertEquals(Phase.CHEST, phase) }

    @Test fun chestEvolvesEveryWeapon() {
        for (wp in Weapon.entries) {
            val w = world(); w.weaponLevel[wp.ordinal] = WEAPON_MAX
            w.chest(); assertFalse("no partner, no evolution", w.evolved[wp.ordinal]); w.closeChest()
            w.passiveLevel[wp.partner.ordinal] = 1
            w.chest()
            assertTrue(w.evolved[wp.ordinal]); assertEquals(wp.evoTitle, w.chestLoot[0].title); assertEquals(1, w.evolutions)
            w.closeChest(); assertEquals(Phase.PLAYING, w.phase)
            w.damageBy.fill(0f); w.hp = 1e6f; w.maxHp = 1e6f
            w.run(600); assertTrue("$wp deals damage", w.damageBy[wp.ordinal] > 0f)
        }
    }

    @Test fun choicesRespectSlotsAndStayDistinct() {
        for (seed in 1L..60L) {
            val w = world(seed)
            repeat(70) {
                w.hp = w.maxHp; w.levelUp()
                assertEquals(3, w.choices.size)
                assertEquals(3, w.choices.map { it.title }.toSet().size)
                for (c in w.choices) assertTrue("${c.title}: ${c.desc}", c.desc.isNotEmpty() && c.desc.length < 38)
                w.choose((seed.toInt() + it) % 3)
                assertTrue(w.weaponLevel.count { l -> l > 0 } <= SLOTS && w.passiveLevel.count { l -> l > 0 } <= SLOTS)
                assertTrue(w.weaponLevel.all { l -> l <= WEAPON_MAX } && w.passiveLevel.all { l -> l <= PASSIVE_MAX })
                while (w.phase != Phase.PLAYING) if (w.phase == Phase.CHEST) w.closeChest() else w.choose(0)
            }
            assertTrue("maxed out falls back", w.levelUp().let { w.choices.any { c -> c.weapon == null && c.passive == null } })
        }
    }

    @Test fun banishAndRerollSpendUses() {
        val w = world(); w.levelUp()
        val gone = w.choices[1].title
        w.banish(1); assertEquals(0, w.banishes); assertEquals(3, w.choices.size)
        w.banish(0); assertEquals(3, w.choices.size)
        w.reroll(); assertEquals(0, w.rerolls)
        repeat(60) { assertTrue(w.choices.none { it.title == gone }); w.choose(0); w.hp = w.maxHp; if (w.phase == Phase.PLAYING) w.levelUp() }
    }

    @Test fun everySkillWorksOnceThenRecharges() {
        for (he in Hero.entries) {
            val w = world(hero = he); w.hp = 50f; w.maxHp = 1e6f; w.xpNeed = 1e9f
            repeat(12) { w.spawnForTest(Foe.BRUTE, w.px + 40f - it % 2 * 80f, w.py + it * 6f - 36f) }
            w.weaponLevel.fill(0)                       // only the skill may deal damage
            w.useSkill(); w.update(DT)
            assertEquals(he.skillCd, w.skillT, .001f)
            repeat(180) { w.hp = 1e5f; w.update(DT) }
            assertTrue("$he skill deals damage", w.damageBy.sum() > 0f)
            val left = w.skillT; w.useSkill(); w.update(DT); assertTrue("no recast while recharging", w.skillT < left)
        }
    }

    @Test fun everyHeroHas25Upgrades() {
        assertEquals(20, Hero.entries.size)
        for (he in Hero.entries) {
            assertEquals(25, he.upgrades.size); assertEquals("$he", 25, he.upgrades.map { it.title }.toSet().size)
            for (u in he.upgrades) assertTrue("$he ${u.title}: ${u.desc}", u.amount > 0f && u.desc.length < 70 && '#' !in u.desc)
        }
        assertEquals("Attack 60% faster for 4 seconds after Tempest", Hero.STORM.upgrades[19].desc)
        assertEquals("Lantern Flare goes off twice", Hero.WARDEN.upgrades[24].desc)
    }

    @Test fun totalsAddUp() {
        val sun = Hero.SUN; val mend = sun.upgrades.indices.filter { sun.upgrades[it].stat == Stat.REGEN }.fold(0) { m, i -> m or (1 shl i) }
        assertEquals("Heal 0.5 health per second", Stat.REGEN.say(sun.bonus(mend, Stat.REGEN), sun))
        assertEquals("+15% damage", Stat.DAMAGE.say(sun.bonus(ALL_UPS, Stat.DAMAGE), sun))
        assertEquals("+20% damage", Perk.DAMAGE.at(4)); assertEquals("Attack 8% faster", Perk.COOLDOWN.at(2)); assertEquals(Perk.REVIVE.desc, Perk.REVIVE.at(1))
    }

    @Test fun refundLosesAQuarter() {
        assertEquals(30, refundOf(40)); assertEquals(412, refundOf(550)); assertEquals(600, refundOf(800))
        for (h in Hero.entries) for (u in h.upgrades) assertTrue(refundOf(u.cost) in 1 until u.cost)
    }

    @Test fun skillGoesOffTwice() {
        val w = World(Hero.HUNT, Stage.WOODS, noPerks(), 7, NoEvents, 1 shl 24); w.weaponLevel.fill(0); w.hp = 1e5f; w.maxHp = 1e5f
        w.useSkill(); w.update(DT); assertEquals(9, w.shotCount)
        var most = 0; repeat(60) { w.update(DT); most = maxOf(most, w.shotCount) }
        assertTrue("$most", most > 9)
    }

    @Test fun deepFreezeStopsFoes() {
        val w = world(hero = Hero.FROST); w.weaponLevel.fill(0)
        w.spawnForTest(Foe.KNIGHT, w.px + 80f, w.py); val i = w.foeCount - 1
        w.useSkill(); w.update(DT); val x = w.foeX[i]
        repeat(30) { w.update(DT) }
        assertEquals(Foe.KNIGHT, w.foeType[i]); assertEquals(x, w.foeX[i], 3f)
    }

    @Test fun reviveOnce() {
        val p = noPerks(); p[Perk.REVIVE.ordinal] = 1
        val w = world(perks = p)
        w.hp = -1f; w.update(DT)
        assertEquals(Phase.PLAYING, w.phase); assertEquals(w.maxHp * .5f, w.hp, .01f); assertEquals(0, w.revives); assertTrue(w.invuln > 0f)
        w.hp = -1f; w.update(DT); assertEquals(Phase.DEAD, w.phase)
        val t = w.time; w.update(DT); assertEquals(t, w.time, 0f)
    }

    @Test fun fullArraysAreSafe() {
        val w = world(); w.jumpTo(590f)
        for (i in w.weaponLevel.indices) { w.weaponLevel[i] = 6; w.evolved[i] = true }
        repeat(900) { w.dropForTest(if (it % 3 == 0) Spr.COIN else Spr.GEM_BLUE, 500f + it, 500f, 1) }
        assertTrue(w.dropCount <= World.MAX_DROPS)
        repeat(300) { w.dropForTest(Spr.COIN, 900f, 500f, 1) }
        assertEquals(World.MAX_DROPS, w.dropCount)
        w.dropForTest(Spr.CHEST, 900f, 500f, 0); assertEquals(World.MAX_DROPS, w.dropCount)
        repeat(1800) {
            w.hp = 1e6f; w.maxHp = 1e6f
            while (w.foeCount < World.MAX_FOES) w.spawnForTest(Foe.entries[it % 8], w.px + it % 90 - 45, w.py + 70)
            w.run(1)
            assertTrue(w.shotCount <= World.MAX_SHOTS && w.dropCount <= World.MAX_DROPS)
        }
        assertTrue("the final boss fits into a full arena", w.bossIndex() >= 0 || w.phase == Phase.WON)
    }

    @Test fun killingTheBroodWins() {
        val w = world(); w.jumpTo(599.9f); w.run(30)
        val b = w.bossIndex(); assertEquals(Foe.BROOD, w.foeType[b]); assertEquals(RUN_SECONDS, w.time, 0f)
        w.foeHp[b] = 0f; w.update(DT)
        assertEquals(Phase.WON, w.phase); assertEquals(1, w.bossKills)
    }

    @Test fun sameSeedSameRun() {
        val a = play(42, Hero.STORM, Stage.CRYPT, noPerks()); val b = play(42, Hero.STORM, Stage.CRYPT, noPerks())
        assertEquals(a.time, b.time, 0f); assertEquals(a.kills, b.kills); assertEquals(a.gold, b.gold); assertEquals(a.level, b.level)
        assertNotEquals(a.time, play(43, Hero.STORM, Stage.CRYPT, noPerks()).time, 0f)
    }

    @Test fun sixHundredFoesAreCheapAndAllocationFree() {
        val w = world(); w.jumpTo(300f)
        for (i in intArrayOf(0, 3, 4, 7)) { w.weaponLevel[i] = 6; w.evolved[i] = true }
        val threads = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val id = Thread.currentThread().threadId0()
        var ns = 0L; var bytes = 0L; var n = 0
        repeat(6000) {
            w.hp = 1e6f; w.maxHp = 1e6f; w.xp = 0f
            for (i in 0 until w.foeCount) w.foeHp[i] = 1e6f
            while (w.foeCount < World.MAX_FOES) w.spawnForTest(Foe.entries[w.foeCount % 8], w.px + w.foeCount % 180 - 90, w.py + w.foeCount % 390 - 195)
            if (w.phase == Phase.CHEST) w.closeChest()
            val b0 = threads.getThreadAllocatedBytes(id); val t0 = System.nanoTime()
            w.update(DT)
            val t1 = System.nanoTime(); val b1 = threads.getThreadAllocatedBytes(id)
            if (it >= 3000) { ns += t1 - t0; bytes += b1 - b0; n++ }
        }
        println("update() at 600 foes: ${ns / n / 1000} us, ${bytes / n} bytes per step")
        assertTrue("${ns / n / 1000} us", ns / n < 3_000_000)
        assertTrue("$bytes bytes", bytes / n < 200)
    }

    @Suppress("DEPRECATION") private fun Thread.threadId0() = id
}
