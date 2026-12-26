package com.duskbrood.game

import android.content.Context
import com.duskbrood.sim.*

/** Things to aim for. Each pays gold once. */
enum class Goal(val icon: Spr, val title: String, val gold: Int, val target: Int, val value: (Save) -> Int) {
    FIRST_STEPS(Spr.I_CLOCK, "Survive 2 minutes", 40, 120, { it.bestTime }),
    SLAYER_1(Spr.I_SKULL, "500 foes slain", 60, 500, { it.totalKills }),
    LEVEL_15(Spr.I_STAR, "Reach level 15", 60, 15, { it.bestLevel }),
    HOLD_5(Spr.I_CLOCK, "Survive 5 minutes", 100, 300, { it.bestTime }),
    BOSS_1(Spr.I_CROWN, "Defeat a boss", 100, 1, { it.totalBosses }),
    EVOLVE_1(Spr.W_BOLT, "Evolve a weapon", 150, 1, { it.totalEvos }),
    RUNS_10(Spr.I_SWORDS, "Play 10 runs", 100, 10, { it.runs }),
    SLAYER_2(Spr.I_SKULL, "5,000 foes slain", 200, 5000, { it.totalKills }),
    HEROES_2(Spr.I_HELM, "Own 2 heroes", 100, 2, { s -> Hero.entries.count { s.owns(it) } }),
    BOSS_10(Spr.I_CROWN, "Defeat 10 bosses", 250, 10, { it.totalBosses }),
    LEVEL_30(Spr.I_STAR, "Reach level 30", 200, 30, { it.bestLevel }),
    EVOLVE_10(Spr.W_BOLT, "Evolve 10 weapons", 300, 10, { it.totalEvos }),
    WIN_WOODS(Spr.I_MAP, "Cleanse Hollow Woods", 300, 1, { it.wins(Stage.WOODS) }),
    WIN_CRYPT(Spr.I_MAP, "Cleanse Drowned Crypt", 500, 1, { it.wins(Stage.CRYPT) }),
    WIN_ASH(Spr.I_MAP, "Claim Ashen Throne", 1000, 1, { it.wins(Stage.ASH) }),
    HEROES_4(Spr.I_HELM, "Own 4 heroes", 400, 4, { s -> Hero.entries.count { s.owns(it) } }),
    HEROES_8(Spr.I_HELM, "Own 8 heroes", 1000, 8, { s -> Hero.entries.count { s.owns(it) } }),
    HEROES_ALL(Spr.I_HELM, "Own every hero", 3000, Hero.entries.size, { s -> Hero.entries.count { s.owns(it) } }),
    UPGRADES_ALL(Spr.I_ANVIL, "Fully upgrade a hero", 1500, UPGRADES, { s -> Hero.entries.maxOf { s.upgraded(it) } }),
    SLAYER_3(Spr.I_SKULL, "50,000 foes slain", 1000, 50000, { it.totalKills }),
}

/** What the Upgrades screen lists for a hero: 25 for that hero and one per [Perk]. */
val UPGRADES = 25 + Perk.entries.size

class Save(ctx: Context) {
    private val p = ctx.getSharedPreferences("save", Context.MODE_PRIVATE)
    private fun put(k: String, v: Int) = p.edit().putInt(k, v).apply()
    private fun best(k: String, v: Int) { if (v > p.getInt(k, 0)) put(k, v) }
    private fun add(k: String, v: Int) = put(k, p.getInt(k, 0) + v)

    var gold: Int get() = p.getInt("gold", 0); private set(v) = put("gold", v)
    var hero: Hero get() = Hero.entries[p.getInt("hero", 0)]; set(v) = put("hero", v.ordinal)
    var stage: Stage get() = Stage.entries[p.getInt("stage", 0)]; set(v) = put("stage", v.ordinal)
    var sound: Boolean get() = p.getBoolean("sound", true); set(v) = p.edit().putBoolean("sound", v).apply()
    var music: Boolean get() = p.getBoolean("music", true); set(v) = p.edit().putBoolean("music", v).apply()
    var haptics: Boolean get() = p.getBoolean("haptics", true); set(v) = p.edit().putBoolean("haptics", v).apply()
    var shake: Boolean get() = p.getBoolean("shake", true); set(v) = p.edit().putBoolean("shake", v).apply()

    val bestTime get() = Stage.entries.maxOf { stageBest(it) }
    val bestLevel get() = p.getInt("bestLevel", 0)
    val totalKills get() = p.getInt("kills", 0)
    val totalBosses get() = p.getInt("bosses", 0)
    val totalEvos get() = p.getInt("evos", 0)
    val runs get() = p.getInt("runs", 0)
    fun stageBest(s: Stage) = p.getInt("best_${s.name}", 0)
    fun wins(s: Stage) = p.getInt("wins_${s.name}", 0)
    /** Surviving 5 minutes in one stage opens the next. */
    fun unlocked(s: Stage) = s.ordinal == 0 || stageBest(Stage.entries[s.ordinal - 1]) >= 300

    fun owns(h: Hero) = h.cost == 0 || p.getBoolean("hero_${h.name}", false)
    fun buy(h: Hero): Boolean {
        if (owns(h) || gold < h.cost) return false
        p.edit().putInt("gold", gold - h.cost).putBoolean("hero_${h.name}", true).apply()
        return true
    }

    /** One bit per upgrade the hero owns. */
    fun upgrades(h: Hero) = p.getInt("ups_${h.name}", 0)
    fun has(h: Hero, i: Int) = upgrades(h) ushr i and 1 == 1
    /** How many of the [UPGRADES] are maxed. */
    fun upgraded(h: Hero) = Integer.bitCount(upgrades(h)) + Perk.entries.count { rank(it) >= it.max }
    /** Name and price of the cheapest upgrade the chosen hero still lacks. */
    fun nextUpgrade(): Pair<String, Int>? =
        (hero.upgrades.filterIndexed { i, _ -> !has(hero, i) }.map { it.title to it.cost } + Perk.entries.filter { rank(it) < it.max }.map { it.title to price(it) }).minByOrNull { it.second }
    fun buy(h: Hero, i: Int): Boolean {
        if (!owns(h) || has(h, i) || gold < h.upgrades[i].cost) return false
        p.edit().putInt("gold", gold - h.upgrades[i].cost).putInt("ups_${h.name}", upgrades(h) or (1 shl i)).apply()
        return true
    }

    fun refund(h: Hero, i: Int): Boolean {
        if (!has(h, i)) return false
        p.edit().putInt("gold", gold + refundOf(h.upgrades[i].cost)).putInt("ups_${h.name}", upgrades(h) and (1 shl i).inv()).apply()
        return true
    }

    fun rank(k: Perk) = p.getInt("perk_${k.name}", 0)
    fun price(k: Perk) = k.baseCost * (rank(k) + 1)
    fun buy(k: Perk): Boolean {
        val cost = price(k)
        if (rank(k) >= k.max || gold < cost) return false
        p.edit().putInt("gold", gold - cost).putInt("perk_${k.name}", rank(k) + 1).apply()
        return true
    }
    /** What the last rank bought cost. */
    fun paid(k: Perk) = k.baseCost * rank(k)
    fun refund(k: Perk): Boolean {
        if (rank(k) <= 0) return false
        p.edit().putInt("gold", gold + refundOf(paid(k))).putInt("perk_${k.name}", rank(k) - 1).apply()
        return true
    }
    fun perks() = IntArray(Perk.entries.size) { rank(Perk.entries[it]) }

    fun claimed(g: Goal) = p.getBoolean("goal_${g.name}", false)

    /** Gold of an unfinished run, kept so that Android killing the app never costs the player anything. */
    fun stash(runGold: Int) = put("stash", runGold)
    fun claimStash() { p.edit().putInt("gold", gold + p.getInt("stash", 0)).putInt("stash", 0).apply() }

    /** Banks a finished run and returns the goals it completed. */
    fun finish(w: World): List<Goal> {
        put("stash", 0)
        gold += w.gold
        add("runs", 1); add("kills", w.kills); add("bosses", w.bossKills); add("evos", w.evolutions)
        best("bestLevel", w.level); best("best_${w.stage.name}", w.time.toInt())
        if (w.phase == Phase.WON) add("wins_${w.stage.name}", 1)
        return payGoals()
    }

    fun payGoals(): List<Goal> {
        val done = Goal.entries.filter { !claimed(it) && it.value(this) >= it.target }
        for (g in done) p.edit().putBoolean("goal_${g.name}", true).putInt("gold", gold + g.gold).apply()
        return done
    }
}
