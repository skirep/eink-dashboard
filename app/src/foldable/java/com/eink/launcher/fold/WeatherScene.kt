package com.eink.launcher.fold

import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.animation.ValueAnimator
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.*

/** A continuous, procedural panorama. Weather always comes from the fixed Cabrils cache. */
internal class WeatherScene(
    context: Context,
    private val code: Int,
    private val night: Boolean,
    private val motion: Boolean,
    private val unfold: Boolean = false,
    val wallpaper: Bitmap? = null,
    private val weatherOverlay: Boolean = true,
    private val nightArtwork: Boolean = false,
    private val ultra: Boolean = false
) : FrameLayout(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val imageBounds = RectF()
    private val sourceBounds = Rect()
    private val wet = code in 51..67 || code in 80..82 || code >= 95
    private val snow = code in 71..77 || code in 85..86
    private val cloudy = code >= 2
    private val known = code >= 0
    private val top = when { !known -> 0xff101c38; night -> 0xff091126; wet || snow -> 0xff203447; else -> 0xff123b63 }.toInt()
    private val horizon = when { !known -> 0xff243652; night -> 0xff34456b; wet || snow -> 0xff648084; else -> 0xffc58a72 }.toInt()
    private var skyGradient: Shader? = null
    private var glowGradient: Shader? = null
    private var cloudGradient: Shader? = null
    private var edgeGradient: Shader? = null
    private val terrain = Array(4) { Path() }
    private val terrainGradients = arrayOfNulls<Shader>(4)
    private val photoFilter = if (wallpaper != null && weatherOverlay && known) {
        val matrix = ColorMatrix().apply { setSaturation(if (wet || snow || cloudy) .55f else 1f) }
        val light = when { night && nightArtwork -> floatArrayOf(1f, 1f, 1f); night -> floatArrayOf(.40f, .48f, .65f); wet || snow -> floatArrayOf(.65f, .76f, .85f); cloudy -> floatArrayOf(.82f, .88f, .95f); else -> floatArrayOf(1f, 1f, 1f) }
        matrix.postConcat(ColorMatrix(floatArrayOf(light[0],0f,0f,0f,0f, 0f,light[1],0f,0f,0f, 0f,0f,light[2],0f,0f, 0f,0f,0f,1f,0f)))
        ColorMatrixColorFilter(matrix)
    } else null
    override fun onSizeChanged(width: Int, height: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(width, height, oldw, oldh)
        if (width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        skyGradient = LinearGradient(0f, 0f, w * .55f, h, intArrayOf(top, horizon, 0xff102a38.toInt()), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
        val r = min(w, h) * .075f
        glowGradient = RadialGradient(w * .79f, h * .22f, r * 4.5f, intArrayOf(if (night) 0x6084adff else 0x70ffd6a2, 0x00ffd6a2), null, Shader.TileMode.CLAMP)
        cloudGradient = RadialGradient(0f, 0f, w * .48f, intArrayOf(if (night) 0x305f7395 else 0x509fbac4, 0x009fbac4), null, Shader.TileMode.CLAMP)
        edgeGradient = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x8c060d1b.toInt(), 0x18060d1b, 0xb3060d1b.toInt()), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
        for (layer in 0..3) {
            val base = h * (.51f + layer * .115f)
            terrain[layer].apply {
                reset(); moveTo(-w * .1f, h * 1.2f); lineTo(-w * .1f, base)
                for (j in 0..40) {
                    val wave = sin(j * .14 + layer * 1.7) * .055 + sin(j * .37 + layer) * .022
                    lineTo(-w * .1f + w * 1.2f * j / 40f, base + (wave * h).toFloat())
                }
                lineTo(w * 1.1f, h * 1.2f); close()
            }
            terrainGradients[layer] = LinearGradient(0f, base - h * .08f, 0f, h,
                intArrayOf(when(layer) { 0 -> 0xff456778; 1 -> 0xff244c5b; 2 -> 0xff13323e; else -> 0xff081b29 }.toInt(), 0xff07101e.toInt()), null, Shader.TileMode.CLAMP)
        }
    }
    private val born = SystemClock.uptimeMillis()
    private var touchX = 0f
    private var touchY = 0f
    private var driftX = 0f
    private var driftY = 0f
    private var running = false
    private var pageActive = true
    private var lastTouch = born
    fun setPageActive(active: Boolean) { pageActive = active; syncMotion() }
    private val frame = object : Runnable {
        override fun run() {
            if (!running) return
            if (!canMove()) { running = false; invalidate(); return }
            driftX += (touchX - driftX) * .065f
            driftY += (touchY - driftY) * .065f
            invalidate()
            val interacting = SystemClock.uptimeMillis() - lastTouch < 1400L
            postDelayed(this, if (ultra && interacting) 16L else if (interacting || wet || snow) 50L else 200L)
        }
    }
    init { setWillNotDraw(false); setBackgroundColor(MetroStyle.background) }
    private fun canMove() = pageActive && motion && !(context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode &&
        (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
    private fun syncMotion() {
        removeCallbacks(frame)
        running = isAttachedToWindow && windowVisibility == VISIBLE && hasWindowFocus() && canMove()
        if (running) post(frame)
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); syncMotion() }
    override fun onDetachedFromWindow() { running = false; removeCallbacks(frame); super.onDetachedFromWindow() }
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) { super.onWindowFocusChanged(hasWindowFocus); syncMotion() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); syncMotion() }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (canMove()) {
            lastTouch = SystemClock.uptimeMillis()
            touchX = if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) 0f else event.x / width.coerceAtLeast(1) - .5f
            touchY = if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) 0f else event.y / height.coerceAtLeast(1) - .5f
        }
        return super.dispatchTouchEvent(event)
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (width == 0 || height == 0) return
        p.alpha = 255
        val moving = canMove()
        val t = if (moving) (SystemClock.uptimeMillis() % 360000L) / 1000f else 0f
        val reveal = if (moving && unfold) (1f - ((SystemClock.uptimeMillis() - born) / 950f).coerceIn(0f, 1f)).pow(3) else 0f
        val w = width.toFloat(); val h = height.toFloat()
        val backdrop = wallpaper ?: if (known) WeatherBackdrop.image(context) else null
        if (backdrop == null) {
        p.alpha = 255; p.shader = skyGradient
        c.drawPaint(p); p.shader = null
        }
        c.save()
        c.translate(driftX * w * .025f, driftY * h * .015f)
        c.scale(1.04f + reveal * .14f, 1.04f + reveal * .14f, w * .58f, h * .42f)
        backdrop?.let { image ->
            val source = sourceBounds.apply {
                if (wallpaper == null) {
                    val index = WeatherBackdrop.quadrant(code, night)
                    val hw = image.width / 2; val hh = image.height / 2
                    val x = index % 2 * hw; val y = index / 2 * hh
                    set(x + 2, y + 2, x + hw - 2, y + hh - 2)
                } else set(0, 0, image.width, image.height)
            }
            val scale = max(w / source.width(), h / source.height())
            val iw = source.width() * scale; val ih = source.height() * scale
            imageBounds.set((w - iw) / 2f, (h - ih) / 2f, (w + iw) / 2f, (h + ih) / 2f)
            imagePaint.colorFilter = photoFilter
            c.drawBitmap(image, source, imageBounds, imagePaint)
            if (weatherOverlay && known) {
                p.color = if (night) 0x55101a38 else 0x151a3549
                c.drawRect(0f, 0f, w, h, p)
            }
        }
        val atmosphere = wallpaper == null || weatherOverlay
        if (known && atmosphere) {
            val sx = w * .79f; val sy = h * .22f; val r = min(w, h) * .075f
            p.alpha = 255; p.shader = glowGradient
            c.drawCircle(sx, sy, r * 4.5f, p); p.shader = null
            if (backdrop == null && code <= 2) {
                p.color = if (night) 0xffe3edff.toInt() else 0xffffe3b2.toInt(); c.drawCircle(sx, sy, r, p)
                if (night) { p.color = top; c.drawCircle(sx + r * .40f, sy - r * .28f, r * .87f, p) }
            }
            if (night && !cloudy) for (i in 0..44) {
                p.color = Color.argb(70 + i % 100, 218, 234, 255)
                c.drawCircle(w * ((i * .618034f) % 1f), h * ((i * .1732f) % .55f), 1f + i % 3, p)
            }
        }
        // Long translucent cloud bands, each drifting at a different speed.
        if (atmosphere && (cloudy || !known)) for (i in 0..6) {
            val x = w * (((i * .31f + t * (.0009f + i * .00015f)) % 1.7f) - .35f)
            val y = h * (.12f + i * .067f)
            p.alpha = 255; p.shader = cloudGradient
            c.save(); c.translate(x, y); c.scale(1.8f, .24f)
            c.drawCircle(0f, 0f, w * .48f, p); c.restore()
        }
        p.shader = null
        // Layered coastal relief, deliberately stylised rather than a claimed geographic map.
        if (backdrop == null) for (layer in 0..3) {
            p.alpha = 255; p.shader = terrainGradients[layer]
            c.save(); c.translate(driftX * layer * 12f + reveal * (layer - 1) * w * .08f, driftY * layer * 7f)
            c.drawPath(terrain[layer], p); c.restore()
        }
        p.shader = null
        if (atmosphere && (wet || snow)) {
            p.strokeWidth = resources.displayMetrics.density * .65f
            for (i in 0 until if (snow) 48 else 70) {
                val x = w * ((i * .618034f + if(snow) sin(t * .18f + i) * .015f else -t * .02f).let { it - floor(it) })
                val y = h * ((i * .137f + t * if(snow) .018f else .21f).let { it - floor(it) })
                p.color = if (snow) 0x89e4f5ff.toInt() else 0x438fd5e9
                if (snow) c.drawCircle(x, y, 1.5f + i % 3, p) else c.drawLine(x, y, x - w * .008f, y + h * .025f, p)
            }
        }
        c.restore()
        // Text contrast and OLED-friendly edges over every condition.
        p.alpha = 255; p.shader = edgeGradient
        c.drawRect(0f, 0f, w, h, p); p.shader = null
    }
}
