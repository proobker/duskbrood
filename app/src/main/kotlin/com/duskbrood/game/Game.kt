package com.duskbrood.game

import android.content.res.AssetManager
import android.view.HapticFeedbackConstants
import com.duskbrood.sim.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val BG = 0xFF0E0B1A.toInt()
private const val PANEL = 0xF01A1530.toInt()
private const val EDGE = 0xFF4A3F73.toInt()
private const val EMBER = 0xFFFF9A3C.toInt()
private const val BONE = 0xFFF2E6CF.toInt()
private const val DIM = 0xFFA79FC4.toInt()
private const val GOLD = 0xFFFFD75E.toInt()
private const val BLOOD = 0xFFE0384A.toInt()
private const val CYAN = 0xFF6FE3F0.toInt()
private const val GREEN = 0xFF7FE08A.toInt()
private const val STEP = 1f / 60f

private enum class Screen { MENU, HEROES, STAGES, UPGRADES, GOALS, SETTINGS, PLAY, RESULT }

private fun clock(s: Int) = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
private fun fade(color: Int, a: Float) = (color and 0xFFFFFF) or (((color ushr 24) * a.coerceIn(0f, 1f)).toInt() shl 24)

/** Screens, input and drawing. Everything here runs on the GL thread. Units: one art pixel. */
class Game(
    private val assets: AssetManager, private val save: Save, private val audio: Audio,
    private val haptic: (Int) -> Unit, private val exit: () -> Unit, private val openPolicy: () -> Unit,
    private val calm: Boolean, // animations are off in the system settings
) : WorldEvents {
    private var g: Gfx? = null
    private val fx = Fx()
    var insetTop = 0f

    private var scale = 5f
    private var w = 216f
    private var h = 480f
    private var top = 0f

    private var screen = Screen.MENU
    private var world: World? = null
    private var paused = false
    private var t = 0f               // seconds since launch
    private var opened = 0f          // when the current screen or overlay appeared
    private var entered = 0f         // when the current screen appeared, overlays excluded
    private var shownGold = 0f       // counts towards the real amount
    private var boughtAt = -9f       // last purchase, for the flash
    private var bought: Any? = null
    private val knobs = FloatArray(4) // switch positions in Settings, 0 off to 1 on
    private var frameDt = 0f
    private var lastNano = 0L
    private var acc = 0f
    private var lastPhase = Phase.PLAYING
    private var endTimer = 0f
    private var banishing = false
    private var viewing = save.hero  // the hero shown on the Heroes screen
    private var bannerText = ""
    private var bannerUntil = 0f
    private var hurtFlash = 0f
    private var shake = 0f
    private var newGoals: List<Goal> = emptyList()
    private var newBest = false

    // one finger drives everything
    private var finger = -1
    private var downX = 0f; private var downY = 0f; private var downAt = 0f
    private var curX = 0f; private var curY = 0f
    private var dragged = false
    private var tapX = -1f; private var tapY = -1f
    private var stickX = 0f; private var stickY = 0f

    init {
        save.claimStash(); shownGold = save.gold.toFloat()
        audio.music(R.raw.music_menu)
    }

    // ---- lifecycle

    fun surfaceCreated() { g = Gfx(assets); lastNano = 0 }

    fun resize(pw: Int, ph: Int) {
        g!!.resize(pw, ph)
        scale = max(1f, floor(min(pw / 200f, ph / 360f)))
        w = pw / scale; h = ph / scale
    }

    fun background() {
        val wo = world
        if (screen == Screen.PLAY && wo != null && endTimer == 0f) {
            save.stash(wo.gold)
            if (!paused) { paused = true; opened = t }
        }
        finger = -1; lastNano = 0
    }

    fun back() {
        when {
            screen == Screen.PLAY -> if (endTimer == 0f) { paused = !paused; opened = t; finger = -1 }
            screen == Screen.MENU -> exit()
            else -> go(Screen.MENU)
        }
    }

    fun touch(kind: Int, id: Int, x: Float, y: Float) {
        val ux = x / scale; val uy = y / scale
        when (kind) {
            0 -> if (onSkill(ux, uy)) world!!.useSkill() else if (finger == -1) {
                finger = id; downX = ux; downY = uy; curX = ux; curY = uy; stickX = ux; stickY = uy; downAt = t; dragged = false
            }
            1 -> if (id == finger) {
                curX = ux; curY = uy
                if (hypot(ux - downX, uy - downY) > 8f) dragged = true
                val d = hypot(ux - stickX, uy - stickY)
                if (d > 26f) { stickX = ux - (ux - stickX) / d * 26f; stickY = uy - (uy - stickY) / d * 26f }
            }
            2 -> if (id == finger) {
                // Ignore touches that began before the overlay did, so steering never picks a card
                if (!dragged && downAt > opened + .2f) { tapX = ux; tapY = uy }
                finger = -1
            }
            else -> finger = -1
        }
    }

    private val skillX get() = w - 26
    private val skillY get() = h - 66

    /** Any finger may press the skill, also while another one steers. */
    private fun onSkill(x: Float, y: Float) = screen == Screen.PLAY && !paused && world?.phase == Phase.PLAYING && hypot(x - skillX, y - skillY) < 24f

    private fun go(s: Screen) {
        viewing = save.hero
        if (screen == Screen.PLAY || (screen == Screen.RESULT && s != Screen.RESULT)) audio.music(R.raw.music_menu)
        fx.clear(); entered = t; boughtAt = -9f
        screen = s; opened = t; world = if (s == Screen.RESULT) world else null
    }

    private fun startRun() {
        world = World(save.hero, save.stage, save.perks(), System.nanoTime(), this)
        fx.clear()
        screen = Screen.PLAY; opened = t; entered = t; paused = false; acc = 0f; lastPhase = Phase.PLAYING; endTimer = 0f
        banishing = false; bannerUntil = 0f; hurtFlash = 0f; shake = 0f; finger = -1
        audio.music(R.raw.music_run)
    }

    private fun endRun() {
        val wo = world!!
        newBest = wo.time.toInt() > save.stageBest(wo.stage)
        newGoals = save.finish(wo)
        go(Screen.RESULT)
        if (newBest || wo.phase == Phase.WON) pop(w / 2, top + 40, 60, GOLD)
    }

    // ---- WorldEvents

    override fun sfx(s: Sfx) {
        audio.play(s)
        if (s == Sfx.LEVEL || s == Sfx.CHEST || s == Sfx.EVOLVE) buzz(HapticFeedbackConstants.LONG_PRESS)
    }
    override fun damage(x: Float, y: Float, amount: Int, crit: Boolean) = fx.number(x, y, amount, crit)
    override fun died(x: Float, y: Float, type: Foe) = fx.burst(x, y, if (type.boss) 60 else 5, when (type) {
        Foe.GHOUL, Foe.SPIDER -> GREEN; Foe.SKELETON, Foe.STAG -> BONE; Foe.WISP, Foe.SHADE -> CYAN; Foe.BAT, Foe.WIDOW -> BLOOD; else -> EMBER
    })
    override fun shake(amount: Float) { if (save.shake) shake = max(shake, amount) }
    override fun banner(text: String) { bannerText = text; bannerUntil = t + 2.5f }
    override fun hurt() { hurtFlash = 1f; buzz(HapticFeedbackConstants.VIRTUAL_KEY) }
    private fun buzz(k: Int) { if (save.haptics) haptic(k) }

    // ---- frame

    fun frame() {
        val g = g ?: return
        val now = System.nanoTime()
        val dt = if (lastNano == 0L) STEP else min((now - lastNano) / 1e9f, .1f)
        lastNano = now
        t += dt; frameDt = dt
        val owed = save.gold - shownGold
        if (screen != Screen.RESULT) shownGold = if (calm || abs(owed) < 1f) save.gold.toFloat() else shownGold + owed * min(1f, dt * 7)
        top = insetTop / scale + 4f
        g.begin(BG)
        when (screen) {
            Screen.PLAY -> play(g, dt)
            Screen.MENU -> menu(g)
            Screen.HEROES -> heroes(g)
            Screen.STAGES -> stages(g)
            Screen.UPGRADES -> upgrades(g)
            Screen.GOALS -> goals(g)
            Screen.SETTINGS -> { backdrop(g); header(g, "Settings", Spr.I_GEAR); val y = toggles(g, top + 60f); if (button(g, "Privacy policy", left, y, col, icon = Spr.I_SCROLL)) openPolicy(); backButton(g) }
            Screen.RESULT -> result(g)
        }
        shift(g, 0f)
        if (screen != Screen.PLAY) { fx.update(dt); fx.draw(g) }
        val veil = 1f - since(entered, .2f)
        if (veil > 0f) g.rect(0f, 0f, w, h, fade(BG, veil))
        g.flush()
        tapX = -1f; tapY = -1f
    }

    private fun play(g: Gfx, dt: Float) {
        val wo = world!!
        val running = !paused && wo.phase == Phase.PLAYING
        if (running) {
            steer(wo)
            acc += dt
            while (acc >= STEP && wo.phase == Phase.PLAYING) { wo.update(STEP); acc -= STEP }
        }
        if (!paused) { fx.update(dt); hurtFlash = max(0f, hurtFlash - dt * 3); shake = max(0f, shake - dt * 2.5f) }
        if (wo.phase != lastPhase) {
            lastPhase = wo.phase; opened = t; banishing = false; acc = 0f
            if (wo.phase != Phase.PLAYING) finger = -1
            if (wo.phase == Phase.DEAD || wo.phase == Phase.WON) endTimer = t + if (wo.phase == Phase.WON) 2.6f else 1.6f
        }
        drawWorld(g, wo)
        g.camera(0f, 0f, scale)
        hud(g, wo)
        when {
            paused -> pauseMenu(g, wo)
            wo.phase == Phase.LEVEL_UP -> levelUp(g, wo)
            wo.phase == Phase.CHEST -> chest(g, wo)
            endTimer > 0f -> {
                val won = wo.phase == Phase.WON
                g.rect(0f, 0f, w, h, fade(if (won) 0xFFFFC070.toInt() else 0xFF000000.toInt(), (1f - (endTimer - t) / 2f) * .75f))
                g.text(if (won) "Dawn breaks!" else "You fell", w / 2, h * .4f, if (won) BONE else BLOOD, 3f, .5f)
                if (t > endTimer) endRun()
            }
        }
    }

    private fun steer(wo: World) {
        wo.moveX = 0f; wo.moveY = 0f
        if (finger == -1) return
        val dx = curX - stickX; val dy = curY - stickY
        val d = hypot(dx, dy)
        if (d < 2.5f) return
        val m = min(1f, d / 14f) / d
        wo.moveX = dx * m; wo.moveY = dy * m
    }

    // ---- world drawing

    private val order = IntArray(World.MAX_FOES)
    private var ordered = 0

    /** Keeps foes sorted by y for overlap. Nearly sorted between frames, so insertion sort is cheap. */
    private fun sortFoes(wo: World) {
        var k = 0
        for (i in 0 until ordered) if (order[i] < wo.foeCount) order[k++] = order[i]
        for (i in ordered until wo.foeCount) order[k++] = i
        ordered = k
        for (i in 1 until ordered) {
            val v = order[i]; val y = wo.foeY[v]
            var j = i - 1
            while (j >= 0 && wo.foeY[order[j]] > y) { order[j + 1] = order[j]; j-- }
            order[j + 1] = v
        }
    }

    private fun ground(s: Spr) = s == Spr.S_HALO || s == Spr.S_SUN || s == Spr.S_PUDDLE || s == Spr.S_PLAGUE || s == Spr.S_NOVA

    private fun shots(g: Gfx, wo: World, ground: Boolean) {
        val f = (t * 10).toInt()
        for (i in 0 until wo.shotCount) {
            val s = wo.shotSpr[i]
            if (ground(s) != ground) continue
            val k = wo.shotScale[i]
            g.spr(s, wo.shotX[i], wo.shotY[i], if (wo.shotFlip[i]) -k else k, k, f, wo.shotRot[i], fade(-1, wo.shotAlpha[i] * if (ground) .55f else 1f))
        }
    }

    private fun drawWorld(g: Gfx, wo: World) {
        val sx = if (shake > 0) sin(t * 71f) * shake * 5f else 0f
        val sy = if (shake > 0) sin(t * 93f) * shake * 5f else 0f
        // Snap to whole screen pixels so tiles never show seams
        val cx = floor((wo.px - w / 2 + sx) * scale) / scale
        val cy = floor((wo.py - h / 2 + sy) * scale) / scale
        g.camera(cx, cy, scale)

        val tile = wo.stage.tile
        for (ty in floor(cy / 32).toInt()..floor((cy + h) / 32).toInt()) for (tx in floor(cx / 32).toInt()..floor((cx + w) / 32).toInt()) {
            var r = tx * 374761393 + ty * 668265263
            r = (r xor (r ushr 13)) * 1274126177
            r = (r xor (r ushr 16)) and 15
            g.spr(tile, tx * 32f + 16, ty * 32f + 16, frame = if (r < 12) 0 else r - 12)
        }
        g.spr(Spr.GLOW, wo.px, wo.py, 3.4f, color = 0x38FFB060)

        shots(g, wo, true)
        for (i in 0 until wo.dropCount) {
            val s = wo.dropSpr[i]; val x = wo.dropX[i]; val y = wo.dropY[i]
            if (x < cx - 12 || x > cx + w + 12 || y < cy - 12 || y > cy + h + 12) continue
            if (s == Spr.CHEST) g.spr(Spr.GLOW, x, y, .8f + sin(t * 4) * .1f, color = 0x90FFD75E.toInt())
            g.spr(s, x, y + sin(t * 4 + x) * 1.2f, frame = if (s == Spr.COIN) (t * 8).toInt() + i else 0)
        }
        sortFoes(wo)
        for (k in 0 until ordered) {
            val i = order[k]
            val x = wo.foeX[i]; val y = wo.foeY[i]
            if (x < cx - 40 || x > cx + w + 40 || y < cy - 40 || y > cy + h + 40) continue
            val s = wo.foeType[i].spr
            val z = if (wo.foeElite[i]) 1.4f else 1f
            g.spr(Spr.SHADOW, x, y + s.h * z / 2, s.w * z / 16f)
            g.spr(s, x, y, if (wo.px < x) -z else z, z, (t * 5 + i * .37f).toInt(), 0f,
                if (wo.foeFreeze[i] > 0) 0xFF70B8FF.toInt() else if (wo.foeElite[i]) 0xFFFFD890.toInt() else -1, if (wo.foeFlash[i] > 0) .55f else 0f)
        }
        if (wo.phase != Phase.DEAD) {
            val s = wo.hero.spr
            g.spr(Spr.SHADOW, wo.px, wo.py + s.h / 2)
            val blink = wo.invuln > 0 && (t * 20).toInt() % 2 == 0
            g.spr(s, wo.px, wo.py, if (wo.faceX < 0) -1f else 1f, 1f, if (wo.moving) (t * 9).toInt() else 0, flash = if (blink) .7f else 0f)
        }
        shots(g, wo, false)
        fx.draw(g)
        if (wo.hp < wo.maxHp && wo.phase != Phase.DEAD) bar(g, wo.px - 10, wo.py + 13, 20f, 3f, wo.hp / wo.maxHp, BLOOD)
    }

    private fun bar(g: Gfx, x: Float, y: Float, bw: Float, bh: Float, v: Float, color: Int) {
        g.rect(x - 1, y - 1, bw + 2, bh + 2, 0xE00A0814.toInt())
        g.rect(x, y, bw * v.coerceIn(0f, 1f), bh, color)
    }

    private fun hud(g: Gfx, wo: World) {
        if (hurtFlash > 0) g.rect(0f, 0f, w, h, fade(0x60E02030, hurtFlash))
        g.rect(0f, 0f, w, top + 20, 0x90080610.toInt()); g.rect(0f, top + 20, w, 14f, 0x60080610)
        bar(g, 4f, top, w - 8, 5f, wo.xp / wo.xpNeed, CYAN)
        g.text("Lv ${wo.level}", 5f, top + 9, BONE)
        g.text(clock(min(wo.time, RUN_SECONDS).toInt()), w / 2, top + 9, BONE, 2f, .5f)
        g.spr(Spr.I_SKULL, w - 34, top + 14, .6f); g.text("${wo.kills}", w - 40, top + 9, BONE, align = 1f)
        g.spr(Spr.COIN, w - 34, top + 26); g.text("${wo.gold}", w - 40, top + 21, GOLD, align = 1f)
        var x = 5f
        for (i in wo.weaponLevel.indices) if (wo.weaponLevel[i] > 0) {
            g.spr(Weapon.entries[i].icon, x + 6, top + 28, .75f, color = if (wo.evolved[i]) GOLD else -1); x += 13
        }
        x = 5f
        for (i in wo.passiveLevel.indices) if (wo.passiveLevel[i] > 0) { g.spr(Passive.entries[i].icon, x + 6, top + 41, .6f); x += 13 }
        val b = wo.bossIndex()
        if (b >= 0) {
            g.rect(0f, h - 34, w, 34f, 0x90080610.toInt())
            g.text(when (wo.foeType[b]) { Foe.STAG -> "The Hollow Stag"; Foe.WIDOW -> "The Weeping Widow"; else -> "The Duskbrood" }, w / 2, h - 30, BONE, align = .5f)
            bar(g, 20f, h - 18, w - 40, 6f, wo.foeHp[b] / wo.foeMaxHp[b], BLOOD)
        }
        if (t < bannerUntil) {
            val a = min(1f, (bannerUntil - t) * 2)
            g.rect(0f, h * .24f - 5, w, 26f, fade(0xB00A0814.toInt(), a))
            val size = if (g.textWidth(bannerText, 2f) > w - 8) 1f else 2f
            g.text(bannerText, w / 2, h * .24f + (if (size == 1f) 3f else -2f), fade(EMBER, a), size, .5f)
        }
        if (save.runs == 0 && wo.time < 7f && wo.phase == Phase.PLAYING) {
            g.text("Drag anywhere to move", w / 2, h * .68f, BONE, align = .5f)
            g.text("Your attacks are automatic", w / 2, h * .68f + 13, DIM, align = .5f)
        }
        if (save.runs == 0 && wo.time in 7f..16f && wo.skillT <= 0f && wo.phase == Phase.PLAYING)
            g.text("Tap for ${wo.hero.skill}", w - 48, skillY - 4, BONE, align = 1f)
        if (paused || wo.phase != Phase.PLAYING) return
        val ready = wo.skillT <= 0f
        if (ready) g.spr(Spr.GLOW, skillX, skillY, 1f + sin(t * 4) * .06f, color = 0xA0FFB040.toInt())
        panel(g, skillX - 16, skillY - 16, 32f, 32f, edge = if (ready) GOLD else EDGE)
        g.spr(wo.hero.weapon.icon, skillX, skillY, 1.5f, color = if (ready) -1 else 0xFF5A5278.toInt())
        if (!ready) {
            g.rect(skillX - 15, skillY + 13, 30 * (1 - wo.skillT / wo.hero.skillCd), 2f, EMBER)
            g.text("${wo.skillT.toInt() + 1}", skillX, skillY - 4, BONE, align = .5f)
        }
        if (finger != -1) {
            g.spr(Spr.GLOW, stickX, stickY, .9f, color = 0x30FFFFFF)
            g.spr(Spr.GLOW, curX, curY, .4f, color = 0x70FFFFFF)
        }
        g.spr(Spr.I_PAUSE, w - 13, top + 18)
        if (tapped(w - 27, top + 6, 27f, 28f)) { paused = true; opened = t; finger = -1; audio.play(Sfx.CLICK) }
    }

    // ---- widgets

    private fun tapped(x: Float, y: Float, bw: Float, bh: Float) = tapX >= x && tapX < x + bw && tapY >= y && tapY < y + bh

    private fun panel(g: Gfx, x: Float, y: Float, bw: Float, bh: Float, fill: Int = PANEL, edge: Int = EDGE) {
        g.rect(x + 1, y, bw - 2, bh, edge); g.rect(x, y + 1, bw, bh - 2, edge)
        g.rect(x + 1, y + 1, bw - 2, bh - 2, fill or 0xFF000000.toInt())
    }

    // Motion only moves the drawing. Touch areas are at their final place from the first frame, so nothing waits for it.

    /** 0 to 1 over [len] seconds from [from], fast at first. Always 1 when animations are off. */
    private fun since(from: Float, len: Float): Float {
        if (calm) return 1f
        val r = 1f - ((t - from) / len).coerceIn(0f, 1f)
        return 1f - r * r * r
    }

    private var shiftY = 0f
    private fun shift(g: Gfx, y: Float) { shiftY = y; g.camera(0f, -y, scale) }

    /** What is drawn next rises into place, a little after the item before it. */
    private fun rise(g: Gfx, i: Int) = shift(g, (1f - since(opened + min(i, 10) * .025f, .22f)) * 16f)

    private fun pop(x: Float, y: Float, n: Int, color: Int) { if (!calm) fx.burst(x, y, n, color) }

    private fun corners(g: Gfx, x: Float, y: Float, bw: Float, bh: Float) {
        for (i in 0..3) {
            val r = i % 2 == 1; val b = i > 1
            g.spr(Spr.CORNER, if (r) x + bw - 2.5f else x + 2.5f, if (b) y + bh - 2.5f else y + 2.5f, if (r) -1f else 1f, if (b) -1f else 1f)
        }
    }

    /** Icon and text centred together on [cx]. [y] is the top of the text. */
    private fun iconText(g: Gfx, icon: Spr, s: String, cx: Float, y: Float, color: Int, size: Float = 1f, k: Float = 1f, bob: Float = 0f, tint: Int = -1) {
        val iw = icon.w * k
        val x = cx - (iw + 4 + g.textWidth(s, size)) / 2
        g.spr(icon, x + iw / 2, y + 4 * size + bob, k, frame = if (icon == Spr.I_GEAR && !calm) (t * 3).toInt() else 0, color = tint)
        g.text(s, x + iw + 4, y, color, size)
    }

    private fun coinFrame() = if (calm) 0 else if (shownGold != save.gold.toFloat()) (t * 16).toInt() else if (t % 4 < .5f) (t % 4 * 8).toInt() else 0

    /** Panel that sinks under the finger together with its [body]. Returns true on tap. */
    private inline fun press(g: Gfx, x: Float, y: Float, bw: Float, bh: Float, edge: Int = EDGE, fill: Int = PANEL, body: () -> Unit): Boolean {
        val held = finger != -1 && !dragged && curX >= x && curX < x + bw && curY >= y && curY < y + bh && downAt > opened
        g.rect(x + 1, y + bh - 1, bw - 2, 3f, 0xFF07050F.toInt())
        val was = shiftY
        if (held) shift(g, was + 2)
        panel(g, x, y, bw, bh, if (held && fill == PANEL) 0xFF33295A.toInt() else fill, edge)
        body()
        if (held) shift(g, was)
        val hit = tapped(x, y, bw, bh)
        if (hit) { audio.play(Sfx.CLICK); buzz(HapticFeedbackConstants.VIRTUAL_KEY) }
        return hit
    }

    private fun button(g: Gfx, label: String, x: Float, y: Float, bw: Float, bh: Float = 24f, main: Boolean = false, on: Boolean = true, icon: Spr? = null): Boolean {
        val hit = press(g, x, y, bw, bh, if (main) GOLD else EDGE, if (main) 0xFFA8431C.toInt() else PANEL) {
            if (main) { shine(g, x, y, bw, bh); corners(g, x, y, bw, bh) }
            val k = if (bh >= 38f) 2f else 1f
            val s = if (main && g.textWidth(label, 2f) + (if (icon != null) icon.w * k + 4 else 0f) < bw - 12) 2f else 1f
            val color = if (on) BONE else 0xFF6A628A.toInt()
            // now and then an icon hops, each at its own moment
            val p = (t + x * .013f + y * .021f) % 5
            val hop = if (calm || !on || p > .3f) 0f else -sin(p / .3f * PI.toFloat()) * 2
            if (icon == null) g.text(label, x + bw / 2, y + bh / 2 - 4 * s, color, s, .5f)
            else iconText(g, icon, label, x + bw / 2, y + bh / 2 - 4 * s, color, s, k, hop, if (on) -1 else 0xFF6A628A.toInt())
        }
        return hit && on
    }

    /** A slanted band of light that crosses the main button every few seconds. */
    private fun shine(g: Gfx, x: Float, y: Float, bw: Float, bh: Float) {
        val p = t % 3.5f / .7f
        if (calm || p > 1f) return
        var r = 1f
        while (r < bh - 1) {
            val a = max(x + 1, x + p * (bw + 40) - 14 - r / 2); val b = min(x + bw - 1, x + p * (bw + 40) - r / 2)
            if (b > a) g.rect(a, y + r, b - a, min(2f, bh - 1 - r), 0x38FFE0A0)
            r += 2
        }
    }

    private fun wrap(g: Gfx, s: String, x: Float, y: Float, maxW: Float, color: Int): Float {
        var line = ""; var cy = y
        for (word in s.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (g.textWidth(next) > maxW && line.isNotEmpty()) { g.text(line, x, cy, color); cy += 10; line = word } else line = next
        }
        g.text(line, x, cy, color)
        return cy + 10
    }

    /** Menus sit in a centred column so tablets look right too. */
    private val col get() = min(w - 16, 210f)
    private val left get() = (w - col) / 2

    private fun backdrop(g: Gfx) {
        shift(g, 0f)
        val tile = save.stage.tile
        val off = if (calm) 0f else (t * 6) % 32
        var y = -off
        while (y < h) { var x = -off; while (x < w) { g.spr(tile, x + 16, y + 16, color = 0xFF8A80B0.toInt()); x += 32 }; y += 32 }
        if (calm) return
        for (i in 0 until 16) { // embers on the wind
            val life = (t * (.05f + i % 5 * .012f) + i * .618f) % 1f
            g.rect((i * 71 % 97 / 97f) * w + sin(t * .8f + i) * 6, h * (1.02f - life), 1f + i % 2, 1f + i % 2, fade(if (i % 3 == 0) GOLD else EMBER, (1 - life) * .7f))
        }
    }

    private fun header(g: Gfx, title: String, icon: Spr) {
        shift(g, (since(opened, .22f) - 1f) * 16f)
        iconText(g, icon, title, w / 2, top + 6, BONE, 2f)
        val gold = "${shownGold.toInt()}"
        val gw = g.textWidth(gold) / 2 + 12
        g.spr(Spr.COIN, w / 2 - gw + 10, top + 36, frame = coinFrame())
        g.text(gold, w / 2 + 6, top + 32, GOLD, align = .5f)
        for (s in -1..1 step 2) { // rule with a diamond at each side of the gold
            val a = w / 2 + s * (gw + 2)
            g.rect(if (s > 0) a else left, top + 36, w / 2 - left - gw - 2, 1f, EDGE)
            g.spr(Spr.PIXEL, a, top + 36.5f, 3f, rot = .785f, color = EMBER)
        }
        shift(g, 0f)
    }

    private fun backButton(g: Gfx) { shift(g, 0f); if (button(g, "Back", left, h - 36, col, icon = Spr.I_BACK)) go(Screen.MENU) }

    // ---- menus

    private fun menu(g: Gfx) {
        backdrop(g)
        if (!calm) for (i in 0..2) { // bats crossing behind the logo
            val p = (t * (.07f + i * .013f) + i * .37f) % 1f
            val d = if (i == 1) -1f else 1f
            g.spr(Spr.E_BAT, if (d > 0) p * (w + 60) - 30 else w + 30 - p * (w + 60), h * (.09f + i * .1f) + sin(t * 2.3f + i * 2) * 8, d, 1f, (t * 9).toInt() + i, color = 0xFF6A5C94.toInt())
        }
        g.spr(Spr.GLOW, w / 2, h * .17f, 4f, 2f, color = 0x50FF7030)
        g.spr(Spr.LOGO, w / 2, h * .17f + if (calm) 0f else sin(t * 1.6f) * 2)
        header2(g)
        val hy = h * .40f
        g.spr(Spr.GLOW, w / 2, hy, 2f, color = 0x60FFB060)
        for (s in -1..1 step 2) {
            g.spr(Spr.GLOW, w / 2 + s * 62, hy - 8, if (calm) 1f else 1f + sin(t * 9 + s) * .06f, color = 0x80FF8030.toInt())
            g.spr(Spr.TORCH, w / 2 + s * 62, hy + 6, 2f, frame = if (calm) 0 else (t * 8).toInt() + s + 1)
        }
        g.spr(Spr.SHADOW, w / 2, hy + 30, 3f)
        g.spr(save.hero.spr, w / 2, hy, 3f, frame = (t * 6).toInt())
        g.text(save.hero.title, w / 2, hy + 38, BONE, align = .5f)
        g.text(save.stage.title + "  best " + clock(save.stageBest(save.stage)), w / 2, hy + 50, DIM, align = .5f)

        val half = (col - 6) / 2
        var y = h - 146
        rise(g, 0)
        if (button(g, "Play", left, y, col, 38f, main = true, icon = Spr.I_SWORDS)) return startRun()
        y += 44; rise(g, 2)
        if (button(g, "Heroes", left, y, half, icon = Spr.I_HELM)) go(Screen.HEROES)
        if (button(g, "Stages", left + half + 6, y, half, icon = Spr.I_MAP)) go(Screen.STAGES)
        y += 30; rise(g, 4)
        val canBuy = Perk.entries.any { save.rank(it) < it.max && save.gold >= save.price(it) }
        if (button(g, "Upgrades", left, y, half, icon = Spr.I_ANVIL)) go(Screen.UPGRADES)
        if (canBuy) g.spr(Spr.PIXEL, left + half - 5, y + 5 - if (calm) 0f else abs(sin(t * 3)) * 3, 5f, rot = .785f, color = EMBER)
        if (button(g, "Goals", left + half + 6, y, half, icon = Spr.I_CHALICE)) go(Screen.GOALS)
        y += 30; rise(g, 6)
        if (button(g, "Settings", left, y, col, icon = Spr.I_GEAR)) go(Screen.SETTINGS)
    }

    private fun header2(g: Gfx) {
        g.spr(Spr.COIN, left + 5, top + 8, frame = coinFrame()); g.text("${shownGold.toInt()}", left + 12, top + 4, GOLD)
        val done = Goal.entries.count { save.claimed(it) }
        g.text("Goals $done/${Goal.entries.size}", left + col, top + 4, DIM, align = 1f)
    }

    private fun heroes(g: Gfx) {
        backdrop(g); header(g, "Heroes", Spr.I_HELM)
        val cw = (col - 12) / 4
        val y0 = top + 50
        for ((i, he) in Hero.entries.withIndex()) {
            val x = left + i % 4 * (cw + 4); val y = y0 + i / 4 * 56
            rise(g, i)
            if (press(g, x, y, cw, 52f, if (viewing == he) EMBER else EDGE) {
                val glad = if (bought == he) 1f - since(boughtAt, .5f) else 0f
                g.spr(he.spr, x + cw / 2, y + 24, 2f + glad * .5f, frame = if (viewing == he) (t * 6).toInt() else 0, color = if (save.owns(he)) -1 else 0xFF5A5080.toInt(), flash = glad)
                if (!save.owns(he)) g.spr(Spr.I_LOCK, x + cw - 10, y + 42)
                if (save.hero == he) g.rect(x + 4, y + 47, cw - 8, 2f, GREEN)
                if (viewing == he) corners(g, x, y, cw, 52f)
            }) viewing = he
        }
        rise(g, 9)
        val he = viewing
        val y = y0 + 114
        panel(g, left, y, col, 114f)
        g.text(he.title, left + 8, y + 7, BONE)
        if (!save.owns(he)) price(g, he.cost, left + col - 8, y + 7)
        g.text(he.desc, left + 8, y + 19, DIM)
        g.spr(he.weapon.icon, left + 16, y + 43)
        g.text(he.weapon.title, left + 30, y + 34, CYAN); g.text(he.weapon.desc, left + 30, y + 46, DIM)
        g.text("Skill: ${he.skill}", left + 8, y + 64, EMBER); g.text("${he.skillCd.toInt()}s", left + col - 8, y + 64, DIM, align = 1f)
        wrap(g, he.skillDesc, left + 8, y + 77, col - 16, DIM)
        val by = y + 120
        when {
            save.hero == he -> button(g, "Chosen", left, by, col, 30f, on = false, icon = Spr.I_CHECK)
            save.owns(he) -> if (button(g, "Choose", left, by, col, 30f, main = true, icon = Spr.I_HELM)) save.hero = he
            save.gold < he.cost -> button(g, "${he.cost - save.gold} more gold needed", left, by, col, 30f, on = false, icon = Spr.I_LOCK)
            button(g, "Unlock", left, by, col, 30f, main = true, icon = Spr.I_LOCK) -> if (save.buy(he)) {
                save.hero = he; save.payGoals(); audio.play(Sfx.EVOLVE)
                bought = he; boughtAt = t
                pop(left + he.ordinal % 4 * (cw + 4) + cw / 2, y0 + he.ordinal / 4 * 56 + 24, 50, GOLD)
            }
        }
        backButton(g)
    }

    private fun price(g: Gfx, cost: Int, right: Float, y: Float) {
        g.text("$cost", right, y, if (save.gold >= cost) GOLD else 0xFF8A7A50.toInt(), align = 1f)
        g.spr(Spr.COIN, right - g.textWidth("$cost") - 6, y + 4)
    }

    private fun stages(g: Gfx) {
        backdrop(g); header(g, "Stages", Spr.I_MAP)
        var y = top + 58
        for (s in Stage.entries) {
            val open = save.unlocked(s)
            rise(g, s.ordinal * 2)
            if (press(g, left, y, col, 66f, if (save.stage == s) EMBER else EDGE) {
                g.spr(s.tile, left + 25, y + 33, 1.3f, color = if (open) -1 else 0xFF40385C.toInt())
                if (!open) g.spr(Spr.I_LOCK, left + 25, y + 33)
                g.text(s.title, left + 52, y + 8, if (open) BONE else DIM)
                val ny = wrap(g, if (open) s.desc else "Survive 5:00 in the ${Stage.entries[s.ordinal - 1].title}", left + 52, y + 21, col - 58, DIM)
                if (open) g.text("Best ${clock(save.stageBest(s))}   Wins ${save.wins(s)}", left + 52, max(ny + 2, y + 46), CYAN)
                if (save.stage == s) { g.spr(Spr.I_CHECK, left + col - 14, y + 12); corners(g, left, y, col, 66f) }
            } && open) save.stage = s
            y += 72
        }
        backButton(g)
    }

    private fun upgrades(g: Gfx) {
        backdrop(g); header(g, "Upgrades", Spr.I_ANVIL)
        val y0 = top + 52
        val rh = min(34f, (h - 44 - y0) / Perk.entries.size)
        for ((i, k) in Perk.entries.withIndex()) {
            val y = y0 + i * rh
            val r = save.rank(k)
            val full = r >= k.max
            val can = !full && save.gold >= save.price(k)
            val m = y + (rh - 3) / 2
            val glad = if (bought == k) 1f - since(boughtAt, .4f) else 0f
            rise(g, i)
            if (press(g, left, y, col, rh - 3, if (can) EMBER else EDGE) {
                if (glad > 0f) g.rect(left + 1, y + 1, col - 2, rh - 5, fade(EMBER, glad * .6f))
                g.spr(k.icon, left + 13, m, (if (k == Perk.REVIVE) .8f else 1f) + glad * .6f)
                g.text(k.title, left + 26, m - 11, BONE)
                g.text(k.desc, left + 26, m + 1, DIM)
                if (full) g.text("Max", left + col - 6, m - 11, GREEN, align = 1f) else price(g, save.price(k), left + col - 6, m - 11)
                for (p in 0 until k.max) {
                    val grow = if (p == r - 1) glad * 2 else 0f
                    g.rect(left + col - 6 - (k.max - p) * 6 - grow, m + 4 - grow, 4 + grow * 2, 4 + grow * 2, if (p < r) EMBER else 0xFF3A3358.toInt())
                }
            } && save.buy(k)) { audio.play(Sfx.LEVEL); bought = k; boughtAt = t; pop(left + 13, m, 24, EMBER) }
        }
        backButton(g)
    }

    private fun goals(g: Gfx) {
        backdrop(g); header(g, "Goals", Spr.I_CHALICE)
        val y0 = top + 52
        val rh = min(23f, (h - 42 - y0) / Goal.entries.size)
        for ((i, q) in Goal.entries.withIndex()) { rise(g, i); goalRow(g, q, y0 + i * rh, rh) }
        backButton(g)
    }

    private fun goalRow(g: Gfx, q: Goal, y: Float, rh: Float) {
        val done = save.claimed(q)
        panel(g, left, y, col, rh - 2, edge = if (done) 0xFF3F7A50.toInt() else EDGE)
        val v = min(q.value(save), q.target)
        if (!done) g.rect(left + 1, y + rh - 5, (col - 2) * v / q.target * since(opened + .1f, .6f), 2f, EMBER)
        g.spr(q.icon, left + 12, y + rh / 2 - 1, if (rh < 19) .75f else 1f, color = if (done) 0xFF8A80B0.toInt() else -1)
        g.text(q.title, left + 24, y + rh / 2 - 6, if (done) GREEN else BONE)
        if (done) g.spr(Spr.I_CHECK, left + col - 12, y + rh / 2 - 1, if (rh < 19) .75f else 1f)
        else { g.text("${q.gold}", left + col - 6, y + rh / 2 - 6, GOLD, align = 1f) }
    }

    private fun toggles(g: Gfx, y0: Float): Float {
        var y = y0
        var i = 0
        fun row(icon: Spr, name: String, on: Boolean, set: (Boolean) -> Unit) {
            val goal = if (on) 1f else 0f
            knobs[i] = if (calm) goal else knobs[i] + (goal - knobs[i]) * min(1f, frameDt * 16)
            rise(g, i)
            if (press(g, left, y, col, 26f) {
                g.spr(icon, left + 15, y + 13, color = if (on) -1 else 0xFF6A628A.toInt())
                g.text(name, left + 30, y + 9, BONE)
                g.text(if (on) "On" else "Off", left + col - 38, y + 9, if (on) GREEN else DIM, align = 1f)
                panel(g, left + col - 33, y + 7, 24f, 12f, if (on) 0xFF2C5A3C.toInt() else BG, if (on) GREEN else EDGE)
                g.rect(left + col - 31 + knobs[i] * 11, y + 9, 9f, 8f, if (on) BONE else DIM)
            }) set(!on)
            y += 31; i++
        }
        row(Spr.I_SOUND, "Sound", save.sound) { save.sound = it }
        row(Spr.I_MUSIC, "Music", save.music) { save.music = it; audio.refresh() }
        row(Spr.I_BUZZ, "Vibration", save.haptics) { save.haptics = it }
        row(Spr.I_SHAKE, "Screen shake", save.shake) { save.shake = it }
        return y
    }

    // ---- overlays

    private fun pauseMenu(g: Gfx, wo: World) {
        g.rect(0f, 0f, w, h, 0xC00A0814.toInt())
        g.text("Paused", w / 2, h * .2f, BONE, 3f, .5f)
        var y = toggles(g, h * .2f + 44) + 8
        if (button(g, "Resume", left, y, col, 34f, main = true, icon = Spr.I_SWORDS)) { paused = false; opened = t }
        y += 42
        if (button(g, "End run, keep ${wo.gold} gold", left, y, col, icon = Spr.I_EXIT)) endRun()
    }

    private fun levelUp(g: Gfx, wo: World) {
        g.rect(0f, 0f, w, h, 0xB00A0814.toInt())
        val y0 = max(top + 58, h / 2 - 135)
        val sway = if (calm) 0f else sin(t * 3) * .1f
        g.spr(Spr.GLOW, w / 2, y0 + 12, 3f + sway, 1.2f + sway, color = 0x60FFB040)
        g.text("Level ${wo.level}!", w / 2, y0 - (1f - since(opened, .25f)) * 24, GOLD, 3f, .5f)
        g.text(if (banishing) "Tap a card to remove it" else "Choose one", w / 2, y0 + 33, if (banishing) BLOOD else DIM, align = .5f)
        for (i in wo.choices.indices) {
            val c = wo.choices[i]
            val y = y0 + 48 + i * 64
            shift(g, (1f - since(opened + i * .05f, .25f)) * 40f)
            if (press(g, left, y, col, 59f, if (banishing) BLOOD else if (c.hint != null) EMBER else EDGE) {
                card(g, c, y)
                if (c.hint != null && !banishing) corners(g, left, y, col, 59f)
            }) {
                if (banishing) { banishing = false; if (c.weapon != null || c.passive != null) wo.banish(i) } else { wo.choose(i); opened = t }
                return
            }
        }
        shift(g, 0f)
        val half = (col - 6) / 2
        val y = y0 + 246
        if (button(g, "Reroll (${wo.rerolls})", left, y, half, on = wo.rerolls > 0, icon = Spr.I_REROLL)) { wo.reroll(); opened = t; banishing = false }
        if (button(g, if (banishing) "Cancel" else "Banish (${wo.banishes})", left + half + 6, y, half, on = banishing || wo.banishes > 0, icon = if (banishing) Spr.I_BACK else Spr.I_SKULL)) banishing = !banishing
    }

    private fun card(g: Gfx, c: Choice, y: Float) {
        panel(g, left + 6, y + 14, 30f, 30f, BG)
        g.spr(c.icon, left + 21, y + 29, if (c.icon.w > 12) 1.5f else 2f)
        g.text(c.title, left + 42, y + 7, BONE)
        if (c.weapon != null || c.passive != null)
            g.text(if (c.nextLevel == 1) "New" else if (c.weapon != null && c.nextLevel > WEAPON_MAX) "Evolved!" else "Lv ${c.nextLevel}", left + col - 6, y + 7, if (c.nextLevel == 1) CYAN else GOLD, align = 1f)
        val ny = wrap(g, c.desc, left + 42, y + 20, col - 48, DIM)
        c.hint?.let { g.text(it, left + 42, min(ny + 2, y + 45), EMBER) }
    }

    private fun chest(g: Gfx, wo: World) {
        g.rect(0f, 0f, w, h, 0xC00A0814.toInt())
        val a = t - opened
        val cy = h * .17f
        val row = min(62f, (h - cy - 106) / max(1, wo.chestLoot.size))
        val shown = .8f + wo.chestLoot.size * .3f
        if (tapX >= 0 && a < shown) opened = t - 10f // a tap skips the show
        val open = a >= .7f
        if (open && !calm) for (i in 0..4) g.spr(Spr.PIXEL, w / 2, cy, 9f, 170 * since(opened + .7f, .4f), rot = t * .35f + i * .628f, color = 0x22FFD75E)
        g.spr(Spr.GLOW, w / 2, cy, 2f + min(a, 1f) * 2.5f, color = 0x90FFD75E.toInt())
        g.spr(Spr.CHEST, w / 2 + if (open || calm) 0f else sin(a * 60) * 3 * a, cy, 3f, if (open) 3.6f - .6f * since(opened + .7f, .2f) else 3f, if (open) 1 else 0)
        val fly = (a - .7f) / .7f
        if (open && fly < 1f && !calm) for (i in 0..19) { // coins thrown out of the chest
            val d = i * 2.4f
            g.spr(Spr.COIN, w / 2 + cos(d) * (40 + i * 3) * fly, cy + sin(d) * 30 * fly - 50 * fly + 90 * fly * fly, 1f, frame = (t * 14).toInt() + i, color = fade(-1, 2 * (1 - fly)))
        }
        if (!open) return
        g.text("Treasure!", w / 2, cy + 34, GOLD, 2f, .5f)
        for (i in wo.chestLoot.indices) if (a > .7f + i * .3f) {
            val y = cy + 58 + i * row
            shift(g, (1f - since(opened + .7f + i * .3f, .2f)) * 14f)
            panel(g, left, y, col, row - 3, edge = GOLD); card(g, wo.chestLoot[i], y); corners(g, left, y, col, row - 3)
            shift(g, 0f)
        }
        if (a > shown && button(g, "Take it", left, cy + 62 + wo.chestLoot.size * row, col, 34f, main = true, icon = Spr.CHEST)) { wo.closeChest(); opened = t }
    }

    private fun result(g: Gfx) {
        val wo = world!!
        backdrop(g)
        val won = wo.phase == Phase.WON
        g.text(if (won) "Victory!" else "Run over", w / 2, top + 6, if (won) GOLD else BONE, 3f, .5f)
        val count = min(1f, (t - opened) / .8f)
        var y = top + 38
        val time = clock((wo.time * count).toInt())
        iconText(g, if (newBest) Spr.I_CROWN else Spr.I_CLOCK, if (newBest) "$time  Best!" else time, w / 2, y, if (newBest) EMBER else CYAN, 2f, bob = if (newBest && !calm) sin(t * 5) else 0f)
        y += 25
        iconText(g, Spr.I_STAR, "Level ${wo.level}", w / 2 - 46, y, BONE)
        iconText(g, Spr.I_SKULL, "${(wo.kills * count).toInt()} foes", w / 2 + 46, y, BONE)
        y += 16
        val earned = "+${((wo.gold + newGoals.sumOf { it.gold }) * count).toInt()} gold"
        iconText(g, Spr.COIN, earned, w / 2, y, GOLD, 2f, 2f)
        y += 26
        val best = wo.damageBy.max().coerceAtLeast(1f)
        for (i in wo.damageBy.indices) if (wo.weaponLevel[i] > 0) {
            val we = Weapon.entries[i]
            g.spr(we.icon, left + 8, y + 6, .75f)
            g.text(if (wo.evolved[i]) we.evoTitle else we.title, left + 18, y + 1, BONE)
            g.rect(left + 104, y + 3, (col - 104) * wo.damageBy[i] / best * count, 5f, EMBER)
            y += 14
        }
        y += 6
        for (q in newGoals.take(3)) { g.text("Goal done: ${q.title}", w / 2, y, GREEN, align = .5f); y += 12 }

        // What the next run is for
        y = max(y + 4, h - 176)
        val goal = Goal.entries.filter { !save.claimed(it) }.maxByOrNull { it.value(save).toFloat() / it.target }
        if (goal != null) {
            g.text("Next goal  ${min(goal.value(save), goal.target)}/${goal.target}", left, y, DIM)
            goalRow(g, goal, y + 12, 24f)
        }
        val perk = Perk.entries.filter { save.rank(it) < it.max }.minByOrNull { save.price(it) }
        if (perk != null) {
            val need = save.price(perk) - save.gold
            g.text(if (need <= 0) "You can afford an upgrade" else "$need gold until ${perk.title}", w / 2, y + 42, if (need <= 0) EMBER else DIM, align = .5f)
        }
        val half = (col - 6) / 2
        if (button(g, "Play again", left, h - 108, col, 38f, main = true, icon = Spr.I_SWORDS)) return startRun()
        if (button(g, "Upgrades", left, h - 64, half, icon = Spr.I_ANVIL)) return go(Screen.UPGRADES)
        if (button(g, "Menu", left + half + 6, h - 64, half, icon = Spr.I_BACK)) go(Screen.MENU)
    }
}
