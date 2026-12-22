package com.duskbrood.game

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.duskbrood.sim.Sfx

/** Effects and one looping music track. Called from the GL thread and the UI thread, so everything is synchronized. */
class Audio(private val ctx: Context, private val save: Save) {
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val pool = SoundPool.Builder().setMaxStreams(12).setAudioAttributes(attrs).build()
    private val ids = IntArray(Sfx.entries.size) {
        when (Sfx.entries[it]) {
            Sfx.SHOOT -> R.raw.sfx_shoot; Sfx.SWING -> R.raw.sfx_swing; Sfx.ZAP -> R.raw.sfx_zap; Sfx.HIT -> R.raw.sfx_hit
            Sfx.KILL -> R.raw.sfx_kill; Sfx.HURT -> R.raw.sfx_hurt; Sfx.GEM -> R.raw.sfx_gem; Sfx.COIN -> R.raw.sfx_coin
            Sfx.LEVEL -> R.raw.sfx_level; Sfx.CHEST -> R.raw.sfx_chest; Sfx.EVOLVE -> R.raw.sfx_evolve; Sfx.BOSS -> R.raw.sfx_boss
            Sfx.BOMB -> R.raw.sfx_bomb; Sfx.HEAL -> R.raw.sfx_heal; Sfx.CLICK -> R.raw.sfx_click; Sfx.WIN -> R.raw.sfx_win; Sfx.LOSE -> R.raw.sfx_lose
        }.let { res -> pool.load(ctx, res, 1) }
    }
    private val last = LongArray(Sfx.entries.size)
    private var gemPitch = 1f
    private var music: MediaPlayer? = null
    private var track = 0
    private var paused = false

    @Synchronized fun play(s: Sfx) {
        if (!save.sound || paused) return
        val now = System.nanoTime() / 1_000_000
        val gap = when (s) { Sfx.HIT, Sfx.KILL, Sfx.SHOOT -> 70; Sfx.GEM, Sfx.COIN, Sfx.SWING, Sfx.ZAP -> 45; else -> 0 }
        val since = now - last[s.ordinal]
        if (since < gap) return
        last[s.ordinal] = now
        var rate = 1f
        if (s == Sfx.GEM) { // pickup chains climb in pitch
            gemPitch = if (since < 350) minOf(gemPitch + .035f, 1.8f) else 1f
            rate = gemPitch
        } else if (s == Sfx.HIT || s == Sfx.KILL) rate = .9f + Math.random().toFloat() * .2f
        val vol = when (s) { Sfx.HIT -> .25f; Sfx.SHOOT, Sfx.KILL, Sfx.SWING -> .35f; Sfx.GEM, Sfx.COIN, Sfx.ZAP -> .45f; else -> .8f }
        pool.play(ids[s.ordinal], vol, vol, if (gap == 0) 2 else 1, 0, rate)
    }

    @Synchronized fun music(res: Int) {
        track = res
        music?.release(); music = null
        if (!save.music || paused) return
        music = MediaPlayer.create(ctx, res, attrs, 0)?.apply { isLooping = true; setVolume(.5f, .5f); start() }
    }

    @Synchronized fun refresh() { if (track != 0) music(track) }
    @Synchronized fun pause() { paused = true; music?.pause(); pool.autoPause() }
    @Synchronized fun resume() { paused = false; pool.autoResume(); if (music == null) refresh() else music?.start() }
    @Synchronized fun release() { music?.release(); music = null; pool.release() }
}
