package com.duskbrood.game

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES20.*
import android.opengl.GLUtils
import com.duskbrood.sim.Spr
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/** Batched sprite renderer: one atlas, one shader, one draw call per batch. Colours are 0xAARRGGBB. */
class Gfx(assets: AssetManager) {
    private companion object {
        const val MAX_QUADS = 4000
        const val FLOATS = 9 // x y u v r g b a flash
    }

    private val verts = FloatArray(MAX_QUADS * 4 * FLOATS)
    private val vbuf = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val ibuf = ByteBuffer.allocateDirect(MAX_QUADS * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
    private var n = 0
    private val prog: Int
    private val uView: Int
    private val texW: Float
    private val texH: Float
    private val ax = IntArray(Spr.entries.size)
    private val ay = IntArray(Spr.entries.size)
    private var fontX = 0
    private var fontY = 0
    private val fontW = IntArray(95) { 7 }

    // view transform: screen = (world - cam) * scale
    private var camX = 0f
    private var camY = 0f
    private var scale = 1f
    var width = 1f; private set
    var height = 1f; private set

    init {
        assets.open("atlas.txt").bufferedReader().forEachLine { line ->
            val p = line.trim().split(' ')
            when {
                p.size < 3 -> {}
                p[0] == "FONT" -> { fontX = p[1].toInt(); fontY = p[2].toInt() }
                p[0] == "FONTW" -> for (i in 0 until 95) fontW[i] = p[i + 1].toInt()
                else -> Spr.valueOf(p[0]).let { ax[it.ordinal] = p[1].toInt(); ay[it.ordinal] = p[2].toInt() }
            }
        }
        val bmp = assets.open("atlas.png").use { BitmapFactory.decodeStream(it) }
        texW = bmp.width.toFloat(); texH = bmp.height.toFloat()
        val id = IntArray(1)
        glGenTextures(1, id, 0)
        glBindTexture(GL_TEXTURE_2D, id[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bmp, 0) // Android bitmaps are premultiplied
        bmp.recycle()

        prog = glCreateProgram()
        glAttachShader(prog, shader(GL_VERTEX_SHADER, """
            uniform vec2 view; attribute vec2 p; attribute vec2 t; attribute vec4 c; attribute float f;
            varying vec2 vt; varying vec4 vc; varying float vf;
            void main() { vt = t; vc = c; vf = f; gl_Position = vec4(p.x / view.x * 2.0 - 1.0, 1.0 - p.y / view.y * 2.0, 0.0, 1.0); }"""))
        glAttachShader(prog, shader(GL_FRAGMENT_SHADER, """
            precision mediump float; uniform sampler2D tex; varying highp vec2 vt; varying vec4 vc; varying float vf;
            void main() { vec4 s = texture2D(tex, vt); s.rgb = mix(s.rgb * vc.rgb, vec3(s.a), vf); gl_FragColor = s * vc.a; }"""))
        glLinkProgram(prog)
        val ok = IntArray(1)
        glGetProgramiv(prog, GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { glGetProgramInfoLog(prog) }
        glUseProgram(prog)
        uView = glGetUniformLocation(prog, "view")
        for (q in 0 until MAX_QUADS) {
            val v = q * 4
            for (k in intArrayOf(0, 1, 2, 2, 1, 3)) ibuf.put((v + k).toShort())
        }
        ibuf.position(0)
        attr("p", 2, 0); attr("t", 2, 2); attr("c", 4, 4); attr("f", 1, 8)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun shader(type: Int, src: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src); glCompileShader(s)
        val ok = IntArray(1)
        glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { glGetShaderInfoLog(s) }
        return s
    }

    private fun attr(name: String, size: Int, offset: Int) {
        val loc = glGetAttribLocation(prog, name)
        glEnableVertexAttribArray(loc)
        vbuf.position(offset)
        glVertexAttribPointer(loc, size, GL_FLOAT, false, FLOATS * 4, vbuf)
        vbuf.position(0)
    }

    fun resize(w: Int, h: Int) {
        width = w.toFloat(); height = h.toFloat()
        glViewport(0, 0, w, h)
        glUniform2f(uView, width, height)
    }

    fun begin(argb: Int) {
        glClearColor((argb shr 16 and 255) / 255f, (argb shr 8 and 255) / 255f, (argb and 255) / 255f, 1f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    fun camera(x: Float, y: Float, s: Float) { camX = x; camY = y; scale = s }

    /** Draws only between [y0] and [y1], in art pixels, until [unclip]. */
    fun clip(y0: Float, y1: Float) { flush(); glEnable(GL_SCISSOR_TEST); glScissor(0, (height - y1 * scale).toInt(), width.toInt(), ((y1 - y0) * scale).toInt()) }
    fun unclip() { flush(); glDisable(GL_SCISSOR_TEST) }

    fun flush() {
        if (n == 0) return
        vbuf.position(0); vbuf.put(verts, 0, n * 4 * FLOATS); vbuf.position(0)
        glDrawElements(GL_TRIANGLES, n * 6, GL_UNSIGNED_SHORT, ibuf)
        n = 0
    }

    private fun vert(o: Int, x: Float, y: Float, u: Float, v: Float, c: Int, flash: Float) {
        verts[o] = (x - camX) * scale; verts[o + 1] = (y - camY) * scale
        verts[o + 2] = u / texW; verts[o + 3] = v / texH
        verts[o + 4] = (c shr 16 and 255) / 255f; verts[o + 5] = (c shr 8 and 255) / 255f
        verts[o + 6] = (c and 255) / 255f; verts[o + 7] = (c ushr 24) / 255f
        verts[o + 8] = flash
    }

    /** Sprite centred on x,y. */
    fun spr(s: Spr, x: Float, y: Float, sx: Float = 1f, sy: Float = sx, frame: Int = 0, rot: Float = 0f, color: Int = -1, flash: Float = 0f) {
        if (n == MAX_QUADS) flush()
        val hw = s.w * sx / 2; val hh = s.h * sy / 2
        val u = (ax[s.ordinal] + s.w * (frame % s.frames)).toFloat(); val v = ay[s.ordinal].toFloat()
        val o = n++ * 4 * FLOATS
        if (rot == 0f) {
            vert(o, x - hw, y - hh, u, v, color, flash)
            vert(o + FLOATS, x + hw, y - hh, u + s.w, v, color, flash)
            vert(o + 2 * FLOATS, x - hw, y + hh, u, v + s.h, color, flash)
            vert(o + 3 * FLOATS, x + hw, y + hh, u + s.w, v + s.h, color, flash)
        } else {
            val c = cos(rot); val d = sin(rot)
            vert(o, x - hw * c + hh * d, y - hw * d - hh * c, u, v, color, flash)
            vert(o + FLOATS, x + hw * c + hh * d, y + hw * d - hh * c, u + s.w, v, color, flash)
            vert(o + 2 * FLOATS, x - hw * c - hh * d, y - hw * d + hh * c, u, v + s.h, color, flash)
            vert(o + 3 * FLOATS, x + hw * c - hh * d, y + hw * d + hh * c, u + s.w, v + s.h, color, flash)
        }
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int) = quad(x, y, w, h, ax[Spr.PIXEL.ordinal] + .5f, ay[Spr.PIXEL.ordinal] + .5f, 0f, 0f, color)

    private fun quad(x: Float, y: Float, w: Float, h: Float, u: Float, v: Float, uw: Float, vh: Float, color: Int) {
        if (n == MAX_QUADS) flush()
        val o = n++ * 4 * FLOATS
        vert(o, x, y, u, v, color, 0f)
        vert(o + FLOATS, x + w, y, u + uw, v, color, 0f)
        vert(o + 2 * FLOATS, x, y + h, u, v + vh, color, 0f)
        vert(o + 3 * FLOATS, x + w, y + h, u + uw, v + vh, color, 0f)
    }

    fun textWidth(t: String, size: Float = 1f): Float {
        var w = 0
        for (ch in t) w += adv(ch)
        return (w - 1) * size
    }

    private fun adv(ch: Char) = fontW[(ch.code - 32).coerceIn(0, 94)]

    /** Top-left anchored; align 0 = left, 0.5 = centre, 1 = right. */
    fun text(t: String, x: Float, y: Float, color: Int = -1, size: Float = 1f, align: Float = 0f, shadow: Boolean = true) {
        val x0 = x - textWidth(t, size) * align
        for (pass in (if (shadow) 0 else 1)..1) {
            var cx = x0 + if (pass == 0) size else 0f
            val cy = y + if (pass == 0) size else 0f
            val c = if (pass == 0) (color and 0xFF000000.toInt()) or 0x0A0814 else color
            for (ch in t) {
                val i = (ch.code - 32).coerceIn(0, 94)
                if (i != 0) quad(cx, cy, 8 * size, 10 * size, (fontX + i % 16 * 8).toFloat(), (fontY + i / 16 * 10).toFloat(), 8f, 10f, c)
                cx += fontW[i] * size
            }
        }
    }
}
