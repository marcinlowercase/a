package marcinlowercase.a

import android.content.Context
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import org.mozilla.geckoview.GeckoView
import java.util.Collections
import java.util.WeakHashMap

class SafeGeckoView(context: Context) : GeckoView(context) {
    var allowInputConnection = true
    private var suppressFocusRequest = false
    var shouldKeepSessionActive: (() -> Boolean)? = null
    var onImeAnimationStateChanged: ((Int) -> Unit)? = null
    var onPreImeKeyEvent: ((KeyEvent) -> Boolean)? = null
    var shouldSuppressPointerIcon: ((winX: Float, winY: Float) -> Boolean)? = null
    private val pointerWindowLocation = IntArray(2)
    private var activeImeAnimCount = 0
    private var lastWindowVisibility = VISIBLE
    private var isUserPointerActive = false
    private var hasFrameSinceWake = false
    private var forwardedUpdateForSurface = false
    private var pendingWakeRunnables: MutableList<Runnable>? = null
    private lateinit var observedHolders: MutableSet<SurfaceHolder>
    private lateinit var observedTextureViews: MutableSet<TextureView>

    private inner class WrappedSurfaceTextureListener(
        private val original: TextureView.SurfaceTextureListener
    ) : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            forwardedUpdateForSurface = false
            original.onSurfaceTextureAvailable(surface, width, height)
            wakeCompositor(preserveExternalFocus = true)
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            forwardedUpdateForSurface = false
            original.onSurfaceTextureSizeChanged(surface, width, height)
            wakeCompositor(preserveExternalFocus = true)
        }

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            forwardedUpdateForSurface = false
            cancelPendingWakes()
            val handled = original.onSurfaceTextureDestroyed(surface)
            // re-assert active state after geckoview deactivates session on surface loss
            post {
                if (shouldKeepSessionActive?.invoke() == true) {
                    session?.takeIf { it.isOpen }?.setActive(true)
                }
            }
            return handled
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
            hasFrameSinceWake = true
            cancelPendingWakes()
            // forward only once per surface/session cycle to prevent per-frame Surface leaks
            if (!forwardedUpdateForSurface) {
                forwardedUpdateForSurface = true
                original.onSurfaceTextureUpdated(surface)
            }
        }
    }

    init {
        observedHolders = Collections.newSetFromMap(WeakHashMap())
        observedTextureViews = Collections.newSetFromMap(WeakHashMap())
        attachSurfaceCallbacksRecursive(this)

        ViewCompat.setWindowInsetsAnimationCallback(
            this,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    if ((animation.typeMask and WindowInsetsCompat.Type.ime()) != 0) {
                        val currentIme = ViewCompat.getRootWindowInsets(this@SafeGeckoView)
                            ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                        activeImeAnimCount++
                        onImeAnimationStateChanged?.invoke(if (currentIme == 0) 1 else 2)
                    }
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat = insets

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if ((animation.typeMask and WindowInsetsCompat.Type.ime()) != 0) {
                        activeImeAnimCount = (activeImeAnimCount - 1).coerceAtLeast(0)
                        if (activeImeAnimCount == 0) {
                            onImeAnimationStateChanged?.invoke(0)
                        }
                    }
                }
            }
        )
    }

    fun resetSurfaceUpdateGate() {
        forwardedUpdateForSurface = false
    }

    private fun attachSurfaceCallbacksRecursive(view: View) {
        if (!::observedHolders.isInitialized || !::observedTextureViews.isInitialized) return
        if (view is SurfaceView) {
            val holder = view.holder
            if (observedHolders.add(holder)) {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {}
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        // re-assert active state after geckoview deactivates session on surface loss
                        post {
                            if (shouldKeepSessionActive?.invoke() == true) {
                                session?.takeIf { it.isOpen }?.setActive(true)
                            }
                        }
                    }
                })
            }
        } else if (view is TextureView) {
            val currentListener = view.surfaceTextureListener
            if (currentListener != null && currentListener !is WrappedSurfaceTextureListener) {
                observedTextureViews.add(view)
                view.surfaceTextureListener = WrappedSurfaceTextureListener(currentListener)
            }
        } else if (view is ViewGroup && view !== this) {
            for (i in 0 until view.childCount) {
                attachSurfaceCallbacksRecursive(view.getChildAt(i))
            }
        }
        if (view === this) {
            for (i in 0 until childCount) {
                attachSurfaceCallbacksRecursive(getChildAt(i))
            }
        }
    }

    private fun invalidateViewTree(view: View) {
        view.invalidate()
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                invalidateViewTree(view.getChildAt(i))
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachSurfaceCallbacksRecursive(this)
        wakeCompositor(preserveExternalFocus = true)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        attachSurfaceCallbacksRecursive(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != oldw || h != oldh)) {
            wakeCompositor(preserveExternalFocus = true)
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) {
            wakeCompositor(preserveExternalFocus = true)
        }
    }

    override fun onViewAdded(child: View?) {
        super.onViewAdded(child)
        if (child != null) {
            attachSurfaceCallbacksRecursive(child)
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        val wasHidden = lastWindowVisibility != VISIBLE
        lastWindowVisibility = visibility
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) {
            isUserPointerActive = false
            cancelPendingWakes()
            if (shouldKeepSessionActive?.invoke() == true) {
                post {
                    if (shouldKeepSessionActive?.invoke() == true) {
                        session?.takeIf { it.isOpen }?.setActive(true)
                    }
                }
            }
        } else if (wasHidden) {
            // re-activate session and wake TextureView compositor when returning from background
            post {
                if (!isAttachedToWindow) return@post
                val liveSession = session
                if (liveSession != null && liveSession.isOpen) {
                    liveSession.setActive(true)
                    wakeCompositor(preserveExternalFocus = true)
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        val attachedSession = session
        val keepActive = shouldKeepSessionActive?.invoke() == true
        isUserPointerActive = false
        cancelPendingWakes()
        activeImeAnimCount = 0
        onImeAnimationStateChanged?.invoke(0)
        super.onDetachedFromWindow()
        if (keepActive && attachedSession != null && attachedSession.isOpen) {
            attachedSession.setActive(true)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.source != InputDevice.SOURCE_UNKNOWN) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isUserPointerActive = true
                    cancelPendingWakes()
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    isUserPointerActive = false
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (suppressFocusRequest) return false
        return super.requestFocus(direction, previouslyFocusedRect)
    }

    fun cancelPendingWakes() {
        val list = pendingWakeRunnables ?: return
        list.forEach { removeCallbacks(it) }
        list.clear()
    }

    private fun dispatchSyntheticWakeTouch(preserveExternalFocus: Boolean) {
        if (isUserPointerActive || width <= 0 || height <= 0) return
        if (preserveExternalFocus) suppressFocusRequest = true
        try {
            val cx = width * 0.5f
            val cy = height * 0.5f
            val now = SystemClock.uptimeMillis()
            val downEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cx, cy, 0).apply {
                source = InputDevice.SOURCE_UNKNOWN
            }
            val cancelEvent = MotionEvent.obtain(now, now + 10, MotionEvent.ACTION_CANCEL, cx, cy, 0).apply {
                source = InputDevice.SOURCE_UNKNOWN
            }
            dispatchTouchEvent(downEvent)
            dispatchTouchEvent(cancelEvent)
            downEvent.recycle()
            cancelEvent.recycle()
        } finally {
            suppressFocusRequest = false
        }
    }

    fun wakeCompositor(preserveExternalFocus: Boolean = true) {
        cancelPendingWakes()
        hasFrameSinceWake = false
        val list = pendingWakeRunnables ?: mutableListOf<Runnable>().also { pendingWakeRunnables = it }
        // retry until TextureView receives an updated frame so black surfaces self-recover
        val retryDelaysMs = longArrayOf(0L, 80L, 250L, 550L)
        retryDelaysMs.forEachIndexed { attempt, delayMs ->
            val task = Runnable {
                if (!isAttachedToWindow || windowVisibility != VISIBLE) return@Runnable
                if (attempt > 0 && (hasFrameSinceWake || isUserPointerActive)) return@Runnable
                attachSurfaceCallbacksRecursive(this)
                val liveSession = session
                if (liveSession != null && liveSession.isOpen) {
                    liveSession.setActive(true)
                }
                if (attempt > 0) {
                    dispatchSyntheticWakeTouch(preserveExternalFocus)
                }
                requestLayout()
                invalidateViewTree(this)
            }
            list.add(task)
            if (delayMs == 0L) {
                post(task)
            } else {
                postDelayed(task, delayMs)
            }
        }
    }

    override fun dispatchKeyEventPreIme(event: KeyEvent): Boolean {
        if (onPreImeKeyEvent?.invoke(event) == true) return true
        return super.dispatchKeyEventPreIme(event)
    }

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? {
        if (pointerIndex in 0 until event.pointerCount) {
            getLocationInWindow(pointerWindowLocation)
            val winX = pointerWindowLocation[0] + event.getX(pointerIndex)
            val winY = pointerWindowLocation[1] + event.getY(pointerIndex)
            // yield pointer icon to compose overlays drawn above geckoview
            if (shouldSuppressPointerIcon?.invoke(winX, winY) == true) {
                return null
            }
        }
        return super.onResolvePointerIcon(event, pointerIndex)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        if (!allowInputConnection) {
            // Forcefully return null to sever the connection between Gecko and the Keyboard
            return null
        }
        return super.onCreateInputConnection(outAttrs)
    }

    /**
     * Call this when the app goes to the background.
     */
    fun detachKeyboard() {
        allowInputConnection = false
        clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(windowToken, 0)
        // Force the system to realize the connection is dead
        imm.restartInput(this)
    }

    /**
     * Call this when the app comes back to the foreground.
     */
    fun reattachKeyboard() {
        allowInputConnection = true
        // Tell the system it can ask for an InputConnection again if needed
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.restartInput(this)
    }
}
