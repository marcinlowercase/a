package marcinlowercase.a.core.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import marcinlowercase.a.core.enum_class.AppState
import marcinlowercase.a.core.enum_class.BrowserShortcut
import marcinlowercase.a.core.server.LocalAppServer
import marcinlowercase.a.ui.viewmodel.BrowserViewModel

class KeyboardShortcutManager(private val context: Context) {

    private val _shortcutEvents = MutableSharedFlow<BrowserShortcut>(extraBufferCapacity = 8)
    val shortcutEvents = _shortcutEvents.asSharedFlow()

    enum class UrlFocusAction {
        SELECT_ALL,
        EMPTY
    }

    private val _pendingUrlFocusAction = MutableStateFlow<UrlFocusAction?>(null)
    val pendingUrlFocusAction = _pendingUrlFocusAction.asStateFlow()

    private val _isPendingNewTab = MutableStateFlow(false)
    val isPendingNewTab = _isPendingNewTab.asStateFlow()

    fun consumePendingUrlFocusAction(): UrlFocusAction? {
        val action = _pendingUrlFocusAction.value ?: return null
        _pendingUrlFocusAction.value = null
        return action
    }

    private var shiftDownPendingTap = false
    private var shiftDownTimeMs = 0L
    private var lastCleanShiftTapMs = 0L
    private var lastShiftEventAction = -1
    private var lastShiftEventKeyCode = -1
    private var lastShiftEventTimeMs = -1L
    private var lastShiftEventDownTimeMs = -1L

    private var lastShortcutEventAction = -1
    private var lastShortcutEventKeyCode = -1
    private var lastShortcutEventTimeMs = -1L
    private var lastShortcutEventDownTimeMs = -1L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val forwardedShortcutKeyCodes = mutableSetOf<Int>()
    private val pendingWebsiteShortcuts = mutableMapOf<BrowserShortcut, Runnable>()

    enum class MouseTouchResult {
        PASS_THROUGH,
        CONSUME,
        CANCEL_AND_CONSUME
    }

    private var isLeftMouseDown = false
    private var isRightMouseDown = false
    private var isSwallowingRightMouseGesture = false
    private var isRightChordPressed = false
    private var cancelActiveLeftPointer = false

    fun isRightMouseButtonDown(ev: MotionEvent): Boolean {
        return isRightMouseDown || (ev.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
    }

    fun cancelShiftTap() {
        shiftDownPendingTap = false
        lastCleanShiftTapMs = 0L
    }

    private fun canShowBottomPanelWithMouse(viewModel: BrowserViewModel): Boolean {
        val uiState = viewModel.uiState.value
        return !viewModel.isStandaloneMode.value &&
                uiState.appState == AppState.REGULAR &&
                !uiState.isBottomPanelVisible
    }

    private fun triggerMouseShowBottomPanel(viewModel: BrowserViewModel) {
        viewModel.contextMenuData.value = null
        executeShortcut(
            BrowserShortcut.SHOW_BOTTOM_PANEL,
            viewModel,
            anchorToCursor = true
        )
        cancelActiveLeftPointer = true
    }

    fun handleTouchEvent(ev: MotionEvent, viewModel: BrowserViewModel): MouseTouchResult {
        val isMouse = ev.isFromSource(InputDevice.SOURCE_MOUSE) ||
                (ev.pointerCount > 0 && ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
        if (!isMouse) {
            isLeftMouseDown = false
            isRightMouseDown = false
            isSwallowingRightMouseGesture = false
            isRightChordPressed = false
            cancelActiveLeftPointer = false
            viewModel.lastMousePosition.value = null
            return MouseTouchResult.PASS_THROUGH
        }
        if (ev.actionMasked != MotionEvent.ACTION_CANCEL) {
            viewModel.lastMousePosition.value = Offset(ev.x, ev.y)
        }

        val nonPrimaryMask = MotionEvent.BUTTON_SECONDARY or
                MotionEvent.BUTTON_TERTIARY or
                MotionEvent.BUTTON_BACK or
                MotionEvent.BUTTON_FORWARD
        val isAnyPanelOpen = viewModel.uiState.value.isBottomPanelVisible ||
                viewModel.uiState.value.isOtherPanelVisible

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val isPrimaryDown = ev.buttonState == MotionEvent.BUTTON_PRIMARY
                val isNonPrimaryOnly = (ev.buttonState and nonPrimaryMask) != 0 &&
                        (ev.buttonState and MotionEvent.BUTTON_PRIMARY) == 0
                isLeftMouseDown = isPrimaryDown
                isRightMouseDown = (ev.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
                isRightChordPressed = false
                cancelActiveLeftPointer = false
                if (isNonPrimaryOnly && isAnyPanelOpen) {
                    // keep right mouse as a modifier instead of triggering panel buttons
                    isSwallowingRightMouseGesture = true
                    return MouseTouchResult.CONSUME
                }
                isSwallowingRightMouseGesture = false
                return MouseTouchResult.PASS_THROUGH
            }

            MotionEvent.ACTION_MOVE -> {
                isRightMouseDown = (ev.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
                if (cancelActiveLeftPointer || isSwallowingRightMouseGesture) {
                    return MouseTouchResult.CONSUME
                }
                if (isLeftMouseDown && canShowBottomPanelWithMouse(viewModel)) {
                    val isRightDown = (ev.buttonState and MotionEvent.BUTTON_SECONDARY) != 0
                    val isLeftStillDown = (ev.buttonState and MotionEvent.BUTTON_PRIMARY) != 0
                    if (isRightDown && isLeftStillDown) {
                        isRightChordPressed = true
                    } else if (isRightChordPressed && !isRightDown && isLeftStillDown) {
                        // right button clicked and released while left button stays held
                        isRightChordPressed = false
                        triggerMouseShowBottomPanel(viewModel)
                        return MouseTouchResult.CANCEL_AND_CONSUME
                    }
                }
                return MouseTouchResult.PASS_THROUGH
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                isLeftMouseDown = false
                isRightMouseDown = false
                isRightChordPressed = false
                if (cancelActiveLeftPointer || isSwallowingRightMouseGesture) {
                    cancelActiveLeftPointer = false
                    isSwallowingRightMouseGesture = false
                    return MouseTouchResult.CONSUME
                }
                return MouseTouchResult.PASS_THROUGH
            }

            else -> return MouseTouchResult.PASS_THROUGH
        }
    }

    fun handleGenericMotionEvent(ev: MotionEvent, viewModel: BrowserViewModel): MouseTouchResult {
        val isMouse = ev.isFromSource(InputDevice.SOURCE_MOUSE) ||
                (ev.pointerCount > 0 && ev.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE)
        val isHover = ev.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
                ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER
        if ((isMouse || isHover) &&
            ev.actionMasked != MotionEvent.ACTION_CANCEL &&
            ev.actionMasked != MotionEvent.ACTION_HOVER_EXIT &&
            ev.x.isFinite() && ev.y.isFinite()
        ) {
            viewModel.lastMousePosition.value = Offset(ev.x, ev.y)
        }
        if (!isMouse) {
            return MouseTouchResult.PASS_THROUGH
        }

        if (ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS &&
            ev.actionButton == MotionEvent.BUTTON_SECONDARY
        ) {
            isRightMouseDown = true
        } else if (ev.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE &&
            ev.actionButton == MotionEvent.BUTTON_SECONDARY
        ) {
            isRightMouseDown = false
        }

        if (isSwallowingRightMouseGesture &&
            (ev.actionMasked == MotionEvent.ACTION_BUTTON_PRESS ||
                ev.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE)
        ) {
            return MouseTouchResult.CONSUME
        }

        if (!isLeftMouseDown || cancelActiveLeftPointer || !canShowBottomPanelWithMouse(viewModel)) {
            return MouseTouchResult.PASS_THROUGH
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_BUTTON_PRESS -> {
                if (ev.actionButton == MotionEvent.BUTTON_SECONDARY &&
                    (ev.buttonState and MotionEvent.BUTTON_PRIMARY) != 0
                ) {
                    isRightChordPressed = true
                    return MouseTouchResult.CONSUME
                }
            }

            MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (ev.actionButton == MotionEvent.BUTTON_SECONDARY &&
                    isRightChordPressed &&
                    (ev.buttonState and MotionEvent.BUTTON_PRIMARY) != 0
                ) {
                    isRightChordPressed = false
                    triggerMouseShowBottomPanel(viewModel)
                    return MouseTouchResult.CANCEL_AND_CONSUME
                }
            }
        }
        return MouseTouchResult.PASS_THROUGH
    }

    fun clearPendingUrlFocusAction() {
        _pendingUrlFocusAction.value = null
    }

    fun consumePendingNewTab(): Boolean {
        if (!_isPendingNewTab.value) return false
        _isPendingNewTab.value = false
        return true
    }

    fun markPendingNewTab() {
        _isPendingNewTab.value = true
    }

    fun clearPendingNewTab() {
        _isPendingNewTab.value = false
    }

    private fun isDuplicateShortcutEvent(event: KeyEvent): Boolean {
        if (event.action == lastShortcutEventAction &&
            event.keyCode == lastShortcutEventKeyCode &&
            event.eventTime == lastShortcutEventTimeMs &&
            event.downTime == lastShortcutEventDownTimeMs
        ) {
            return true
        }
        lastShortcutEventAction = event.action
        lastShortcutEventKeyCode = event.keyCode
        lastShortcutEventTimeMs = event.eventTime
        lastShortcutEventDownTimeMs = event.downTime
        return false
    }

    private fun isNativeTextFieldFocused(viewModel: BrowserViewModel): Boolean {
        val uiState = viewModel.uiState.value
        return uiState.isFocusOnTextField ||
                viewModel.isFocusOnPromptTextField.value ||
                viewModel.landscapeInputSession.value != null
    }

    private fun shouldCheckWebsiteFirst(
        shortcut: BrowserShortcut,
        viewModel: BrowserViewModel
    ): Boolean {
        if (shortcut == BrowserShortcut.DISMISS_URL_BAR ||
            shortcut == BrowserShortcut.OPEN_URL_IN_NEW_TAB ||
            shortcut == BrowserShortcut.SHOW_BOTTOM_PANEL ||
            shortcut == BrowserShortcut.HIDE_BOTTOM_PANEL
        ) {
            return false
        }
        val uiState = viewModel.uiState.value
        if (isNativeTextFieldFocused(viewModel) ||
            uiState.isBottomPanelVisible ||
            uiState.isOtherPanelVisible ||
            uiState.appState != AppState.REGULAR
        ) {
            return false
        }
        val tab = viewModel.activeTab ?: return false
        if (tab.errorState != null) return false
        val url = tab.currentURL
        if (url.isBlank() || url == "about:blank") return false
        if (url.substringBefore('?').substringBefore('#').endsWith(".pdf", ignoreCase = true)) return false
        val session = viewModel.geckoManager.peekSession(tab.id) ?: return false
        return session.isOpen && !viewModel.geckoManager.isSessionDead(session)
    }

    private fun scheduleWebsiteFirstShortcut(shortcut: BrowserShortcut, viewModel: BrowserViewModel) {
        pendingWebsiteShortcuts.remove(shortcut)?.let { mainHandler.removeCallbacks(it) }
        val fallback = Runnable {
            pendingWebsiteShortcuts.remove(shortcut)
            executeShortcut(shortcut, viewModel)
        }
        pendingWebsiteShortcuts[shortcut] = fallback
        // fallback if page content script cannot respond (e.g. restricted page)
        mainHandler.postDelayed(fallback, 120L)
    }

    fun onWebsiteShortcutResult(shortcutName: String, handled: Boolean, viewModel: BrowserViewModel) {
        val shortcut = try {
            BrowserShortcut.valueOf(shortcutName)
        } catch (_: Exception) {
            return
        }
        val pending = pendingWebsiteShortcuts.remove(shortcut) ?: return
        mainHandler.removeCallbacks(pending)
        if (!handled) {
            executeShortcut(shortcut, viewModel)
        }
    }

    private fun resolveShortcut(event: KeyEvent, viewModel: BrowserViewModel): BrowserShortcut? {
        val uiState = viewModel.uiState.value
        val isCtrl = event.isCtrlPressed
        val isShift = event.isShiftPressed
        val isAlt = event.isAltPressed
        val isMeta = event.isMetaPressed

        return when {
            // shift + esc sends the browser to home screen in the background
            event.keyCode == KeyEvent.KEYCODE_ESCAPE &&
                    !isCtrl && isShift && !isAlt && !isMeta -> {
                BrowserShortcut.GO_HOME
            }

            // esc unfocuses url bar or overlay first, then hides the bottom panel on the next press
            event.keyCode == KeyEvent.KEYCODE_ESCAPE &&
                    !isCtrl && !isShift && !isMeta && !isAlt &&
                    (uiState.isFocusOnUrlTextField || uiState.isFocusOnIconUrlTextField || viewModel.landscapeInputSession.value != null) -> {
                BrowserShortcut.DISMISS_URL_BAR
            }

            event.keyCode == KeyEvent.KEYCODE_ESCAPE &&
                    !isCtrl && !isShift && !isMeta && !isAlt &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR &&
                    uiState.isBottomPanelVisible &&
                    !uiState.isFocusOnSettingTextField &&
                    !viewModel.isFocusOnPromptTextField.value -> {
                BrowserShortcut.HIDE_BOTTOM_PANEL
            }

            // ctrl + shift + c works anywhere in the browser
            event.keyCode == KeyEvent.KEYCODE_C &&
                    isCtrl && isShift && !isAlt && !isMeta -> {
                BrowserShortcut.COPY_URL
            }

            // ctrl + l works anywhere in regular mode
            event.keyCode == KeyEvent.KEYCODE_L &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.FOCUS_OR_EDIT_URL
            }

            // ctrl + r refreshes active tab
            event.keyCode == KeyEvent.KEYCODE_R &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.REFRESH_TAB
            }

            // ctrl + shift + t reopens last closed tab in regular mode
            event.keyCode == KeyEvent.KEYCODE_T &&
                    isCtrl && isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.REOPEN_CLOSED_TAB
            }

            // ctrl + t focuses url bar to open a new tab on submit
            event.keyCode == KeyEvent.KEYCODE_T &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.NEW_TAB
            }

            // ctrl + w closes active tab in regular mode
            event.keyCode == KeyEvent.KEYCODE_W &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.CLOSE_TAB
            }

            // alt + h goes back on active tab without changing focus
            event.keyCode == KeyEvent.KEYCODE_H &&
                    !isCtrl && !isShift && isAlt && !isMeta &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.GO_BACK
            }

            // alt + l goes forward on active tab without changing focus
            event.keyCode == KeyEvent.KEYCODE_L &&
                    !isCtrl && !isShift && isAlt && !isMeta &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.GO_FORWARD
            }

            // alt + j switches to next tab on same profile without changing focus
            event.keyCode == KeyEvent.KEYCODE_J &&
                    !isCtrl && !isShift && isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.NEXT_TAB
            }

            // alt + k switches to previous tab on same profile without changing focus
            event.keyCode == KeyEvent.KEYCODE_K &&
                    !isCtrl && !isShift && isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.PREVIOUS_TAB
            }

            // ctrl + alt + j switches to next profile without changing focus
            event.keyCode == KeyEvent.KEYCODE_J &&
                    isCtrl && !isShift && isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.NEXT_PROFILE
            }

            // ctrl + alt + k switches to previous profile without changing focus
            event.keyCode == KeyEvent.KEYCODE_K &&
                    isCtrl && !isShift && isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.PREVIOUS_PROFILE
            }

            // ctrl + j opens download panel and defocuses url bar if focused
            event.keyCode == KeyEvent.KEYCODE_J &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.OPEN_DOWNLOADS
            }

            // ctrl + f opens find in page panel and focuses its text field
            event.keyCode == KeyEvent.KEYCODE_F &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR -> {
                BrowserShortcut.OPEN_FIND_IN_PAGE
            }

            // ctrl + enter opens url bar input in a new tab
            (event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) &&
                    isCtrl && !isShift && !isAlt && !isMeta &&
                    !viewModel.isStandaloneMode.value &&
                    uiState.appState == AppState.REGULAR &&
                    (uiState.isFocusOnUrlTextField || viewModel.landscapeInputSession.value?.isUrlBar == true) -> {
                BrowserShortcut.OPEN_URL_IN_NEW_TAB
            }

            else -> null
        }
    }

    fun handlePreImeKeyEvent(event: KeyEvent, viewModel: BrowserViewModel): Boolean {
        val isShiftKey = event.keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT
        if (isShiftKey) {
            return handleShiftKeyEvent(event, viewModel)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            cancelShiftTap()
        }
        if (event.action == KeyEvent.ACTION_UP && forwardedShortcutKeyCodes.remove(event.keyCode)) {
            val session = viewModel.activeTab?.let { viewModel.geckoManager.peekSession(it.id) }
            if (session != null && session.isOpen && !viewModel.geckoManager.isSessionDead(session)) {
                session.textInput.onKeyUp(event.keyCode, event)
            }
            return true
        }
        val shortcut = resolveShortcut(event, viewModel) ?: return false
        if (shouldCheckWebsiteFirst(shortcut, viewModel)) {
            if (isDuplicateShortcutEvent(event)) return true
            val session = viewModel.activeTab?.let { viewModel.geckoManager.peekSession(it.id) }
                ?: return false
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    forwardedShortcutKeyCodes.add(event.keyCode)
                    scheduleWebsiteFirstShortcut(shortcut, viewModel)
                    // bypass ime so website always sees the shortcut before browser decides
                    session.textInput.onKeyDown(event.keyCode, event)
                    return true
                }
                if (forwardedShortcutKeyCodes.contains(event.keyCode)) {
                    session.textInput.onKeyDown(event.keyCode, event)
                    return true
                }
            }
        }
        return false
    }

    private fun handleShiftKeyEvent(event: KeyEvent, viewModel: BrowserViewModel): Boolean {
        // deduplicate events already observed pre-ime before reaching activity dispatch
        if (event.action == lastShiftEventAction &&
            event.keyCode == lastShiftEventKeyCode &&
            event.eventTime == lastShiftEventTimeMs &&
            event.downTime == lastShiftEventDownTimeMs
        ) {
            return false
        }
        lastShiftEventAction = event.action
        lastShiftEventKeyCode = event.keyCode
        lastShiftEventTimeMs = event.eventTime
        lastShiftEventDownTimeMs = event.downTime

        val uiState = viewModel.uiState.value
        val isCtrl = event.isCtrlPressed
        val isAlt = event.isAltPressed
        val isMeta = event.isMetaPressed

        if (!isCtrl && !isAlt && !isMeta) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) {
                        shiftDownPendingTap = true
                        shiftDownTimeMs = event.eventTime
                    } else {
                        cancelShiftTap()
                    }
                }

                KeyEvent.ACTION_UP -> {
                    val isQuickTap = shiftDownPendingTap &&
                            (event.eventTime - shiftDownTimeMs) <= 300L
                    shiftDownPendingTap = false
                    if (isQuickTap) {
                        val now = event.eventTime
                        if (lastCleanShiftTapMs != 0L && (now - lastCleanShiftTapMs) <= 400L) {
                            lastCleanShiftTapMs = 0L
                            if (!viewModel.isStandaloneMode.value &&
                                uiState.appState == AppState.REGULAR &&
                                !uiState.isBottomPanelVisible
                            ) {
                                executeShortcut(
                                    BrowserShortcut.SHOW_BOTTOM_PANEL,
                                    viewModel,
                                    anchorToCursor = true
                                )
                            }
                        } else {
                            lastCleanShiftTapMs = now
                        }
                    } else {
                        lastCleanShiftTapMs = 0L
                    }
                }
            }
        } else {
            cancelShiftTap()
        }
        return false
    }

    fun handleKeyEvent(event: KeyEvent, viewModel: BrowserViewModel): Boolean {
        val isShiftKey = event.keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT
        if (isShiftKey) {
            return handleShiftKeyEvent(event, viewModel)
        }

        // any non-shift key down cancels an in-progress shift tap or double-shift sequence
        if (event.action == KeyEvent.ACTION_DOWN) {
            cancelShiftTap()
        }

        if (event.action == KeyEvent.ACTION_UP && forwardedShortcutKeyCodes.remove(event.keyCode)) {
            val session = viewModel.activeTab?.let { viewModel.geckoManager.peekSession(it.id) }
            if (session != null && session.isOpen && !viewModel.geckoManager.isSessionDead(session)) {
                session.textInput.onKeyUp(event.keyCode, event)
            }
            return true
        }

        val shortcut = resolveShortcut(event, viewModel) ?: return false

        if (shouldCheckWebsiteFirst(shortcut, viewModel)) {
            if (isDuplicateShortcutEvent(event)) return true
            val session = viewModel.activeTab?.let { viewModel.geckoManager.peekSession(it.id) }
                ?: return false
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    forwardedShortcutKeyCodes.add(event.keyCode)
                    scheduleWebsiteFirstShortcut(shortcut, viewModel)
                    session.textInput.onKeyDown(event.keyCode, event)
                    return true
                }
                if (forwardedShortcutKeyCodes.contains(event.keyCode)) {
                    session.textInput.onKeyDown(event.keyCode, event)
                    return true
                }
            }
            return true
        }

        // trigger action once on key down, consume repeats and key up
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            executeShortcut(shortcut, viewModel)
        }
        return true
    }

    private fun executeShortcut(
        shortcut: BrowserShortcut,
        viewModel: BrowserViewModel,
        anchorToCursor: Boolean = false
    ) {
        val uiState = viewModel.uiState.value
        when (shortcut) {
            BrowserShortcut.COPY_URL -> {
                val activeUrl = viewModel.activeTab?.currentURL ?: return
                val cleanUrl = LocalAppServer.formatForDisplay(activeUrl)
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("url", cleanUrl))
            }

            BrowserShortcut.DISMISS_URL_BAR -> {
                _pendingUrlFocusAction.value = null
                _isPendingNewTab.value = false
                _shortcutEvents.tryEmit(BrowserShortcut.DISMISS_URL_BAR)
            }

            BrowserShortcut.FOCUS_OR_EDIT_URL -> {
                _isPendingNewTab.value = false
                if (uiState.isFindInPageVisible) {
                    viewModel.updateUI { it.copy(isFindInPageVisible = false) }
                }
                if (uiState.isFocusOnUrlTextField || viewModel.landscapeInputSession.value != null) {
                    _shortcutEvents.tryEmit(BrowserShortcut.FOCUS_OR_EDIT_URL)
                } else if (!uiState.isPinningApp && !uiState.isCreatingProfile && !uiState.isRenamingProfile) {
                    if (!uiState.isBottomPanelVisible) {
                        viewModel.floatingDragAnchor.value = null
                        viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                    }
                    _pendingUrlFocusAction.value = UrlFocusAction.SELECT_ALL
                    viewModel.updateUI {
                        it.copy(
                            isFindInPageVisible = false,
                            isUrlBarVisible = true,
                            isBottomPanelVisible = true,
                            isUrlOverlayBoxVisible = uiState.useFullscreenTextInput
                        )
                    }
                }
            }

            BrowserShortcut.REFRESH_TAB -> {
                viewModel.activeTab?.let { viewModel.geckoManager.getSession(it).reload() }
                if (uiState.isFocusOnUrlTextField || uiState.isFocusOnIconUrlTextField) {
                    _pendingUrlFocusAction.value = null
                    _isPendingNewTab.value = false
                    _shortcutEvents.tryEmit(BrowserShortcut.DISMISS_URL_BAR)
                }
            }

            BrowserShortcut.NEW_TAB -> {
                _isPendingNewTab.value = true
                if (uiState.isFocusOnUrlTextField || viewModel.landscapeInputSession.value != null) {
                    if (uiState.isPinningApp || uiState.isCreatingProfile || uiState.isRenamingProfile || uiState.isFindInPageVisible) {
                        viewModel.updateUI {
                            it.copy(
                                isPinningApp = false,
                                isCreatingProfile = false,
                                isRenamingProfile = false,
                                isFindInPageVisible = false
                            )
                        }
                    }
                    _shortcutEvents.tryEmit(BrowserShortcut.NEW_TAB)
                } else {
                    if (!uiState.isBottomPanelVisible) {
                        viewModel.floatingDragAnchor.value = null
                        viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                    }
                    _pendingUrlFocusAction.value = UrlFocusAction.EMPTY
                    viewModel.updateUI {
                        it.copy(
                            isPinningApp = false,
                            isCreatingProfile = false,
                            isRenamingProfile = false,
                            isFindInPageVisible = false,
                            isUrlBarVisible = true,
                            isBottomPanelVisible = true,
                            isUrlOverlayBoxVisible = uiState.useFullscreenTextInput
                        )
                    }
                }
            }

            BrowserShortcut.OPEN_URL_IN_NEW_TAB -> {
                _shortcutEvents.tryEmit(BrowserShortcut.OPEN_URL_IN_NEW_TAB)
            }

            BrowserShortcut.CLOSE_TAB -> {
                _pendingUrlFocusAction.value = null
                _isPendingNewTab.value = false
                if (uiState.isFocusOnUrlTextField || uiState.isFocusOnIconUrlTextField) {
                    _shortcutEvents.tryEmit(BrowserShortcut.DISMISS_URL_BAR)
                }
                _shortcutEvents.tryEmit(BrowserShortcut.CLOSE_TAB)
            }

            BrowserShortcut.REOPEN_CLOSED_TAB -> {
                if (viewModel.recentlyClosedTabs.isNotEmpty()) {
                    _pendingUrlFocusAction.value = null
                    _isPendingNewTab.value = false
                    viewModel.reopenClosedTab()
                    if (uiState.isFocusOnUrlTextField || uiState.isFocusOnIconUrlTextField) {
                        _shortcutEvents.tryEmit(BrowserShortcut.DISMISS_URL_BAR)
                    }
                }
            }

            BrowserShortcut.GO_BACK -> {
                viewModel.activeTab?.let { tab ->
                    if (tab.canGoBack) {
                        viewModel.geckoManager.getSession(tab).goBack(true)
                    }
                }
            }

            BrowserShortcut.GO_FORWARD -> {
                viewModel.activeTab?.let { tab ->
                    if (tab.canGoForward) {
                        viewModel.geckoManager.getSession(tab).goForward(true)
                    }
                }
            }

            BrowserShortcut.NEXT_TAB -> {
                val count = viewModel.tabs.size
                if (count > 1) {
                    val nextIndex = (viewModel.activeTabIndex.value + 1) % count
                    viewModel.selectTab(nextIndex)
                }
            }

            BrowserShortcut.PREVIOUS_TAB -> {
                val count = viewModel.tabs.size
                if (count > 1) {
                    val prevIndex = (viewModel.activeTabIndex.value - 1 + count) % count
                    viewModel.selectTab(prevIndex)
                }
            }

            BrowserShortcut.NEXT_PROFILE -> {
                val count = viewModel.profiles.size
                if (count > 1) {
                    val currentIndex = viewModel.profiles
                        .indexOfFirst { it.id == viewModel.activeProfileId.value }
                        .coerceAtLeast(0)
                    val nextIndex = (currentIndex + 1) % count
                    viewModel.switchProfile(viewModel.profiles[nextIndex].id)
                }
            }

            BrowserShortcut.PREVIOUS_PROFILE -> {
                val count = viewModel.profiles.size
                if (count > 1) {
                    val currentIndex = viewModel.profiles
                        .indexOfFirst { it.id == viewModel.activeProfileId.value }
                        .coerceAtLeast(0)
                    val prevIndex = (currentIndex - 1 + count) % count
                    viewModel.switchProfile(viewModel.profiles[prevIndex].id)
                }
            }

            BrowserShortcut.OPEN_DOWNLOADS -> {
                if (!uiState.isBottomPanelVisible) {
                    viewModel.floatingDragAnchor.value = null
                    viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                }
                val wasTextFocused = uiState.isFocusOnUrlTextField || uiState.isFocusOnIconUrlTextField
                _pendingUrlFocusAction.value = null
                _isPendingNewTab.value = false
                viewModel.updateUI {
                    it.copy(
                        isPinningApp = false,
                        isCreatingProfile = false,
                        isRenamingProfile = false,
                        isFocusOnUrlTextField = false,
                        isFocusOnIconUrlTextField = false,
                        isUrlBarVisible = true,
                        isBottomPanelVisible = true,
                        isUrlOverlayBoxVisible = true,
                        isDownloadPanelVisible = true,
                        isTabsPanelVisible = viewModel.browserSettings.value.isTabsPanelLock,
                        isOptionsPanelVisible = false,
                        isAppsPanelVisible = false,
                        isSettingsPanelVisible = false,
                        isSyncPanelVisible = false,
                        isFindInPageVisible = false,
                        isTabDataPanelVisible = false,
                        isNavPanelVisible = false,
                        savedPanelState = null
                    )
                }
                if (wasTextFocused) {
                    _shortcutEvents.tryEmit(BrowserShortcut.DISMISS_URL_BAR)
                }
            }

            BrowserShortcut.OPEN_FIND_IN_PAGE -> {
                if (!uiState.isBottomPanelVisible) {
                    viewModel.floatingDragAnchor.value = null
                    viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                }
                _isPendingNewTab.value = false
                val isAlreadyFocused = uiState.isFocusOnUrlTextField || viewModel.landscapeInputSession.value != null
                if (!isAlreadyFocused) {
                    _pendingUrlFocusAction.value = UrlFocusAction.EMPTY
                }
                viewModel.updateUI {
                    it.copy(
                        isPinningApp = false,
                        isCreatingProfile = false,
                        isRenamingProfile = false,
                        isFocusOnIconUrlTextField = false,
                        isUrlBarVisible = true,
                        isBottomPanelVisible = true,
                        isUrlOverlayBoxVisible = false,
                        isFindInPageVisible = true,
                        isOptionsPanelVisible = false,
                        isAppsPanelVisible = false,
                        isSettingsPanelVisible = false,
                        isSyncPanelVisible = false,
                        isDownloadPanelVisible = false,
                        isTabDataPanelVisible = false,
                        isNavPanelVisible = false,
                        savedPanelState = null
                    )
                }
                if (isAlreadyFocused) {
                    _shortcutEvents.tryEmit(BrowserShortcut.OPEN_FIND_IN_PAGE)
                }
            }

            BrowserShortcut.SHOW_BOTTOM_PANEL -> {
                viewModel.floatingDragAnchor.value = null
                viewModel.bottomPanelCursorAnchor.value = if (anchorToCursor) {
                    viewModel.lastMousePosition.value
                } else {
                    null
                }
                viewModel.updateUI {
                    it.copy(
                        isUrlBarVisible = true,
                        isBottomPanelVisible = true,
                        isTabsPanelVisible = if (viewModel.browserSettings.value.isTabsPanelLock) true else it.isTabsPanelVisible
                    )
                }
            }

            BrowserShortcut.HIDE_BOTTOM_PANEL -> {
                _pendingUrlFocusAction.value = null
                _isPendingNewTab.value = false
                val dialog = viewModel.confirmationState.value
                if (dialog != null) {
                    dialog.onCancel()
                    viewModel.confirmationState.value = null
                    return
                }
                if (viewModel.contextMenuData.value != null) {
                    viewModel.contextMenuData.value = null
                }
                if (viewModel.choiceState.value != null) {
                    val choice = viewModel.choiceState.value
                    viewModel.choiceState.value = null
                    choice?.result?.complete(choice.prompt.dismiss())
                }
                if (uiState.isUrlBarVisible) {
                    viewModel.updateUI {
                        val keepBottomOpen = it.isPermissionPanelVisible ||
                            it.isPromptPanelVisible ||
                            viewModel.confirmationState.value != null
                        // clear saved panel state so delayed blur cleanup cannot reopen panels mid-close
                        it.copy(
                            isUrlBarVisible = false,
                            isTabsPanelVisible = if (keepBottomOpen) false else it.isTabsPanelVisible,
                            isBottomPanelVisible = if (keepBottomOpen) it.isBottomPanelVisible else false,
                            savedPanelState = null
                        )
                    }
                }
            }

            BrowserShortcut.GO_HOME -> {
                _pendingUrlFocusAction.value = null
                _isPendingNewTab.value = false
                _shortcutEvents.tryEmit(BrowserShortcut.GO_HOME)
            }
        }
    }
}