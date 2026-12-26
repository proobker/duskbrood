package com.duskbrood.sim

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** What the view layer hears about. Called synchronously from World.update/choose. */
interface WorldEvents {
    fun sfx(s: Sfx) {}
    fun damage(x: Float, y: Float, amount: Int, crit: Boolean) {}
    fun died(x: Float, y: Float, type: Foe) {}
    fun shake(amount: Float) {}          // 0..1
    fun banner(text: String) {}          // boss warnings, "Horde incoming"
    fun hurt() {}                        // player took damage: haptic + red flash
}

enum class Foe(val spr: Spr, val boss: Boolean = false) {
    BAT(Spr.E_BAT), GHOUL(Spr.E_GHOUL), SKELETON(Spr.E_SKELETON), WISP(Spr.E_WISP),
    SPIDER(Spr.E_SPIDER), KNIGHT(Spr.E_KNIGHT), SHADE(Spr.E_SHADE), BRUTE(Spr.E_BRUTE),
    STAG(Spr.B_STAG, true), WIDOW(Spr.B_WIDOW, true), BROOD(Spr.B_BROOD, true),
}

/** One card on the level-up screen. weapon == null && passive == null is the gold/heal fallback. */
class Choice(val weapon: Weapon?, val passive: Passive?, val nextLevel: Int, val title: String, val desc: String,
             val icon: Spr, /** "Evolve with X", or null */ val hint: String?)

enum class Phase { PLAYING, LEVEL_UP, CHEST, DEAD, WON }

const val RUN_SECONDS = 600f

/** The whole simulation. No Android imports. 1 unit = 1 art pixel; the phone shows about 200 x 440. */
/** [ups] has a bit set for each of the hero's upgrades that is owned. */
class World(val hero: Hero, val stage: Stage, val perks: IntArray, seed: Long, val events: WorldEvents, ups: Int = 0) {
    companion object { const val MAX_FOES = 600; const val MAX_SHOTS = 400; const val MAX_DROPS = 700 }

    // --- input: set by the view before update(), length <= 1
    var moveX = 0f; var moveY = 0f

    // --- state the view reads
    var phase = Phase.PLAYING
    var time = 0f                       // counts up to RUN_SECONDS, then the final boss must die
    var px = 0f; var py = 0f; var faceX = 1f; var moving = false
    var hp = 100f; var maxHp = 100f; var invuln = 0f
    var level = 1; var xp = 0f; var xpNeed = 5f
    var gold = 0; var kills = 0; var bossKills = 0; var evolutions = 0
    var rerolls = 0; var banishes = 0; var revives = 0
    val weaponLevel = IntArray(Weapon.entries.size)      // 0 = not owned
    val evolved = BooleanArray(Weapon.entries.size)
    val damageBy = FloatArray(Weapon.entries.size)       // for the results screen
    val passiveLevel = IntArray(Passive.entries.size)
    var skillT = 0f                     // seconds until the hero's skill is ready
    val choices = ArrayList<Choice>()                    // valid in LEVEL_UP
    val chestLoot = ArrayList<Choice>()                  // valid in CHEST, already applied

    // foes 0 until foeCount (swap-remove, no allocation while playing)
    var foeCount = 0
    val foeType = Array(MAX_FOES) { Foe.BAT }
    val foeX = FloatArray(MAX_FOES); val foeY = FloatArray(MAX_FOES)
    val foeHp = FloatArray(MAX_FOES); val foeMaxHp = FloatArray(MAX_FOES)
    val foeFlash = FloatArray(MAX_FOES)                  // seconds of white flash left
    val foeElite = BooleanArray(MAX_FOES)                // drawn 1.4x with a gold tint, drops a chest
    val foeFreeze = FloatArray(MAX_FOES)                 // seconds of being frozen left, drawn ice blue

    // shots, puddles, auras, slashes: everything drawn from a weapon or a foe projectile
    var shotCount = 0
    val shotSpr = Array(MAX_SHOTS) { Spr.S_BOLT }
    val shotX = FloatArray(MAX_SHOTS); val shotY = FloatArray(MAX_SHOTS)   // centre
    val shotRot = FloatArray(MAX_SHOTS)                  // radians
    val shotScale = FloatArray(MAX_SHOTS); val shotAlpha = FloatArray(MAX_SHOTS)
    val shotFlip = BooleanArray(MAX_SHOTS)

    var dropCount = 0
    val dropSpr = Array(MAX_DROPS) { Spr.GEM_BLUE }
    val dropX = FloatArray(MAX_DROPS); val dropY = FloatArray(MAX_DROPS)

    // ------------------------------------------------------------------ internals
    private var rng = (seed xor 0x5DEECE66DL) * -0x61c8864680b583ebL or 1L
    private fun rnd(): Float {
        rng = rng xor (rng shl 13); rng = rng xor (rng ushr 7); rng = rng xor (rng shl 17)
        return (rng ushr 40).toInt() * (1f / 16777216f)
    }
    private fun rnd(n: Int) = min((rnd() * n).toInt(), n - 1)
    private val ups = FloatArray(Stat.entries.size).also { a ->
        for ((s, v) in hero.trait) a[s.ordinal] += v
        for ((i, u) in hero.upgrades.withIndex()) if (ups shr i and 1 == 1) a[u.stat.ordinal] += u.amount
    }
    private fun up(s: Stat) = ups[s.ordinal]
    /** Seconds the skill takes to recharge. */
    val skillCd = hero.skillCd * (1 - up(Stat.S_CD))
    private fun perk(p: Perk) = perks.getOrElse(p.ordinal) { 0 }

    private var clock = 0f              // like time, but keeps running during the final boss
    private var goldPart = 0f
    private var eventIdx = 0
    private var spawnAcc = 0f
    private var pendingChests = 0
    private var broodDead = false
    private var hitSfx = 0f; private var killSfx = 0f; private var gemSfx = 0f
    private var headX = 1f; private var headY = 0f      // last movement direction
    private var aimX = 0f; private var aimY = 0f        // out-params of edge()
    private val bannedW = BooleanArray(Weapon.entries.size)
    private val bannedP = BooleanArray(Passive.entries.size)

    // derived stats, see recalc()
    private var might = 1f; private var haste = 1f; private var area = 1f; private var velocity = 1f
    private var speed = 62f; private var regen = 0f; private var pickup = 34f; private var crit = .05f
    private var goldMul = 1f; private var xpMul = 1f
    private val stageHp = when (stage) { Stage.WOODS -> 1f; Stage.CRYPT -> 1.35f; Stage.ASH -> 1.8f }
    private val stageDmg = when (stage) { Stage.WOODS -> 1f; Stage.CRYPT -> 1.2f; Stage.ASH -> 1.45f }

    // foes
    private val foeVx = FloatArray(MAX_FOES); private val foeVy = FloatArray(MAX_FOES)   // knockback
    private val foeDx = FloatArray(MAX_FOES); private val foeDy = FloatArray(MAX_FOES)   // charge direction
    private val foeT = FloatArray(MAX_FOES); private val foeT2 = FloatArray(MAX_FOES)
    private val foeState = IntArray(MAX_FOES); private val foeId = IntArray(MAX_FOES)
    private val foeSlow = FloatArray(MAX_FOES); private val foeBird = FloatArray(MAX_FOES)
    private var nextId = 1
    private var casting = false
    private var echoT = 0f              // seconds until the skill goes off again
    private var rushT = 0f              // seconds of attacking faster left
    private val pace get() = if (rushT > 0f) haste * RUSH else haste

    // uniform grid around the player, rebuilt every step
    private val cellStart = IntArray(GRID * GRID + 1); private val cellFoe = IntArray(MAX_FOES); private val foeCell = IntArray(MAX_FOES)
    private var gridX = 0f; private var gridY = 0f; private var maxR = 0f
    private val found = IntArray(MAX_FOES)

    // moving things and slash/lightning effects; the public shot arrays are rebuilt from these each step
    private var pn = 0
    private val pKind = IntArray(MAX_P); private val pW = IntArray(MAX_P)
    private val pSpr = Array(MAX_P) { Spr.S_BOLT }
    private val pX = FloatArray(MAX_P); private val pY = FloatArray(MAX_P)
    private val pVx = FloatArray(MAX_P); private val pVy = FloatArray(MAX_P)
    private val pRot = FloatArray(MAX_P); private val pScale = FloatArray(MAX_P)
    private val pDmg = FloatArray(MAX_P); private val pLife = FloatArray(MAX_P); private val pAge = FloatArray(MAX_P)
    private val pTick = FloatArray(MAX_P); private val pPierce = IntArray(MAX_P); private val pFlip = BooleanArray(MAX_P)
    private val pSeen = IntArray(MAX_P * SEEN); private val pSeenN = IntArray(MAX_P)
    private var enemyShots = 0

    private val dropVal = IntArray(MAX_DROPS); private val dropV = FloatArray(MAX_DROPS)

    // weapons
    private val wT = FloatArray(Weapon.entries.size)
    private var burst = 0; private var burstT = 0f
    private var ravensOut = false; private var orbit = 0f

    init {
        weaponLevel[hero.weapon.ordinal] = 1 + up(Stat.W_LEVEL).toInt()
        rerolls = 1 + perk(Perk.REROLL); banishes = 1 + perk(Perk.BANISH); revives = perk(Perk.REVIVE)
        recalc(); hp = maxHp
        for (i in 0 until 7) { edge(rnd() * TAU, .8f); spawn(Foe.GHOUL, aimX, aimY, false) }
        emit()
    }

    private fun lv(p: Passive) = passiveLevel[p.ordinal]

    private fun recalc() {
        might = (1 + .12f * lv(Passive.MIGHT)) * (1 + .05f * perk(Perk.DAMAGE)) * (1 + up(Stat.DAMAGE))
        haste = (1 + .08f * lv(Passive.HASTE)) * (1 + .04f * perk(Perk.COOLDOWN)) * (1 + up(Stat.HASTE))
        area = (1 + .12f * lv(Passive.AREA)) * (1 + up(Stat.AREA))
        velocity = (1 + .15f * lv(Passive.VELOCITY)) * (1 + up(Stat.VELOCITY))
        speed = 62f * (1 + .09f * lv(Passive.SWIFT)) * (1 + .04f * perk(Perk.SPEED)) * (1 + up(Stat.SPEED))
        pickup = 36f * (1 + .35f * lv(Passive.PULL)) * (1 + .2f * perk(Perk.MAGNET)) * (1 + up(Stat.PICKUP))
        crit = .05f + .05f * lv(Passive.LUCK) + up(Stat.CRIT)
        goldMul = (1 + .2f * lv(Passive.LUCK)) * (1 + .1f * perk(Perk.GREED)) * (1 + up(Stat.GOLD)) *
            when (stage) { Stage.WOODS -> 1f; Stage.CRYPT -> 1.25f; Stage.ASH -> 1.6f }
        xpMul = (1 + .05f * perk(Perk.GROWTH)) * (1 + up(Stat.XP))
        regen = .3f * lv(Passive.VIGOR) + up(Stat.REGEN)
        val m = 100f * (1 + .2f * lv(Passive.VIGOR)) * (1 + .1f * perk(Perk.HEALTH)) * (1 + up(Stat.HEALTH))
        hp += max(0f, m - maxHp); maxHp = m
    }

    /** no-op unless PLAYING */
    fun update(dt: Float) {
        if (phase != Phase.PLAYING) return
        clock += dt; time = min(clock, RUN_SECONDS)
        hitSfx -= dt; killSfx -= dt; gemSfx -= dt
        invuln = max(0f, invuln - dt); skillT = max(0f, skillT - dt); rushT = max(0f, rushT - dt)
        hp = min(maxHp, hp + regen * dt)
        val m2 = moveX * moveX + moveY * moveY
        moving = m2 > .0025f
        if (moving) {
            val k = if (m2 > 1f) 1f / sqrt(m2) else 1f
            px += moveX * k * speed * dt; py += moveY * k * speed * dt
            val l = sqrt(m2); headX = moveX / l; headY = moveY / l
            if (abs(moveX) > .1f) faceX = if (moveX > 0) 1f else -1f
        }
        direct(dt)
        moveFoes(dt)
        buildGrid()
        separate()
        if (casting) { casting = false; skillT = skillCd; if (up(Stat.S_TWICE) > 0f) echoT = .7f; cast() }
        else if (echoT > 0f) { echoT -= dt; if (echoT <= 0f) cast() }
        weapons(dt)
        moveShots(dt)
        sweep()
        moveDrops(dt)
        if (broodDead) { addGold(60f); phase = Phase.WON; events.sfx(Sfx.WIN) }
        else if (hp <= 0f) fall()
        emit()
        if (phase == Phase.PLAYING) settle()
    }

    private fun fall() {
        if (revives <= 0) { hp = 0f; phase = Phase.DEAD; events.sfx(Sfx.LOSE); return }
        revives--; hp = maxHp * .5f; invuln = 2.5f
        for (i in 0 until foeCount) {
            val dx = foeX[i] - px; val dy = foeY[i] - py; val d = sqrt(dx * dx + dy * dy) + .01f
            if (d < 180f) { hurt(i, -1, 60f, dx / d, dy / d, 0f, false); if (!foeType[i].boss) { foeVx[i] = dx / d * 420f; foeVy[i] = dy / d * 420f } }
        }
        sweep()
        events.sfx(Sfx.BOMB); events.shake(1f); events.banner("Undying!")
    }

    /** Opens the next queued level-up or chest, or resumes play. */
    private fun settle() {
        if (xp >= xpNeed) {
            xp -= xpNeed; level++
            val l = level - 1
            xpNeed = 5f + XP_LINEAR * l + XP_SQUARE * l * l
            choices.clear(); fill(); phase = Phase.LEVEL_UP; events.sfx(Sfx.LEVEL)
        } else if (pendingChests > 0) { pendingChests--; openChest() } else phase = Phase.PLAYING
    }

    // ------------------------------------------------------------------ spawning
    /** Point on the rectangle just outside the view, in direction [a], into aimX/aimY. */
    private fun edge(a: Float, scale: Float = 1f) {
        val c = cos(a); val s = sin(a)
        val k = min(114f / max(abs(c), .001f), 234f / max(abs(s), .001f)) * scale
        aimX = px + c * k; aimY = py + s * k
    }

    private fun spawn(t: Foe, x: Float, y: Float, elite: Boolean): Boolean {
        if (foeCount >= MAX_FOES) return false
        val i = foeCount++; val m = clock / 60f; val s = FOES[t.ordinal]
        var h = s.hp * stageHp
        if (!t.boss) h *= 1f + HP_LINEAR * m + HP_SQUARE * m * m
        if (elite) h *= 10f
        foeType[i] = t; foeX[i] = x; foeY[i] = y; foeHp[i] = h; foeMaxHp[i] = h; foeElite[i] = elite
        foeFlash[i] = 0f; foeVx[i] = 0f; foeVy[i] = 0f; foeState[i] = 0; foeSlow[i] = 0f; foeBird[i] = 0f; foeFreeze[i] = 0f
        foeT[i] = 1f + rnd() * 2f; foeT2[i] = 3f; foeId[i] = nextId++
        if (t == Foe.SHADE) { foeT[i] = .8f; foeFlash[i] = .3f }
        return true
    }

    private fun pick(): Foe {
        val row = WAVES[min((clock / 60f).toInt(), 10)]
        var sum = 0; for (w in row) sum += w
        var r = rnd(sum)
        for (i in row.indices) { r -= row[i]; if (r < 0) return FOE[i] }
        return Foe.BAT
    }

    private fun direct(dt: Float) {
        val minute = min((clock / 60f).toInt(), 10)
        val f = if (minute == 10) 0f else clock / 60f - minute
        // 50s breathing cycle: a build-up, a peak, then a lull
        val wave = .7f + .6f * (.5f - .5f * cos(clock * TAU / 50f))
        val nx = min(minute + 1, 9); val base = min(minute, 10)
        val crowd = if (base == 10) CROWD[10] else CROWD[base] + (CROWD[nx] - CROWD[base]) * f
        val rate = if (base == 10) RATE[10] else RATE[base] + (RATE[nx] - RATE[base]) * f
        val boost = if (foeCount < crowd * wave * .5f) 2.5f else if (foeCount < crowd * wave) 1f else .35f
        if (foeCount < min(crowd * 2.2f, 520f)) spawnAcc += rate * wave * boost * dt
        while (spawnAcc >= 1f) {
            spawnAcc -= 1f
            val t = pick()
            edge(rnd() * TAU, if (t == Foe.SHADE) .6f + rnd() * .2f else 1f)
            spawn(t, aimX, aimY, false)
        }
        while (eventIdx < EVENTS.size && clock >= EVENTS[eventIdx].t) fire(EVENTS[eventIdx++])
    }

    private fun fire(e: Event) {
        if (e.text != null) events.banner(e.text)
        val a = rnd() * TAU
        when (e.kind) {
            Ev.HORDE -> { edge(a); val cx = aimX + cos(a) * 25f; val cy = aimY + sin(a) * 25f
                for (i in 0 until e.n) spawn(e.foe, cx + (rnd() - .5f) * 90f, cy + (rnd() - .5f) * 90f, false) }
            Ev.RING -> for (i in 0 until e.n) { val b = a + TAU * i / e.n; spawn(e.foe, px + cos(b) * 135f, py + sin(b) * 135f, false) }
            Ev.ELITE -> { edge(a); makeRoom(); spawn(e.foe, aimX, aimY, true) }
            Ev.BOSS -> { edge(-TAU / 4 + (rnd() - .5f)); makeRoom(); spawn(e.foe, aimX, aimY, false)
                events.sfx(Sfx.BOSS); events.shake(.7f) }
        }
    }

    /** Elites and bosses must always fit. */
    private fun makeRoom() {
        if (foeCount < MAX_FOES) return
        for (i in 0 until foeCount) if (!foeType[i].boss && !foeElite[i]) { removeFoe(i); return }
    }

    // ------------------------------------------------------------------ foes
    private fun radius(i: Int) = FOES[foeType[i].ordinal].r * (if (foeElite[i]) 1.4f else 1f)

    private fun moveFoes(dt: Float) {
        val ramp = (DMG_BASE + clock / 60f * DMG_RAMP) * stageDmg
        val drag = max(0f, 1f - 7f * dt)
        var i = 0
        while (i < foeCount) {     // summoned foes join the list while we walk it
            val t = foeType[i]; val s = FOES[t.ordinal]
            var dx = px - foeX[i]; var dy = py - foeY[i]
            if (abs(dx) > 165f || abs(dy) > 285f) {
                val a = if (moving) atan2(headY, headX) + (rnd() - .5f) * 2.2f else rnd() * TAU
                edge(a); foeX[i] = aimX; foeY[i] = aimY; foeState[i] = 0
                dx = px - aimX; dy = py - aimY
            }
            val d = sqrt(dx * dx + dy * dy) + .001f
            dx /= d; dy /= d
            var v = s.speed * (if (foeElite[i]) 1.1f else 1f)
            foeT[i] -= dt; foeT2[i] -= dt
            if (foeFlash[i] > 0f) foeFlash[i] -= dt
            var harmless = false
            when (t) {
                Foe.BAT -> { val w = sin(clock * 5f + foeId[i]) * .7f; val ox = dx; dx -= dy * w; dy += ox * w }
                Foe.WISP -> {
                    if (d < 85f) { val ox = dx; dx = -dy; dy = ox; v *= .7f }
                    if (foeT[i] <= 0f && d < 130f) {
                        foeT[i] = 4f + rnd() * 2f
                        if (enemyShots < 24) enemyShot(foeX[i], foeY[i], (px - foeX[i]) / d, (py - foeY[i]) / d, 62f, 8f * ramp)
                    }
                }
                Foe.SPIDER -> when (foeState[i]) {
                    0 -> if (d < 75f && foeT[i] <= 0f) { foeState[i] = 1; foeT[i] = .4f }
                    1 -> { v = 0f; if (foeT[i] <= 0f) { foeState[i] = 2; foeT[i] = .45f; foeDx[i] = dx; foeDy[i] = dy } }
                    else -> { v = 135f; dx = foeDx[i]; dy = foeDy[i]; if (foeT[i] <= 0f) { foeState[i] = 0; foeT[i] = 2f + rnd() * 1.5f } }
                }
                Foe.SHADE -> if (foeState[i] == 0) { v = 0f; harmless = true; if (foeT[i] <= 0f) foeState[i] = 1 }
                Foe.STAG -> when (foeState[i]) {
                    0 -> if (foeT[i] <= 0f) { foeState[i] = 1; foeT[i] = .75f }
                    1 -> { v = 0f; foeFlash[i] = max(foeFlash[i], .03f)
                        if (foeT[i] <= 0f) { foeState[i] = 2; foeT[i] = 1.1f; foeDx[i] = dx; foeDy[i] = dy; events.shake(.3f) } }
                    else -> { v = 145f; dx = foeDx[i]; dy = foeDy[i]; if (foeT[i] <= 0f) { foeState[i] = 0; foeT[i] = 2.8f } }
                }
                Foe.WIDOW -> {
                    if (foeT[i] <= 0f) { foeT[i] = 5f; for (k in 0 until 5) spawn(Foe.SPIDER, foeX[i] + (rnd() - .5f) * 50f, foeY[i] + (rnd() - .5f) * 50f, false) }
                    if (foeT2[i] <= 0f) { foeT2[i] = 2.4f
                        val a = atan2(dy, dx); for (k in -1..1) enemyShot(foeX[i], foeY[i], cos(a + k * .3f), sin(a + k * .3f), 75f, 9f * ramp) }
                }
                Foe.BROOD -> {
                    val angry = foeHp[i] < foeMaxHp[i] * .5f
                    if (angry) v *= 1.35f
                    if (foeT[i] <= 0f) { foeT[i] = 6f; for (k in 0 until 7) { val a = rnd() * TAU; spawn(pick(), foeX[i] + cos(a) * 45f, foeY[i] + sin(a) * 45f, false) } }
                    if (foeT2[i] <= 0f) { foeT2[i] = if (angry) 2f else 2.9f
                        val c = if (angry) 16 else 12; val o = rnd() * TAU
                        for (k in 0 until c) enemyShot(foeX[i], foeY[i], cos(o + TAU * k / c), sin(o + TAU * k / c), 66f, 8f * ramp) }
                }
                else -> {}
            }
            if (foeSlow[i] > 0f) { foeSlow[i] -= dt; v *= if (t.boss) .8f else .5f }
            if (foeFreeze[i] > 0f) { foeFreeze[i] -= dt; if (t.boss) v *= .4f else { v = 0f; harmless = true } }
            foeX[i] += (dx * v + foeVx[i]) * dt; foeY[i] += (dy * v + foeVy[i]) * dt
            foeVx[i] *= drag; foeVy[i] *= drag
            if (!harmless && foeHp[i] > 0f && d < radius(i) + 5f) {
                if (up(Stat.SPIKES) > 0f && invuln <= 0f) hurt(i, -1, up(Stat.SPIKES) * (1 + .1f * level), -dx, -dy, 90f, false)
                hurtPlayer(s.dmg * ramp * (if (foeElite[i]) 1.4f else 1f))
            }
            i++
        }
    }

    private fun hurtPlayer(d: Float) {
        if (invuln > 0f || hp <= 0f) return
        invuln = .5f
        if (up(Stat.DODGE) > 0f && rnd() < up(Stat.DODGE)) return
        hp -= d * (1 - up(Stat.ARMOR))
        events.hurt(); events.sfx(Sfx.HURT); events.shake(.35f)
    }

    private fun cellOf(x: Float, o: Float) = ((x - o) * (1f / CELL)).toInt().coerceIn(0, GRID - 1)

    private fun buildGrid() {
        gridX = px - GRID * CELL / 2; gridY = py - GRID * CELL / 2; maxR = 0f
        cellStart.fill(0)
        for (i in 0 until foeCount) {
            val c = cellOf(foeY[i], gridY) * GRID + cellOf(foeX[i], gridX)
            foeCell[i] = c; cellStart[c]++; maxR = max(maxR, radius(i))
        }
        var sum = 0
        for (c in 0 until GRID * GRID) { sum += cellStart[c]; cellStart[c] = sum }
        cellStart[GRID * GRID] = sum
        for (i in foeCount - 1 downTo 0) cellFoe[--cellStart[foeCell[i]]] = i
    }

    /** Living foes touching the circle, into [found]. */
    private fun collect(x: Float, y: Float, r: Float): Int {
        val e = r + maxR; var n = 0
        val x0 = cellOf(x - e, gridX); val x1 = cellOf(x + e, gridX)
        for (cy in cellOf(y - e, gridY)..cellOf(y + e, gridY)) {
            for (k in cellStart[cy * GRID + x0] until cellStart[cy * GRID + x1 + 1]) {
                val i = cellFoe[k]
                val dx = foeX[i] - x; val dy = foeY[i] - y; val rr = r + radius(i)
                if (foeHp[i] > 0f && dx * dx + dy * dy < rr * rr) found[n++] = i
            }
        }
        return n
    }

    /** Pushes overlapping foes apart; half of them each step. */
    private fun separate() {
        val odd = (clock * 60f).toInt() and 1
        var i = odd
        while (i < foeCount) {
            if (!foeType[i].boss) {
                val ri = radius(i); val cx = foeCell[i] % GRID; val cy = foeCell[i] / GRID
                var sx = 0f; var sy = 0f; var checks = 0
                for (yy in max(0, cy - 1)..min(GRID - 1, cy + 1)) {
                    val a = cellStart[yy * GRID + max(0, cx - 1)]; val b = cellStart[yy * GRID + min(GRID - 1, cx + 1) + 1]
                    var k = a
                    while (k < b && checks < 40) {
                        val j = cellFoe[k++]; if (j == i) continue
                        checks++
                        val dx = foeX[i] - foeX[j]; val dy = foeY[i] - foeY[j]; val rr = (ri + radius(j)) * .85f
                        val d2 = dx * dx + dy * dy
                        if (d2 < rr * rr) {
                            if (d2 < .01f) { sx += (foeId[i] and 3) - 1.5f; sy += (foeId[i] shr 2 and 3) - 1.5f }
                            else { val d = sqrt(d2); val p = (rr - d) / d * .4f; sx += dx * p; sy += dy * p }
                        }
                    }
                }
                foeX[i] += sx.coerceIn(-3f, 3f); foeY[i] += sy.coerceIn(-3f, 3f)
            }
            i += 2
        }
    }

    private fun hurt(i: Int, w: Int, base: Float, nx: Float, ny: Float, knock: Float, sureCrit: Boolean) {
        if (foeHp[i] <= 0f) return
        val c = sureCrit || (w >= 0 && rnd() < crit)
        val d = base * (if (w >= 0) might * (.9f + rnd() * .2f) else 1f) * (if (c) 2f + up(Stat.CRIT_DAMAGE) else 1f) *
            (if (foeType[i].boss || foeElite[i]) 1 + up(Stat.SLAYER) else 1f) * (if (hp < maxHp * .5f) 1 + up(Stat.RAGE) else 1f)
        if (w >= 0) damageBy[w] += min(d, foeHp[i])
        foeHp[i] -= d; foeFlash[i] = .1f
        val k = knock * FOES[foeType[i].ordinal].push * (if (foeElite[i]) .3f else 1f)
        foeVx[i] = (foeVx[i] + nx * k).coerceIn(-260f, 260f); foeVy[i] = (foeVy[i] + ny * k).coerceIn(-260f, 260f)
        events.damage(foeX[i], foeY[i] - radius(i), max(1, d.roundToInt()), c)
        if (hitSfx <= 0f) { hitSfx = .07f; events.sfx(Sfx.HIT) }
    }

    /** Buries everything that ran out of health this step. Damage never removes foes directly, so indices stay valid. */
    private fun sweep() {
        for (i in foeCount - 1 downTo 0) if (foeHp[i] <= 0f) {
            val t = foeType[i]; val x = foeX[i]; val y = foeY[i]; val elite = foeElite[i]
            removeFoe(i); kills++
            if (hp > 0f) hp = min(maxHp, hp + up(Stat.LEECH))
            events.died(x, y, t)
            if (killSfx <= 0f) { killSfx = .06f; events.sfx(Sfx.KILL) }
            if (t.boss) {
                bossKills++; events.shake(1f); events.sfx(Sfx.BOMB)
                if (t == Foe.BROOD) broodDead = true
            }
            if (t.boss || elite) drop(Spr.CHEST, x, y, 0)
            val v = FOES[t.ordinal].xp * (if (elite) 8 else 1)
            if (v > 0) drop(Spr.GEM_BLUE, x + rnd() * 4f - 2f, y + rnd() * 4f, v)
            val r = rnd()
            val coin = COIN_CHANCE / (1f + clock / 300f)
            if (r < coin) drop(Spr.COIN, x + 7f, y, 1)
            else if (r < coin + (if (hp < maxHp * .4f) .011f else .005f)) drop(Spr.MEAT, x + 7f, y, 0)
            else if (r > .9982f) drop(if (rnd() < .5f) Spr.MAGNET else Spr.BOMB, x, y + 6f, 0)
        }
    }

    private fun removeFoe(i: Int) {
        val l = --foeCount; if (i == l) return
        foeType[i] = foeType[l]; foeX[i] = foeX[l]; foeY[i] = foeY[l]; foeHp[i] = foeHp[l]; foeMaxHp[i] = foeMaxHp[l]
        foeFlash[i] = foeFlash[l]; foeElite[i] = foeElite[l]; foeVx[i] = foeVx[l]; foeVy[i] = foeVy[l]
        foeDx[i] = foeDx[l]; foeDy[i] = foeDy[l]; foeT[i] = foeT[l]; foeT2[i] = foeT2[l]
        foeState[i] = foeState[l]; foeId[i] = foeId[l]; foeSlow[i] = foeSlow[l]; foeBird[i] = foeBird[l]; foeFreeze[i] = foeFreeze[l]
    }

    // ------------------------------------------------------------------ weapons
    private fun onScreen(i: Int) = foeHp[i] > 0f && abs(foeX[i] - px) < 104f && abs(foeY[i] - py) < 216f

    private fun nearest(): Int {
        var best = -1; var bd = Float.MAX_VALUE
        for (i in 0 until foeCount) if (onScreen(i)) {
            val dx = foeX[i] - px; val dy = foeY[i] - py; val d = dx * dx + dy * dy
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    private fun randomFoe(): Int {
        if (foeCount == 0) return -1
        val s = rnd(foeCount)
        for (k in 0 until foeCount) { val i = (s + k) % foeCount; if (onScreen(i)) return i }
        return -1
    }

    private fun mine(w: Int, s: Stat) = if (w == hero.weapon.ordinal) up(s) else 0f
    private fun countOf(w: Int, k: Int) = STATS[w].count[k] + mine(w, Stat.W_COUNT).toInt()
    private fun sizeOf(w: Int, k: Int) = STATS[w].size[k] * area * (1 + mine(w, Stat.W_SIZE))

    private fun weapons(dt: Float) {
        for (w in 0 until wT.size) {
            val lvl = weaponLevel[w]; if (lvl == 0) continue
            val evo = evolved[w]; val s = STATS[w]; val k = if (evo) 6 else lvl - 1
            val size = sizeOf(w, k); val dmg = s.dmg[k] * (1 + mine(w, Stat.W_DAMAGE)); val count = countOf(w, k)
            val rest = s.cd[k] / pace / (1 + mine(w, Stat.W_HASTE))
            wT[w] -= dt
            val ready = wT[w] <= 0f
            if (ready && w != RAVENS) wT[w] = rest
            when (w) {
                BOLT -> {
                    if (ready) burst = count
                    burstT -= dt
                    if (burst > 0 && burstT <= 0f) {
                        val i = nearest()
                        if (i < 0) { burst = 0; wT[w] = .1f } else {
                            burst--; burstT = .07f
                            val a = atan2(foeY[i] - py, foeX[i] - px) + (rnd() - .5f) * .12f
                            shoot(K_LINE, w, if (evo) Spr.S_FIREBALL else Spr.S_BOLT, a, 200f * velocity, size, dmg, 1.3f, s.pierce[k])
                            events.sfx(Sfx.SHOOT)
                        }
                    }
                }
                SCYTHE -> if (ready) {
                    sweepAt(faceX, evo, size, dmg); if (count > 1) sweepAt(-faceX, evo, size, dmg)
                    events.sfx(Sfx.SWING)
                }
                HALO -> if (ready) {
                    val n = collect(px, py, 48f * size)
                    for (q in 0 until n) { val i = found[q]; push(i, w, dmg, px, py, 25f); if (evo) foeSlow[i] = .6f }
                }
                RAVENS -> {
                    if (ready) { ravensOut = evo || !ravensOut; wT[w] = if (ravensOut) 4f else rest }
                    if (ravensOut) {
                        orbit += dt * 3.4f * velocity; if (orbit > TAU) orbit -= TAU
                        val n = count
                        for (b in 0 until n) {
                            val a = orbit + TAU * b / n; val bx = px + cos(a) * ORBIT * area; val by = py + sin(a) * ORBIT * area
                            val c = collect(bx, by, (if (evo) 9f else 7f) * size)
                            for (q in 0 until c) { val i = found[q]; if (clock >= foeBird[i]) { foeBird[i] = clock + .35f; push(i, w, dmg, px, py, 60f) } }
                        }
                    }
                }
                THORNS -> if (ready) {
                    val n = count; val o = rnd() * TAU
                    for (b in 0 until n) shoot(K_LINE, w, if (evo) Spr.S_SPEAR else Spr.S_THORN, o + TAU * b / n, (if (evo) 190f else 140f) * velocity, size, dmg, 1.1f, s.pierce[k])
                    events.sfx(Sfx.SHOOT)
                }
                STORM -> if (ready) {
                    var hit = false
                    for (b in 0 until count) {
                        var i = if (b == 0) nearest() else randomFoe(); if (i < 0) break
                        hit = true; strike(i, size, dmg, evo)
                        if (evo) for (c in 0 until 2) {
                            val n = collect(foeX[i], foeY[i], 60f); if (n == 0) break
                            i = found[rnd(n)]; strike(i, size * .75f, dmg * .7f, true)
                        }
                    }
                    if (hit) events.sfx(Sfx.ZAP) else wT[w] = .1f
                }
                FLASK -> if (ready) for (b in 0 until count) {
                    val i = if (b == 0) nearest() else randomFoe()
                    val tx: Float; val ty: Float
                    if (i >= 0) { tx = foeX[i]; ty = foeY[i] } else { tx = px + (rnd() - .5f) * 120f; ty = py + (rnd() - .5f) * 120f }
                    val dx = tx - px; val dy = ty - py; val d = sqrt(dx * dx + dy * dy)
                    val c = if (d > 100f) 100f / d else 1f
                    if (!add(K_FLASK, w, Spr.S_FLASK, px, py, dx * c / .5f, dy * c / .5f, size, dmg, .5f, 0)) break
                }
                MOON -> if (ready) {
                    val i = nearest(); val n = count
                    val a = if (i >= 0) atan2(foeY[i] - py, foeX[i] - px) else atan2(headY, headX)
                    for (b in 0 until n) shoot(K_MOON, w, if (evo) Spr.S_ECLIPSE else Spr.S_MOON, a + (b - (n - 1) / 2f) * .5f, 210f * velocity, size, dmg, 4f, ENDLESS)
                    events.sfx(Sfx.SWING)
                }
                FROST -> if (ready) {
                    nova(size)
                    val n = collect(px, py, 48f * size)
                    for (q in 0 until n) { val i = found[q]; push(i, w, dmg, px, py, 50f); if (evo) foeFreeze[i] = .9f else foeSlow[i] = 1.2f }
                    events.sfx(Sfx.SWING)
                }
                SOULS -> if (ready) {
                    val n = count; val o = rnd() * TAU
                    for (b in 0 until n) shoot(K_SOUL, w, Spr.S_SOUL, o + TAU * b / n, 130f * velocity, size, dmg, 2.6f, s.pierce[k])
                    events.sfx(Sfx.SHOOT)
                }
                STAR -> if (ready) {
                    if (nearest() < 0) wT[w] = .1f
                    else for (b in 0 until count) { val i = if (b == 0) nearest() else randomFoe(); if (i >= 0) meteor(foeX[i], foeY[i], size, dmg, b * .1f) }
                }
                TOTEM -> if (ready) for (b in 0 until count) {
                    val spread = if (b == 0) 0f else 70f
                    totem(px + (rnd() - .5f) * spread, py + (rnd() - .5f) * spread, size, dmg, s.pierce[k])
                }
            }
        }
    }

    /** Asks for the hero's skill; it goes off in the next update, once the foe grid is fresh. */
    fun useSkill() { if (phase == Phase.PLAYING && skillT <= 0f) casting = true }

    private fun cast() {
        val p = (1f + .1f * level) * (1 + up(Stat.S_DAMAGE))
        val area = area * (1 + up(Stat.S_SIZE))
        when (hero) {
            Hero.WARDEN -> { nova(2f * area); val n = collect(px, py, 96f * area); for (q in 0 until n) push(found[q], BOLT, 30f * p, px, py, 260f) }
            Hero.REAPER -> {
                nova(1.6f * area); val n = collect(px, py, 77f * area)
                for (q in 0 until n) push(found[q], SCYTHE, 30f * p, px, py, 120f)
                hp = min(maxHp, hp + maxHp * .02f * min(n, 15))
            }
            Hero.WITCH -> for (b in 0 until 8) { val a = TAU * b / 8; add(K_FLASK, FLASK, Spr.S_FLASK, px, py, cos(a) * 120f, sin(a) * 120f, 1.2f * area, 5f * p, .5f, 0) }
            Hero.STORM -> for (b in 0 until 14) { val i = randomFoe(); if (i >= 0) strike(i, 1.3f * area, 30f * p, false) }
            Hero.FROST -> { nova(3.5f); for (i in 0 until foeCount) if (onScreen(i)) { push(i, FROST, 12f * p, px, py, 0f); foeFreeze[i] = 3.5f } }
            Hero.SOUL -> for (b in 0 until 16) shoot(K_SOUL, SOULS, Spr.S_SOUL, TAU * b / 16, 130f * velocity, 1.2f * area, 18f * p, 3.5f, 1)
            Hero.STAR -> for (b in 0 until 10) {
                val i = randomFoe(); val x = if (i >= 0) foeX[i] else px + (rnd() - .5f) * 180f; val y = if (i >= 0) foeY[i] else py + (rnd() - .5f) * 300f
                meteor(x, y, 1.5f * area, 40f * p, b * .08f)
            }
            Hero.BONE -> { invuln = 2f; for (b in 0 until 4) totem(px + (if (b < 2) -32f else 32f), py + (if (b % 2 == 0) -32f else 32f), 1.2f * area, 10f * p, 1) }
            Hero.HUNT -> {
                val i = nearest(); val a = if (i >= 0) atan2(foeY[i] - py, foeX[i] - px) else atan2(headY, headX)
                for (b in -4..4) shoot(K_LINE, THORNS, Spr.S_SPEAR, a + b * .14f, 230f * velocity, 1.4f * area, 42f * p, 1.2f, 6)
            }
            Hero.MOON -> for (b in 0 until 8) shoot(K_MOON, MOON, Spr.S_MOON, TAU * b / 8, 210f * velocity, 1.3f * area, 20f * p, 4f, ENDLESS)
            Hero.RAVEN -> for (b in 0 until 20) shoot(K_SOUL, RAVENS, Spr.S_RAVEN, TAU * b / 20, 150f * velocity, 1.1f * area, 15f * p, 3.5f, 1)
            Hero.THORN -> for (r in 0 until 3) for (b in 0 until 14) shoot(K_LINE, THORNS, Spr.S_SPEAR, TAU * (b + r / 3f) / 14, (100f + 50f * r) * velocity, 1.1f * area, 15f * p, 1.4f, 2)
            Hero.SUN -> { nova(3.5f); for (i in 0 until foeCount) if (onScreen(i)) push(i, HALO, 20f * p, px, py, 60f); hp = min(maxHp, hp + maxHp * .15f) }
            Hero.THIEF -> for (b in 0 until 8) { val i = randomFoe(); if (i >= 0) {
                blast(foeX[i], foeY[i]); push(i, MOON, 45f * p, px, py, 120f); drop(Spr.COIN, foeX[i], foeY[i] + 6f, 1) } }
            Hero.MONK -> { val n = collect(px, py, 100f * area); for (q in 0 until min(n, 30)) { val i = found[q]; blast(foeX[i], foeY[i]); push(i, HALO, 20f * p, px, py, 120f, true) } }
            Hero.TIDE -> { nova(3.5f); for (i in 0 until foeCount) if (onScreen(i)) { push(i, FROST, 16f * p, px, py, 260f); foeSlow[i] = 4f }; magnet() }
            Hero.PLAGUE -> for (b in 0 until 10) {
                val i = randomFoe(); val x = if (i >= 0) foeX[i] - px else (rnd() - .5f) * 160f; val y = if (i >= 0) foeY[i] - py else (rnd() - .5f) * 240f
                add(K_FLASK, FLASK, Spr.S_FLASK, px, py, x / .5f, y / .5f, 1.2f * area, 5f * p, .5f, 0)
            }
            Hero.PYRE -> for (b in 0 until 24) shoot(K_LINE, BOLT, Spr.S_FIREBALL, TAU * b / 8 + b * .06f, (90f + 6f * b) * velocity, 1.2f * area, 18f * p, 1.6f, 3)
            Hero.KNIGHT -> { invuln = 4f; nova(2f * area); val n = collect(px, py, 96f * area); for (q in 0 until n) push(found[q], SCYTHE, 26f * p, px, py, 260f) }
            Hero.VAMP -> { rushT = 6f; nova(2f * area); val n = collect(px, py, 96f * area); for (q in 0 until n) push(found[q], SOULS, 24f * p, px, py, 120f) }
        }
        if (up(Stat.S_GUARD) > 0f) invuln += up(Stat.S_GUARD)
        rushT += up(Stat.S_RUSH)
        hp = min(maxHp, hp + maxHp * up(Stat.S_HEAL))
        if (up(Stat.S_FREEZE) > 0f) { val n = collect(px, py, 110f); for (q in 0 until n) foeFreeze[found[q]] = max(foeFreeze[found[q]], up(Stat.S_FREEZE)) }
        events.sfx(Sfx.BOMB); events.shake(.5f)
    }

    private fun blast(x: Float, y: Float) { add(K_FX, -1, Spr.S_BLAST, x, y, 0f, 0f, .5f, 0f, .25f, 0) }
    private fun nova(size: Float) { add(K_NOVA, FROST, Spr.S_NOVA, px, py, 0f, 0f, size, 0f, .35f, 0) }

    /** Lands on the spot after a fall of .6s plus [delay]. */
    private fun meteor(x: Float, y: Float, size: Float, dmg: Float, delay: Float) { add(K_METEOR, STAR, Spr.S_METEOR, x, y, 0f, 0f, size, dmg, .6f + delay, 0) }

    private fun totem(x: Float, y: Float, size: Float, dmg: Float, pierce: Int) { add(K_TOTEM, TOTEM, Spr.S_TOTEM, x, y, 0f, 0f, size, dmg, 6f, pierce) }

    /** The closest foe within [r] of shot [i] that it has not hit yet, or -1. */
    private fun prey(i: Int, r: Float): Int {
        val n = collect(pX[i], pY[i], r); var best = -1; var bd = Float.MAX_VALUE
        for (q in 0 until n) {
            val j = found[q]; val dx = foeX[j] - pX[i]; val dy = foeY[j] - pY[i]; val d = dx * dx + dy * dy
            if (d >= bd) continue
            var seen = false
            for (k in 0 until min(pSeenN[i], SEEN)) if (pSeen[i * SEEN + k] == foeId[j]) { seen = true; break }
            if (!seen) { bd = d; best = j }
        }
        return best
    }

    private fun push(i: Int, w: Int, dmg: Float, x: Float, y: Float, knock: Float, sure: Boolean = false) {
        val dx = foeX[i] - x; val dy = foeY[i] - y; val d = sqrt(dx * dx + dy * dy) + .01f
        hurt(i, w, dmg, dx / d, dy / d, knock, sure)
    }

    private fun sweepAt(dir: Float, evo: Boolean, size: Float, dmg: Float) {
        val spr = if (evo) Spr.S_REAPER else Spr.S_SCYTHE
        val hw = spr.w / 2f * size; val hh = spr.h / 2f * size; val ox = dir * hw * .85f
        val n = collect(px + ox, py, hw); var hits = 0
        for (q in 0 until n) { val i = found[q]; if (abs(foeY[i] - py) < hh + radius(i)) { push(i, SCYTHE, dmg, px, py, 150f); hits++ } }
        if (evo) hp = min(maxHp, hp + min(hits, 6) * .5f)
        if (add(K_SLASH, SCYTHE, spr, px + ox, py, ox, 0f, size, 0f, .2f, 0)) pFlip[pn - 1] = dir < 0
    }

    private fun strike(i: Int, size: Float, dmg: Float, sure: Boolean) {
        val x = foeX[i]; val y = foeY[i]
        val n = collect(x, y, 8f * size)
        for (q in 0 until n) push(found[q], STORM, dmg, x, y, 40f, sure)
        if (add(K_FX, STORM, Spr.S_LIGHTNING, x, y - 48f * size, 0f, 0f, size, 0f, .22f, 0)) pFlip[pn - 1] = rnd() < .5f
    }

    private fun shoot(kind: Int, w: Int, spr: Spr, a: Float, v: Float, scale: Float, dmg: Float, life: Float, pierce: Int) {
        if (add(kind, w, spr, px, py, cos(a) * v, sin(a) * v, scale, dmg, life, pierce)) pRot[pn - 1] = a
    }

    private fun enemyShot(x: Float, y: Float, dx: Float, dy: Float, v: Float, dmg: Float) {
        if (add(K_ENEMY, -1, Spr.S_ENEMY, x, y, dx * v, dy * v, 1f, dmg, 4f, 0)) enemyShots++
    }

    private fun add(kind: Int, w: Int, spr: Spr, x: Float, y: Float, vx: Float, vy: Float, scale: Float, dmg: Float, life: Float, pierce: Int): Boolean {
        if (pn >= MAX_P) return false
        val i = pn++
        pKind[i] = kind; pW[i] = w; pSpr[i] = spr; pX[i] = x; pY[i] = y; pVx[i] = vx; pVy[i] = vy; pScale[i] = scale
        pDmg[i] = dmg; pLife[i] = life; pPierce[i] = pierce; pRot[i] = 0f; pAge[i] = 0f; pTick[i] = 0f; pFlip[i] = false; pSeenN[i] = 0
        return true
    }

    private fun removeShot(i: Int) {
        if (pKind[i] == K_ENEMY) enemyShots--
        val l = --pn; if (i == l) return
        pKind[i] = pKind[l]; pW[i] = pW[l]; pSpr[i] = pSpr[l]; pX[i] = pX[l]; pY[i] = pY[l]; pVx[i] = pVx[l]; pVy[i] = pVy[l]
        pScale[i] = pScale[l]; pDmg[i] = pDmg[l]; pLife[i] = pLife[l]; pPierce[i] = pPierce[l]; pRot[i] = pRot[l]
        pAge[i] = pAge[l]; pTick[i] = pTick[l]; pFlip[i] = pFlip[l]; pSeenN[i] = pSeenN[l]
        System.arraycopy(pSeen, l * SEEN, pSeen, i * SEEN, SEEN)
    }

    private fun moveShots(dt: Float) {
        for (i in pn - 1 downTo 0) {
            pAge[i] += dt
            var dead = pAge[i] >= pLife[i]
            when (pKind[i]) {
                K_LINE -> { pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt; if (strikeWith(i)) dead = true }
                K_MOON -> {
                    pRot[i] += 12f * dt
                    if (pPierce[i] == ENDLESS) {       // outbound: brake, then turn round
                        val k = max(0f, 1f - 2.6f * dt); pVx[i] *= k; pVy[i] *= k
                        if (pAge[i] > .75f) { pPierce[i]++; pSeenN[i] = 0; pTick[i] = 60f }
                    } else {
                        pTick[i] += 420f * dt
                        val dx = px - pX[i]; val dy = py - pY[i]; val d = sqrt(dx * dx + dy * dy) + .01f
                        pVx[i] = dx / d * pTick[i]; pVy[i] = dy / d * pTick[i]
                        if (d < 10f) dead = true
                    }
                    pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt
                    if (pSpr[i] == Spr.S_ECLIPSE && (pAge[i] * 4f).toInt() != ((pAge[i] - dt) * 4f).toInt()) pSeenN[i] = 0
                    strikeWith(i)
                }
                K_SOUL -> {
                    val j = if (pAge[i] > .2f) prey(i, 110f) else -1
                    if (j >= 0) {                      // turn towards the prey, keeping the speed
                        val v = sqrt(pVx[i] * pVx[i] + pVy[i] * pVy[i]); val dx = foeX[j] - pX[i]; val dy = foeY[j] - pY[i]
                        val d = sqrt(dx * dx + dy * dy) + .01f; val k = min(1f, 9f * dt)
                        val nx = pVx[i] / v * (1 - k) + dx / d * k; val ny = pVy[i] / v * (1 - k) + dy / d * k; val l = sqrt(nx * nx + ny * ny) + .01f
                        pVx[i] = nx / l * v; pVy[i] = ny / l * v
                    }
                    pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt; pFlip[i] = pVx[i] < 0f; pRot[i] = 0f
                    if (strikeWith(i)) dead = true
                }
                K_METEOR -> if (dead) {                // burst, in place
                    val n = collect(pX[i], pY[i], 24f * pScale[i])
                    for (q in 0 until n) push(found[q], STAR, pDmg[i], pX[i], pY[i], 90f)
                    dead = false; pKind[i] = K_FX; pSpr[i] = Spr.S_BLAST; pAge[i] = 0f; pLife[i] = .25f
                    if (hitSfx <= 0f) { hitSfx = .07f; events.sfx(Sfx.HIT) }
                }
                K_TOTEM -> {
                    pTick[i] -= dt
                    if (pTick[i] <= 0f) {
                        val j = prey(i, 115f)
                        if (j < 0) pTick[i] = .1f else {
                            pTick[i] = .6f / pace
                            val a = atan2(foeY[j] - pY[i], foeX[j] - pX[i])
                            if (add(K_LINE, TOTEM, Spr.S_BONE, pX[i], pY[i] - 4f, cos(a) * 190f * velocity, sin(a) * 190f * velocity, pScale[i], pDmg[i], 1f, pPierce[i])) pRot[pn - 1] = a
                        }
                    }
                }
                K_NOVA -> { pX[i] = px; pY[i] = py }
                K_SLASH -> { pX[i] = px + pVx[i]; pY[i] = py }
                K_FLASK -> {
                    pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt; pRot[i] += 10f * dt
                    if (dead) {                        // shatter into a pool, in place
                        dead = false; val evo = evolved[FLASK]
                        pKind[i] = K_POOL; pSpr[i] = if (evo) Spr.S_PLAGUE else Spr.S_PUDDLE; pRot[i] = 0f
                        pAge[i] = 0f; pLife[i] = if (evo) 5f else 3.2f; pTick[i] = 0f
                    }
                }
                K_POOL -> {
                    if (pSpr[i] == Spr.S_PLAGUE) {
                        pScale[i] += .16f * dt * area
                        val a = pVx[i] + pAge[i] * .8f      // leftover throw speed: a different heading per pool
                        pX[i] += cos(a) * 22f * dt; pY[i] += sin(a) * 22f * dt
                    }
                    pTick[i] -= dt
                    if (pTick[i] <= 0f) {
                        pTick[i] = .4f / pace
                        val n = collect(pX[i], pY[i], 24f * pScale[i])
                        for (q in 0 until n) push(found[q], FLASK, pDmg[i], pX[i], pY[i], 0f)
                    }
                }
                K_ENEMY -> {
                    pX[i] += pVx[i] * dt; pY[i] += pVy[i] * dt
                    val dx = pX[i] - px; val dy = pY[i] - py
                    if (dx * dx + dy * dy < 81f) { hurtPlayer(pDmg[i]); dead = true }
                }
            }
            if (dead) removeShot(i)
        }
    }

    /** Hits each foe the shot touches once. True when it has no pierce left. */
    private fun strikeWith(i: Int): Boolean {
        val n = collect(pX[i], pY[i], pSpr[i].w * .5f * pScale[i]); if (n == 0) return false
        val v = sqrt(pVx[i] * pVx[i] + pVy[i] * pVy[i]) + .01f
        val nx = pVx[i] / v; val ny = pVy[i] / v; val o = i * SEEN
        for (q in 0 until n) {
            val j = found[q]; val id = foeId[j]
            var seen = false
            for (k in 0 until min(pSeenN[i], SEEN)) if (pSeen[o + k] == id) { seen = true; break }
            if (seen) continue
            pSeen[o + pSeenN[i] % SEEN] = id; pSeenN[i]++
            hurt(j, pW[i], pDmg[i], nx, ny, 70f, false)
            if (pPierce[i] < ENDLESS && --pPierce[i] < 0) return true
        }
        return false
    }

    /** Rebuilds the public draw list: pools and auras first so they sit under everything else, foe shots last. */
    private fun emit() {
        shotCount = 0
        for (i in 0 until pn) if (pKind[i] == K_POOL) emitShot(i)
        if (weaponLevel[HALO] > 0) {
            val e = evolved[HALO]
            draw(if (e) Spr.S_SUN else Spr.S_HALO, px, py, clock * .4f % TAU, sizeOf(HALO, if (e) 6 else weaponLevel[HALO] - 1), .85f, false)
        }
        for (i in 0 until pn) if (pKind[i] != K_POOL && pKind[i] != K_ENEMY) emitShot(i)
        if (weaponLevel[RAVENS] > 0 && ravensOut) {
            val e = evolved[RAVENS]; val k = if (e) 6 else weaponLevel[RAVENS] - 1; val n = countOf(RAVENS, k)
            for (b in 0 until n) {
                val a = orbit + TAU * b / n
                draw(if (e) Spr.S_PHOENIX else Spr.S_RAVEN, px + cos(a) * ORBIT * area, py + sin(a) * ORBIT * area, 0f, sizeOf(RAVENS, k), 1f, sin(a) > 0)
            }
        }
        for (i in 0 until pn) if (pKind[i] == K_ENEMY) emitShot(i)
    }

    private fun emitShot(i: Int) {
        val left = pLife[i] - pAge[i]
        val alpha = when (pKind[i]) { K_POOL -> min(.8f, left * 1.6f); K_SLASH, K_FX, K_NOVA -> min(1f, left / pLife[i] * 1.6f); K_TOTEM -> min(1f, left * 2f); else -> 1f }
        val lob = if (pKind[i] == K_FLASK) sin(pAge[i] / pLife[i] * TAU / 2) * 24f else 0f
        if (pKind[i] == K_METEOR) {                    // waits off screen, then falls for .6s
            if (left < .6f) draw(pSpr[i], pX[i] + left * 130f, pY[i] - left * 260f, 0f, pScale[i], 1f, false)
            return
        }
        val scale = when (pKind[i]) { K_FLASK -> 1f; K_NOVA -> pScale[i] * (1f - .7f * left / pLife[i]); else -> pScale[i] }
        draw(pSpr[i], pX[i], pY[i] - lob, pRot[i], scale, alpha.coerceIn(0f, 1f), pFlip[i])
    }

    private fun draw(s: Spr, x: Float, y: Float, rot: Float, scale: Float, alpha: Float, flip: Boolean) {
        if (shotCount >= MAX_SHOTS) return
        val i = shotCount++
        shotSpr[i] = s; shotX[i] = x; shotY[i] = y; shotRot[i] = rot; shotScale[i] = scale; shotAlpha[i] = alpha; shotFlip[i] = flip
    }

    // ------------------------------------------------------------------ drops
    private fun isGem(i: Int) = dropSpr[i] == Spr.GEM_BLUE || dropSpr[i] == Spr.GEM_GREEN || dropSpr[i] == Spr.GEM_RED
    private fun gemSpr(v: Int) = if (v >= 12) Spr.GEM_RED else if (v >= 4) Spr.GEM_GREEN else Spr.GEM_BLUE

    private fun drop(s: Spr, x: Float, y: Float, v: Int) {
        val gem = s == Spr.GEM_BLUE
        if (gem && dropCount >= GEMS_MERGE) {
            // merge into the closest of a few random gems
            var best = -1; var bd = Float.MAX_VALUE
            for (k in 0 until 16) {
                val i = rnd(dropCount); if (!isGem(i)) continue
                val dx = dropX[i] - x; val dy = dropY[i] - y; val d = dx * dx + dy * dy
                if (d < bd) { bd = d; best = i }
            }
            if (best >= 0) { dropVal[best] += v; dropSpr[best] = gemSpr(dropVal[best]); return }
        }
        var i = dropCount
        if (i >= MAX_DROPS) {
            if (s != Spr.CHEST) { if (gem) xp += v * xpMul; return }
            i = 0; while (i < MAX_DROPS && dropSpr[i] == Spr.CHEST) i++
            if (i == MAX_DROPS) return
            if (isGem(i)) xp += dropVal[i] * xpMul
        } else dropCount++
        dropSpr[i] = if (gem) gemSpr(v) else s; dropX[i] = x; dropY[i] = y; dropVal[i] = v; dropV[i] = 0f
    }

    private fun moveDrops(dt: Float) {
        val p2 = pickup * pickup
        var i = dropCount - 1
        while (i >= 0) {
            val dx = px - dropX[i]; val dy = py - dropY[i]; val d2 = dx * dx + dy * dy; val s = dropSpr[i]
            if (dropV[i] == 0f && d2 < p2 && s != Spr.CHEST && !(s == Spr.MEAT && hp >= maxHp)) dropV[i] = 50f
            if (dropV[i] > 0f) {
                dropV[i] += 520f * dt
                val d = sqrt(d2) + .01f; val m = min(d, dropV[i] * dt)
                dropX[i] += dx / d * m; dropY[i] += dy / d * m
            }
            if (d2 < (if (s == Spr.CHEST) 256f else 81f)) take(i)
            i--
        }
    }

    private fun take(i: Int) {
        val s = dropSpr[i]; val v = dropVal[i]
        val l = --dropCount
        dropSpr[i] = dropSpr[l]; dropX[i] = dropX[l]; dropY[i] = dropY[l]; dropVal[i] = dropVal[l]; dropV[i] = dropV[l]
        when (s) {
            Spr.COIN -> { addGold(v.toFloat()); events.sfx(Sfx.COIN) }
            Spr.MEAT -> { hp = min(maxHp, hp + maxHp * .25f); events.sfx(Sfx.HEAL) }
            Spr.MAGNET -> { magnet(); events.sfx(Sfx.LEVEL) }
            Spr.BOMB -> bomb()
            Spr.CHEST -> pendingChests++
            else -> { xp += v * xpMul; if (gemSfx <= 0f) { gemSfx = .05f; events.sfx(Sfx.GEM) } }
        }
    }

    /** Every gem and coin flies to the player. */
    private fun magnet() { for (k in 0 until dropCount) if (dropV[k] == 0f && (isGem(k) || dropSpr[k] == Spr.COIN)) dropV[k] = 120f }

    /** Clears the screen of normal foes. They are buried by the next sweep(). */
    private fun bomb() {
        for (i in 0 until foeCount) if (onScreen(i)) hurt(i, -1, if (foeType[i].boss || foeElite[i]) 250f else foeHp[i] + 1f, 0f, 0f, 0f, false)
        events.sfx(Sfx.BOMB); events.shake(.8f)
    }

    private fun addGold(v: Float) { goldPart += v * goldMul; val g = goldPart.toInt(); gold += g; goldPart -= g }

    // ------------------------------------------------------------------ level-ups and chests (rare, may allocate)
    private fun ownedWeapons(): Int { var n = 0; for (l in weaponLevel) if (l > 0) n++; return n }
    private fun ownedPassives(): Int { var n = 0; for (l in passiveLevel) if (l > 0) n++; return n }

    private fun card(w: Weapon): Choice {
        val n = weaponLevel[w.ordinal] + 1
        return Choice(w, null, n, w.title, if (n == 1) w.desc else STATS[w.ordinal].describe(n), w.icon, "Evolve with ${w.partner.title}")
    }

    private fun card(p: Passive): Choice {
        val w = Weapon.entries.firstOrNull { it.partner == p && weaponLevel[it.ordinal] > 0 && !evolved[it.ordinal] }
        return Choice(null, p, passiveLevel[p.ordinal] + 1, p.title, p.desc, p.icon, w?.let { "Evolves ${it.title}" })
    }

    /** Tops [choices] up to three distinct cards. */
    private fun fill() {
        while (choices.size < 3) {
            val pool = ArrayList<Choice>(); val weight = ArrayList<Float>()
            for (w in Weapon.entries) {
                val l = weaponLevel[w.ordinal]
                if (bannedW[w.ordinal] || l >= WEAPON_MAX || (l == 0 && ownedWeapons() >= SLOTS) || choices.any { it.weapon == w }) continue
                pool += card(w); weight += if (l > 0) 1.7f else 1f
            }
            for (p in Passive.entries) {
                val l = passiveLevel[p.ordinal]
                if (bannedP[p.ordinal] || l >= PASSIVE_MAX || (l == 0 && ownedPassives() >= SLOTS) || choices.any { it.passive == p }) continue
                val c = card(p); pool += c; weight += if (l > 0) 1.2f else if (c.hint != null) 1.5f else .8f
            }
            if (pool.isEmpty()) {
                val icon = FALLBACKS.first { f -> choices.none { it.weapon == null && it.passive == null && it.icon == f } }
                choices += when (icon) {
                    Spr.COIN -> goldCard(25)
                    Spr.MEAT -> Choice(null, null, 0, "Hearty Meal", "Restore 40% health", icon, null)
                    else -> Choice(null, null, 0, "Black Powder", "Destroy every foe in sight", icon, null)
                }
                continue
            }
            var r = rnd() * weight.sum(); var i = 0
            while (i < pool.size - 1 && r >= weight[i]) { r -= weight[i]; i++ }
            choices += pool[i]
        }
    }

    private fun goldCard(n: Int) = Choice(null, null, 0, "Coin Pouch", "+${(n * goldMul).toInt()} gold", Spr.COIN, null)

    private fun apply(c: Choice) {
        if (c.weapon != null) weaponLevel[c.weapon.ordinal]++
        else if (c.passive != null) passiveLevel[c.passive.ordinal]++
        else when (c.icon) { Spr.COIN -> addGold(25f); Spr.MEAT -> hp = min(maxHp, hp + maxHp * .4f); else -> { bomb(); sweep() } }
        recalc()
    }

    /** LEVEL_UP -> PLAYING (or LEVEL_UP again if more are queued) */
    fun choose(i: Int) {
        if (phase != Phase.LEVEL_UP || i !in choices.indices) return
        apply(choices[i]); choices.clear(); settle(); emit()
    }

    fun reroll() {
        if (phase != Phase.LEVEL_UP || rerolls <= 0) return
        rerolls--; choices.clear(); fill()
    }

    /** removes choices[i] from this run and refills the card */
    fun banish(i: Int) {
        if (phase != Phase.LEVEL_UP || banishes <= 0 || i !in choices.indices) return
        val c = choices[i]
        if (c.weapon != null) bannedW[c.weapon.ordinal] = true else if (c.passive != null) bannedP[c.passive.ordinal] = true else return
        banishes--; choices.removeAt(i); fill()
        choices.add(i, choices.removeAt(2))
    }

    private fun openChest() {
        chestLoot.clear()
        val evo = Weapon.entries.filter { weaponLevel[it.ordinal] == WEAPON_MAX && !evolved[it.ordinal] && lv(it.partner) > 0 }
        if (evo.isNotEmpty()) {
            val w = evo[rnd(evo.size)]
            evolved[w.ordinal] = true; evolutions++; wT[w.ordinal] = 0f
            chestLoot += Choice(w, null, WEAPON_MAX + 1, w.evoTitle, w.evoDesc, w.icon, null)
            events.sfx(Sfx.EVOLVE)
        } else {
            val lucky = rnd() < .12f + .04f * lv(Passive.LUCK)
            for (k in 0 until if (lucky) 3 else 1) {
                val pool = Weapon.entries.filter { weaponLevel[it.ordinal] in 1 until WEAPON_MAX }.map { card(it) } +
                    Passive.entries.filter { passiveLevel[it.ordinal] in 1 until PASSIVE_MAX }.map { card(it) }
                if (pool.isEmpty()) break
                val c = pool[rnd(pool.size)]; apply(c); chestLoot += c
            }
            events.sfx(Sfx.CHEST)
        }
        chestLoot += goldCard(12); addGold(12f)
        phase = Phase.CHEST
    }

    fun closeChest() { if (phase == Phase.CHEST) { settle(); emit() } }

    /** The boss with the lowest index, for the health bar, or -1. */
    fun bossIndex(): Int { for (i in 0 until foeCount) if (foeType[i].boss) return i; return -1 }

    /** Test hooks. */
    internal fun spawnForTest(t: Foe, x: Float, y: Float) = spawn(t, x, y, false)
    internal fun dropForTest(s: Spr, x: Float, y: Float, v: Int) = drop(s, x, y, v)
    internal fun jumpTo(t: Float) { clock = t; time = min(t, RUN_SECONDS); while (eventIdx < EVENTS.size && EVENTS[eventIdx].t < t) eventIdx++ }
}

private val FOE = Foe.entries.toTypedArray()
private val FALLBACKS = arrayOf(Spr.COIN, Spr.MEAT, Spr.BOMB)
private const val TAU = 6.2831855f
private const val GRID = 32
private const val CELL = 24f
private const val MAX_P = 360          // leaves room in the draw list for the halo and birds
private const val SEEN = 12
private const val ORBIT = 44f
private const val GEMS_MERGE = 400
private const val K_LINE = 0; private const val K_MOON = 1; private const val K_SLASH = 2; private const val K_FX = 3
private const val K_FLASK = 4; private const val K_POOL = 5; private const val K_ENEMY = 6
private const val K_SOUL = 7; private const val K_METEOR = 8; private const val K_TOTEM = 9; private const val K_NOVA = 10
private const val BOLT = 0; private const val SCYTHE = 1; private const val HALO = 2; private const val RAVENS = 3
private const val THORNS = 4; private const val STORM = 5; private const val FLASK = 6; private const val MOON = 7
private const val FROST = 8; private const val SOULS = 9; private const val STAR = 10; private const val TOTEM = 11

// balance knobs, tuned with BotTest
private const val HP_LINEAR = .25f
private const val HP_SQUARE = .08f
private const val DMG_BASE = .36f
private const val DMG_RAMP = .175f
private const val XP_LINEAR = 2f
private const val XP_SQUARE = 2f
private const val COIN_CHANCE = .12f
private const val RUSH = 1.6f
