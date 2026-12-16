package com.limelight.binding.input.virtual_keyboard

import androidx.core.graphics.withClip
import androidx.core.util.containsValue
import androidx.core.util.size
import androidx.core.view.isVisible

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import android.util.SparseArray
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class KeyboardInputSource { Touch, Mouse, Gamepad }

class VirtualKeyboardOverlay(
    context: Context,
    private val sendKey: KeySender,
) : FrameLayout(context) {
    fun interface KeySender {
        fun send(keyCode: Int, down: Boolean)
    }

    private val store = KeyboardLayoutStore(context)
    private var layout: KeyboardLayout? = null
    private val visibleLayers = mutableMapOf<String, Boolean>()
    private val held = mutableMapOf<String, Set<Int>>()
    private val swipeOrigins = SparseArray<KeyView>()
    private val swipedKeys = SparseArray<KeyView>()
    private var source = KeyboardInputSource.Touch
    private var cursorCaptured = true
    private var hasSwipeKeys = false
    private var editing = false
    private var editLayers: Set<String>? = null

    init {
        isMotionEventSplittingEnabled = true
        reloadLayout()
    }

    private fun updateLayout(next: KeyboardLayout) {
        if (layout == next) return
        val previousLayers = visibleLayers.toMap()
        val originalLayers = layout?.layers?.associate { it.id to it.visible }.orEmpty()
        val sameLayout = layout?.id == next.id
        layout = next
        visibleLayers.clear()
        hasSwipeKeys = false
        val views = (0 until childCount).associate { index ->
            (getChildAt(index) as KeyView).let { it.key.id to it }
        }
        var position = 0
        next.layers.forEach { layer ->
            visibleLayers[layer.id] = previousLayers[layer.id]
                ?.takeIf { sameLayout && originalLayers[layer.id] == layer.visible } ?: layer.visible
            layer.keys.forEach { key ->
                val view = views[key.id] ?: KeyView(layer, key)
                view.update(layer, key)
                if (indexOfChild(view) != position) {
                    if (view.parent == this) removeView(view)
                    addView(view, position)
                }
                position++
                hasSwipeKeys = hasSwipeKeys || view.swipeKey
            }
        }
        if (position < childCount) removeViews(position, childCount - position)
        requestLayout()
        updateVisibility()
    }

    fun reloadLayout() {
        releaseAll()
        updateLayout(store.active())
    }

    internal fun editLayout(layout: KeyboardLayout) = updateLayout(layout)

    internal fun setEditingMode(edit: Boolean) {
        releaseAll()
        editing = edit
        updateVisibility()
    }

    internal fun finishEditing(saved: KeyboardLayout, layerVisibility: Map<String, Boolean>) {
        updateLayout(saved)
        visibleLayers.putAll(layerVisibility)
        showEditLayers(null)
        setEditingMode(false)
    }

    internal fun currentLayout() = checkNotNull(layout)

    internal fun currentLayerVisibility() = visibleLayers.toMap()

    internal fun editableKeys(selectedLayer: String? = null): List<Pair<String, VirtualKey>> =
        (0 until childCount).mapNotNull { index ->
            val view = getChildAt(index) as KeyView
            if (view.layer.id == selectedLayer || isShownInStream(view)) view.layer.id to view.key else null
        }

    internal fun showEditLayers(ids: Set<String>?) {
        if (editLayers == ids) return
        editLayers = ids
        updateVisibility()
    }

    fun setInputSource(source: KeyboardInputSource) {
        if (this.source == source) return
        this.source = source
        updateVisibility()
    }

    fun setCursorCaptured(captured: Boolean) {
        if (cursorCaptured == captured) return
        cursorCaptured = captured
        updateVisibility()
    }

    fun setShown(shown: Boolean) {
        if (!shown) releaseAll()
        visibility = if (shown) VISIBLE else GONE
    }

    fun releaseAll() {
        val keys = held.values.flatten().distinct().reversed()
        held.clear()
        swipeOrigins.clear()
        swipedKeys.clear()
        keys.forEach { sendKey.send(it, false) }
        for (index in 0 until childCount) (getChildAt(index) as KeyView).reset()
    }

    private fun matches(visibility: KeyVisibility) = when (visibility) {
        KeyVisibility.Always -> true
        KeyVisibility.TouchOnly -> source == KeyboardInputSource.Touch
        KeyVisibility.MouseOnly -> source == KeyboardInputSource.Mouse
        KeyVisibility.GamepadOnly -> source == KeyboardInputSource.Gamepad
        KeyVisibility.CursorCaptured -> cursorCaptured
        KeyVisibility.CursorFree -> !cursorCaptured
    }

    private fun isShownInStream(view: KeyView): Boolean {
        val layer = view.layer
        return view.key.hasInput() && visibleLayers[layer.id] == true &&
            matches(layer.visibility) && matches(view.key.visibility) &&
            !(layer.hideWithMouse && source == KeyboardInputSource.Mouse) &&
            !(layer.hideWithGamepad && source == KeyboardInputSource.Gamepad)
    }

    private fun updateVisibility() {
        for (index in 0 until childCount) {
            val child = getChildAt(index) as KeyView
            val show = if (editing && editLayers != null) child.layer.id in editLayers!! else isShownInStream(child)
            if (!show && child.isVisible) {
                child.visibility = INVISIBLE
                for (index in swipeOrigins.size - 1 downTo 0) {
                    if (swipeOrigins.valueAt(index) == child) swipeOrigins.removeAt(index)
                }
                for (index in swipedKeys.size - 1 downTo 0) {
                    if (swipedKeys.valueAt(index) == child) swipedKeys.removeAt(index)
                }
                if (child.swipeKey) {
                    child.refreshSwipePress()
                } else {
                    child.reset()
                    setKeys(child.key.id, emptyList())
                }
            }
            child.visibility = if (show) VISIBLE else INVISIBLE
        }
    }

    private fun applyLayerBindings(key: VirtualKey) {
        if (key.layerBindings.isEmpty()) return
        key.layerBindings.forEach { (id, action) ->
            visibleLayers[id] = when (action) {
                LayerAction.Toggle -> visibleLayers[id] != true
                LayerAction.Show -> true
                LayerAction.Hide -> false
            }
        }
        updateVisibility()
    }

    private fun setKeys(id: String, keys: List<Int>) {
        val previouslyHeld = held.values.flatten().toSet()
        if (keys.isEmpty()) held.remove(id) else held[id] = keys.toSet()
        val nowHeld = held.values.flatten().toSet()
        (previouslyHeld - nowHeld).reversed().forEach { sendKey.send(it, false) }
        (nowHeld - previouslyHeld).forEach { sendKey.send(it, true) }
    }

    private fun moveSwipe(pointer: Int, origin: KeyView, x: Float, y: Float) {
        val target = (childCount - 1 downTo 0).firstNotNullOfOrNull { index ->
            (getChildAt(index) as KeyView).takeIf {
                it.isVisible && it.contains(x - it.left, y - it.top)
            }
        }?.takeIf { it.swipeKey && it != origin }
        if (swipedKeys[pointer] == target) return
        releaseSwipe(pointer)
        if (target == null || target.visibility != VISIBLE) return
        swipedKeys.put(pointer, target)
        target.refreshSwipePress()
    }

    private fun releaseSwipe(pointer: Int) {
        val target = swipedKeys[pointer] ?: return
        swipedKeys.remove(pointer)
        target.refreshSwipePress()
    }

    private fun finishSwipe(pointer: Int) {
        releaseSwipe(pointer)
        val origin = swipeOrigins[pointer] ?: return
        swipeOrigins.remove(pointer)
        origin.refreshSwipePress()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        for (index in 0 until childCount) {
            val child = getChildAt(index) as KeyView
            val bounds = child.key.bounds(width.toFloat(), height.toFloat(), resources.displayMetrics.density)
            child.measure(MeasureSpec.makeMeasureSpec(bounds.width().roundToInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(bounds.height().roundToInt(), MeasureSpec.EXACTLY))
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (index in 0 until childCount) {
            val child = getChildAt(index) as KeyView
            val bounds = child.key.bounds(width.toFloat(), height.toFloat(), resources.displayMetrics.density)
            val left = bounds.left.roundToInt()
            val top = bounds.top.roundToInt()
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    override fun onDetachedFromWindow() {
        releaseAll()
        super.onDetachedFromWindow()
    }

    private inner class KeyView(var layer: KeyboardLayer, var key: VirtualKey) : View(context) {
        private val artwork = KeyboardKeyArtwork()
        private val bounds = RectF()
        private val hitRegion = Region()
        private val hitPath = Path()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            updateHitRegion(w, h)
        }

        private fun updateHitRegion(w: Int, h: Int) {
            bounds.set(0f, 0f, w.toFloat(), h.toFloat())
            key.style.setOutline(hitPath, bounds, resources.displayMetrics.density)
            hitRegion.setPath(hitPath, Region(0, 0, w, h))
        }

        fun contains(x: Float, y: Float) =
            x >= 0 && y >= 0 && hitRegion.contains(x.toInt(), y.toInt())
        private var pointer = -1
        private val swipePointers = mutableSetOf<Int>()
        private var toggled = false
        private var knobX = 0f
        private var knobY = 0f
        private var changedDirection = emptyList<Int>()

        init {
            updateDescription()
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        fun update(layer: KeyboardLayer, key: VirtualKey) {
            this.layer = layer
            if (this.key == key) return
            this.key = key
            updateDescription()
            updateHitRegion(width, height)
            invalidate()
        }

        private fun updateDescription() {
            contentDescription = key.label.ifBlank {
                key.keys.joinToString(" + ") { code ->
                    VirtualMouseBinding.fromCode(code)?.let { context.getString(it.label) } ?: keyboardCodeName(code)
                }
            }
        }

        fun reset() {
            releaseSwipe(pointer)
            pointer = -1
            swipePointers.forEach(::finishSwipe)
            swipePointers.clear()
            toggled = false
            knobX = 0f
            knobY = 0f
            changedDirection = emptyList()
            isPressed = false
            invalidate()
        }

        fun refreshSwipePress() {
            val pressed = swipeOrigins.containsValue(this) || swipedKeys.containsValue(this)
            if (pressed == isPressed) return
            isPressed = pressed
            invalidate()
            setKeys(key.id, if (pressed) key.keys else emptyList())
            if (pressed) applyLayerBindings(key)
        }

        override fun onDraw(canvas: Canvas) {
            artwork.draw(canvas, key, bounds,
                resources.displayMetrics.density, isPressed || toggled, knobX, knobY)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (editing || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
            if (swipeKey) return onSwipeTouch(event)
            val index = event.actionIndex
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (pointer != -1) return true
                    if (!contains(event.getX(index), event.getY(index))) return false
                    pointer = event.getPointerId(index)
                    isPressed = true
                    if (key.stick?.trigger == StickTrigger.Touch) moveStick(event.getX(index), event.getY(index))
                    if (key.stick == null && key.trigger == KeyTrigger.Hold) {
                        setKeys(key.id, key.keys)
                        applyLayerBindings(key)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val active = event.findPointerIndex(pointer)
                    if (active >= 0) {
                        if (key.stick != null) {
                            moveStick(event.getX(active), event.getY(active))
                        } else if (hasSwipeKeys && key.trigger != KeyTrigger.Toggle) {
                            moveSwipeThroughSamples(event, pointer, active) { pointer != -1 }
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(index) == pointer) {
                    releaseSwipe(pointer)
                    pointer = -1
                    isPressed = false
                    knobX = 0f
                    knobY = 0f
                    changedDirection = emptyList()
                    if (key.stick != null || key.trigger == KeyTrigger.Hold) setKeys(key.id, emptyList())
                    else if ((event.flags and MotionEvent.FLAG_CANCELED) == 0 &&
                        contains(event.getX(index), event.getY(index))) performClick()
                }
                MotionEvent.ACTION_CANCEL -> {
                    reset()
                    setKeys(key.id, emptyList())
                }
            }
            invalidate()
            return true
        }

        val swipeKey get() = key.stick == null && key.trigger == KeyTrigger.Swipe

        private fun onSwipeTouch(event: MotionEvent): Boolean {
            val index = event.actionIndex
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (!contains(event.getX(index), event.getY(index))) return swipePointers.isNotEmpty()
                    val id = event.getPointerId(index)
                    swipePointers.add(id)
                    swipeOrigins.put(id, this)
                    refreshSwipePress()
                }
                MotionEvent.ACTION_MOVE -> swipePointers.toList().forEach { id ->
                    val active = event.findPointerIndex(id)
                    if (active >= 0) moveSwipeThroughSamples(event, id, active) { id in swipePointers }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val id = event.getPointerId(index)
                    if (swipePointers.remove(id)) finishSwipe(id)
                }
                MotionEvent.ACTION_CANCEL -> reset()
            }
            return true
        }

        private inline fun moveSwipeThroughSamples(event: MotionEvent, id: Int, index: Int, active: () -> Boolean) {
            for (sample in 0 until event.historySize) {
                if (!active()) return
                moveSwipe(id, this, left + event.getHistoricalX(index, sample), top + event.getHistoricalY(index, sample))
            }
            if (active()) moveSwipe(id, this, left + event.getX(index), top + event.getY(index))
        }

        override fun performClick(): Boolean {
            super.performClick()
            if (key.trigger == KeyTrigger.Toggle) {
                toggled = !toggled
                setKeys(key.id, if (toggled) key.keys else emptyList())
            } else {
                setKeys(key.id, key.keys)
                setKeys(key.id, emptyList())
            }
            applyLayerBindings(key)
            invalidate()
            return true
        }

        private fun moveStick(x: Float, y: Float) {
            val stick = key.stick ?: return
            val radius = min(width, height) / 2f
            if (radius <= 0f) return
            val dx = (x - width / 2f) / radius
            val dy = (y - height / 2f) / radius
            val length = hypot(dx, dy)
            val knobTravel = radius * (1 - stick.knobSize) / length.coerceAtLeast(1f)
            knobX = dx * knobTravel
            knobY = dy * knobTravel
            val direction = if (length <= stick.deadZone) emptyList() else stick.keysAt(dx, dy, length)
            if (changedDirection != direction) {
                changedDirection = direction
                setKeys(key.id, direction)
            }
        }
    }
}

private fun KeyStick.keysAt(x: Float, y: Float, length: Float): List<Int> {
    val horizontal = abs(x) >= length * .383f
    val vertical = abs(y) >= length * .383f
    val horizontalKeys = if (x < 0) left else right
    val verticalKeys = if (y < 0) up else down
    if (!horizontal) return verticalKeys
    if (!vertical) return horizontalKeys

    val diagonal = when {
        x < 0 && y < 0 -> StickDiagonal.UpLeft
        x < 0 -> StickDiagonal.DownLeft
        y < 0 -> StickDiagonal.UpRight
        else -> StickDiagonal.DownRight
    }
    return diagonals[diagonal] ?: horizontalKeys + verticalKeys
}

internal fun VirtualKey.bounds(width: Float, height: Float, density: Float): RectF {
    fun scale(value: Float, reference: SizeReference) = when (reference) {
        SizeReference.Dp -> value * density
        SizeReference.ScreenWidth -> value * width
        SizeReference.ScreenHeight -> value * height
    }
    val w = scale(size.width, size.widthReference).coerceIn(0f, width)
    val h = scale(size.height, size.heightReference).coerceIn(0f, height)
    val left = x * (width - w)
    val top = y * (height - h)
    return RectF(left, top, left + w, top + h)
}

internal class KeyboardKeyArtwork {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val textBounds = Rect()
    private val drawBounds = RectF()
    private val knob = RectF()
    private val radii = FloatArray(8)

    fun draw(
        canvas: Canvas, key: VirtualKey, bounds: RectF, density: Float,
        pressed: Boolean = false, knobX: Float = 0f, knobY: Float = 0f,
    ) {
        val style = key.style
        val border = style.borderWidth * density
        drawBounds.set(bounds)
        drawBounds.inset(border / 2, border / 2)
        if (drawBounds.isEmpty) return
        style.setOutline(path, drawBounds, density, radii = radii)
        paint.style = Paint.Style.FILL
        paint.color = if (pressed && key.stick == null) style.pressed else style.background
        canvas.drawPath(path, paint)
        if (border > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = border
            paint.color = style.border
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        val stick = key.stick
        if (stick != null) {
            val half = min(drawBounds.width(), drawBounds.height()) * stick.knobSize / 2f
            val x = drawBounds.centerX() + knobX
            val y = drawBounds.centerY() + knobY
            knob.set(x - half, y - half, x + half, y + half)
            style.setOutline(path, knob, density, stick.knobShape, stick.knobRadiusPercent ?: 16f, radii)
            paint.color = style.pressed
            canvas.drawPath(path, paint)
            return
        }
        if (key.label.isBlank()) return
        val padding = 4 * density
        paint.color = style.text
        paint.typeface = if (style.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.textSize = style.textSize * density
        val measured = paint.measureText(key.label)
        paint.getTextBounds(key.label, 0, key.label.length, textBounds)
        val fitWidth = if (measured > 0) (drawBounds.width() - padding * 2) / measured else 1f
        val fitHeight = if (textBounds.height() > 0) drawBounds.height() / textBounds.height() else 1f
        val fit = min(fitWidth, fitHeight).coerceAtMost(1f)
        if (fit <= 0f) return
        if (fit < 1f) {
            paint.textSize *= fit
            paint.getTextBounds(key.label, 0, key.label.length, textBounds)
        }
        paint.textAlign = when (style.alignment) {
            KeyAlignment.Left -> Paint.Align.LEFT
            KeyAlignment.Center -> Paint.Align.CENTER
            KeyAlignment.Right -> Paint.Align.RIGHT
        }
        val x = when (paint.textAlign) {
            Paint.Align.LEFT -> drawBounds.left + padding
            Paint.Align.CENTER -> drawBounds.centerX()
            Paint.Align.RIGHT -> drawBounds.right - padding
        }
        canvas.withClip(path) {
            drawText(key.label, x, drawBounds.centerY() - textBounds.exactCenterY(), paint)
        }
    }

}

private fun KeyStyle.setOutline(
    path: Path, rect: RectF, density: Float, outline: KeyShape = shape, cornerPercent: Float? = null, radii: FloatArray = FloatArray(8),
) {
    path.rewind()
    when (outline) {
        KeyShape.Oval -> path.addOval(rect, Path.Direction.CW)
        KeyShape.Rectangle -> path.addRect(rect, Path.Direction.CW)
        KeyShape.Rounded -> {
            val limit = min(rect.width(), rect.height())
            val scale = if (relativeCorners || cornerPercent != null) limit / 100f else density
            for (i in radii.indices) radii[i] = ((cornerPercent ?: corners[i / 2]) * scale).coerceIn(0f, limit)
            path.addRoundRect(rect, radii, Path.Direction.CW)
        }
    }
}
