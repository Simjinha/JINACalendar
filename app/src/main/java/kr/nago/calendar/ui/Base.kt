package kr.nago.calendar.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kr.nago.calendar.data.Store
import kr.nago.calendar.theme.Look
import kr.nago.calendar.theme.Theme

/** 모든 화면의 바탕: 테마, 시스템 여백, 아래에서 올라오는 시트, 짧은 안내 */
abstract class Base : Activity() {
    lateinit var kit: Kit
    protected lateinit var root: FrameLayout
    /** 시트가 열리면 흐려지는 부분 */
    protected lateinit var stage: FrameLayout
    private lateinit var over: FrameLayout
    protected var insetTop = 0; protected var insetBottom = 0; private var ime = 0
    private val sheets = ArrayList<Sheet>()
    val ui = Handler(Looper.getMainLooper())
    private var themeKey = ""
    /** 바탕이 비치는 창(빠른 입력)인지 */
    protected open val floating = false

    private val onStore: () -> Unit = { ui.post { if (!isDestroyed) onData() } }
    protected open fun onData() {}
    protected abstract fun build()
    protected open fun onInsets() {}

    private fun keyNow() = Theme.app(this).let { "${it.style}${it.dark}${it.pri}" }

    override fun onCreate(s: Bundle?) {
        val p = Theme.app(this); themeKey = keyNow()
        if (!floating) setTheme(if (p.dark) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar)
        super.onCreate(s)
        kit = Kit(this, p)
        window.apply {
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS); statusBarColor = Color.TRANSPARENT; navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) { isNavigationBarContrastEnforced = false; isStatusBarContrastEnforced = false }
            if (Build.VERSION.SDK_INT >= 28) attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        root = FrameLayout(this).apply { clipChildren = false }
        stage = FrameLayout(this).apply { clipChildren = false }
        over = FrameLayout(this).apply { clipChildren = false }
        root.addView(stage, FILL, FILL); root.addView(over, FILL, FILL)
        if (!floating) stage.addView(SkyView(this, kit.pen), FILL, FILL)
        setContentView(root)
        edgeToEdge(p.dark)
        root.setOnApplyWindowInsetsListener { _, i -> insets(i); i }
        build()
        Store.listen(onStore)
    }

    @Suppress("DEPRECATION")
    private fun edgeToEdge(dark: Boolean) {
        val lightIcons = dark || floating
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (lightIcons) 0 else m, m)
        } else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            if (lightIcons) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    @Suppress("DEPRECATION")
    private fun insets(i: WindowInsets) {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); insetTop = b.top; insetBottom = b.bottom
            ime = i.getInsets(WindowInsets.Type.ime()).bottom
        } else { insetTop = i.systemWindowInsetTop; insetBottom = minOf(i.systemWindowInsetBottom, i.stableInsetBottom); ime = i.systemWindowInsetBottom.takeIf { it > i.stableInsetBottom } ?: 0 }
        onInsets(); sheets.forEach { it.place() }
    }

    override fun onResume() { super.onResume(); if (keyNow() != themeKey) recreate() }
    override fun onDestroy() { Store.unlisten(onStore); super.onDestroy() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); if (keyNow() != themeKey) recreate() }

    // ── 시트 ──
    @SuppressLint("ClickableViewAccessibility")
    inner class Sheet(private val onClose: () -> Unit, live: Boolean, fill: LinearLayout.(Sheet) -> Unit) {
        private val shade = View(this@Base).apply { setBackgroundColor(if (kit.p.dark) 0x80000000.toInt() else 0x59222F42) }
        val body = kit.column()
        private val scroll = object : ScrollView(this@Base) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec((View.MeasureSpec.getSize(h)), View.MeasureSpec.AT_MOST))
        }.apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; isFillViewport = false; addView(body) }
        private val grip = FrameLayout(this@Base).apply { addView(View(this@Base).apply { background = android.graphics.drawable.GradientDrawable().apply { setColor(Theme.alpha(kit.p.soft, .45f)); cornerRadius = kit.pen.dp(3f) } }, FrameLayout.LayoutParams(kit.dp(38), kit.dp(5), Gravity.CENTER)) }
        private val box = kit.column { background = SheetBg(kit); isClickable = true; add(grip, FILL, kit.dp(24)); add(scroll, FILL, WRAP, 1f) }
        private var open = true
        /** 일정이 바뀌면 저절로 다시 그린다. 글자를 적는 시트에는 쓰지 않는다 */
        var refill: (() -> Unit)? = null; private set
        var again: () -> Unit = {}; private set

        init {
            shade.setOnClickListener { close() }
            over.addView(shade, FILL, FILL)
            over.addView(box, FrameLayout.LayoutParams(FILL, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            sheets += this
            body.setPadding(kit.dp(20), kit.dp(4), kit.dp(20), kit.dp(20)); body.fill(this); again = { body.removeAllViews(); body.fill(this) }; if (live) refill = again
            place(); blur()
            shade.alpha = 0f; shade.animate().alpha(1f).setDuration(180).start()
            box.translationY = kit.pen.dp(420f); box.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
            // 손잡이를 끌어내려 닫기
            var y0 = 0f; val slop = ViewConfiguration.get(this@Base).scaledTouchSlop
            grip.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> y0 = e.rawY
                    MotionEvent.ACTION_MOVE -> box.translationY = maxOf(0f, e.rawY - y0)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (e.rawY - y0 > kit.dp(90) || e.rawY - y0 < slop && e.actionMasked == MotionEvent.ACTION_UP) close() else box.animate().translationY(0f).setDuration(160).start()
                }
                true
            }
        }

        fun place() {
            val lp = box.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = insetTop + kit.dp(28); lp.bottomMargin = 0
            lp.width = if (resources.configuration.screenWidthDp > 640) kit.dp(560) else FILL
            box.setPadding(0, 0, 0, maxOf(ime, insetBottom)); box.layoutParams = lp
        }

        fun close() {
            if (!open) return
            open = false; sheets -= this; hideKeys(); blur(); onClose()
            shade.animate().alpha(0f).setDuration(150).start()
            box.animate().translationY(box.height.toFloat().coerceAtLeast(1f)).setDuration(190).withEndAction { over.removeView(shade); over.removeView(box) }.start()
        }
    }

    fun sheet(onClose: () -> Unit = {}, live: Boolean = false, fill: LinearLayout.(Sheet) -> Unit) = Sheet(onClose, live, fill)
    protected val topSheet get() = sheets.lastOrNull()
    protected fun refillSheets() = sheets.toList().forEach { it.refill?.invoke() }

    private fun blur() {
        if (Build.VERSION.SDK_INT < 31 || floating) return
        val r = kit.pen.dp(14f)
        stage.setRenderEffect(if (sheets.isEmpty()) null else RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP))
    }

    @Deprecated("") override fun onBackPressed() { val s = topSheet; if (s != null) s.close() else if (!onBack()) @Suppress("DEPRECATION") super.onBackPressed() }
    protected open fun onBack() = false

    fun showKeys(v: View) { v.requestFocus(); v.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(v, 0) }, 220) }
    fun hideKeys() { currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() } }

    // ── 짧은 안내 ──
    private var toast: View? = null
    fun toast(msg: String, undo: (() -> Unit)? = null) {
        toast?.let { root.removeView(it) }
        val v = kit.row {
            background = PanelBg(kit.pen, Look.BUTTON, kit.pen.dp(24f), primary = true); setPadding(kit.dp(18), kit.dp(4), kit.dp(if (undo != null) 8 else 18), kit.dp(4)); minimumHeight = kit.dp(48)
            add(kit.text(msg, 15f, 600, kit.p.onPri), WRAP, WRAP, 1f)
            if (undo != null) add(kit.link("되돌리기", kit.p.onPri) { toast?.let { root.removeView(it) }; toast = null; undo() }, WRAP, WRAP, l = kit.dp(8))
        }
        val lp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { setMargins(kit.dp(20), 0, kit.dp(20), maxOf(ime, insetBottom) + kit.dp(if (floating) 20 else 96)) }
        root.addView(v, lp); toast = v
        v.alpha = 0f; v.animate().alpha(1f).setDuration(150).start()
        ui.postDelayed({ if (toast === v) { root.removeView(v); toast = null } }, if (undo != null) 6000 else 3500)
    }
}

/** 시트 배경. 위쪽 모서리만 둥글다 */
class SheetBg(private val k: Kit) : android.graphics.drawable.Drawable() {
    override fun draw(c: android.graphics.Canvas) {
        val r = android.graphics.RectF(bounds); val rad = k.pen.dp(k.p.radius + 4)
        c.save(); c.clipRect(r.left, r.top - k.pen.dp(40f), r.right, r.bottom)
        r.bottom += rad * 1.5f
        c.drawRoundRect(r, rad, rad, k.pen.fill(k.p.sheet))
        val i = k.pen.dp(.5f); r.inset(i, i); c.drawRoundRect(r, rad, rad, k.pen.stroke(k.p.edge, k.pen.dp(1f)))
        c.restore()
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: android.graphics.ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
