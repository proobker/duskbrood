package com.duskbrood.game

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.opengl.GLSurfaceView
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : Activity() {
    private lateinit var view: GLSurfaceView
    private lateinit var game: Game
    private lateinit var audio: Audio

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val save = Save(this)
        audio = Audio(this, save)
        view = GLSurfaceView(this)
        game = Game(assets, save, audio, { kind -> buzz(kind) }, { runOnUiThread { moveTaskToBack(true) } }, ::openPolicy,
            calm = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f)
        view.setEGLContextClientVersion(2)
        view.setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        view.preserveEGLContextOnPause = true
        view.setRenderer(object : GLSurfaceView.Renderer {
            override fun onSurfaceCreated(gl: GL10?, c: EGLConfig?) = game.surfaceCreated()
            override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) = game.resize(w, h)
            override fun onDrawFrame(gl: GL10?) = game.frame()
        })
        view.setOnTouchListener { _, e ->
            val a = e.actionMasked
            val i = e.actionIndex
            when (a) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> post(0, e.getPointerId(i), e.getX(i), e.getY(i))
                MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) post(1, e.getPointerId(k), e.getX(k), e.getY(k))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> post(2, e.getPointerId(i), e.getX(i), e.getY(i))
                MotionEvent.ACTION_CANCEL -> post(3, 0, 0f, 0f)
            }
            true
        }
        view.setOnApplyWindowInsetsListener { _, ins ->
            val top = if (Build.VERSION.SDK_INT >= 28) ins.displayCutout?.safeInsetTop ?: 0 else 0
            view.queueEvent { game.insetTop = top.toFloat() }
            ins
        }
        setContentView(view)
        if (Build.VERSION.SDK_INT >= 33)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { view.queueEvent { game.back() } }
    }

    private fun post(kind: Int, id: Int, x: Float, y: Float) = view.queueEvent { game.touch(kind, id, x, y) }

    private fun openPolicy() = runOnUiThread {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/proobker/duskbrood/blob/main/docs/privacy-policy.md")))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No browser found", Toast.LENGTH_LONG).show()
        }
    }

    private fun buzz(kind: Int) = runOnUiThread { view.performHapticFeedback(kind) }

    @SuppressLint("GestureBackNavigation") // Android 13+ uses the callback registered in onCreate
    @Deprecated("Used below Android 13")
    override fun onBackPressed() = view.queueEvent { game.back() }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) hideBars()
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else view.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    override fun onPause() {
        view.queueEvent { game.background() }
        audio.pause()
        view.onPause()
        super.onPause()
    }

    override fun onResume() { super.onResume(); view.onResume(); audio.resume() }
    override fun onDestroy() { audio.release(); super.onDestroy() }
}
