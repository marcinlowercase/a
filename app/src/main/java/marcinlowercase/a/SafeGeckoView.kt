package marcinlowercase.a

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.SurfaceHolder
import android.view.SurfaceView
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
    private lateinit var observedHolders: MutableSet<SurfaceHolder>

    init {
        observedHolders = Collections.newSetFromMap(WeakHashMap())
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

    private fun attachSurfaceCallbacksRecursive(view: View) {
        if (!::observedHolders.isInitialized) return
        if (view is SurfaceView) {
            val holder = view.holder
            if (observedHolders.add(holder)) {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {}
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        // re-assert active state after GeckoView deactivates session on surface loss
                        post {
                            if (shouldKeepSessionActive?.invoke() == true) {
                                session?.takeIf { it.isOpen }?.setActive(true)
                            }
                        }
                    }
                })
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
        if (visibility != VISIBLE && shouldKeepSessionActive?.invoke() == true) {
            post {
                if (shouldKeepSessionActive?.invoke() == true) {
                    session?.takeIf { it.isOpen }?.setActive(true)
                }
            }
        } else if (visibility == VISIBLE && wasHidden) {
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
        activeImeAnimCount = 0
        onImeAnimationStateChanged?.invoke(0)
        super.onDetachedFromWindow()
        if (keepActive && attachedSession != null && attachedSession.isOpen) {
            attachedSession.setActive(true)
        }
    }

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (suppressFocusRequest) return false
        return super.requestFocus(direction, previouslyFocusedRect)
    }

    fun wakeCompositor(preserveExternalFocus: Boolean = true) {
        post {
            if (!isAttachedToWindow) return@post
            if (width > 0 && height > 0) {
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
            requestLayout()
            invalidate()
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                child?.requestLayout()
                child?.invalidate()
                if (child is ViewGroup) {
                    for (j in 0 until child.childCount) {
                        child.getChildAt(j)?.invalidate()
                    }
                }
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