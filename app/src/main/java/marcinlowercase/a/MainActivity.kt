package marcinlowercase.a

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import marcinlowercase.a.core.constant.generic_location_permission
import marcinlowercase.a.core.constant.google_drive_access_permission
import marcinlowercase.a.core.constant.leave_site_permission
import android.app.AppOpsManager
import android.os.Process
import marcinlowercase.a.core.data_class.ConfirmationDialogState
import marcinlowercase.a.core.data_class.CustomPermissionRequest
import marcinlowercase.a.core.data_class.DownloadItem
import marcinlowercase.a.core.data_class.DownloadParams
import marcinlowercase.a.core.data_class.ErrorState
import marcinlowercase.a.core.data_class.JsAlert
import marcinlowercase.a.core.data_class.JsConfirm
import marcinlowercase.a.core.data_class.JsPrompt
import marcinlowercase.a.core.data_class.Tab
import marcinlowercase.a.core.data_class.activeOffHighlight
import marcinlowercase.a.core.data_class.activeOnHighlight
import marcinlowercase.a.core.enum_class.ActivePanel
import marcinlowercase.a.core.enum_class.AppState
import marcinlowercase.a.core.enum_class.BrowserShortcut
import marcinlowercase.a.core.enum_class.DownloadStatus
import marcinlowercase.a.core.enum_class.FloatingPanelAnchor
import marcinlowercase.a.core.enum_class.GestureNavAction
import marcinlowercase.a.core.enum_class.LayoutMode
import marcinlowercase.a.core.enum_class.MediaControlMode
import marcinlowercase.a.core.enum_class.MediaControlOption
import marcinlowercase.a.core.enum_class.PipAction
import marcinlowercase.a.core.enum_class.RevealState
import marcinlowercase.a.core.enum_class.SharpMode
import marcinlowercase.a.core.enum_class.WindowMode
import marcinlowercase.a.core.function.computeLayoutMode
import marcinlowercase.a.core.function.createNotificationChannel
import marcinlowercase.a.core.function.extractEdgeColorsFromBitmap
import marcinlowercase.a.core.function.getCurrentDisplayId
import marcinlowercase.a.core.function.hasPhysicalKeyboardConnected
import marcinlowercase.a.core.function.parseHexColorOrNull
import marcinlowercase.a.core.function.registerPointerIconOverlay
import marcinlowercase.a.core.function.rememberAnchoredDraggableState
import marcinlowercase.a.core.function.resolveWindowMode
import marcinlowercase.a.core.function.shouldUseFullscreenTextInput
import marcinlowercase.a.core.function.toDomain
import marcinlowercase.a.core.function.webViewLoad
import marcinlowercase.a.core.manager.DriveSyncManager
import marcinlowercase.a.core.manager.MediaGestureManager
import marcinlowercase.a.core.service.ShakeDetector
import marcinlowercase.a.ui.component.BackSquare
import marcinlowercase.a.ui.component.CursorPointer
import marcinlowercase.a.ui.panel.BottomPanel
import marcinlowercase.a.ui.panel.BuildPanel
import marcinlowercase.a.ui.panel.ChatView
import marcinlowercase.a.ui.panel.ChoicePanel
import marcinlowercase.a.ui.panel.ColorPickerPanel
import marcinlowercase.a.ui.panel.DateTimePickerPanel
import marcinlowercase.a.ui.panel.GestureMediaControlOverlay
import marcinlowercase.a.ui.panel.LandscapeTextInputOverlay
import marcinlowercase.a.ui.panel.MediaControlPanel
import marcinlowercase.a.ui.panel.SettingPanelView
import marcinlowercase.a.ui.panel.SettingsPanel
import marcinlowercase.a.ui.panel.VideoSeekBar
import marcinlowercase.a.ui.panel.VideoStatusAction
import marcinlowercase.a.ui.panel.VideoStatusPanel
import marcinlowercase.a.ui.panel.isColorDark
import marcinlowercase.a.ui.screen.ErrorScreen
import marcinlowercase.a.ui.theme.Theme
import marcinlowercase.a.ui.viewmodel.BrowserViewModel
import marcinlowercase.a.ui.viewmodel.LocalBrowserViewModel
import org.mozilla.gecko.util.ThreadUtils.runOnUiThread
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds

//region Composable

open class MainActivity : ComponentActivity() {

    data class TabTransientSnapshot(
        val canGoBack: Boolean,
        val canGoForward: Boolean,
        val errorState: ErrorState?
    )

    data class ReclaimedPipTabInfo(
        val tab: Tab,
        val wasPlaying: Boolean
    )

    data class ReleasedBrowserState(
        val profileId: String,
        val tabs: List<Tab>,
        val recentlyClosedTabs: List<Tab>
    )

    companion object {
        // keeps track of the one allowed full browser window globally
        var currentFullBrowserInstance: java.lang.ref.WeakReference<MainActivity>? = null
        private val activeInstances = mutableListOf<java.lang.ref.WeakReference<MainActivity>>()
        private var lastSyncedGeckoDisplaySig: String = ""

        fun syncGeckoDisplayMetrics(
            activity: Activity,
            runtime: GeckoRuntime,
            displayId: Int
        ) {
            val displayManager = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val targetDisplay = displayManager?.getDisplay(displayId)
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else null
            val displayContext = if (targetDisplay != null) {
                runCatching { activity.createDisplayContext(targetDisplay) }.getOrNull() ?: activity
            } else {
                activity
            }
            val dm = displayContext.resources.displayMetrics
            val screenRect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && getCurrentDisplayId(activity) == displayId) {
                val b = activity.windowManager.maximumWindowMetrics.bounds
                android.graphics.Rect(0, 0, b.width(), b.height())
            } else {
                android.graphics.Rect(0, 0, dm.widthPixels, dm.heightPixels)
            }
            val sig = "$displayId|${dm.density}|${dm.densityDpi}|${screenRect.width()}x${screenRect.height()}"
            if (sig == lastSyncedGeckoDisplaySig) return
            lastSyncedGeckoDisplaySig = sig

            // update geckoview's cached display metrics before reattaching on the new display
            val shellClass = runCatching { Class.forName("org.mozilla.gecko.GeckoAppShell") }.getOrNull()
            if (shellClass != null) {
                runCatching {
                    shellClass.getDeclaredField("sDensity").apply { isAccessible = true }
                        .set(null, java.lang.Float.valueOf(dm.density))
                }
                runCatching {
                    shellClass.getDeclaredField("sDensityDpi").apply { isAccessible = true }
                        .setInt(null, dm.densityDpi)
                }
                runCatching {
                    shellClass.getMethod("setScreenSizeOverride", android.graphics.Rect::class.java)
                        .invoke(null, screenRect)
                }
                runCatching {
                    shellClass.getMethod("setDisplayId", Int::class.javaPrimitiveType)
                        .invoke(null, displayId)
                }
            }
            runtime.orientationChanged(activity.resources.configuration.orientation)
            runtime.configurationChanged(activity.resources.configuration)
        }

        fun applyMaxRefreshRate(activity: Activity, displayId: Int) {
            val dm = activity.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val targetDisplay = dm?.getDisplay(displayId)
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else null
                ?: return
            val currentMode = targetDisplay.mode ?: return
            val bestMode = targetDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: currentMode
            val window = activity.window ?: return
            val attrs = window.attributes ?: return
            if (attrs.preferredDisplayModeId != bestMode.modeId ||
                attrs.preferredRefreshRate != bestMode.refreshRate
            ) {
                attrs.preferredDisplayModeId = bestMode.modeId
                attrs.preferredRefreshRate = bestMode.refreshRate
                window.attributes = attrs
            }
        }
        private val pendingTabTransientStates = mutableMapOf<Long, TabTransientSnapshot>()

        const val ACTION_PIP_PREV_TRACK = "marcinlowercase.a.PIP_PREV_TRACK"
        const val ACTION_PIP_PREV_5 = "marcinlowercase.a.PIP_PREV_5"
        const val ACTION_PIP_PLAY_PAUSE = "marcinlowercase.a.PIP_PLAY_PAUSE"
        const val ACTION_PIP_NEXT_5 = "marcinlowercase.a.PIP_NEXT_5"
        const val ACTION_PIP_NEXT_TRACK = "marcinlowercase.a.PIP_NEXT_TRACK"

        private fun pruneDeadInstances(): List<MainActivity> {
            val iter = activeInstances.iterator()
            val alive = mutableListOf<MainActivity>()
            while (iter.hasNext()) {
                val inst = iter.next().get()
                if (inst == null || inst.isDestroyed) {
                    iter.remove()
                } else {
                    alive.add(inst)
                }
            }
            return alive
        }

        fun registerInstance(activity: MainActivity) {
            pruneDeadInstances()
            activeInstances.removeAll { it.get() === activity }
            activeInstances.add(java.lang.ref.WeakReference(activity))
        }

        fun unregisterInstance(activity: MainActivity) {
            activeInstances.removeAll { it.get() == null || it.get() === activity }
        }

        fun findLiveInstance(clazz: Class<out MainActivity>): MainActivity? {
            return pruneDeadInstances().firstOrNull {
                it.javaClass == clazz &&
                    !it.isFinishing &&
                    !it.isDestroyed &&
                    !it.isReclaimingPipTab &&
                    !it.isClosingIsolatedPipWindow &&
                    !it.isMergingIntoOtherInstance
            }
        }

        fun isActivityInPip(activity: MainActivity?): Boolean {
            return activity != null &&
                !activity.isFinishing &&
                !activity.isDestroyed &&
                activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) &&
                (activity.isPipMode || activity.isInPictureInPictureMode || activity.isEnteringPip)
        }

        fun hasAnyActivityInPip(): Boolean {
            return pruneDeadInstances().any { isActivityInPip(it) }
        }

        fun hasOtherLiveInstance(exclude: Activity): Boolean {
            return pruneDeadInstances().any {
                it !== exclude && !it.isFinishing && !it.isDestroyed && !it.isReclaimingPipTab && !it.isClosingIsolatedPipWindow && !it.isMergingIntoOtherInstance
            }
        }

        fun hasOtherLiveInstanceByClassName(excludeClassName: String?): Boolean {
            return pruneDeadInstances().any {
                it.javaClass.name != excludeClassName && !it.isFinishing && !it.isDestroyed && !it.isReclaimingPipTab && !it.isClosingIsolatedPipWindow && !it.isMergingIntoOtherInstance
            }
        }

        fun hasAnyLiveInstance(): Boolean {
            return pruneDeadInstances().any { !it.isFinishing && !it.isDestroyed && !it.isClosingIsolatedPipWindow && !it.isMergingIntoOtherInstance }
        }

        fun isTabOwnedByOtherInstance(tabId: Long, exclude: MainActivity): Boolean {
            return pruneDeadInstances().any {
                it !== exclude && !it.isFinishing && !it.isDestroyed && !it.isReclaimingPipTab && !it.isClosingIsolatedPipWindow && !it.isMergingIntoOtherInstance && it.ownsTab(tabId)
            }
        }

        fun findOtherFullBrowserForMerge(exclude: MainActivity): MainActivity? {
            return pruneDeadInstances().firstOrNull {
                it !== exclude &&
                    !it.isFinishing &&
                    !it.isDestroyed &&
                    !it.isStandaloneWindow() &&
                    !it.isPipIsolatedWindow() &&
                    !it.isReclaimingPipTab &&
                    !it.isClosingIsolatedPipWindow &&
                    !it.isMergingIntoOtherInstance
            }
        }

        fun closeOtherPipBrowserInstances(excluding: MainActivity): Boolean {
            var closedAny = false
            pruneDeadInstances().forEach { inst ->
                if (inst !== excluding &&
                    !inst.isFinishing &&
                    !inst.isDestroyed &&
                    !inst.isStandaloneWindow() &&
                    (isActivityInPip(inst) || inst.isPipIsolatedWindow())
                ) {
                    if (inst.isPipIsolatedWindow()) {
                        inst.finishIsolatedPipWindow(forceCloseSession = false)
                        closedAny = true
                    }
                }
            }
            return closedAny
        }

        fun findHostActivityClassNameForTab(tabId: Long?): String? {
            if (tabId == null) return null
            return pruneDeadInstances().firstOrNull {
                !it.isFinishing && !it.isDestroyed && it.ownsTab(tabId)
            }?.javaClass?.name
        }

        fun dispatchCloseTabToOwner(tabId: Long) {
            val owner = pruneDeadInstances().firstOrNull {
                !it.isFinishing && !it.isDestroyed && it.ownsTab(tabId)
            } ?: return
            owner.runOnUiThread {
                owner.closeOwnedTab(tabId)
            }
        }

        fun reclaimPipTabFromOtherInstances(tabId: Long): ReclaimedPipTabInfo? {
            val owner = pruneDeadInstances().firstOrNull {
                !it.isFinishing && !it.isDestroyed && it.isPipIsolatedWindow() && it.ownsTab(tabId)
            } ?: return null
            return owner.releasePipTabForHandoff(tabId)
        }

        fun finishIsolatedPipWindowForTab(tabId: Long) {
            val owner = pruneDeadInstances().firstOrNull {
                !it.isFinishing && !it.isDestroyed && it.isPipIsolatedWindow() && it.ownsTab(tabId)
            } ?: return
            owner.finishIsolatedPipWindow(forceCloseSession = true)
        }

        fun syncIsolatedTabToOtherInstances(latestTab: Tab) {
            pruneDeadInstances().forEach { inst ->
                if (!inst.isFinishing && !inst.isDestroyed && !inst.isPipIsolatedWindow() && !inst.isStandaloneWindow()) {
                    inst.applyExternalTabSnapshot(latestTab)
                }
            }
        }

        fun storePendingTabTransientStates(states: Map<Long, TabTransientSnapshot>) {
            pendingTabTransientStates.clear()
            pendingTabTransientStates.putAll(states)
        }

        fun applyPendingTabTransientStates(tabs: List<Tab>) {
            if (pendingTabTransientStates.isEmpty()) return
            tabs.forEach { tab ->
                pendingTabTransientStates.remove(tab.id)?.let { snap ->
                    tab.canGoBack = snap.canGoBack
                    tab.canGoForward = snap.canGoForward
                    tab.errorState = snap.errorState
                }
            }
            pendingTabTransientStates.clear()
        }

        fun resolveTargetForMediaControl(activeMediaTabId: Long?): Class<out MainActivity> {
            if (activeMediaTabId != null) {
                val host = pruneDeadInstances().firstOrNull {
                    !it.isFinishing && !it.isDestroyed && it.ownsTab(activeMediaTabId)
                }
                if (host != null) return host.javaClass
            }
            return resolveTargetForBrowserLaunch(null)
        }

        fun resolveTargetForNotificationClick(): Class<out MainActivity> {
            val currentFull = currentFullBrowserInstance?.get()
            if (currentFull != null && !currentFull.isFinishing && !currentFull.isDestroyed && !isActivityInPip(currentFull)) {
                return currentFull.javaClass
            }
            val fallback = pruneDeadInstances().firstOrNull {
                !it.isFinishing && !it.isDestroyed && !isActivityInPip(it) && !it.isPipIsolatedWindow()
            }
            if (fallback != null) return fallback.javaClass
            return resolveTargetForBrowserLaunch(null)
        }

        fun resolveTargetForStandaloneLaunch(): Class<out MainActivity> {
            val inst1 = findLiveInstance(MainActivity::class.java)
            return if (isActivityInPip(inst1)) SecondaryBrowserActivity::class.java else MainActivity::class.java
        }

        fun resolveTargetForBrowserLaunch(initialIntentUrl: String?): Class<out MainActivity> {
            val inst1 = findLiveInstance(MainActivity::class.java)
            val inst2 = findLiveInstance(SecondaryBrowserActivity::class.java)

            val inst1InPip = isActivityInPip(inst1)
            val inst2InPip = isActivityInPip(inst2)

            val hasIncomingIntentUrl = !initialIntentUrl.isNullOrBlank()

            if (inst1InPip) {
                if (inst1 != null && !inst1.isStandaloneWindow() && !inst1.isPipIsolatedWindow()) {
                    inst1.detachOtherTabsForNewInstance(hasIncomingIntentUrl)
                }
                if (inst2 != null && inst2.isPipIsolatedWindow() && !inst2InPip) {
                    inst2.promoteFromIsolatedToFullBrowser()
                }
                return SecondaryBrowserActivity::class.java
            }

            if (inst2InPip) {
                if (inst2 != null && !inst2.isStandaloneWindow() && !inst2.isPipIsolatedWindow()) {
                    inst2.detachOtherTabsForNewInstance(hasIncomingIntentUrl)
                }
                if (inst1 != null && inst1.isPipIsolatedWindow() && !inst1InPip) {
                    inst1.promoteFromIsolatedToFullBrowser()
                }
                return MainActivity::class.java
            }

            if (inst2 != null && !inst2.isPipIsolatedWindow()) {
                return SecondaryBrowserActivity::class.java
            }
            if (inst1 != null && !inst1.isPipIsolatedWindow()) {
                return MainActivity::class.java
            }
            if (inst1 == null) {
                return MainActivity::class.java
            }
            return SecondaryBrowserActivity::class.java
        }
    }

    private val mediaPlaybackListener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing && !isDestroyed && (isCurrentlyFullscreen || isInPictureInPictureMode)) {
                updatePipParams(isCurrentlyFullscreen)
            }
        }
    }

    fun isStandaloneWindow(): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        return viewModel.isStandaloneMode.value
    }

    fun isPipIsolatedWindow(): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        return viewModel.isPipIsolatedMode.value
    }

    fun ownsTab(tabId: Long): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        return viewModel.ownsTab(tabId)
    }

    fun closeOwnedTab(tabId: Long) {
        val viewModel: BrowserViewModel by viewModels()
        viewModel.closeTabById(tabId)
    }

    var isReclaimingPipTab by mutableStateOf(false)
    var isClosingIsolatedPipWindow by mutableStateOf(false)
    var isMergingIntoOtherInstance by mutableStateOf(false)

    fun applyExternalTabSnapshot(latestTab: Tab) {
        val viewModel: BrowserViewModel by viewModels()
        viewModel.syncExternalTabSnapshot(latestTab)
    }

    fun detachOtherTabsForNewInstance(hasIncomingIntentUrl: Boolean = false) {
        val viewModel: BrowserViewModel by viewModels()
        val mediaTabId = viewModel.geckoManager.getActiveMediaTabId()
        viewModel.detachOtherTabsForNewInstance(mediaTabId, hasIncomingIntentUrl)
    }

    fun promoteFromIsolatedToFullBrowser() {
        val viewModel: BrowserViewModel by viewModels()
        viewModel.promoteFromIsolatedToFullBrowser()
    }

    fun releaseAllTabsForMergeAndFinish(): ReleasedBrowserState {
        val viewModel: BrowserViewModel by viewModels()
        isMergingIntoOtherInstance = true
        val state = viewModel.releaseStateForMergeIntoPipInstance()
        activeGeckoView?.releaseSession()
        (application as CustomApplication).geckoManager.clearDelegatesForOwner(this)
        finishAndRemoveTask()
        return state
    }

    fun mergeBackFromFullBrowserInstance() {
        val viewModel: BrowserViewModel by viewModels()
        if (!viewModel.isPipIsolatedMode.value) return
        val otherBrowser = findOtherFullBrowserForMerge(this)
        val releasedState = otherBrowser?.releaseAllTabsForMergeAndFinish()
        viewModel.mergeFromFullBrowserInstance(releasedState)
        currentFullBrowserInstance = java.lang.ref.WeakReference(this)
    }

    fun releasePipTabForHandoff(tabId: Long): ReclaimedPipTabInfo? {
        val viewModel: BrowserViewModel by viewModels()
        val tab = viewModel.tabs.firstOrNull { it.id == tabId } ?: return null
        val gm = (application as CustomApplication).geckoManager
        val wasPlaying = !gm.isTabMediaPaused(tabId)
        val session = gm.peekSession(tabId)

        isReclaimingPipTab = true
        gm.setPipMode(false, session)
        gm.sendVideoCommandForTab(tabId, "exit_fullscreen_speed")
        gm.unmarkPipIsolatedTab(tabId)

        activeGeckoView?.releaseSession()
        viewModel.isPipIsolatedMode.value = false

        isCurrentlyFullscreen = false
        isEnteringPip = false
        wasInPipMode = false
        isPipMode = false
        updatePipParams(false)
        finishAndRemoveTask()
        return ReclaimedPipTabInfo(tab, wasPlaying)
    }

    fun finishIsolatedPipWindow(forceCloseSession: Boolean = false) {
        if (isFinishing || isDestroyed || isReclaimingPipTab || isClosingIsolatedPipWindow) return
        val viewModel: BrowserViewModel by viewModels()
        if (!viewModel.isPipIsolatedMode.value) return
        val gm = (application as CustomApplication).geckoManager
        isClosingIsolatedPipWindow = true
        isCurrentlyFullscreen = false
        isEnteringPip = false
        wasInPipMode = false
        isPipMode = false
        updatePipParams(false)
        val ownedTabs = viewModel.tabs.toList()
        viewModel.isPipIsolatedMode.value = false
        activeGeckoView?.releaseSession()
        ownedTabs.forEach { tab ->
            val session = gm.peekSession(tab.id)
            gm.setPipMode(false, session)
            gm.sendVideoCommandForTab(tab.id, "pause")
            gm.sendVideoCommandForTab(tab.id, "exit_fullscreen_speed")
            gm.clearMediaProtectionForClosedPipTab(tab.id)
            if (!forceCloseSession && isTabOwnedByOtherInstance(tab.id, this)) {
                gm.markTabNeedsExitFullscreen(tab.id)
                gm.flushAndPersistTabState(tab.id)
                session?.let { s ->
                    if (s.isOpen) {
                        s.exitFullScreen()
                        s.setActive(false)
                    }
                }
            } else {
                gm.closeSession(tab)
            }
        }
        finishAndRemoveTask()
    }

    private fun isSystemPipAllowed(): Boolean {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return false
        val appOps = getSystemService(APP_OPS_SERVICE) as? AppOpsManager ?: return true
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    val newUrlFromIntent = MutableStateFlow<String?>(null)

    private var pendingFilePrompt: GeckoSession.PromptDelegate.FilePrompt? = null
    private var pendingFileResult: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? = null

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val prompt = pendingFilePrompt
        val geckoResult = pendingFileResult

        if (result.resultCode == RESULT_OK && prompt != null && geckoResult != null) {
            val data = result.data
            val uri = data?.data
            val clipData = data?.clipData

            // We use a Coroutine to handle file copying so we don't block the UI thread
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val response = when {
                        clipData != null -> {
                            val uris = mutableListOf<Uri>()
                            for (i in 0 until clipData.itemCount) {
                                // Copy each file to cache
                                val localUri = copyFileToCache(clipData.getItemAt(i).uri)
                                if (localUri != null) uris.add(localUri)
                            }
                            prompt.confirm(this@MainActivity, uris.toTypedArray())
                        }

                        uri != null -> {
                            // Copy single file to cache
                            val localUri = copyFileToCache(uri)
                            if (localUri != null) {
                                prompt.confirm(this@MainActivity, localUri)
                            } else {
                                prompt.dismiss()
                            }
                        }

                        else -> prompt.dismiss()
                    }

                    withContext(Dispatchers.Main) {
                        geckoResult.complete(response)
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        geckoResult.complete(prompt.dismiss())
                    }
                }
            }
        } else {
            geckoResult?.complete(prompt?.dismiss())
        }
        pendingFilePrompt = null
        pendingFileResult = null
    }

    /**
     * Copies a content:// URI to a local file in the app cache and returns a file:// URI.
     * This is required because GeckoView often fails to resolve modern Android content URIs.
     */
    private fun copyFileToCache(contentUri: Uri): Uri? {
        return try {
            val fileName = getFileName(contentUri)
            val tempFile = File(cacheDir, fileName)

            contentResolver.openInputStream(contentUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(tempFile)
        } catch (_: Exception) {
            null
        }
    }

    private fun getFileName(uri: Uri): String {
        var name = "upload_${System.currentTimeMillis()}"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex != -1) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    fun openFilePicker(
        prompt: GeckoSession.PromptDelegate.FilePrompt,
        result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) {
        pendingFilePrompt = prompt
        pendingFileResult = result

        val rawTypes = prompt.mimeTypes?.filter { it.isNotBlank() }.orEmpty()
        val resolvedTypes = mutableListOf<String>()
        var hasUnresolvedOrWildcard = rawTypes.isEmpty()

        for (raw in rawTypes) {
            val token = raw.substringBefore(';').trim().lowercase()
            if (token == "*/*") {
                hasUnresolvedOrWildcard = true
                break
            } else if (token.startsWith(".")) {
                val ext = token.removePrefix(".")
                val mapped = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                if (mapped != null) {
                    resolvedTypes.add(mapped)
                } else {
                    hasUnresolvedOrWildcard = true
                    break
                }
            } else if (token.contains('/') && token.substringBefore('/')
                    .isNotBlank() && token.substringAfter('/').isNotBlank()
            ) {
                resolvedTypes.add(token)
            } else {
                hasUnresolvedOrWildcard = true
                break
            }
        }

        // use get_content for widest compatibility with standard web uploads
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            if (hasUnresolvedOrWildcard || resolvedTypes.isEmpty()) {
                type = "*/*"
            } else if (resolvedTypes.size == 1 && (
                        resolvedTypes[0].startsWith("image/") ||
                                resolvedTypes[0].startsWith("video/") ||
                                resolvedTypes[0].startsWith("audio/")
                        )
            ) {
                type = resolvedTypes[0]
            } else {
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, resolvedTypes.distinct().toTypedArray())
            }

            if (prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }

        try {
            filePickerLauncher.launch(Intent.createChooser(intent, "Select File"))
        } catch (_: ActivityNotFoundException) {
            // fallback to open_document if no app handles get_content
            val fallbackIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                if (prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
            try {
                filePickerLauncher.launch(fallbackIntent)
            } catch (_: Exception) {
                pendingFilePrompt = null
                pendingFileResult = null
                result.complete(prompt.dismiss())
            }
        }
    }

    @SuppressLint(
        "SetJavaScriptEnabled",
//        configure orientation manually
        "SourceLockedOrientationActivity"
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.dark(
                android.graphics.Color.TRANSPARENT,
            )
        )
        window.isNavigationBarContrastEnforced = false


        super.onCreate(savedInstanceState)
        registerInstance(this)
//        val isPwa = intent?.getBooleanExtra("is_pwa", false) == true
//        val isClonedBrowser = intent?.getBooleanExtra("is_cloned_browser", false) == true

//        if (!isTaskRoot && !isPwa && !isClonedBrowser) {
//            // We are trapped inside another app's task!
//            // Clone the intent, add the NEW_TASK flag, and fire it to our Main Browser task!
//            val bounceIntent = Intent(intent).apply {
//                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
//            }
//            startActivity(bounceIntent)
//
//            // Immediately kill this ghost window so it disappears from Google Keep
//            finish()
//            return
//        }


        handleIntent(intent, isColdStart = true)

        if (!hasOtherLiveInstance(this)) {
            lifecycleScope.launch(Dispatchers.IO) {
                cacheDir.listFiles()?.forEach {
                    if (it.name != "opened_files") it.delete()
                }
                val openedDir = File(cacheDir, "opened_files")
                if (openedDir.exists()) {
                    val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                    openedDir.listFiles()?.forEach { child ->
                        if (child.lastModified() < cutoff) child.deleteRecursively()
                    }
                }
            }
        }
//        GeckoRuntime.getDefault(applicationContext)



        createNotificationChannel(this)

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter().apply {
                addAction(ACTION_PIP_PREV_TRACK)
                addAction(ACTION_PIP_PREV_5)
                addAction(ACTION_PIP_PLAY_PAUSE)
                addAction(ACTION_PIP_NEXT_5)
                addAction(ACTION_PIP_NEXT_TRACK)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        (application as CustomApplication).geckoManager.addMediaPlaybackStateListener(mediaPlaybackListener)

        val startupViewModel: BrowserViewModel by viewModels()
        if (startupViewModel.browserSettings.value.isFullscreenMode) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            val viewModel: BrowserViewModel = viewModel()
            val settings by viewModel.browserSettings.collectAsState()
            Theme(dynamicColor = settings.isEnabledMaterialYou) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    BrowserScreen(
                        innerPadding = innerPadding,
                        modifier = Modifier,
                        newUrlFlow = newUrlFromIntent,
                        initialIntentUrl = if (viewModel.isStandaloneMode.value) null else intent?.dataString,
                        viewModel = viewModel
                    )
                }
            }
        }

    }

    override fun onStop() {
        super.onStop()
        if (isReclaimingPipTab || isClosingIsolatedPipWindow || isMergingIntoOtherInstance) return
        val viewModel: BrowserViewModel by viewModels()
        if (isInPictureInPictureMode
            || isPipMode || isEnteringPip
        ) return
        if (!viewModel.isStandaloneMode.value && !viewModel.isPipIsolatedMode.value) {
            viewModel.flushLiveTabStatesToDisk()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterInstance(this)
        val gm = (application as CustomApplication).geckoManager
        gm.removeMediaPlaybackStateListener(mediaPlaybackListener)
        try {
            unregisterReceiver(pipActionReceiver)
        } catch (_: Exception) {
        }
        if (currentFullBrowserInstance?.get() == this) {
            currentFullBrowserInstance = null
        }
        if (!isChangingConfigurations && !isReclaimingPipTab && !isClosingIsolatedPipWindow && !isMergingIntoOtherInstance) {
            val viewModel: BrowserViewModel by viewModels()
            viewModel.tabs.toList().forEach { tab ->
                if (!isTabOwnedByOtherInstance(tab.id, this)) {
                    gm.unmarkPipIsolatedTab(tab.id)
                    gm.closeSession(tab)
                }
            }
            if (viewModel.isStandaloneMode.value) {
                viewModel.pwaTab.value?.let { pwa ->
                    if (!isTabOwnedByOtherInstance(pwa.id, this)) {
                        gm.closeSession(pwa)
                    }
                }
            }
            if (!hasAnyLiveInstance()) {
                gm.stopAllMediaImmediate()
            }
        }
        gm.clearDelegatesForOwner(this)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        return viewModel.keyboardShortcutManager.handleKeyEvent(event, viewModel) || super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        return when (viewModel.keyboardShortcutManager.handleTouchEvent(ev, viewModel)) {
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.PASS_THROUGH -> {
                super.dispatchTouchEvent(ev)
            }
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.CONSUME -> {
                true
            }
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.CANCEL_AND_CONSUME -> {
                val cancelEv = MotionEvent.obtain(ev).apply {
                    action = MotionEvent.ACTION_CANCEL
                }
                super.dispatchTouchEvent(cancelEv)
                cancelEv.recycle()
                true
            }
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        val viewModel: BrowserViewModel by viewModels()
        when (viewModel.keyboardShortcutManager.handleGenericMotionEvent(ev, viewModel)) {
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.PASS_THROUGH -> {}
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.CONSUME -> return true
            marcinlowercase.a.core.manager.KeyboardShortcutManager.MouseTouchResult.CANCEL_AND_CONSUME -> {
                val cancelEv = MotionEvent.obtain(ev).apply {
                    action = MotionEvent.ACTION_CANCEL
                }
                super.dispatchTouchEvent(cancelEv)
                cancelEv.recycle()
                return true
            }
        }

        val isShiftHeld = (ev.metaState and KeyEvent.META_SHIFT_ON) != 0
        val isRightMouseHeld = viewModel.keyboardShortcutManager.isRightMouseButtonDown(ev)
        if (ev.actionMasked == MotionEvent.ACTION_SCROLL &&
            (isShiftHeld || isRightMouseHeld) &&
            ev.getAxisValue(MotionEvent.AXIS_HSCROLL) == 0f
        ) {
            val vScroll = ev.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (vScroll != 0f) {
                if (isShiftHeld) {
                    viewModel.keyboardShortcutManager.cancelShiftTap()
                }
                val converted = convertVerticalScrollToHorizontal(ev, -vScroll)
                return try {
                    super.dispatchGenericMotionEvent(converted)
                } finally {
                    converted.recycle()
                }
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun convertVerticalScrollToHorizontal(ev: MotionEvent, hScroll: Float): MotionEvent {
        val pointerCount = ev.pointerCount
        val properties = Array(pointerCount) { i ->
            MotionEvent.PointerProperties().also { ev.getPointerProperties(i, it) }
        }
        val coords = Array(pointerCount) { i ->
            MotionEvent.PointerCoords().also {
                ev.getPointerCoords(i, it)
                if (i == 0) {
                    it.setAxisValue(MotionEvent.AXIS_HSCROLL, hScroll)
                    it.setAxisValue(MotionEvent.AXIS_VSCROLL, 0f)
                }
            }
        }
        val cleanMeta = ev.metaState and (
            KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON or KeyEvent.META_SHIFT_RIGHT_ON
        ).inv()
        val cleanButtonState = ev.buttonState and MotionEvent.BUTTON_SECONDARY.inv()
        return MotionEvent.obtain(
            ev.downTime,
            ev.eventTime,
            ev.action,
            pointerCount,
            properties,
            coords,
            cleanMeta,
            cleanButtonState,
            ev.xPrecision,
            ev.yPrecision,
            ev.deviceId,
            ev.edgeFlags,
            ev.source,
            ev.flags
        )
    }


    //region Intent
    //region Intent
//region Intent
//region Intent
    private fun handleIntent(intent: Intent?, isColdStart: Boolean = false) {
        val viewModel: BrowserViewModel by viewModels()

        if (intent?.action == "marcinlowercase.a.WEB_NOTIFICATION_CLICK") {
            try {
                val webNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(
                        "web_notification",
                        org.mozilla.geckoview.WebNotification::class.java
                    )
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra("web_notification")
                }

                // This natively triggers the JavaScript `notification.onclick` event!
                webNotification?.click()
            } catch (e: Exception) {
                Log.e("GeckoExt", "Failed to click WebNotification", e)
            }
            // It's safe to return early if the intent was purely a notification click
            return
        }

        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.let { urlFromIntent ->

                val isPwa = intent.getBooleanExtra("is_pwa", false)
                val targetProfileId = intent.getStringExtra("profileId")

                // Activate Standalone Mode if launched from the WebAPK
                viewModel.isStandaloneMode.value = isPwa

                if (isPwa) {
                    viewModel.initPwa(
                        urlFromIntent,
                        targetProfileId ?: viewModel.activeProfileId.value
                    )
                } else {
                    // Normal Browser Mode: Rely on TabManager for cold starts, Flow for hot starts
                    if (!isColdStart) {
                        newUrlFromIntent.update { urlFromIntent }
                    }
                }
            }
        } else {
            viewModel.isStandaloneMode.value = false
        }

        if (!viewModel.isStandaloneMode.value && !viewModel.isPipIsolatedMode.value) {
            val oldInstance = currentFullBrowserInstance?.get()
            if (oldInstance != null &&
                oldInstance != this@MainActivity &&
                !oldInstance.isFinishing &&
                !oldInstance.isDestroyed &&
                !oldInstance.isReclaimingPipTab &&
                !oldInstance.isClosingIsolatedPipWindow &&
                !oldInstance.isMergingIntoOtherInstance &&
                !isActivityInPip(oldInstance) &&
                !oldInstance.isPipIsolatedWindow()
            ) {
                Log.i(
                    "MultiWindow",
                    "Killing old full browser instance to prevent state collision!"
                )
                try {
                    val caller = oldInstance.callingActivity
                    Log.i("marcCloned", "caller ${caller?.packageName}")
                    if (caller != null) {
                        val killIntent = Intent()

                        killIntent.component = caller
                        killIntent.putExtra("kill_shell", true)
                        killIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

                        startActivity(killIntent)
                    } else {
                        oldInstance.finishAndRemoveTask()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            // crown this window as the new active full browser
            currentFullBrowserInstance = java.lang.ref.WeakReference(this@MainActivity)
        }
    }

    override fun onNewIntent(intent: Intent) {
        Log.e("mrcLink", "onNewIntent")
        Log.e("mrcLink", "${intent.dataString}")
        Log.e("mrcLink", "")
        super.onNewIntent(intent)
        // Hot start!
        setIntent(intent)
        handleIntent(intent, isColdStart = false)
    }
    //endregion

    //region Pip

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isInPictureInPictureMode && !isPipMode) return
            val targetHost = intent?.getStringExtra("EXTRA_PIP_HOST_CLASS")
            if (targetHost != null && targetHost != this@MainActivity.javaClass.name) return
            val gm = (application as CustomApplication).geckoManager
            val viewModel: BrowserViewModel by viewModels()
            val tabId = viewModel.activeTab?.id
            when (intent?.action) {
                ACTION_PIP_PREV_TRACK -> gm.sendVideoCommandForTab(tabId, "prev_track")
                ACTION_PIP_PREV_5 -> gm.sendVideoCommandForTab(tabId, "prev_5")
                ACTION_PIP_PLAY_PAUSE -> {
                    if (gm.isTabMediaPaused(tabId)) gm.sendVideoCommandForTab(tabId, "play")
                    else gm.sendVideoCommandForTab(tabId, "pause")
                }

                ACTION_PIP_NEXT_5 -> gm.sendVideoCommandForTab(tabId, "next_5")
                ACTION_PIP_NEXT_TRACK -> gm.sendVideoCommandForTab(tabId, "next_track")
            }
        }
    }

    private fun buildPipActions(): List<RemoteAction> {
        val reqOffset = if (this is SecondaryBrowserActivity) 200 else 0
        fun makeAction(reqCode: Int, action: String, iconRes: Int, title: String): RemoteAction {
            val intent = Intent(action)
                .setPackage(packageName)
                .putExtra("EXTRA_PIP_HOST_CLASS", this.javaClass.name)
            val pending = PendingIntent.getBroadcast(
                this,
                reqCode + reqOffset,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return RemoteAction(
                Icon.createWithResource(this, iconRes),
                title,
                title,
                pending
            )
        }

        val viewModel: BrowserViewModel by viewModels()
        val gm = (application as CustomApplication).geckoManager
        val isPaused = gm.isTabMediaPaused(viewModel.activeTab?.id)
        val stepSec = gm.mediaSeekStepSeconds.toInt().coerceIn(1, 60)

        return viewModel.browserSettings.value.getPipActionList().map { action ->
            when (action) {
                PipAction.PREV_TRACK -> makeAction(
                    104,
                    ACTION_PIP_PREV_TRACK,
                    R.drawable.ic_skip_previous,
                    "Previous video"
                )

                PipAction.PREV_5 -> makeAction(
                    101,
                    ACTION_PIP_PREV_5,
                    R.drawable.ic_replay_5,
                    "Back ${stepSec}s"
                )

                PipAction.PLAY_PAUSE -> if (isPaused) {
                    makeAction(102, ACTION_PIP_PLAY_PAUSE, R.drawable.ic_play_arrow, "Play")
                } else {
                    makeAction(102, ACTION_PIP_PLAY_PAUSE, R.drawable.ic_pause, "Pause")
                }

                PipAction.NEXT_5 -> makeAction(
                    103,
                    ACTION_PIP_NEXT_5,
                    R.drawable.ic_forward_5,
                    "Forward ${stepSec}s"
                )

                PipAction.NEXT_TRACK -> makeAction(
                    105,
                    ACTION_PIP_NEXT_TRACK,
                    R.drawable.ic_skip_next,
                    "Next video"
                )
            }
        }
    }

    private var pipAspectRatio = android.util.Rational(16, 9)

    fun updateVideoAspectRatio(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val ratio = width.toFloat() / height.toFloat()
        // clamp inside android's allowed pip aspect ratio bounds
        pipAspectRatio = when {
            ratio > 2.38f -> android.util.Rational(238, 100)
            ratio < 0.42f -> android.util.Rational(42, 100)
            else -> android.util.Rational(width, height)
        }
        if (isCurrentlyFullscreen) {
            updatePipParams(true)
        }
    }

    fun updatePipParams(isDataFullscreen: Boolean) {
        val viewModel: BrowserViewModel by viewModels()
        val effectiveAutoEnter =
            isDataFullscreen && viewModel.browserSettings.value.isEnabledBackgroundPlayback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = android.app.PictureInPictureParams.Builder()
                .setAutoEnterEnabled(effectiveAutoEnter)
                .setSeamlessResizeEnabled(false)
                .setAspectRatio(pipAspectRatio)
                .setActions(buildPipActions())
                .build()
            setPictureInPictureParams(params)
        } else if (isInPictureInPictureMode) {
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(pipAspectRatio)
                .setActions(buildPipActions())
                .build()
            setPictureInPictureParams(params)
        }
    }

    var isCurrentlyFullscreen by mutableStateOf(false)
    var isEnteringPip by mutableStateOf(false)
    var activeGeckoView: GeckoView? = null
    var pipTransitionGraceUntilMs = 0L
    var wasInPipMode = false
    var wasPipDismissed by mutableStateOf(false)

    private fun hideKeyboardAndClearFocus() {
        try {
            val view = window.decorView
            val imm =
                getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
            currentFocus?.clearFocus()
            view.clearFocus()
        } catch (_: Exception) {
        }
    }

    override fun onUserLeaveHint() {
        hideKeyboardAndClearFocus()

        val viewModel: BrowserViewModel by viewModels()
        val allowBackground = viewModel.browserSettings.value.isEnabledBackgroundPlayback

        if (isCurrentlyFullscreen && allowBackground && isSystemPipAllowed()) {
            val hadOtherPip = closeOtherPipBrowserInstances(this)
            // cancel any in-progress touch on geckoview so hold-to-2x does not stick during swipe home
            activeGeckoView?.let { gv ->
                val now = android.os.SystemClock.uptimeMillis()
                val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
                    .apply { source = InputDevice.SOURCE_UNKNOWN }
                gv.dispatchTouchEvent(cancelEvent)
                cancelEvent.recycle()
            }

            viewModel.geckoManager.setPipMode(true, activeGeckoView?.session)
            isEnteringPip = true

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || hadOtherPip) {
                enterPip()
            }
        }

        super.onUserLeaveHint()
    }

    private fun enterPip() {
        val params = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio)
            .setActions(buildPipActions())
            .build()
        enterPictureInPictureMode(params)
    }

    var isPipMode by mutableStateOf(false)

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isReclaimingPipTab || isClosingIsolatedPipWindow || isMergingIntoOtherInstance) return
        val viewModel: BrowserViewModel by viewModels()
        isPipMode = isInPictureInPictureMode
        viewModel.geckoManager.setPipMode(isInPictureInPictureMode, activeGeckoView?.session)

        if (isInPictureInPictureMode) {
            closeOtherPipBrowserInstances(this)
            wasInPipMode = true
            wasPipDismissed = false
            isEnteringPip = false
            viewModel.activeTab?.let {
                viewModel.geckoManager.getSession(it).setActive(true)
            }
        } else {
            isEnteringPip = false
            pipTransitionGraceUntilMs = System.currentTimeMillis() + 450L
            // handle devices that invoke onStop before onPictureInPictureModeChanged when dismissing pip
            if (wasInPipMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                wasInPipMode = false
                wasPipDismissed = true
                isCurrentlyFullscreen = false
                updatePipParams(false)
                viewModel.updateUI {
                    it.copy(
                        isOnFullscreenVideo = false,
                        isMediaControlPanelDisplayed = false,
                        isMediaControlPanelVisible = false
                    )
                }
                viewModel.geckoManager.setNotificationPlayPauseHidden(true, activeGeckoView?.session)
                viewModel.geckoManager.sendVideoCommandForTab(viewModel.activeTab?.id, "pause")
                viewModel.geckoManager.sendVideoCommandForTab(viewModel.activeTab?.id, "exit_fullscreen_speed")
                updateVideoAspectRatio(16, 9)
                if (viewModel.isPipIsolatedMode.value) {
                    finishIsolatedPipWindow()
                }
            } else {
                wasInPipMode = false
                viewModel.geckoManager.setPipMode(false, activeGeckoView?.session)
                viewModel.geckoManager.setNotificationPlayPauseHidden(false, activeGeckoView?.session)
                if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                    viewModel.isPipIsolatedMode.value &&
                    !wasPipDismissed
                ) {
                    mergeBackFromFullBrowserInstance()
                }
            }
            if (!wasPipDismissed && isCurrentlyFullscreen) {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val viewModel: BrowserViewModel by viewModels()
        if (!isInPictureInPictureMode) {
            val wasThisActivityInPip = wasInPipMode || isPipMode || isEnteringPip
            isEnteringPip = false
            wasInPipMode = false
            val gm = (application as CustomApplication).geckoManager
            if (wasThisActivityInPip) {
                gm.setPipMode(false, activeGeckoView?.session)
                gm.setNotificationPlayPauseHidden(false, activeGeckoView?.session)
            } else if (!hasAnyActivityInPip()) {
                gm.setPipMode(false)
                gm.setNotificationPlayPauseHidden(false)
            }
            if (!isPipMode) {
                syncGeckoDisplayMetrics(this, gm.runtime, getCurrentDisplayId(this))
            }
            if (viewModel.isPipIsolatedMode.value && !wasPipDismissed && !isReclaimingPipTab && !isClosingIsolatedPipWindow) {
                mergeBackFromFullBrowserInstance()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (isReclaimingPipTab || isClosingIsolatedPipWindow || isMergingIntoOtherInstance) return

        hideKeyboardAndClearFocus()

        val gm = (application as CustomApplication).geckoManager
        val viewModel: BrowserViewModel by viewModels()
        val inOrEnteringPip = isInPictureInPictureMode || isPipMode || isEnteringPip
        if (!viewModel.isStandaloneMode.value && !viewModel.isPipIsolatedMode.value && !inOrEnteringPip) {
            gm.flushOpenSessionStates()
        }

        if (inOrEnteringPip) {
            viewModel.activeTab?.let {
                gm.getSession(it).setActive(true)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        // Force Landscape orientation report to Gecko if we are Fullscreen + PiP
        // This prevents Gecko from exiting fullscreen due to "Portrait" home screen signals
        if (isCurrentlyFullscreen && (isEnteringPip || isInPictureInPictureMode)) {
            newConfig.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        super.onConfigurationChanged(newConfig)
    }
    //endregion
}

@SuppressLint("SourceLockedOrientationActivity", "ClickableViewAccessibility")
@Composable
fun BrowserScreen(
    modifier: Modifier = Modifier,
    innerPadding: PaddingValues,
    newUrlFlow: StateFlow<String?>,
    initialIntentUrl: String? = null,
    viewModel: BrowserViewModel = viewModel()
) {


    //region Variables
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val mainActivity = context as MainActivity

    val isPipMode = mainActivity.isPipMode
    var saveTrigger by remember { mutableIntStateOf(0) }

    val imeInsets = WindowInsets.ime.asPaddingValues()
    val keyboardHeight = imeInsets.calculateBottomPadding()
    val isKeyboardVisible = keyboardHeight > 0.dp

    //region Load from ViewModel

    val settingsState = viewModel.browserSettings.collectAsState()
    val settings = settingsState.value

    // 1. Grab the active primary color from the Theme
    val currentPrimaryColor = MaterialTheme.colorScheme.primary.toArgb()

    // 2. Automatically sync it to your settings whenever the OS theme changes!
    LaunchedEffect(currentPrimaryColor, settings.isEnabledMaterialYou) {
        // Only override the color if "Material You" is turned ON
        // AND the current highlight color doesn't match the new OS color
        if (settings.isEnabledMaterialYou && settings.highlightColor != currentPrimaryColor) {
            viewModel.updateSettings {
                it.copy(highlightColor = currentPrimaryColor)
            }
        }
    }

    val uiState = viewModel.uiState.collectAsState()
    val configuration = LocalConfiguration.current
    val isInPipOrVideoFullscreen = isPipMode ||
        mainActivity.isInPictureInPictureMode ||
        mainActivity.isEnteringPip ||
        mainActivity.isCurrentlyFullscreen ||
        uiState.value.isOnFullscreenVideo
    val isFirstModeLoad = !isInPipOrVideoFullscreen &&
        settings.isFirstLoadFor(uiState.value.currentDisplayId, uiState.value.windowMode)

    viewModel.initializeTabs(initialIntentUrl)
    if (mainActivity.isReclaimingPipTab || mainActivity.isClosingIsolatedPipWindow || mainActivity.isMergingIntoOtherInstance || viewModel.activeTab == null) {
        return
    }
    val activeTabIndex by viewModel.activeTabIndex.collectAsState()

    //endregion
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hapticFeedback = LocalHapticFeedback.current


    // avoid saving large urls, data uris, or raw html into the binder saved state bundle
    val textFieldState = remember { TextFieldState(viewModel.activeTab!!.currentURL.toDomain()) }


    val currentDomain = viewModel.siteSettingsManager.getDomain(viewModel.activeTab?.currentURL)
    val isCurrentDomainDesktop =
        currentDomain?.let { viewModel.siteSettings[it]?.isDesktopMode } ?: false

    val activeSession =
        remember(viewModel.activeTab!!.id, viewModel.sessionRefreshTrigger.intValue) {
            viewModel.geckoManager.getSession(
                tab = viewModel.activeTab!!,
//                isDesktopMode = settings.isDesktopMode,
                isDesktopMode = isCurrentDomainDesktop,

                isEnabledBackgroundPlayback = settings.isEnabledBackgroundPlayback
            )
        }
//    tab: Tab, isDesktopMode: Boolean = false, isEnabledBackgroundPlayback: Boolean = true


    LaunchedEffect(viewModel.activeTab?.id, currentDomain) {
        viewModel.onActiveDomainChanged(viewModel.activeTab?.id, currentDomain)
    }

    val sharpMode = if (uiState.value.isSettingCornerRadius) {
        SharpMode.ROUND
    } else {
        currentDomain?.takeIf { it.isNotBlank() && it != "about:blank" }?.let {
            viewModel.siteSettings[it]?.currentSharpMode()
        } ?: SharpMode.ROUND
    }

    val isBrowserTextFieldFocused = uiState.value.isFocusOnTextField ||
        viewModel.isFocusOnPromptTextField.value ||
        viewModel.landscapeInputSession.value != null

    val providerSharpMode = if (isBrowserTextFieldFocused) {
        SharpMode.ROUND
    } else {
        sharpMode
    }

    LaunchedEffect(providerSharpMode) {
        viewModel.syncActiveSharpModeForProvider(providerSharpMode.ordinal)
    }

    val isDoubleLayout = uiState.value.layoutMode == LayoutMode.DOUBLE && !uiState.value.isOnFullscreenVideo
    val isFloatingLayout = uiState.value.layoutMode == LayoutMode.FLOATING && !uiState.value.isOnFullscreenVideo
    val isCompactPhoneLandscape = uiState.value.isLandscape &&
        uiState.value.layoutMode == LayoutMode.DOUBLE &&
        (viewModel.windowSizeDp.value.height.takeIf { it > 0 } ?: configuration.screenHeightDp) < 520

    val hasSharpTopCorners = sharpMode != SharpMode.ROUND
    val hasSharpBottomCorners =
        sharpMode == SharpMode.SHARP || (sharpMode == SharpMode.SEMI_SHARP && isCompactPhoneLandscape)

    val animatedTopCornerRadius by animateDpAsState(
        targetValue = if (isPipMode || hasSharpTopCorners) 0.dp else settings.cornerRadiusForLayer(0).dp,
        label = "Top Corner Radius Animation",
    )
    val animatedBottomCornerRadius by animateDpAsState(
        targetValue = if (isPipMode || hasSharpBottomCorners) 0.dp else settings.cornerRadiusForLayer(
            0
        ).dp,
        label = "Bottom Corner Radius Animation",
    )


    //region Container Shape
    // device cutout
    // get the raw cutout padding values
    val cutoutPaddingValues = WindowInsets.displayCutout.asPaddingValues()
    val cutoutTop = cutoutPaddingValues.calculateTopPadding()
    val cutoutBottom = cutoutPaddingValues.calculateBottomPadding()
    val cutoutLeft = cutoutPaddingValues.calculateLeftPadding(LocalLayoutDirection.current)
    val cutoutRight = cutoutPaddingValues.calculateRightPadding(LocalLayoutDirection.current)

    val paddingAnimationSpec = if (
        isPipMode ||
        mainActivity.isEnteringPip ||
        mainActivity.isCurrentlyFullscreen ||
        uiState.value.isOnFullscreenVideo
    ) {
        snap()
    } else {
        spring(visibilityThreshold = Dp.VisibilityThreshold)
    }
    val isEffectivelyFullscreen = when (uiState.value.windowMode) {
        WindowMode.FLOAT -> !uiState.value.isExternalDisplay
        WindowMode.SPLIT -> false
        WindowMode.FULLSCREEN -> settings.isFullscreenMode || isCompactPhoneLandscape
    } || uiState.value.isOnFullscreenVideo

    // top padding
    val webViewTopPaddingFullscreen = if (hasSharpTopCorners && !uiState.value.isLandscape) {
        maxOf(cutoutTop, settings.cornerRadiusForLayer(0).dp)
    } else {
        cutoutTop
    }

    val webViewTopPaddingRegular = if (hasSharpTopCorners) {
        maxOf(
            maxOf(cutoutTop, settings.cornerRadiusForLayer(0).dp),
            innerPadding.calculateTopPadding()
        )
    } else {
        innerPadding.calculateTopPadding()
    }

    val webViewTopPaddingNormalScreen = if (isEffectivelyFullscreen) {
        webViewTopPaddingFullscreen
    } else {
        webViewTopPaddingRegular
    }

    val targetWebViewTopPadding =
        if (uiState.value.isSettingCornerRadius
            || isPipMode
        ) 0.dp else webViewTopPaddingNormalScreen

    val webViewTopPadding by animateDpAsState(
        targetValue = targetWebViewTopPadding,
        animationSpec = paddingAnimationSpec,
        label = "WebView Top Padding Animation",
    )

    // bottom padding
    val webViewBottomPaddingFullscreen =
        if (hasSharpBottomCorners && !uiState.value.isLandscape) {
            maxOf(cutoutBottom, settings.cornerRadiusForLayer(0).dp)
        } else {
            cutoutBottom
        }
    val tappableBottom = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
    val regularBottomInset = when {
        uiState.value.isExternalDisplay && uiState.value.windowMode == WindowMode.FULLSCREEN -> 0.dp
        uiState.value.isExternalDisplay -> tappableBottom
        else -> innerPadding.calculateBottomPadding()
    }
    val webViewBottomPaddingRegular = if (hasSharpBottomCorners) {
        maxOf(
            maxOf(cutoutBottom, settings.cornerRadiusForLayer(0).dp),
            regularBottomInset
        )
    } else {
        regularBottomInset
    }
    val webViewBottomPaddingNormalScreen = if (isEffectivelyFullscreen) {
        webViewBottomPaddingFullscreen
    } else {
        webViewBottomPaddingRegular
    }

    val targetWebViewBottomPadding = if (uiState.value.isSettingCornerRadius || isPipMode) {
        0.dp
    } else {
        webViewBottomPaddingNormalScreen
    }

    val webViewBottomPadding by animateDpAsState(
        targetValue = targetWebViewBottomPadding,
        animationSpec = paddingAnimationSpec,
        label = "WebView Bottom Padding Animation",
    )

    // start padding
    val webViewStartPaddingFullscreen =
        if (hasSharpBottomCorners && uiState.value.isLandscape) {
            maxOf(cutoutLeft, settings.cornerRadiusForLayer(0).dp)
        } else {
            cutoutLeft
        }
    val targetWebViewStartPadding =
        if (uiState.value.isSettingCornerRadius
            || isPipMode
        ) 0.dp else webViewStartPaddingFullscreen
    val webViewStartPadding by animateDpAsState(
        targetValue = targetWebViewStartPadding,
        animationSpec = paddingAnimationSpec,
        label = "WebView Start Padding Animation"
    )

    // end padding
    val webViewEndPaddingFullscreen = if (hasSharpBottomCorners && uiState.value.isLandscape) {
        maxOf(cutoutRight, settings.cornerRadiusForLayer(0).dp)
    } else {
        cutoutRight
    }
    val targetWebViewEndPadding =
        if (uiState.value.isSettingCornerRadius
            || isPipMode
        ) 0.dp else webViewEndPaddingFullscreen

    val webViewEndPadding by animateDpAsState(
        targetValue = targetWebViewEndPadding,
        animationSpec = paddingAnimationSpec,
        label = "WebView End Padding Animation"
    )

    val webViewPaddingValue = PaddingValues(
        start = webViewStartPadding,
        top = webViewTopPadding,
        end = webViewEndPadding,
        bottom = webViewBottomPadding
    )

    //endregion

    //region Panel Paddings
    // if keyboard is displayed, only need the regular padding, no need extra padding
    val floatingPanelBottomPaddingNoKeyboard = if (settings.isEnabledImmersiveWebview) {
        if (isEffectivelyFullscreen) {
            cutoutBottom
        } else {
            regularBottomInset
        }
    } else {
        if (isEffectivelyFullscreen) {
            webViewBottomPaddingFullscreen
        } else {
            webViewBottomPaddingRegular
        }
    }
    val floatingPanelBottomPadding by animateDpAsState(
        targetValue = if (isKeyboardVisible) (
                if (!uiState.value.isFocusOnTextField) settings.padding.dp else 0.dp
                ) else (floatingPanelBottomPaddingNoKeyboard),
        animationSpec = tween(settings.animationSpeedForLayer(1)),
        label = "Floating Panel Padding Animation"
    )
    val floatingPanelStartPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview -> cutoutLeft
            else -> targetWebViewStartPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "Floating Panel Start Padding Animation"
    )
    val floatingPanelEndPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview -> cutoutRight
            else -> targetWebViewEndPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "Floating Panel End Padding Animation"
    )

    val backSquareTopPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview ->
                if (isEffectivelyFullscreen) 0.dp else innerPadding.calculateTopPadding()
            else -> targetWebViewTopPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "BackSquare Top Padding Animation"
    )
    val backSquareBottomPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview ->
                if (isEffectivelyFullscreen) 0.dp else regularBottomInset
            else -> targetWebViewBottomPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "BackSquare Bottom Padding Animation"
    )
    val backSquareStartPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview -> 0.dp
            else -> targetWebViewStartPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "BackSquare Start Padding Animation"
    )
    val backSquareEndPadding by animateDpAsState(
        targetValue = when {
            uiState.value.isSettingCornerRadius || isPipMode -> 0.dp
            settings.isEnabledImmersiveWebview -> 0.dp
            else -> targetWebViewEndPadding
        },
        animationSpec = paddingAnimationSpec,
        label = "BackSquare End Padding Animation"
    )
    val backSquarePaddingValue = PaddingValues(
        start = backSquareStartPadding,
        top = backSquareTopPadding,
        end = backSquareEndPadding,
        bottom = backSquareBottomPadding
    )
    //endregion


    //region Permissions Handle

    val pendingWebAuthenticationResult = remember { mutableStateOf<GeckoResult<Intent>?>(null) }
    val webAuthenticationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                // pass FIDO result back to GeckoView even if intent data is empty
                pendingWebAuthenticationResult.value?.complete(result.data ?: Intent())
            } else {
                pendingWebAuthenticationResult.value?.completeExceptionally(Exception("WebAuthentication canceled or failed"))
            }
            pendingWebAuthenticationResult.value = null
        }
    )

    // keep GeckoRuntime.ActivityDelegate bound to the currently resumed activity
    val activityLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(activityLifecycleOwner, viewModel.geckoManager.runtime) {
        val delegate = GeckoRuntime.ActivityDelegate { intent ->
            pendingWebAuthenticationResult.value?.completeExceptionally(Exception("WebAuthentication superseded"))
            val geckoResult = GeckoResult<Intent>()
            pendingWebAuthenticationResult.value = geckoResult

            try {
                val request =
                    androidx.activity.result.IntentSenderRequest.Builder(intent.intentSender)
                        .build()
                webAuthenticationLauncher.launch(request)
            } catch (e: Exception) {
                geckoResult.completeExceptionally(e)
                pendingWebAuthenticationResult.value = null
            }

            geckoResult
        }
        viewModel.geckoManager.runtime.activityDelegate = delegate

        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.geckoManager.runtime.activityDelegate = delegate
            }
        }
        activityLifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            activityLifecycleOwner.lifecycle.removeObserver(observer)
            if (viewModel.geckoManager.runtime.activityDelegate === delegate) {
                viewModel.geckoManager.runtime.activityDelegate = null
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            // this result run when user click on the android dialog to result

            if (permissions.contains(Manifest.permission.CAMERA) || permissions.contains(Manifest.permission.RECORD_AUDIO)) {
                // if it is media permission, use the stored viewModel.pendingMediaPermissionRequest we stored later to display the app permission panel
                viewModel.pendingMediaPermissionRequest.value?.onResult?.invoke(
                    permissions,
                    viewModel.pendingMediaPermissionRequest
                )

            } else {
                // if it is location we have displayed the app permission panel before the android panel so just grant the result from android level
                viewModel.pendingPermissionRequest.value?.let { request: CustomPermissionRequest ->
                    viewModel.siteSettingsManager.getDomain(request.origin)?.let { domain ->
                        viewModel.savePermissionDecision(domain, permissions)
                    }
                }

                viewModel.pendingPermissionRequest.value?.onResult?.invoke(
                    permissions,
                    viewModel.pendingPermissionRequest
                )

                // clear the request to hide the panel.
                viewModel.pendingPermissionRequest.value = null
            }

        }
    )


    // Inside BrowserScreen composable in MainActivity.kt
    var pendingDriveCallback by remember { mutableStateOf<((String?) -> Unit)?>(null) }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        coroutineScope.launch {
            val token = viewModel.driveSyncManager.handleDriveAuthResult(result.data)
            pendingDriveCallback?.invoke(token)
            pendingDriveCallback = null
        }
    }


    //endregion

    val activity = context as Activity
    val gestureManager = remember { MediaGestureManager(activity) }
    isSystemInDarkTheme()
    val view = LocalView.current
    val density = LocalDensity.current


    val squareAlpha = remember { Animatable(0f) }


    rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (!isGranted) {
                Toast.makeText(context, "Notification permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    )
    val urlBarFocusRequester = remember { FocusRequester() }


    val geckoViewRef = remember { mutableStateOf<GeckoView?>(null) }
    var sampleTrigger by remember { mutableIntStateOf(0) }

    val targetTopBarColor = when {
        viewModel.landscapeInputSession.value != null -> MaterialTheme.colorScheme.surfaceContainer
        uiState.value.isSettingCornerRadius -> viewModel.backgroundColor.value
        isKeyboardVisible && uiState.value.useFullscreenTextInput -> MaterialTheme.colorScheme.surfaceContainer
        !settings.isEnabledImmersiveWebview -> Color.Black
        uiState.value.isOnFullscreenVideo -> Color.Black
        uiState.value.appState == AppState.BUILD && !uiState.value.isBuildPreview -> Color.Black
        viewModel.activeTab?.errorState != null -> Color.Black
        viewModel.activeTab?.currentURL.isNullOrBlank() || viewModel.activeTab?.currentURL == "about:blank" -> Color.Black
        else -> viewModel.sampledTopBarColor.value
    }

    val targetBottomBarColor = when {
        viewModel.landscapeInputSession.value != null -> MaterialTheme.colorScheme.surfaceContainer
        uiState.value.isSettingCornerRadius -> viewModel.backgroundColor.value
        isKeyboardVisible && uiState.value.useFullscreenTextInput -> MaterialTheme.colorScheme.surfaceContainer
        !settings.isEnabledImmersiveWebview -> Color.Black
        uiState.value.isOnFullscreenVideo -> Color.Black
        uiState.value.appState == AppState.BUILD && !uiState.value.isBuildPreview -> Color.Black
        viewModel.activeTab?.errorState != null -> Color.Black
        viewModel.activeTab?.currentURL.isNullOrBlank() || viewModel.activeTab?.currentURL == "about:blank" -> Color.Black
        isDoubleLayout -> targetTopBarColor
        else -> viewModel.sampledBottomBarColor.value
    }

    val animatedTopBarColor by animateColorAsState(
        targetValue = targetTopBarColor,
        animationSpec = tween(settings.animationSpeedForLayer(0)),
        label = "Top Bar Color Animation"
    )

    val animatedBottomBarColor by animateColorAsState(
        targetValue = targetBottomBarColor,
        animationSpec = tween(settings.animationSpeedForLayer(0)),
        label = "Bottom Bar Color Animation"
    )

    LaunchedEffect(
        sampleTrigger,
        settings.isEnabledImmersiveWebview,
        viewModel.activeTab?.id,
        viewModel.activeTab?.currentURL,
        uiState.value.appState,
        uiState.value.isBuildPreview,
        uiState.value.isOnFullscreenVideo
    ) {
        val tab = viewModel.activeTab
        val isShowingWeb = settings.isEnabledImmersiveWebview &&
                tab != null &&
                tab.errorState == null &&
                tab.currentURL.isNotBlank() &&
                tab.currentURL != "about:blank" &&
                !uiState.value.isOnFullscreenVideo &&
                !(uiState.value.appState == AppState.BUILD && !uiState.value.isBuildPreview)

        if (!isShowingWeb) {
            viewModel.sampledTopBarColor.value = Color.Black
            viewModel.sampledBottomBarColor.value = Color.Black
            return@LaunchedEffect
        }

        // debounce rapid scroll and load events before capturing surface pixels
        delay(120.milliseconds)
        if (mainActivity.isMergingIntoOtherInstance ||
            mainActivity.isReclaimingPipTab ||
            mainActivity.isClosingIsolatedPipWindow ||
            mainActivity.isFinishing ||
            mainActivity.isDestroyed
        ) {
            return@LaunchedEffect
        }
        val gv = geckoViewRef.value ?: return@LaunchedEffect
        if (!gv.isAttachedToWindow || gv.session == null) {
            return@LaunchedEffect
        }
        gv.capturePixels().accept(
            { bitmap ->
                if (bitmap != null) {
                    coroutineScope.launch(Dispatchers.Default) {
                        try {
                            val (topColor, bottomColor) = extractEdgeColorsFromBitmap(
                                bitmap = bitmap,
                                jsTopBg = viewModel.jsTopBackgroundColor.value,
                                jsBottomBg = viewModel.jsBottomBackgroundColor.value
                            )
                            withContext(Dispatchers.Main) {
                                viewModel.sampledTopBarColor.value = topColor
                                viewModel.sampledBottomBarColor.value = bottomColor
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            },
            { /* ignore if compositor is not ready yet */ }
        )
    }

    LaunchedEffect(keyboardHeight, settings.isEnabledImmersiveWebview) {
        if (settings.isEnabledImmersiveWebview) {
            // resample after ime open or close animation finishes
            delay(250.milliseconds)
            sampleTrigger++
        }
    }

    val insetsController = activity.let {
        WindowCompat.getInsetsController(
            it.window,
            it.window.decorView
        )
    }


//region OptionsPanel Drag State
    val optionsPanelHeight = (settings.heightForLayer(2) + settings.padding * 2).dp


    val appsPanelHeight = settings.maxContainerSizeForLayer(
        3,
        uiState.value.windowMode,
        ignoreSplitClamp = isFloatingLayout || uiState.value.isExternalDisplay
    ).dp

    val totalRevealHeight = optionsPanelHeight + settings.padding.dp + appsPanelHeight
    LaunchedEffect(optionsPanelHeight, appsPanelHeight, totalRevealHeight, density) {
        val optionsPx = with(density) { optionsPanelHeight.toPx() }
        val appsPx = with(density) { appsPanelHeight.toPx() }
        val totalPx = with(density) { totalRevealHeight.toPx() }

        if (uiState.value.optionsPanelHeightPx != optionsPx ||
            uiState.value.appsPanelHeightPx != appsPx ||
            uiState.value.totalRevealHeightPx != totalPx
        ) {
            viewModel.updateUI {
                it.copy(
                    optionsPanelHeightPx = optionsPx,
                    appsPanelHeightPx = appsPx,
                    totalRevealHeightPx = totalPx
                )
            }
        }
    }

    // 1. Keep track of where the panel actually is physically
    var lastSettledState by remember { mutableStateOf(RevealState.Hidden) }

    // 2. Define anchors dynamically
    val anchors = remember(
        uiState.value.optionsPanelHeightPx,
        uiState.value.totalRevealHeightPx,
        uiState.value.isOptionsPanelVisible,
        uiState.value.isAppsPanelVisible,
        lastSettledState // <-- ADD THIS to trigger recomposition when settled state changes
    ) {
        DraggableAnchors {
            RevealState.Hidden at 0f
            RevealState.Visible at -uiState.value.optionsPanelHeightPx

            // Keep the 'Expanded' anchor available so the panel can ANIMATE down smoothly.
            // It will only be removed once the panel has safely settled at 'Hidden'.
            if (uiState.value.isOptionsPanelVisible ||
                uiState.value.isAppsPanelVisible ||
                lastSettledState == RevealState.Visible ||
                lastSettledState == RevealState.Expanded
            ) {
                RevealState.Expanded at -uiState.value.totalRevealHeightPx
            }
        }
    }

    // 3. Pass 'lastSettledState' as the initialValue.
    val draggableState = rememberAnchoredDraggableState(
        initialValue = lastSettledState,
        anchors = anchors
    )

    val flingBehavior = AnchoredDraggableDefaults.flingBehavior(
        state = draggableState,
        positionalThreshold = { distance -> distance * 0.5f },
    )

    LaunchedEffect(draggableState.targetValue) {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LaunchedEffect(
        draggableState.settledValue,
        uiState.value.layoutMode,
        uiState.value.isOnFullscreenVideo
    ) {
        lastSettledState = draggableState.settledValue

        if (uiState.value.layoutMode == LayoutMode.DOUBLE && !uiState.value.isOnFullscreenVideo) {
            return@LaunchedEffect
        }

        if (uiState.value.isFocusOnUrlTextField || uiState.value.isFocusOnIconUrlTextField) {
            return@LaunchedEffect
        }

        val isOptionsVisible =
            draggableState.settledValue == RevealState.Visible || draggableState.settledValue == RevealState.Expanded
        val isAppsVisible = draggableState.settledValue == RevealState.Expanded

        if (uiState.value.isOptionsPanelVisible != isOptionsVisible || uiState.value.isAppsPanelVisible != isAppsVisible) {
            viewModel.updateUI {
                it.copy(
                    isOptionsPanelVisible = isOptionsVisible,
                    isAppsPanelVisible = isAppsVisible
                )
            }
        }
    }
    //endregion


    //endregion
    // region Top Function
    fun confirmationPopup(
        message: Int,
        url: String = "",
        onConfirm: () -> Unit,
        onCancel: () -> Unit = {}
    ) {
        if (settings.isEnabledConfirmation) {
            viewModel.confirmationState.value = ConfirmationDialogState(
                message = message,
                url = url,
                onConfirm = {
                    onConfirm()
                    viewModel.confirmationState.value = null // Automatically dismiss after action
                },
                onCancel = {
                    onCancel()
                    viewModel.confirmationState.value = null // Automatically dismiss after action
                }
            )
            viewModel.confirmationDisplayState.value = viewModel.confirmationState.value
        } else {
            onConfirm()
        }

    }

    var isShakeHighlightActive by remember { mutableStateOf(false) }
    var shakeTrigger by remember { mutableIntStateOf(0) }

    suspend fun hideBackSquare(blinkEffect: Boolean = true) {
        if (isShakeHighlightActive) return
        if (blinkEffect) {
            squareAlpha.snapTo(1f)
        }
        // wait two seconds then fade smoothly to idle opacity
        delay(300.milliseconds)
        if (isShakeHighlightActive) return
        squareAlpha.animateTo(
            targetValue = settingsState.value.backSquareIdleOpacity,
            animationSpec = tween(400)
        )
    }
// animate panel whenever state changes or mid-drag disable leaves offset away from target
    LaunchedEffect(
        uiState.value.isOptionsPanelVisible,
        uiState.value.isAppsPanelVisible,
        uiState.value.isFocusOnUrlTextField,
        uiState.value.isFocusOnIconUrlTextField,
        uiState.value.layoutMode,
        uiState.value.isOnFullscreenVideo,
        draggableState.settledValue,
        draggableState.isAnimationRunning
    ) {
        if (uiState.value.layoutMode == LayoutMode.DOUBLE && !uiState.value.isOnFullscreenVideo) {
            return@LaunchedEffect
        }

        val isUrlInputFocused =
            uiState.value.isFocusOnUrlTextField || uiState.value.isFocusOnIconUrlTextField
        val targetState = when {
            isUrlInputFocused -> RevealState.Hidden
            uiState.value.isAppsPanelVisible -> RevealState.Expanded
            uiState.value.isOptionsPanelVisible -> RevealState.Visible
            else -> RevealState.Hidden
        }

        val targetOffset = draggableState.anchors.positionOf(targetState)
        val isOffsetAtTarget =
            !targetOffset.isNaN() && kotlin.math.abs(draggableState.offset - targetOffset) < 1f

        if (!uiState.value.isBottomPanelVisible) {
            if (draggableState.currentValue != targetState || !isOffsetAtTarget) {
                draggableState.snapTo(targetState)
            }
            return@LaunchedEffect
        }
        if (draggableState.currentValue != targetState ||
            draggableState.targetValue != targetState ||
            (!draggableState.isAnimationRunning && !isOffsetAtTarget)
        ) {
            draggableState.animateTo(
                targetValue = targetState,
                animationSpec = tween(
                    durationMillis = settings.animationSpeedForLayer(1),
                )
            )
        }
    }

    val handlePermissionToggle = { domain: String?, permission: String, isGranted: Boolean ->
        if (domain != null) {
            // 1. Get the current settings for the domain, or create a new one if it doesn't exist.

            if (permission.contains(generic_location_permission)
                && isGranted
                && !(ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                        || ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED)
            ) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }

            viewModel.toggleSitePermission(domain, permission)
        }

    }
    val exitWindowCleanly = {
        activity.finishAndRemoveTask()
        if (!MainActivity.hasOtherLiveInstance(activity)) {
            exitProcess(0)
        }
    }
    val handleCloseInspectedTab = {
        val tabToClose = viewModel.currentInspectingTab
        if (tabToClose != null && viewModel.tabs.indexOf(tabToClose) > -1) {
            confirmationPopup(
                message = R.string.confirm_close_tab,
                onConfirm = {
                    viewModel.closeInspectedTab {
                        exitWindowCleanly()
                    }
                }
            )
        }
    }
    val closeAllTabs = {
        viewModel.closeAllTabsAndExit {
            exitWindowCleanly()
        }
    }
    val handleClearInspectedTabData = {
        confirmationPopup(
            message = R.string.confirm_clear_site_data,
            onConfirm = {
                val inspectingTab = viewModel.currentInspectingTab

                if (inspectingTab != null) {
                    val domain = viewModel.siteSettingsManager.getDomain(inspectingTab.currentURL)

                    if (domain != null) {
                        viewModel.clearDomainData(domain)
                        val runtime = viewModel.geckoManager.runtime
                        val flags = StorageController.ClearFlags.ALL
                        runtime.storageController.clearDataFromHost(domain, flags).then {
                            runOnUiThread {
                                // loop through ALL viewModel.tabs to find matches
                                viewModel.tabs.forEachIndexed { _, tab ->
                                    val tabDomain =
                                        viewModel.siteSettingsManager.getDomain(tab.currentURL)

                                    // check if this tab belongs to the domain just cleared
                                    if (tabDomain == domain) {
                                        viewModel.geckoManager.clearSavedState(tab.id)
                                        viewModel.updateTabById(tab.id) { t ->
                                            t.copy(savedState = null)
                                        }

                                        if (tab.id == viewModel.activeTab!!.id) {
                                            viewModel.geckoManager.closeSession(tab)
                                            viewModel.sessionRefreshTrigger.intValue++
                                        } else {
                                            MainActivity.finishIsolatedPipWindowForTab(tab.id)
                                            viewModel.geckoManager.forceKillSession(tab.id)
                                        }
                                    }
                                }
                            }
                            // Return a result to satisfy the chain
                            GeckoResult.fromValue(it)
                        }
                    }

                    viewModel.updateUI { it.copy(isTabDataPanelVisible = false) }
                }
            }
        )
    }
    var pendingBlobAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.pendingDownload?.let {
                viewModel.performDownloadEnqueue(it)
            }
        } else {
            Toast.makeText(context, "Storage permission denied", Toast.LENGTH_LONG).show()
        }

        // Execute the pending blob action (if any) and clear it
        pendingBlobAction?.invoke(isGranted)
        pendingBlobAction = null

        viewModel.pendingDownload = null
    }
    val startDownload =
        { url: String, userAgent: String, contentDisposition: String?, mimeType: String?, stream: java.io.InputStream? ->
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                if (stream != null) {
                    // 1. Guess the file name
                    var fileName = viewModel.getBestGuessFilename(url, contentDisposition, mimeType)
                    if (fileName.startsWith("downloadfile")) {
                        val ext = android.webkit.MimeTypeMap.getSingleton()
                            .getExtensionFromMimeType(mimeType) ?: "bin"
                        fileName = "download_${System.currentTimeMillis()}.$ext"
                    }

                    // 2. Wrap the core writing logic in a lambda
                    val performBlobWrite = {
                        coroutineScope.launch(Dispatchers.IO) {
                            var fileSize = 0L
                            try {
                                val resolver = context.contentResolver
                                val contentValues = android.content.ContentValues().apply {
                                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                                    put(
                                        MediaStore.Downloads.MIME_TYPE,
                                        mimeType ?: "application/octet-stream"
                                    )
                                    put(
                                        MediaStore.Downloads.RELATIVE_PATH,
                                        Environment.DIRECTORY_DOWNLOADS
                                    )
                                }
                                val uri = resolver.insert(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    contentValues
                                )
                                if (uri != null) {
                                    resolver.openOutputStream(uri)?.use { output ->
                                        stream.use { input -> fileSize = input.copyTo(output) }
                                    }
                                }

                                // 3. Update UI on success
                                withContext(Dispatchers.Main) {
                                    val downloadId = System.currentTimeMillis()
                                    val completedItem = DownloadItem(
                                        id = downloadId,
                                        url = url,
                                        filename = fileName,
                                        mimeType = mimeType ?: "application/octet-stream",
                                        status = DownloadStatus.SUCCESSFUL,
                                        progress = 100,
                                        totalBytes = fileSize,
                                        downloadedBytes = fileSize,
                                        isBlobDownload = true
                                    )

                                    viewModel.downloads.add(0, completedItem)
                                    viewModel.downloadTracker.saveDownloads(viewModel.downloads)

                                    viewModel.updateUI {
                                        it.copy(
                                            isUrlBarVisible = true,
                                            isDownloadPanelVisible = true,
                                            isSyncPanelVisible = false,
                                            isSettingsPanelVisible = false,
                                            isAppsPanelVisible = false,
                                            isFindInPageVisible = false,
                                            isNavPanelVisible = false,
                                            savedPanelState = null
                                        )
                                    }
                                }
                            } catch (e: Exception) {
                                e.printStackTrace()
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        "Blob download failed",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } finally {
                                // Important: Only close the stream AFTER writing finishes
                                try {
                                    stream.close()
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }

                    // 4. Check permissions and run
                    performBlobWrite()

                } else {
                    Toast.makeText(context, "Error: Data stream is empty", Toast.LENGTH_SHORT)
                        .show()
                }
            } else {
                // Standard HTTP/HTTPS download
                val params = DownloadParams(url, userAgent, contentDisposition, mimeType)

                val needsPermission = false
                val hasPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED

                if (needsPermission && !hasPermission) {
                    viewModel.pendingDownload = params
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    viewModel.performDownloadEnqueue(params)
                }
            }
        }

    fun resolveLiveActiveSession(): Pair<GeckoSession, Boolean> {
        val tab = viewModel.activeTab ?: return activeSession to false
        val poolSession = viewModel.geckoManager.peekSession(tab.id)
        val needsRefresh = poolSession !== activeSession ||
            viewModel.geckoManager.isSessionDead(activeSession)
        if (needsRefresh) {
            viewModel.geckoManager.forceKillSession(tab.id)
            viewModel.sessionRefreshTrigger.intValue++
            val fresh = viewModel.geckoManager.getSession(
                tab = tab,
                isDesktopMode = isCurrentDomainDesktop,
                isEnabledBackgroundPlayback = settings.isEnabledBackgroundPlayback
            )
            return fresh to true
        }
        return activeSession to false
    }

    fun navigateWebView() {
        val (liveSession, wasRefreshed) = resolveLiveActiveSession()
        when (viewModel.activeNavAction.value) {
            GestureNavAction.BACK -> if (viewModel.activeTab!!.canGoBack) {
                liveSession.goBack(true)
            }

            GestureNavAction.REFRESH -> {
                val tab = viewModel.activeTab
                if (tab?.errorState != null) {
                    val targetUrl = tab.errorState!!.failingUrl.ifBlank { tab.currentURL }
                    viewModel.updateTabById(tab.id) { it.copy(errorState = null) }
                    webViewLoad(liveSession, targetUrl, context)
                } else if (wasRefreshed && tab != null) {
                    webViewLoad(liveSession, tab.currentURL.ifBlank { settings.defaultUrl }, context)
                } else {
                    liveSession.reload()
                }
            }

            GestureNavAction.FORWARD -> if (viewModel.activeTab!!.canGoForward) {
                liveSession.goForward(true)
            }

            GestureNavAction.CLOSE_TAB -> {
                viewModel.activeTab?.let { viewModel.setTabLoading(it.id, false) }
                viewModel.closeActiveTab {
                    exitWindowCleanly()
                }
            }

            GestureNavAction.NEW_TAB -> {
                val newIndex = activeTabIndex + 1
                viewModel.createNewTab(newIndex, "")
            }

            GestureNavAction.NONE -> { /* Do nothing */
            }
        }
    }

    val handleOpenDownloadsFolder = {
        val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val genericFileManagerIntent = Intent(Intent.ACTION_GET_CONTENT).apply {

                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                setDataAndType(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "*/*")
            }
            try {
                context.startActivity(genericFileManagerIntent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "Could not find a file manager app.", Toast.LENGTH_LONG)
                    .show()
            }
        }
    }
    val handleOpenFile = { item: DownloadItem ->
        if (item.status == DownloadStatus.SUCCESSFUL) {

            val fileUri: Uri? = if (item.isBlobDownload) {
                // It's a blob file we saved manually. Use FileProvider.
                val downloadsDir =
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, item.filename)
                if (file.exists()) {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider", // Must match authority in manifest
                        file
                    )
                } else {
                    null
                }
            } else {
                // It's a standard download. Use the DownloadManager.
                val downloadManager =
                    context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                downloadManager.getUriForDownloadedFile(item.id)
            }

            if (fileUri != null) {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(fileUri, item.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                        context,
                        "No app found to open this file type.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                Toast.makeText(context, "File not found or has been deleted.", Toast.LENGTH_LONG)
                    .show()
            }
        } else {
            Toast.makeText(context, "Download has not completed.", Toast.LENGTH_SHORT).show()
        }
    }
    // endregion

    //region Single Panel


    val isLandscapeLayout = isDoubleLayout
    var activeMainPanel by remember { mutableStateOf<ActivePanel?>(null) }
    var activeBottomLeftPanel by remember { mutableStateOf<ActivePanel?>(null) }
    var activeOtherLandscapePanel by remember { mutableStateOf<ActivePanel?>(null) }

    LaunchedEffect(viewModel.suggestions.size, isLandscapeLayout) {
        if (viewModel.suggestions.isNotEmpty()) {
            if (isLandscapeLayout) activeBottomLeftPanel = ActivePanel.SUGGESTIONS
            else activeMainPanel = ActivePanel.SUGGESTIONS
        } else if (isLandscapeLayout && activeBottomLeftPanel == ActivePanel.SUGGESTIONS) {
            activeBottomLeftPanel = null
        }
    }
    LaunchedEffect(uiState.value.isSyncPanelVisible, isLandscapeLayout) {
        if (uiState.value.isSyncPanelVisible) {
            if (isLandscapeLayout) activeBottomLeftPanel = ActivePanel.SYNC
            else activeMainPanel = ActivePanel.SYNC
        } else if (isLandscapeLayout && activeBottomLeftPanel == ActivePanel.SYNC) {
            activeBottomLeftPanel = null
        }
    }
    LaunchedEffect(uiState.value.isDownloadPanelVisible, isLandscapeLayout) {
        if (uiState.value.isDownloadPanelVisible) {
            if (isLandscapeLayout) activeBottomLeftPanel = ActivePanel.DOWNLOADS
            else activeMainPanel = ActivePanel.DOWNLOADS
        } else if (isLandscapeLayout && activeBottomLeftPanel == ActivePanel.DOWNLOADS) {
            activeBottomLeftPanel = null
        }
    }
    LaunchedEffect(uiState.value.isAppsPanelVisible, isLandscapeLayout) {
        if (uiState.value.isAppsPanelVisible) {
            if (isLandscapeLayout) activeBottomLeftPanel = ActivePanel.APPS
            else activeMainPanel = ActivePanel.APPS
        } else if (isLandscapeLayout && activeBottomLeftPanel == ActivePanel.APPS) {
            activeBottomLeftPanel = null
        }
    }
    LaunchedEffect(viewModel.contextMenuData.value, isLandscapeLayout) {
        if (viewModel.contextMenuData.value != null) {
            if (isLandscapeLayout) activeOtherLandscapePanel = ActivePanel.CONTEXT_MENU
            else activeMainPanel = ActivePanel.CONTEXT_MENU
        } else if (isLandscapeLayout && activeOtherLandscapePanel == ActivePanel.CONTEXT_MENU) {
            activeOtherLandscapePanel = null
        }
    }
    LaunchedEffect(uiState.value.isFindInPageVisible, isLandscapeLayout) {
        if (uiState.value.isFindInPageVisible) {
            if (isLandscapeLayout) activeOtherLandscapePanel = ActivePanel.FIND_IN_PAGE
            else activeMainPanel = ActivePanel.FIND_IN_PAGE
        } else if (isLandscapeLayout && activeOtherLandscapePanel == ActivePanel.FIND_IN_PAGE) {
            activeOtherLandscapePanel = null
        }
    }
    LaunchedEffect(viewModel.jsDialogState.value, isLandscapeLayout) {
        if (viewModel.jsDialogState.value != null) {
            if (isLandscapeLayout) activeOtherLandscapePanel = ActivePanel.PROMPT
            else activeMainPanel = ActivePanel.PROMPT
        } else if (isLandscapeLayout && activeOtherLandscapePanel == ActivePanel.PROMPT) {
            activeOtherLandscapePanel = null
        }
    }
    LaunchedEffect(
        uiState.value.isSettingsPanelVisible,
        viewModel.isLandscapeSettingsSubView.value,
        isLandscapeLayout
    ) {
        if (isLandscapeLayout) {
            if (uiState.value.isSettingsPanelVisible) {
                if (viewModel.isLandscapeSettingsSubView.value) {
                    activeBottomLeftPanel = ActivePanel.SETTINGS
                    if (activeOtherLandscapePanel == ActivePanel.SETTINGS) {
                        activeOtherLandscapePanel = null
                    }
                } else {
                    activeOtherLandscapePanel = ActivePanel.SETTINGS
                    if (activeBottomLeftPanel == ActivePanel.SETTINGS) {
                        activeBottomLeftPanel = null
                    }
                }
            } else {
                if (activeBottomLeftPanel == ActivePanel.SETTINGS) activeBottomLeftPanel = null
                if (activeOtherLandscapePanel == ActivePanel.SETTINGS) activeOtherLandscapePanel = null
            }
        } else if (uiState.value.isSettingsPanelVisible) {
            activeMainPanel = ActivePanel.SETTINGS
        }
    }
    LaunchedEffect(viewModel.pendingPermissionRequest.value, isLandscapeLayout) {
        if (viewModel.pendingPermissionRequest.value != null) {
            if (isLandscapeLayout) activeOtherLandscapePanel = ActivePanel.PERMISSION
            else activeMainPanel = ActivePanel.PERMISSION
        } else if (isLandscapeLayout && activeOtherLandscapePanel == ActivePanel.PERMISSION) {
            activeOtherLandscapePanel = null
        }
    }
    LaunchedEffect(uiState.value.isTabDataPanelVisible, isLandscapeLayout) {
        if (uiState.value.isTabDataPanelVisible) {
            if (isLandscapeLayout) activeOtherLandscapePanel = ActivePanel.TAB_DATA
            else activeMainPanel = ActivePanel.TAB_DATA
        } else if (isLandscapeLayout && activeOtherLandscapePanel == ActivePanel.TAB_DATA) {
            activeOtherLandscapePanel = null
        }
    }

    // portrait single-panel enforcer
    LaunchedEffect(activeMainPanel, isLandscapeLayout) {
        if (isLandscapeLayout) return@LaunchedEffect
        val current = activeMainPanel

        if (current != ActivePanel.APPS && uiState.value.isAppsPanelVisible) viewModel.updateUI {
            it.copy(
                isAppsPanelVisible = false
            )
        }
        if (current != ActivePanel.TAB_DATA && uiState.value.isTabDataPanelVisible) viewModel.updateUI {
            it.copy(
                isTabDataPanelVisible = false
            )
        }
        if (current != ActivePanel.DOWNLOADS && uiState.value.isDownloadPanelVisible) viewModel.updateUI {
            it.copy(
                isDownloadPanelVisible = false
            )
        }
        if (current != ActivePanel.SYNC && uiState.value.isSyncPanelVisible) viewModel.updateUI {
            it.copy(
                isSyncPanelVisible = false
            )
        }

        if (current != ActivePanel.CONTEXT_MENU && viewModel.contextMenuData.value != null) viewModel.contextMenuData.value =
            null
        if (current != ActivePanel.FIND_IN_PAGE && uiState.value.isFindInPageVisible) viewModel.updateUI {
            it.copy(
                isFindInPageVisible = false
            )
        }
        if (current != ActivePanel.PROMPT && viewModel.jsDialogState.value != null) viewModel.dismissJsDialog()
        if (current != ActivePanel.SETTINGS && uiState.value.isSettingsPanelVisible && !(current == ActivePanel.APPS && viewModel.isSortingButtons.value)) {
            viewModel.updateUI { it.copy(isSettingsPanelVisible = false) }
        }

        if (current != ActivePanel.PERMISSION && viewModel.pendingPermissionRequest.value != null) viewModel.pendingPermissionRequest.value =
            null

        if (current != ActivePanel.SUGGESTIONS && viewModel.suggestions.isNotEmpty()) viewModel.suggestions.clear()
    }

    // keep only one panel active in landscape bottom-left column without closing outside panels
    LaunchedEffect(activeBottomLeftPanel, isLandscapeLayout) {
        if (!isLandscapeLayout) return@LaunchedEffect
        val current = activeBottomLeftPanel ?: return@LaunchedEffect

        if (current != ActivePanel.APPS && uiState.value.isAppsPanelVisible) {
            viewModel.updateUI { it.copy(isAppsPanelVisible = false) }
        }
        if (current != ActivePanel.DOWNLOADS && uiState.value.isDownloadPanelVisible) {
            viewModel.updateUI { it.copy(isDownloadPanelVisible = false) }
        }
        if (current != ActivePanel.SYNC && uiState.value.isSyncPanelVisible) {
            viewModel.updateUI { it.copy(isSyncPanelVisible = false) }
        }
        if (current != ActivePanel.SETTINGS &&
            uiState.value.isSettingsPanelVisible &&
            viewModel.isLandscapeSettingsSubView.value &&
            !(current == ActivePanel.APPS && viewModel.isSortingButtons.value)
        ) {
            viewModel.resetSettingsToMainTrigger.intValue++
        }
        if (current != ActivePanel.SUGGESTIONS && viewModel.suggestions.isNotEmpty()) {
            viewModel.suggestions.clear()
        }
    }

    // enforce mutual exclusion for landscape panels outside bottom-left column
    LaunchedEffect(activeOtherLandscapePanel, isLandscapeLayout) {
        if (!isLandscapeLayout) return@LaunchedEffect
        val current = activeOtherLandscapePanel ?: return@LaunchedEffect

        if (current != ActivePanel.TAB_DATA && uiState.value.isTabDataPanelVisible) {
            viewModel.updateUI { it.copy(isTabDataPanelVisible = false) }
        }
        if (current != ActivePanel.CONTEXT_MENU && viewModel.contextMenuData.value != null) {
            viewModel.contextMenuData.value = null
        }
        if (current != ActivePanel.FIND_IN_PAGE && uiState.value.isFindInPageVisible) {
            viewModel.updateUI { it.copy(isFindInPageVisible = false) }
        }
        if (current != ActivePanel.PROMPT && viewModel.jsDialogState.value != null) {
            viewModel.dismissJsDialog()
        }
        if (current != ActivePanel.SETTINGS &&
            uiState.value.isSettingsPanelVisible &&
            !viewModel.isLandscapeSettingsSubView.value
        ) {
            viewModel.updateUI { it.copy(isSettingsPanelVisible = false) }
        }
        if (current != ActivePanel.PERMISSION && viewModel.pendingPermissionRequest.value != null) {
            viewModel.pendingPermissionRequest.value = null
        }

//        // If the active panel is NOT TABS, close both TABS and TAB_DATA.
//        if (current != ActivePanel.APPS && current != ActivePanel.TABS) {
//            if (uiState.value.isTabsPanelVisible) viewModel.updateUI { it.copy(isTabsPanelVisible = false) }
//
//            if (uiState.value.isTabsPanelLock) viewModel.updateUI { it.copy(isTabsPanelLock = false) }
//
//            if (uiState.value.isTabDataPanelVisible) viewModel.updateUI {
//                it.copy(
//                    isTabDataPanelVisible = false
//                )
//            }
//
//        }
    }

    // 4. Exception Rule: If TabsPanel is closed, TabDataPanel must also close.
    // This enforces their parent-child relationship.
    LaunchedEffect(uiState.value.isTabsPanelVisible) {
        if (!uiState.value.isTabsPanelVisible && uiState.value.isTabDataPanelVisible) {
            viewModel.updateUI { it.copy(isTabDataPanelVisible = false) }
        }
    }
    //endregion


    CompositionLocalProvider(
        LocalBrowserViewModel provides viewModel
    ) {
        //region LaunchedEffect

        // Connect the bridge to the Compose UI lifecycle
        DisposableEffect(Unit) {
            DriveSyncManager.consentLauncher = { intentSenderRequest, onTokenReceived ->
                pendingDriveCallback = onTokenReceived
                driveConsentLauncher.launch(intentSenderRequest)
            }
            onDispose {
                DriveSyncManager.consentLauncher = null
            }
        }
        // In MainActivity.kt -> BrowserScreen
        val googleDriveAppFolderString =
            stringResource(R.string.desc_permission_google_drive_app_folder)
        val saveFileToDevice = stringResource(R.string.desc_permission_save_file_to_device)
        val cameraPermissionString = stringResource(R.string.desc_permission_camera)
        val leavePermissionString = stringResource(R.string.desc_permission_leave)
        val domainCameraCallback: (String, (Boolean) -> Unit) -> Unit = { domain, onDecision ->
            val activeDomain = viewModel.activeTab?.currentURL?.toDomain()

            if (domain == activeDomain) {
                val cameraRequest = CustomPermissionRequest(
                    origin = if (domain.startsWith("http") || domain.startsWith("local://")) domain else "https://$domain",
                    title = cameraPermissionString,
                    rationale = "$domain wants to use your device's camera.",
                    iconResAllow = R.drawable.ic_camera_on,
                    iconResDeny = R.drawable.ic_camera_off,
                    permissionsToRequest = listOf(Manifest.permission.CAMERA),
                    onResult = { permissionsMap, pendingRequest ->
                        val isGranted = permissionsMap[Manifest.permission.CAMERA] == true
                        viewModel.savePermissionDecision(
                            domain,
                            mapOf(Manifest.permission.CAMERA to isGranted)
                        )
                        onDecision(isGranted)
                        pendingRequest.value = null
                    },
                    isSystemRequest = false
                )
                viewModel.pendingPermissionRequest.value = cameraRequest
            } else {
                onDecision(false)
            }
        }
        val domainDriveCallback: (String, (Boolean) -> Unit) -> Unit = { domain, onDecision ->
            val activeDomain = viewModel.activeTab?.currentURL?.toDomain()

            if (domain == activeDomain) {
                val targetOrigin =
                    if (domain.startsWith("http") || domain.startsWith("local://")) domain else "https://$domain"
                val driveRequest = CustomPermissionRequest(
                    origin = targetOrigin,
                    title = googleDriveAppFolderString,
                    rationale = "Allow $domain to save and read files in your Google Drive.",
                    iconResAllow = R.drawable.ic_drive_access_allow,
                    iconResDeny = R.drawable.ic_drive_access_deny,
                    permissionsToRequest = listOf(google_drive_access_permission),
                    onResult = { permissionsMap, pendingRequest ->
                        val isGranted = permissionsMap[google_drive_access_permission] == true
                        viewModel.savePermissionDecision(
                            domain,
                            mapOf(google_drive_access_permission to isGranted)
                        )
                        onDecision(isGranted)
                        pendingRequest.value = null
                    },
                    isSystemRequest = false
                )
                viewModel.pendingPermissionRequest.value = driveRequest
            } else {
                onDecision(false)
            }
        }
        val domainFileCallback: (String, (Boolean) -> Unit) -> Unit = { domain, onDecision ->
            val activeDomain = viewModel.activeTab?.currentURL?.toDomain()

            if (domain == activeDomain) {
                val targetOrigin =
                    if (domain.startsWith("http") || domain.startsWith("local://")) domain else "https://$domain"
                val fileRequest = CustomPermissionRequest(
                    origin = targetOrigin,
                    title = saveFileToDevice,
                    rationale = "Allow $domain to save files directly to your device storage.",
                    iconResAllow = R.drawable.ic_write_file,
                    iconResDeny = R.drawable.ic_write_file_deny,
                    permissionsToRequest = listOf(marcinlowercase.a.core.constant.local_file_storage_permission),
                    onResult = { permissionsMap, pendingRequest ->
                        val isGranted =
                            permissionsMap[marcinlowercase.a.core.constant.local_file_storage_permission] == true
                        viewModel.savePermissionDecision(
                            domain,
                            mapOf(marcinlowercase.a.core.constant.local_file_storage_permission to isGranted)
                        )
                        onDecision(isGranted)
                        pendingRequest.value = null
                    },
                    isSystemRequest = false
                )
                viewModel.pendingPermissionRequest.value = fileRequest
            } else {
                onDecision(false)
            }
        }
        val domainLeaveCallback: (String, String, (Boolean) -> Unit) -> Unit =
            { domain, targetUrl, onDecision ->
                val activeDomain = viewModel.activeTab?.currentURL?.toDomain()

                if (domain == activeDomain) {
                    val targetOrigin =
                        if (domain.startsWith("http") || domain.startsWith("local://")) domain else "https://$domain"
                    val leaveRequest = CustomPermissionRequest(
                        origin = targetOrigin,
                        title = leavePermissionString,
                        rationale = "Allow $domain to open $targetUrl in a new tab.",
                        iconResAllow = R.drawable.ic_open_in_new,
                        iconResDeny = R.drawable.ic_open_in_new_off,
                        permissionsToRequest = listOf(leave_site_permission),
                        onResult = { permissionsMap, pendingRequest ->
                            val isGranted = permissionsMap[leave_site_permission] == true
                            viewModel.savePermissionDecision(
                                domain,
                                mapOf(leave_site_permission to isGranted)
                            )
                            onDecision(isGranted)
                            pendingRequest.value = null
                        },
                        isSystemRequest = false
                    )
                    viewModel.pendingPermissionRequest.value = leaveRequest
                } else {
                    onDecision(false)
                }
            }
        val registerDomainPermissionCallbacks = {
            if (!mainActivity.isMergingIntoOtherInstance && !mainActivity.isFinishing && !mainActivity.isDestroyed) {
                viewModel.geckoManager.onDomainCameraPermissionRequested = domainCameraCallback
                viewModel.geckoManager.onDomainDrivePermissionRequested = domainDriveCallback
                viewModel.geckoManager.onDomainFileStoragePermissionRequested = domainFileCallback
                viewModel.geckoManager.onDomainLeavePermissionRequested = domainLeaveCallback
            }
        }
        DisposableEffect(viewModel.activeProfileId.value) {
            registerDomainPermissionCallbacks()

            onDispose {
                if (viewModel.geckoManager.onDomainLeavePermissionRequested === domainLeaveCallback) {
                    viewModel.geckoManager.cancelPendingLeaveRequest()
                    viewModel.geckoManager.onDomainLeavePermissionRequested = null
                }
                if (viewModel.geckoManager.onDomainCameraPermissionRequested === domainCameraCallback) {
                    viewModel.geckoManager.onDomainCameraPermissionRequested = null
                }
                if (viewModel.geckoManager.onDomainDrivePermissionRequested === domainDriveCallback) {
                    viewModel.geckoManager.onDomainDrivePermissionRequested = null
                }
                if (viewModel.geckoManager.onDomainFileStoragePermissionRequested === domainFileCallback) {
                    viewModel.geckoManager.onDomainFileStoragePermissionRequested = null
                }
            }
        }

        LaunchedEffect(
            viewModel.requestedManualOrientation.value,
            uiState.value.isOnFullscreenVideo,
            activity.isInMultiWindowMode,
            uiState.value.isExternalDisplay,
            isPipMode
        ) {
            if (activity.isInPictureInPictureMode || isPipMode || mainActivity.isEnteringPip) {
                return@LaunchedEffect
            }
            if (uiState.value.isOnFullscreenVideo || mainActivity.isCurrentlyFullscreen) {
                return@LaunchedEffect
            }
            val target = if (activity.isInMultiWindowMode || uiState.value.isExternalDisplay) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                viewModel.requestedManualOrientation.value ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (activity.requestedOrientation != target) {
                activity.requestedOrientation = target
            }
        }

        val manualOrientationTarget = viewModel.requestedManualOrientation.value
        DisposableEffect(manualOrientationTarget, uiState.value.isExternalDisplay) {
            if (manualOrientationTarget == null || uiState.value.isExternalDisplay) {
                return@DisposableEffect onDispose {}
            }
            val orientationListener = object : android.view.OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val autoRotateOn = android.provider.Settings.System.getInt(
                        context.contentResolver,
                        android.provider.Settings.System.ACCELEROMETER_ROTATION,
                        0
                    ) == 1
                    if (!autoRotateOn) return

                    val isPhysicalLandscape = (orientation in 60..120) || (orientation in 240..300)
                    val isPhysicalPortrait = (orientation <= 30) || (orientation >= 330)

                    val aligned = (manualOrientationTarget == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE && isPhysicalLandscape) ||
                        (manualOrientationTarget == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT && isPhysicalPortrait)

                    if (aligned) {
                        viewModel.requestedManualOrientation.value = null
                    }
                }
            }
            if (orientationListener.canDetectOrientation()) {
                orientationListener.enable()
            }
            onDispose {
                orientationListener.disable()
            }
        }

        var pipResizeTrigger by remember { mutableIntStateOf(0) }
        var isPipResizing by remember { mutableStateOf(false) }
        var pipResizeArmed by remember { mutableStateOf(false) }
        var lastPipSize by remember { mutableStateOf(IntSize.Zero) }
        var hadEnteredPip by remember { mutableStateOf(false) }

        LaunchedEffect(isPipMode) {
            if (mainActivity.isReclaimingPipTab || mainActivity.isClosingIsolatedPipWindow || mainActivity.isMergingIntoOtherInstance) return@LaunchedEffect
            if (isPipMode) {
                hadEnteredPip = true
                delay(250.milliseconds)
                pipResizeArmed = true
            } else {
                pipResizeArmed = false
                isPipResizing = false
                lastPipSize = IntSize.Zero
                if (hadEnteredPip) {
                    hadEnteredPip = false
                    val pipSession = geckoViewRef.value?.session
                    viewModel.geckoManager.setPipMode(false, pipSession)
                }
            }
        }

        LaunchedEffect(pipResizeTrigger) {
            if (pipResizeTrigger > 0 && isPipMode) {
                delay(300.milliseconds)
                isPipResizing = false
            }
        }

        val pipBlurRadius by animateDpAsState(
            targetValue = if (isPipMode && isPipResizing) 16.dp else 0.dp,
            animationSpec = if (isPipMode && isPipResizing) snap() else tween(220),
            label = "PiP Resize Blur Animation"
        )

        val displayManager = remember(context) {
            context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        }
        var liveDisplayId by remember { mutableIntStateOf(getCurrentDisplayId(activity)) }
        DisposableEffect(displayManager, activity) {
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {
                    liveDisplayId = getCurrentDisplayId(activity)
                }

                override fun onDisplayRemoved(displayId: Int) {
                    liveDisplayId = getCurrentDisplayId(activity)
                }

                override fun onDisplayChanged(displayId: Int) {
                    liveDisplayId = getCurrentDisplayId(activity)
                }
            }
            displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            onDispose {
                displayManager?.unregisterDisplayListener(listener)
            }
        }
        LaunchedEffect(configuration) {
            val detectedId = getCurrentDisplayId(activity)
            if (detectedId != liveDisplayId) {
                liveDisplayId = detectedId
            }
        }
        val liveIsExternalDisplay = liveDisplayId != android.view.Display.DEFAULT_DISPLAY
        LaunchedEffect(liveDisplayId, liveIsExternalDisplay) {
            viewModel.activeDisplayId.intValue = liveDisplayId
            viewModel.syncActiveDisplayIdForProvider(liveDisplayId)
            MainActivity.applyMaxRefreshRate(activity, liveDisplayId)
            if (uiState.value.currentDisplayId != liveDisplayId ||
                uiState.value.isExternalDisplay != liveIsExternalDisplay
            ) {
                viewModel.updateUI {
                    it.copy(
                        currentDisplayId = liveDisplayId,
                        isExternalDisplay = liveIsExternalDisplay
                    )
                }
            }
        }

        var geckoDisplayKey by remember { mutableIntStateOf(liveDisplayId) }
        var geckoDensityKey by remember { mutableIntStateOf(configuration.densityDpi) }
        if (!isInPipOrVideoFullscreen) {
            geckoDisplayKey = liveDisplayId
            geckoDensityKey = configuration.densityDpi
            remember(geckoDisplayKey, geckoDensityKey, configuration.orientation) {
                MainActivity.syncGeckoDisplayMetrics(
                    activity = activity,
                    runtime = viewModel.geckoManager.runtime,
                    displayId = geckoDisplayKey
                )
            }
        }


        val liveWindowMode = resolveWindowMode(activity)
        LaunchedEffect(
            activity.isInMultiWindowMode,
            liveWindowMode,
            liveDisplayId,
            viewModel.windowSizeDp.value,
            isPipMode,
            mainActivity.isEnteringPip,
            mainActivity.isCurrentlyFullscreen,
            uiState.value.isOnFullscreenVideo
        ) {
            if (activity.isInPictureInPictureMode ||
                isPipMode ||
                mainActivity.isEnteringPip ||
                mainActivity.isCurrentlyFullscreen ||
                uiState.value.isOnFullscreenVideo
            ) {
                val targetRadius = settings.cornerRadiusFor(liveDisplayId, WindowMode.FULLSCREEN)
                if (uiState.value.windowMode != WindowMode.FULLSCREEN) {
                    viewModel.updateUI { it.copy(windowMode = WindowMode.FULLSCREEN) }
                }
                if (settings.currentCornerRadius != targetRadius) {
                    viewModel.updateSettings { it.copy(currentCornerRadius = targetRadius) }
                }
                return@LaunchedEffect
            }
            val graceRemainingMs = mainActivity.pipTransitionGraceUntilMs - System.currentTimeMillis()
            if (graceRemainingMs > 0L) {
                delay(graceRemainingMs.milliseconds)
            }
            if (activity.isInPictureInPictureMode ||
                isPipMode ||
                mainActivity.isEnteringPip ||
                mainActivity.isCurrentlyFullscreen ||
                uiState.value.isOnFullscreenVideo
            ) {
                return@LaunchedEffect
            }
            val resolvedMode = resolveWindowMode(activity)
            val targetRadius = settings.cornerRadiusFor(liveDisplayId, resolvedMode)
            if (uiState.value.windowMode != resolvedMode) {
                viewModel.updateUI { it.copy(windowMode = resolvedMode) }
            }
            if (settings.currentCornerRadius != targetRadius) {
                viewModel.updateSettings { it.copy(currentCornerRadius = targetRadius) }
            }
        }

        LaunchedEffect(viewModel.activeProfileId.value) {
            if (viewModel.inspectingOption.value != null || viewModel.isSortingButtons.value) {
                viewModel.isSortingButtons.value = false
                viewModel.inspectingOption.value = null
            }
        }
        LaunchedEffect(viewModel.isSortingButtons.value) {
            if (!viewModel.isSortingButtons.value) viewModel.updateUI { it.copy(isAppsPanelVisible = false) }
        }

        LaunchedEffect(isCurrentDomainDesktop, activeSession) {
            val targetUserAgent = if (isCurrentDomainDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            val targetViewportMode = if (isCurrentDomainDesktop) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }

            // If the user agent mode differs from the current setting, update and reload
            if (activeSession.settings.userAgentMode != targetUserAgent || activeSession.settings.viewportMode != targetViewportMode) {
                activeSession.settings.userAgentMode = targetUserAgent
                activeSession.settings.viewportMode = targetViewportMode

                val currentUrl = viewModel.activeTab!!.currentURL
                if (currentUrl.isNotBlank() && currentUrl != "about:blank") {
                    // THE FIX: Use LOAD_FLAGS_REPLACE_HISTORY.
                    // This replaces the current page in the history stack with itself.
                    // It preserves the "Back" button history, but forces Gecko to discard the old Zoom level!
                    val loader = GeckoSession.Loader()
                        .uri(currentUrl)
                        .flags(GeckoSession.LOAD_FLAGS_REPLACE_HISTORY)

                    activeSession.load(loader)
                } else {
                    activeSession.reload()
                }
            }
        }

        var lastObservedTabIdForSave by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(viewModel.activeTab?.id, viewModel.activeProfileId.value) {
            val observedTabId = viewModel.activeTab?.id
            val prevTabId = lastObservedTabIdForSave
            if (prevTabId != null && prevTabId != observedTabId) {
                viewModel.geckoManager.flushAndPersistTabState(prevTabId)
            }
            lastObservedTabIdForSave = observedTabId

            viewModel.pendingPermissionRequest.value = null
            viewModel.pendingMediaPermissionRequest.value = null
            viewModel.dismissJsDialog()
            viewModel.choiceState.value = null
            viewModel.colorState.value = null
            viewModel.dateTimeState.value = null
            viewModel.jsTopBackgroundColor.value = null
            viewModel.jsBottomBackgroundColor.value = null

            val currentActiveTab = viewModel.activeTab
            if (currentActiveTab != null && viewModel.consumeTabNeedsReload(currentActiveTab.id)) {
                viewModel.updateTabById(currentActiveTab.id) { it.copy(errorState = null) }
                viewModel.geckoManager.forceKillSession(currentActiveTab.id)
                viewModel.sessionRefreshTrigger.intValue++
            }

            val currentUrl = viewModel.activeTab?.currentURL ?: ""
            if (!uiState.value.isFocusOnUrlTextField) {
                textFieldState.setTextAndPlaceCursorAtEnd(currentUrl.toDomain())
            }
            (geckoViewRef.value as? SafeGeckoView)?.resetSurfaceUpdateGate()
        }
        LaunchedEffect(viewModel.choiceState.value) {
            if (viewModel.choiceState.value != null)
                viewModel.choiceDisplayState.value = viewModel.choiceState.value
        }
        LaunchedEffect(viewModel.colorState.value) {
            if (viewModel.colorState.value != null)
                viewModel.colorDisplayState.value = viewModel.colorState.value
        }

        LaunchedEffect(viewModel.dateTimeState.value) {
            if (viewModel.dateTimeState.value != null)
                viewModel.dateTimeDisplayState.value = viewModel.dateTimeState.value
        }

        LaunchedEffect(
            viewModel.choiceState.value,
            viewModel.colorState.value,
            viewModel.dateTimeState.value,
        ) {
            viewModel.updateUI {
                it.copy(
                    isOtherPanelVisible = viewModel.choiceState.value != null
                            || viewModel.colorState.value != null
                            || viewModel.dateTimeState.value != null
                )
            }

        }
        LaunchedEffect(uiState.value.isOtherPanelVisible) {
            if (uiState.value.isOtherPanelVisible) viewModel.updateUI { it.copy(isBottomPanelVisible = false) }
        }
        LaunchedEffect(
            uiState.value.isFocusOnSettingTextField,
            uiState.value.isFocusOnUrlTextField,
            uiState.value.isFocusOnFindTextField,
            uiState.value.isFocusOnProfileTextField,
            uiState.value.isFocusOnIconUrlTextField,
            uiState.value.isFocusOnBuildTextField
        ) {
            viewModel.updateUI {
                it.copy(
                    isFocusOnTextField = uiState.value.isFocusOnFindTextField || uiState.value.isFocusOnUrlTextField || uiState.value.isFocusOnSettingTextField || uiState.value.isFocusOnProfileTextField || uiState.value.isFocusOnIconUrlTextField || uiState.value.isFocusOnBuildTextField
                )
            }
        }
         LaunchedEffect(
            uiState.value.isFocusOnUrlTextField,
            uiState.value.isTabsPanelVisible,
            uiState.value.isOptionsPanelVisible,
            uiState.value.isAppsPanelVisible,
            uiState.value.isDownloadPanelVisible,
            uiState.value.isSyncPanelVisible,
            uiState.value.isSettingsPanelVisible,
            uiState.value.isTabDataPanelVisible,
            uiState.value.isFindInPageVisible,
            uiState.value.layoutMode
        ) {
            // if the user is currently typing in the url bar
            if (uiState.value.isFocusOnUrlTextField) {
                val allowOptionsInLandscapeFind =
                    uiState.value.layoutMode == LayoutMode.DOUBLE &&
                        !uiState.value.isOnFullscreenVideo &&
                        uiState.value.isFindInPageVisible

                // check if any incompatible panel somehow managed to sneak open
                val hasInvalidPanelOpen = uiState.value.isTabsPanelVisible ||
                        (!allowOptionsInLandscapeFind && uiState.value.isOptionsPanelVisible) ||
                        uiState.value.isAppsPanelVisible ||
                        uiState.value.isDownloadPanelVisible ||
                        uiState.value.isSettingsPanelVisible ||
                        uiState.value.isSyncPanelVisible ||
                        uiState.value.isTabDataPanelVisible

                // if one did, shut it down
                if (hasInvalidPanelOpen) {
                    viewModel.updateUI {
                        it.copy(
                            isTabsPanelVisible = false,
                            isOptionsPanelVisible = if (allowOptionsInLandscapeFind) it.isOptionsPanelVisible else false,
                            isAppsPanelVisible = false,
                            isDownloadPanelVisible = false,
                            isSyncPanelVisible = false,
                            isSettingsPanelVisible = false,
                            isTabDataPanelVisible = false
                        )
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            newUrlFlow.collect { url ->
                if (url != null) {
                    // Normal Browser Mode: Always open a new tab safely
                    val insertIndex = (activeTabIndex + 1).coerceAtMost(viewModel.tabs.size)
                    viewModel.createNewTab(insertIndex, url)

                    context.newUrlFromIntent.update { null }
                }
            }
        }
        LaunchedEffect(isEffectivelyFullscreen, uiState.value.isFullscreenPreview) {
            // Unify observation for Global Mode, Video Fullscreen, and Landscape Button Mode
            val shouldHideBars = isEffectivelyFullscreen || uiState.value.isFullscreenPreview

            if (shouldHideBars) {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            }
        }
        val isSystemLandscape =
            configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        LaunchedEffect(isSystemLandscape, uiState.value.isOnFullscreenVideo) {
            val nextLandscape = isSystemLandscape || uiState.value.isOnFullscreenVideo
            viewModel.updateUI { it.copy(isLandscape = nextLandscape) }
        }

        var stableWindowHeightDp by remember { mutableIntStateOf(configuration.screenHeightDp) }
        var lastMeasuredWidthDp by remember { mutableIntStateOf(configuration.screenWidthDp) }
        val rawWinWidthDp = viewModel.windowSizeDp.value.width.takeIf { it > 0 } ?: configuration.screenWidthDp
        val rawWinHeightDp = viewModel.windowSizeDp.value.height.takeIf { it > 0 } ?: configuration.screenHeightDp
        LaunchedEffect(rawWinWidthDp, rawWinHeightDp, isKeyboardVisible) {
            // keep window height stable while soft ime is open so input mode cannot flip mid-typing
            if (!isKeyboardVisible || rawWinWidthDp != lastMeasuredWidthDp || rawWinHeightDp > stableWindowHeightDp) {
                lastMeasuredWidthDp = rawWinWidthDp
                stableWindowHeightDp = rawWinHeightDp
            }
        }
        val hasPhysicalKeyboard = remember(configuration) {
            hasPhysicalKeyboardConnected(context)
        }
        val targetLayoutMode = computeLayoutMode(
            windowWidthDp = rawWinWidthDp,
            windowHeightDp = stableWindowHeightDp,
            isExternalDisplay = liveIsExternalDisplay
        )
        val isLandscapeOverlayOpen = viewModel.landscapeInputSession.value != null
        val targetUseFullscreenInput = shouldUseFullscreenTextInput(
            windowHeightDp = stableWindowHeightDp,
            hasPhysicalKeyboard = hasPhysicalKeyboard,
            isVirtualKeyboardVisible = isKeyboardVisible || isLandscapeOverlayOpen
        )
        // only clamp double layout list heights on short screens such as phones in landscape
        val targetIsCompactDoubleLayout = targetLayoutMode == LayoutMode.DOUBLE &&
            stableWindowHeightDp in 1 until 520
        LaunchedEffect(
            targetLayoutMode,
            targetUseFullscreenInput,
            targetIsCompactDoubleLayout,
            uiState.value.isOnFullscreenVideo
        ) {
            val resolvedLayoutMode = if (uiState.value.isOnFullscreenVideo) {
                uiState.value.layoutMode
            } else {
                targetLayoutMode
            }
            val resolvedUseFullscreenInput = !uiState.value.isOnFullscreenVideo && targetUseFullscreenInput
            val resolvedCompactDoubleLayout = !uiState.value.isOnFullscreenVideo && targetIsCompactDoubleLayout
            if (uiState.value.layoutMode != resolvedLayoutMode ||
                uiState.value.useFullscreenTextInput != resolvedUseFullscreenInput ||
                uiState.value.isCompactDoubleLayout != resolvedCompactDoubleLayout
            ) {
                viewModel.updateUI {
                    it.copy(
                        layoutMode = resolvedLayoutMode,
                        useFullscreenTextInput = resolvedUseFullscreenInput,
                        isCompactDoubleLayout = resolvedCompactDoubleLayout
                    )
                }
            }
            if (!resolvedUseFullscreenInput) {
                viewModel.landscapeInputSession.value = null
            }
        }

        LaunchedEffect(uiState.value.isOnFullscreenVideo) {
            viewModel.updateUI { it.copy(isMediaControlPanelVisible = uiState.value.isOnFullscreenVideo) }
        }
        LaunchedEffect(uiState.value.isFocusOnTextField, uiState.value.isPromptPanelVisible) {
            if ((!uiState.value.isFocusOnTextField && !uiState.value.isPromptPanelVisible)) {
                delay(300.milliseconds)
                viewModel.isApplyImePaddingToWebView.value = true
            } else {
                viewModel.isApplyImePaddingToWebView.value = false
            }

        }
        val isLightTopBar =
            !uiState.value.isSettingCornerRadius && !isColorDark(targetTopBarColor.toArgb())
        val isLightBottomBar =
            !uiState.value.isSettingCornerRadius && !isColorDark(targetBottomBarColor.toArgb())

        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as Activity).window
                val insetsController = WindowCompat.getInsetsController(window, view)

                insetsController.isAppearanceLightNavigationBars = isLightBottomBar
                insetsController.isAppearanceLightStatusBars = isLightTopBar
            }
        }
        LaunchedEffect(viewModel.inspectingAppId.longValue) {
            if (viewModel.inspectingAppId.longValue > 0L) viewModel.descriptionContent.value =
                viewModel.apps.find { it.id == viewModel.inspectingAppId.longValue }?.label
                    ?: "hello"
            else viewModel.descriptionContent.value = ""
//            if (viewModel.inspectingAppId.longValue > 0L) textFieldState.setTextAndPlaceCursorAtEnd(viewModel.apps.find { it.id == viewModel.inspectingAppId.longValue }?.label ?: viewModel.activeTab!!.currentURL.toDomain())
//            else if (textFieldState.text != viewModel.activeTab!!.currentURL && !uiState.value.isFocusOnUrlTextField) textFieldState.setTextAndPlaceCursorAtEnd(viewModel.activeTab!!.currentURL.toDomain() )
        }
        LaunchedEffect(viewModel.apps.size) {
            if (viewModel.apps.isEmpty()) {
                viewModel.resetBottomPanelTrigger.value = !viewModel.resetBottomPanelTrigger.value
            }
        }

        LaunchedEffect(
            textFieldState.text,
            uiState.value.isFocusOnUrlTextField,
            uiState.value.isFindInPageVisible
        ) {
            if (uiState.value.isFocusOnUrlTextField && !uiState.value.isFindInPageVisible) {
                viewModel.fetchSuggestions(
                    query = textFieldState.text.toString(),
                    isPinning = uiState.value.isPinningApp
                )
            } else {
                viewModel.suggestions.clear()
            }
        }
        LaunchedEffect(uiState.value.isFindInPageVisible) {
            if (!uiState.value.isFindInPageVisible) {
                viewModel.findInPageTextFieldState.setTextAndPlaceCursorAtEnd("")
                viewModel.findInPageResult.value = 0 to 0
            }
        }
        LaunchedEffect(uiState.value.isSettingsPanelVisible) {
            if (!uiState.value.isSettingsPanelVisible) {
                viewModel.backgroundColor.value = Color.Black
            }
        }
        LaunchedEffect(uiState.value.isCursorMode) {
            viewModel.updateUI { it.copy(isCursorPadVisible = uiState.value.isCursorMode) }
            if (uiState.value.isCursorMode) {
                viewModel.updateUI { it.copy(isUrlBarVisible = false) }
            }
        }
        LaunchedEffect(uiState.value.inspectingTabId) {
            if (uiState.value.inspectingTabId == null) {
                viewModel.updateUI { it.copy(isTabDataPanelVisible = false) }
            }
        }
        LaunchedEffect(uiState.value.isAppsPanelVisible) {
            if (!uiState.value.isAppsPanelVisible) {
                viewModel.inspectingAppId.longValue = 0L
                if (viewModel.inspectingOption.value != null || viewModel.isSortingButtons.value) {
                    viewModel.isSortingButtons.value = false
                    viewModel.inspectingOption.value = null
                }
            } else {
                activeSession.flushSessionState()
            }
        }
        LaunchedEffect(
            settings.isEnabledBackgroundPlayback,
            activeSession,
            uiState.value.isOnFullscreenVideo
        ) {
            val targetSuspend = !settings.isEnabledBackgroundPlayback

            // instantly apply the setting to the live engine
            if (activeSession.settings.suspendMediaWhenInactive != targetSuspend) {
                activeSession.settings.suspendMediaWhenInactive = targetSuspend
            }

            mainActivity.updatePipParams(mainActivity.isCurrentlyFullscreen && settings.isEnabledBackgroundPlayback)
            viewModel.geckoManager.setBackgroundPlaybackEnabled(settings.isEnabledBackgroundPlayback)
        }

        LaunchedEffect(settings.mediaSeekStep, settings.pipActions) {
            viewModel.geckoManager.mediaSeekStepSeconds = settings.mediaSeekStep.toDouble()
            viewModel.geckoManager.syncMediaNotification()
            if (mainActivity.isCurrentlyFullscreen || mainActivity.isInPictureInPictureMode) {
                mainActivity.updatePipParams(mainActivity.isCurrentlyFullscreen)
            }
        }

        val errorTitle = stringResource(R.string.error_failed_to_load)

        val onHighlightState = rememberUpdatedState(settings.activeOnHighlight())
        val offHighlightState = rememberUpdatedState(settings.activeOffHighlight())
        var isAppInForeground by remember { mutableStateOf(true) }

        val ensureSessionReady: (GeckoSession, Tab) -> Unit = { targetSession, targetTab ->
            if (!viewModel.geckoManager.isSessionBoundToOwner(targetSession, mainActivity)) {
                viewModel.geckoManager.setupDelegates(
                    session = targetSession,
//                tab = viewModel.activeTab!!,
                tab = object : MutableState<Tab> { // Bridge for the old delegate code
                    override var value: Tab
                        // CRITICAL FIX: Dynamically fetch activeTab so Gecko uses pwaTab instead of Tab 2!
                        get() = viewModel.activeTab
                            ?: Tab.createEmpty(viewModel.activeProfileId.value)
                        set(newTab) {
                            viewModel.updateTabById(newTab.id) { newTab }
                        }

                    override fun component1() = value
                    override fun component2(): (Tab) -> Unit = { value = it }
                },
                isStandaloneMode = viewModel.isStandaloneMode.value,
                browserSettings = settingsState,
                activeOnHighlight = onHighlightState,
                activeOffHighlight = offHighlightState,
                onTitleChangeFun = { eventTabId, _, title ->
                    if (viewModel.ownsTab(eventTabId)) {
                        val targetTab = viewModel.tabs.find { it.id == eventTabId }
                            ?: if (viewModel.isStandaloneMode.value && viewModel.pwaTab.value?.id == eventTabId) viewModel.pwaTab.value else null
                        val tabUrl = targetTab?.currentURL ?: viewModel.activeTab?.currentURL ?: ""
                        val isPdfTab = tabUrl.substringBefore('?').substringBefore('#')
                            .endsWith(".pdf", ignoreCase = true)

                        var shouldIgnoreTitle = false
                        if (isPdfTab) {
                            val trimmedTitle = title.trim()
                            val isViewerPlaceholder = trimmedTitle.equals("PDF.js", ignoreCase = true) ||
                                trimmedTitle.equals("PDF.js viewer", ignoreCase = true)
                            if (isViewerPlaceholder) {
                                shouldIgnoreTitle = true
                            } else {
                                val fileName = tabUrl.toDomain()
                                val baseName = fileName.substringBeforeLast('.')
                                val isFilenameOnly = trimmedTitle.equals(fileName, ignoreCase = true) ||
                                    (baseName.isNotBlank() && trimmedTitle.equals(baseName, ignoreCase = true))
                                val existingTitle = targetTab?.currentTitle?.trim().orEmpty()
                                val hasExistingRealTitle = existingTitle.isNotBlank() &&
                                    !existingTitle.equals("PDF.js", ignoreCase = true) &&
                                    !existingTitle.equals("PDF.js viewer", ignoreCase = true) &&
                                    !existingTitle.equals(fileName, ignoreCase = true) &&
                                    !(baseName.isNotBlank() && existingTitle.equals(baseName, ignoreCase = true))
                                if (isFilenameOnly && hasExistingRealTitle) {
                                    shouldIgnoreTitle = true
                                }
                            }
                        }

                        if (!shouldIgnoreTitle) {
                            viewModel.updateTabById(eventTabId) { it.copy(currentTitle = title) }

                            val url = viewModel.activeTab!!.currentURL
                            viewModel.addHistory(url, title)
                        }
                    }
                },
                onProgressChange = { eventTabId, int ->
                    if (viewModel.ownsTab(eventTabId)) {
                        viewModel.setTabLoading(eventTabId, int < 100)
                    }
                },
                onLocationChangeFun = { eventTabId, _, url, _, _ ->
                    if (viewModel.ownsTab(eventTabId)
                        && eventTabId == viewModel.activeTab!!.id
                        && url != null
                        && !url.startsWith("javascript:")
                    ) {
                        val isGhostBlank =
                            url == "about:blank" && viewModel.activeTab!!.currentURL != "about:blank" && viewModel.activeTab!!.currentURL.isNotBlank()

                        if (!isGhostBlank) {
                            val activeTab = viewModel.activeTab
                            val isCurrentLocal = activeTab?.currentURL?.startsWith(
                                "local://",
                                ignoreCase = true
                            ) == true
                            val isIncomingDataUri = url.startsWith("data:", ignoreCase = true)

                            // protect local:// scheme from being overwritten by GeckoView internal data uri
                            val rawUrl = if (isCurrentLocal && isIncomingDataUri) {
                                activeTab.currentURL
                            } else {
                                url
                            }
                            val finalUrl =
                                marcinlowercase.a.core.server.LocalAppServer.toVirtualUrl(rawUrl)

                            if (!uiState.value.isFocusOnUrlTextField) {
                                val displayUrl = if (finalUrl.startsWith(
                                        marcinlowercase.a.core.server.LocalAppServer.VIRTUAL_SCHEME,
                                        ignoreCase = true
                                    )
                                ) {
                                    marcinlowercase.a.core.server.LocalAppServer.formatForDisplay(
                                        finalUrl
                                    )
                                } else {
                                    finalUrl.toDomain()
                                }
                                textFieldState.setTextAndPlaceCursorAtEnd(displayUrl)
                            }
                            viewModel.updateTabById(eventTabId) { tab ->
                                val cachedIcon = tab.faviconCache[finalUrl] ?: ""

                                tab.copy(
                                    currentURL = finalUrl,
                                    currentFaviconUrl = cachedIcon
                                )
                            }
                        }
                    }
                },
                onNewSessionFunWithId = { id, uri ->
                    viewModel.handleNewSession(id, uri)
                },
                onHistoryStateChangeFun = { _, _, _ -> },
                onSessionStateChangeFun = { eventTabId, _, _ ->
                    viewModel.scheduleSaveTabState(eventTabId)
                },
                onCanGoBackFun = { eventTabId, _, canGoBack ->
                    if (viewModel.ownsTab(eventTabId)) {
                        viewModel.updateTabById(eventTabId) { it.copy(canGoBack = canGoBack) }
                    }
                },
                onCanGoForwardFun = { eventTabId, _, canGoForward ->
                    if (viewModel.ownsTab(eventTabId)) {
                        viewModel.updateTabById(eventTabId) { it.copy(canGoForward = canGoForward) }
                    }
                },
                setPermissionDelegate = { request ->
                    if (request.permissionsToRequest.contains(Manifest.permission.CAMERA) || request.permissionsToRequest.contains(
                            Manifest.permission.RECORD_AUDIO
                        )
                    ) {
                        // this is the problem
                        if (request.isSystemRequest) {
                            viewModel.pendingMediaPermissionRequest.value = request
                            permissionLauncher.launch(request.permissionsToRequest.toTypedArray())

//                        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
//
//
//                        val hasVideo = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
//
//
//                        if (!hasAudio || !hasVideo) {
//                            // We don't have OS permission, so we can't give Site permission.
////                            viewModel.pendingMediaPermissionRequest = request
//                            permissionLauncher.launch(request.permissionsToRequest.toTypedArray())
//                        } else {
//
//                            viewModel.pendingPermissionRequest.value = request
//                        }
                        } else {
                            val previous = viewModel.pendingPermissionRequest.value
                            if (previous != null && previous !== request) {
                                viewModel.pendingPermissionRequest.value = null
                                previous.onResult(emptyMap(), viewModel.pendingPermissionRequest)
                            }
                            viewModel.pendingPermissionRequest.value = request
                        }

                    } else {
                        val previous = viewModel.pendingPermissionRequest.value
                        if (previous != null && previous !== request) {
                            viewModel.pendingPermissionRequest.value = null
                            previous.onResult(emptyMap(), viewModel.pendingPermissionRequest)
                        }
                        viewModel.pendingPermissionRequest.value = request
                    }
                },
                onPageStartFun = { eventTabId, _, url ->
                    if (viewModel.ownsTab(eventTabId)) {
                        viewModel.pendingPermissionRequest.value?.let { request ->
                            val newHost = url.toUri().host
                            val requestHost = request.origin.toUri().host

                            if (newHost != requestHost) {
                                viewModel.pendingPermissionRequest.value = null
                                request.onResult(emptyMap(), viewModel.pendingPermissionRequest)
                            }
                        }

                        val tab = viewModel.tabs.find { it.id == eventTabId }
                        val isGhostBlank =
                            url == "about:blank" && tab?.currentURL != "about:blank" && !tab?.currentURL.isNullOrBlank()

                        if (!isGhostBlank) {
                            if (tab?.errorState != null) {
                                viewModel.updateTabById(eventTabId) { it.copy(errorState = null) }
                            }
                        }

                        if (!isGhostBlank) {
                            viewModel.setTabLoading(eventTabId, true)
                        }

                        if (eventTabId == viewModel.activeTab!!.id) {
                            if (!isGhostBlank) {
                                viewModel.jsTopBackgroundColor.value = null
                                viewModel.jsBottomBackgroundColor.value = null

                                val activeTab = viewModel.activeTab
                                val isCurrentLocal = activeTab?.currentURL?.startsWith(
                                    "local://",
                                    ignoreCase = true
                                ) == true
                                val isIncomingDataUri = url.startsWith("data:", ignoreCase = true)

                                val rawDisplay = if (isCurrentLocal && isIncomingDataUri) {
                                    activeTab.currentURL
                                } else {
                                    marcinlowercase.a.core.server.LocalAppServer.toVirtualUrl(url)
                                }

                                val displayUrl = if (rawDisplay.startsWith(
                                        marcinlowercase.a.core.server.LocalAppServer.VIRTUAL_SCHEME,
                                        ignoreCase = true
                                    )
                                ) {
                                    marcinlowercase.a.core.server.LocalAppServer.formatForDisplay(
                                        rawDisplay
                                    )
                                } else {
                                    rawDisplay.toDomain()
                                }

                                if (!uiState.value.isFocusOnUrlTextField) {
                                    textFieldState.setTextAndPlaceCursorAtEnd(displayUrl)
                                }
                            }
                        }
                    }
                },
                onPageStopFun = { eventTabId, _, _ ->
                    if (viewModel.ownsTab(eventTabId)) {
                        viewModel.setTabLoading(eventTabId, false)
                        if (eventTabId == viewModel.activeTab?.id) {
                            viewModel.updateUI {
                                it.copy(isFirstLoadPWA = false)
                            }
                            (geckoViewRef.value as? SafeGeckoView)?.wakeCompositor()
                            sampleTrigger++
                        }
                    }
                },
                onFaviconChanged = { tabId, faviconUrl ->
                    if (viewModel.ownsTab(tabId) && faviconUrl.isNotBlank()) {
                        viewModel.updateTabById(tabId) { targetTab ->
                            val newCache = targetTab.faviconCache.toMutableMap().apply {
                                put(targetTab.currentURL, faviconUrl)
                            }
                            targetTab.copy(
                                currentFaviconUrl = faviconUrl,
                                faviconCache = newCache
                            )
                        }
                        saveTrigger++
                    }
                },
                onContextMenuFun = { data ->
                    if (data.linkUrl.isNullOrBlank() && data.srcUrl.isNullOrBlank()) {
                        // do nothing
                    } else {
                        viewModel.contextMenuData.value = data
                        viewModel.contextMenuDisplayData.value = viewModel.contextMenuData.value
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    }

                },
                onDownloadRequested = { url, userAgent, contentDisposition, mimeType, stream ->
                    // Trigger your existing download logic
                    confirmationPopup(
                        message = R.string.confirm_download_file_on,
                        url = url,
                        onConfirm = {
                            startDownload(url, userAgent, contentDisposition, mimeType, stream)
                        },
                        onCancel = {
                        }
                    )
                },
                // In MainActivity.kt -> setupDelegates
                onJsAlert = { tabId, message ->
                    // IGNORE if the tab is not the currently active tab
                    if (tabId == viewModel.activeTab?.id) {
                        viewModel.jsDialogState.value = JsAlert(message)
                    }
                },
                onJsConfirm = { tabId, message, callback ->
                    if (tabId == viewModel.activeTab?.id) {
                        viewModel.jsDialogState.value = JsConfirm(message, callback)
                    } else {
                        callback(false) // Auto-cancel if fired from a background tab
                    }
                },
                onJsPrompt = { tabId, message, defaultValue, callback ->
                    if (tabId == viewModel.activeTab?.id) {
                        viewModel.jsDialogState.value = JsPrompt(message, defaultValue, callback)
                    } else {
                        callback(null) // Auto-cancel if fired from a background tab
                    }
                },

                onLoadErrorFun = { eventTabId, session, uri, error ->
                    if (viewModel.ownsTab(eventTabId)) {
                        val failingUrl =
                            uri ?: viewModel.tabs.find { it.id == eventTabId }?.currentURL ?: ""

                        viewModel.setTabLoading(eventTabId, false)

                        if (!isAppInForeground) {
                            // background load failed during doze; reload once user returns to foreground
                            viewModel.markTabNeedsReload(eventTabId)
                        } else {
                            if (session == activeSession) {
                                if (!uiState.value.isFocusOnUrlTextField) {
                                    textFieldState.setTextAndPlaceCursorAtEnd(failingUrl.toDomain())
                                }
                            }

                            val newError = ErrorState(
                                error = error,
                                failingUrl = failingUrl
                            )

                            viewModel.updateTabById(eventTabId) {
                                it.copy(
                                    errorState = newError,
                                    currentURL = failingUrl,
                                    currentTitle = errorTitle,
                                    currentFaviconUrl = ""
                                )
                            }
                        }
                    }
                },
                siteSettings = viewModel.siteSettings,


                onFullScreenFun = { isFullscreen ->
                    if (!mainActivity.isClosingIsolatedPipWindow && !mainActivity.isReclaimingPipTab && !mainActivity.isFinishing && !mainActivity.isDestroyed) {
                    viewModel.updateUI {
                        it.copy(
                            isMediaControlPanelDisplayed = isFullscreen,
                            isMediaControlPanelVisible = isFullscreen,
                            isOnFullscreenVideo = isFullscreen
                        )
                    }

                    val inPip = mainActivity.isInPictureInPictureMode ||
                            mainActivity.isPipMode ||
                            mainActivity.isEnteringPip ||
                            System.currentTimeMillis() < mainActivity.pipTransitionGraceUntilMs

                    if (inPip && !isFullscreen) {
                        // just nothing right now
                    } else {
                        if (isFullscreen && !mainActivity.isCurrentlyFullscreen) {
                            // save browser orientation before forcing landscape for fullscreen video
                            val savedOrientation = viewModel.requestedManualOrientation.value ?: if (
                                context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                            ) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                            viewModel.preFullscreenOrientation.value = savedOrientation
                            if (settingsState.value.currentMediaControlMode() == MediaControlMode.GESTURE) {
                                viewModel.geckoManager.sendVideoCommand("enter_fullscreen_speed")
                            }
                        } else if (!isFullscreen) {
                            viewModel.preFullscreenOrientation.value = null
                            viewModel.geckoManager.sendVideoCommand("exit_fullscreen_speed")
                            mainActivity.updateVideoAspectRatio(16, 9)
                        }
                        if (isFullscreen) {
                            MainActivity.closeOtherPipBrowserInstances(mainActivity)
                        }
                        mainActivity.isCurrentlyFullscreen = isFullscreen
                        mainActivity.updatePipParams(isFullscreen && settingsState.value.isEnabledBackgroundPlayback)

                        if (isFullscreen) {
                            activity.requestedOrientation =
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            insetsController.hide(WindowInsetsCompat.Type.systemBars())
                            insetsController.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            if (uiState.value.isUrlBarVisible || uiState.value.isBottomPanelVisible) {
                                viewModel.updateUI {
                                    it.copy(
                                        isUrlBarVisible = false,
                                        isBottomPanelVisible = false
                                    )
                                }
                            }
                        } else {
                            activity.requestedOrientation =
                                viewModel.requestedManualOrientation.value
                                    ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            if (!isEffectivelyFullscreen) {
                                insetsController.show(WindowInsetsCompat.Type.systemBars())
                                insetsController.systemBarsBehavior =
                                    WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                            }
                            coroutineScope.launch {
                                hideBackSquare(true)
                            }
                        }
                    }
                    }
                },
                onSessionCrash = { crashedId ->
                    if (viewModel.ownsTab(crashedId)) {
                        viewModel.setTabLoading(crashedId, false)
                        if (isAppInForeground && crashedId == viewModel.activeTab?.id) {
                            viewModel.geckoManager.forceKillSession(crashedId)
                            viewModel.sessionRefreshTrigger.intValue++
                        } else {
                            // defer reload until app returns to foreground or user switches to this tab
                            viewModel.markTabNeedsReload(crashedId)
                        }
                    }
                },
                onChoicePromptFun = { viewModel.choiceState.value = it },
                onFilePromptFun = { prompt, result ->
                    mainActivity.openFilePicker(prompt, result)
                },
                onColorPromptFun = {
                    viewModel.colorState.value = it
                },
                onDateTimePromptFun = { viewModel.dateTimeState.value = it },
                onCloseTabFun = { id ->
                    if (!viewModel.ownsTab(id)) {
                        MainActivity.dispatchCloseTabToOwner(id)
                    } else {
                        if (viewModel.activeTab?.id == id) {
                            viewModel.pendingPermissionRequest.value = null
                            viewModel.pendingMediaPermissionRequest.value = null
                            viewModel.dismissJsDialog()
                            viewModel.choiceState.value = null
                            viewModel.colorState.value = null
                            viewModel.dateTimeState.value = null
                        }
                        viewModel.closeTabById(id)
                    }
                },

                onExternalAppRequest = { eventTabId, url ->
                    if (eventTabId == viewModel.activeTab?.id) {
                        viewModel.geckoManager.cancelPendingLeaveRequest()
                        val originUrl =
                            viewModel.activeTab?.currentURL?.takeIf { it.isNotBlank() } ?: url
                        viewModel.pendingPermissionRequest.value = CustomPermissionRequest(
                            origin = originUrl,
                            title = leavePermissionString,
                            rationale = "Allow opening external app for $url?",
                            iconResAllow = R.drawable.ic_open_in_new,
                            iconResDeny = R.drawable.ic_open_in_new_off,
                            permissionsToRequest = listOf(leave_site_permission),
                            onResult = { permissionsMap, pendingRequest ->
                                if (permissionsMap[leave_site_permission] == true) {
                                    viewModel.handleExternalIntent(activity, url)
                                }
                                pendingRequest.value = null
                            },
                            isSystemRequest = false,
                            isPersistent = false
                        )
                    }
                },
                onContentPaintedFun = { eventTabId ->
                    if (eventTabId == viewModel.activeTab?.id) {
                        (geckoViewRef.value as? SafeGeckoView)?.let { sgv ->
                            sgv.resetSurfaceUpdateGate()
                            sgv.wakeCompositor()
                        }
                        sampleTrigger++
                    }
                },
                onScrollChangedFun = { eventTabId ->
                    if (eventTabId == viewModel.activeTab?.id) {
                        sampleTrigger++
                    }
                },
                onVisualChangeFun = { eventTabId, topBgHex, bottomBgHex ->
                    if (eventTabId == viewModel.activeTab?.id && settingsState.value.isEnabledImmersiveWebview) {
                        viewModel.jsTopBackgroundColor.value = parseHexColorOrNull(topBgHex)
                        viewModel.jsBottomBackgroundColor.value = parseHexColorOrNull(bottomBgHex)
                        sampleTrigger++
                    }
                },
                onVideoAspectRatioFun = { w, h ->
                    mainActivity.runOnUiThread {
                        mainActivity.updateVideoAspectRatio(w, h)
                    }
                },
                onShortcutCheckFun = { eventTabId, shortcutName, handled ->
                    if (eventTabId == viewModel.activeTab?.id) {
                        mainActivity.runOnUiThread {
                            viewModel.keyboardShortcutManager.onWebsiteShortcutResult(
                                shortcutName = shortcutName,
                                handled = handled,
                                viewModel = viewModel
                            )
                        }
                    }
                },
                delegateOwner = mainActivity
            )
            }

            if (!targetSession.isOpen && !viewModel.geckoManager.isEngineManaged(targetTab.id)) {
                try {
                    targetSession.open(viewModel.geckoManager.runtime)
                } catch (_: Exception) {
                }
            }
            targetSession.setActive(true)
            viewModel.geckoManager.applyPendingRestore(targetSession)
            val shouldLoadInitial = viewModel.geckoManager.shouldLoadInitialUrl(targetTab.id)
            if (!uiState.value.initialLoadDone && initialIntentUrl != null && targetTab.currentURL == initialIntentUrl) {
                webViewLoad(targetSession, initialIntentUrl, context)
                viewModel.updateUI { it.copy(initialLoadDone = true) }
            } else if (shouldLoadInitial) {
                val baseLoad = targetTab.currentURL.ifBlank { settings.defaultUrl }

                val urlToLoad = baseLoad.ifBlank { "about:blank" }
                webViewLoad(targetSession, urlToLoad, context)
            }
        }

        LaunchedEffect(activeSession) {
            val currentActiveTab = viewModel.activeTab ?: return@LaunchedEffect
            ensureSessionReady(activeSession, currentActiveTab)
        }
        var isBrowserVisible by remember { mutableStateOf(true) }

        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

        val currentActiveSession by rememberUpdatedState(activeSession)

        DisposableEffect(lifecycleOwner) {
            var resumeWakeJob: Job? = null
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_START -> {
                        isAppInForeground = true
                        if (!viewModel.geckoManager.isSessionDead(currentActiveSession) && currentActiveSession.isOpen) {
                            currentActiveSession.setActive(true)
                        }
                    }

                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                        isAppInForeground = true
                        registerDomainPermissionCallbacks()

                        val returningFromDismissedPip = mainActivity.wasPipDismissed
                        if (returningFromDismissedPip) {
                            mainActivity.wasPipDismissed = false
                            mainActivity.isCurrentlyFullscreen = false
                            mainActivity.updatePipParams(false)
                            viewModel.updateUI {
                                it.copy(
                                    isOnFullscreenVideo = false,
                                    isMediaControlPanelDisplayed = false,
                                    isMediaControlPanelVisible = false
                                )
                            }
                            val isAutoRotateOn = android.provider.Settings.System.getInt(
                                context.contentResolver,
                                android.provider.Settings.System.ACCELEROMETER_ROTATION,
                                0
                            ) == 1
                            val savedOrientation = viewModel.preFullscreenOrientation.value
                            viewModel.preFullscreenOrientation.value = null
                            if (!isAutoRotateOn && savedOrientation != null) {
                                viewModel.requestedManualOrientation.value = savedOrientation
                                activity.requestedOrientation = savedOrientation
                            } else if (isAutoRotateOn) {
                                activity.requestedOrientation =
                                    viewModel.requestedManualOrientation.value
                                        ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                            val willBeLandscape = savedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ||
                                (isAutoRotateOn && context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
                            val keepSystemBarsHidden = when (viewModel.uiState.value.windowMode) {
                                WindowMode.FLOAT -> true
                                WindowMode.SPLIT -> false
                                WindowMode.FULLSCREEN -> settingsState.value.isFullscreenMode || willBeLandscape
                            }
                            if (!keepSystemBarsHidden) {
                                insetsController.show(WindowInsetsCompat.Type.systemBars())
                                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                            }
                        }

                        // refresh dead or evicted session before re-attaching GeckoView
                        val resumeTab = viewModel.activeTab
                        val resumePoolSession = resumeTab?.let { viewModel.geckoManager.peekSession(it.id) }
                        if (resumeTab != null && (
                                viewModel.consumeTabNeedsReload(resumeTab.id) ||
                                    resumePoolSession !== currentActiveSession ||
                                    viewModel.geckoManager.isSessionDead(currentActiveSession)
                                )
                        ) {
                            viewModel.updateTabById(resumeTab.id) { it.copy(errorState = null) }
                            viewModel.geckoManager.forceKillSession(resumeTab.id)
                            viewModel.sessionRefreshTrigger.intValue++
                        }

                        isBrowserVisible = true

                        resumeWakeJob?.cancel()
                        resumeWakeJob = coroutineScope.launch {
                            delay(250.milliseconds)
                            if (!isAppInForeground ||
                                mainActivity.isInPictureInPictureMode ||
                                mainActivity.isPipMode ||
                                mainActivity.isFinishing ||
                                mainActivity.isDestroyed ||
                                mainActivity.isMergingIntoOtherInstance
                            ) {
                                return@launch
                            }

                            val currentTab = viewModel.activeTab
                            val latePoolSession = currentTab?.let { viewModel.geckoManager.peekSession(it.id) }
                            if (currentTab != null && (
                                    viewModel.consumeTabNeedsReload(currentTab.id) ||
                                        latePoolSession == null ||
                                        viewModel.geckoManager.isSessionDead(latePoolSession)
                                    )
                            ) {
                                viewModel.updateTabById(currentTab.id) { it.copy(errorState = null) }
                                viewModel.geckoManager.forceKillSession(currentTab.id)
                                viewModel.sessionRefreshTrigger.intValue++
                            }

                            val currentGeckoView = geckoViewRef.value
                            val safeGeckoView = currentGeckoView as? SafeGeckoView

                            val liveSession = currentTab?.let { viewModel.geckoManager.peekSession(it.id) }
                                ?: currentActiveSession
                            if (liveSession.isOpen) {
                                liveSession.setActive(true)
                                if (returningFromDismissedPip) {
                                    liveSession.exitFullScreen()
                                }
                            }
                            if (safeGeckoView != null && !safeGeckoView.allowInputConnection) {
                                safeGeckoView.reattachKeyboard()
                            }

                            // wake compositor on every resume including pause-only overlays and focus switches
                            safeGeckoView?.wakeCompositor(preserveExternalFocus = true)
                                ?: currentGeckoView?.let { gv ->
                                    gv.requestLayout()
                                    gv.invalidate()
                                }
                            sampleTrigger++
                        }
                    }

                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                        resumeWakeJob?.cancel()
                        resumeWakeJob = null
                        (geckoViewRef.value as? SafeGeckoView)?.cancelPendingWakes()
                    }

                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                        resumeWakeJob?.cancel()
                        resumeWakeJob = null
                        (geckoViewRef.value as? SafeGeckoView)?.cancelPendingWakes()
                        if (mainActivity.isReclaimingPipTab || mainActivity.isClosingIsolatedPipWindow || mainActivity.isMergingIntoOtherInstance) return@LifecycleEventObserver
                        isAppInForeground = false
                        val allowBackground = settingsState.value.isEnabledBackgroundPlayback

                        if (!mainActivity.isPipMode && !mainActivity.isInPictureInPictureMode && mainActivity.isEnteringPip) {
                            // activity stopped without entering pip, cancel pending pip state
                            mainActivity.isEnteringPip = false
                            viewModel.geckoManager.setPipMode(false, currentActiveSession)
                        }

                        val isPip = mainActivity.isPipMode || mainActivity.isEnteringPip
                        if (!isPip) {
                            val closedPipManually =
                                mainActivity.wasInPipMode && !mainActivity.isInPictureInPictureMode
                            if (closedPipManually) {
                                mainActivity.wasPipDismissed = true
                                mainActivity.isCurrentlyFullscreen = false
                                mainActivity.updatePipParams(false)
                                viewModel.updateUI {
                                    it.copy(
                                        isOnFullscreenVideo = false,
                                        isMediaControlPanelDisplayed = false,
                                        isMediaControlPanelVisible = false
                                    )
                                }
                                viewModel.geckoManager.setNotificationPlayPauseHidden(true, currentActiveSession)
                                viewModel.geckoManager.sendVideoCommandForTab(viewModel.activeTab?.id, "exit_fullscreen_speed")
                                mainActivity.updateVideoAspectRatio(16, 9)

                                val isAutoRotateOn = android.provider.Settings.System.getInt(
                                    context.contentResolver,
                                    android.provider.Settings.System.ACCELEROMETER_ROTATION,
                                    0
                                ) == 1
                                val savedOrientation = viewModel.preFullscreenOrientation.value
                                if (!isAutoRotateOn && savedOrientation != null) {
                                    viewModel.requestedManualOrientation.value = savedOrientation
                                    activity.requestedOrientation = savedOrientation
                                } else if (isAutoRotateOn) {
                                    activity.requestedOrientation =
                                        viewModel.requestedManualOrientation.value
                                            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                                if (viewModel.isPipIsolatedMode.value) {
                                    viewModel.geckoManager.sendVideoCommandForTab(viewModel.activeTab?.id, "pause")
                                    mainActivity.finishIsolatedPipWindow()
                                }
                            }
                            if (!viewModel.isPipIsolatedMode.value && (closedPipManually || !allowBackground)) {
                                viewModel.geckoManager.sendVideoCommandForTab(viewModel.activeTab?.id, "pause")
                            }

                            val currentGeckoView = geckoViewRef.value
                            val safeGeckoView = currentGeckoView as? SafeGeckoView

                            safeGeckoView?.detachKeyboard()
                            keyboardController?.hide()

                            val isWebAuthnPending = pendingWebAuthenticationResult.value != null
                            val isPlayingBackgroundMedia = !closedPipManually &&
                                    allowBackground &&
                                    viewModel.geckoManager.isSessionProtectedMedia(currentActiveSession)
                            if (isPlayingBackgroundMedia || isWebAuthnPending) {
                                currentActiveSession.setActive(true)
                            } else {
                                currentActiveSession.setActive(false)
                            }

                            if (!closedPipManually && allowBackground) {
                                viewModel.geckoManager.ensureMediaSessionsActive()
                                currentGeckoView?.post {
                                    viewModel.geckoManager.ensureMediaSessionsActive()
                                }
                            }
                        }
                    }

                    else -> {}
                }
            }

            lifecycleOwner.lifecycle.addObserver(observer)

            // Safe to use currentActiveSession for the initial setup
            currentActiveSession.setActive(true)
            isBrowserVisible = true

            onDispose {
                resumeWakeJob?.cancel()
                resumeWakeJob = null
                lifecycleOwner.lifecycle.removeObserver(observer)
                // do not deactivate session on transient dispose, lifecycle stop handles backgrounding
            }
        }

        LaunchedEffect(viewModel.jsDialogState.value) {
            if (viewModel.jsDialogState.value != null) {
                viewModel.jsDialogDisplayState.value = viewModel.jsDialogState.value
            }
        }
        LaunchedEffect(uiState.value.isUrlBarVisible) {
            if (!uiState.value.isUrlBarVisible) {
                viewModel.keyboardShortcutManager.clearPendingNewTab()
                viewModel.keyboardShortcutManager.clearPendingUrlFocusAction()
                // wait for morph only when the whole bottom panel is closing
                if (!viewModel.uiState.value.isBottomPanelVisible) {
                    delay(50.milliseconds)
                    snapshotFlow { viewModel.isBottomPanelMorphMounted.value }.first { !it }
                }
                viewModel.updateUI {
                    it.copy(
                        isPinningApp = false,
                        isCreatingProfile = false,
                        isRenamingProfile = false,
                        isTabDataPanelVisible = false,
                        isTabsPanelVisible = false,
                        isDownloadPanelVisible = false,
                        isSyncPanelVisible = false,
                        isNavPanelVisible = false,
                        savedPanelState = null
                    )
                }
                if (!viewModel.isSortingButtons.value) {
                    viewModel.updateUI {
                        it.copy(
                            isOptionsPanelVisible = false,
                            isAppsPanelVisible = false,
                            isSettingsPanelVisible = false,
                        )
                    }
                }
            } else {
                if (settings.isTabsPanelLock) viewModel.updateUI {
                    it.copy(
                        isTabsPanelVisible = true
                    )
                }
                if (uiState.value.isCursorMode) viewModel.updateUI { it.copy(isCursorMode = false) }
            }
        }
        LaunchedEffect(settings.isTabsPanelLock) {
            if (!settings.isTabsPanelLock) {
                viewModel.updateUI { it.copy(isTabsPanelVisible = false) }
            }
        }
        LaunchedEffect(viewModel.jsDialogState.value) {
            viewModel.updateUI { it.copy(isPromptPanelVisible = viewModel.jsDialogState.value != null) }
        }
        LaunchedEffect(
            uiState.value.isUrlBarVisible,
            uiState.value.isPermissionPanelVisible,
            uiState.value.isPromptPanelVisible,
            viewModel.confirmationState.value,
            viewModel.contextMenuData.value,
            viewModel.choiceState.value
        ) {
            val nextBottomPanelVisible = uiState.value.isUrlBarVisible
                    || uiState.value.isPermissionPanelVisible
                    || uiState.value.isPromptPanelVisible
                    || viewModel.confirmationState.value != null
                    || viewModel.contextMenuData.value != null
                    || viewModel.choiceState.value != null
            if (nextBottomPanelVisible && !uiState.value.isBottomPanelVisible) {
                viewModel.floatingDragAnchor.value = null
                viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                viewModel.lastOpenHadUrlBar = uiState.value.isUrlBarVisible
                viewModel.bottomPanelOpenRequestSeq.intValue++
            }
            viewModel.updateUI {
                it.copy(
                    isBottomPanelVisible = nextBottomPanelVisible,
                    isTabsPanelVisible = if (
                        nextBottomPanelVisible &&
                        !it.isBottomPanelVisible &&
                        it.isUrlBarVisible &&
                        settings.isTabsPanelLock &&
                        !it.isFindInPageVisible
                    ) true else it.isTabsPanelVisible
                )
            }
        }


           DisposableEffect(Unit) {
            val shakeDetector = ShakeDetector(context) {
                if (!uiState.value.isBottomPanelVisible &&
                    !uiState.value.isOnFullscreenVideo &&
                    !uiState.value.isOtherPanelVisible &&
                    !viewModel.isStandaloneMode.value &&
                    !mainActivity.isPipMode
                ) {
                    isShakeHighlightActive = true
                    shakeTrigger++
                }
            }

            shakeDetector.start()

            onDispose {
                shakeDetector.stop()
            }
        }

        LaunchedEffect(shakeTrigger, isShakeHighlightActive, uiState.value.isBottomPanelVisible) {
            if (uiState.value.isBottomPanelVisible) {
                isShakeHighlightActive = false
                return@LaunchedEffect
            }
            if (shakeTrigger > 0 && isShakeHighlightActive) {
                squareAlpha.animateTo(1f, animationSpec = tween(200))
                delay(5000.milliseconds)
                if (isShakeHighlightActive) {
                    isShakeHighlightActive = false
                    squareAlpha.animateTo(
                        settingsState.value.backSquareIdleOpacity,
                        animationSpec = tween(400)
                    )
                }
            }
        }
        LaunchedEffect(viewModel.pendingPermissionRequest.value) {
            val pending = viewModel.pendingPermissionRequest.value
            viewModel.updateUI { it.copy(isPermissionPanelVisible = pending != null) }
            if (pending == null) {
                viewModel.geckoManager.cancelPendingLeaveRequest()
            }
        }
        LaunchedEffect(uiState.value.isBottomPanelVisible, viewModel.isBottomPanelMorphMounted.value) {
            Log.i("mrc", "isBottomPanelVisible Change")
            if (!uiState.value.isBottomPanelVisible) {
                // wait for shrink morph to finish before starting two-second fade to idle
                if (viewModel.isBottomPanelMorphMounted.value) return@LaunchedEffect
                if (!uiState.value.isCursorMode) hideBackSquare()
            } else {
                if (!uiState.value.isFocusOnUrlTextField) {
                    geckoViewRef.value?.let { gv ->
                        gv.clearFocus()
                        val imm =
                            context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                        imm?.hideSoftInputFromWindow(gv.windowToken, 0)
                    }
                }
                // hold full opacity behind the open panel so close morph lands seamlessly before fading to idle
                squareAlpha.snapTo(1f)
            }
        }
        LaunchedEffect(settings.backSquareIdleOpacity) {
            if (!uiState.value.isBottomPanelVisible && !uiState.value.isCursorPadVisible && !isShakeHighlightActive) {
                squareAlpha.animateTo(settings.backSquareIdleOpacity)
            }
        }
//        LaunchedEffect(viewModel.overlayHeightPx.floatValue) {
//            // We only want to act the first time the height is measured (it changes from 0f to a positive value).
//            // The `offsetY.value == 0f` check is an extra safeguard to ensure we only do this once on startup.
//            if (viewModel.overlayHeightPx.floatValue > 0f && offsetY.value == 0f) {
//                // Instantly "snap" the overlay to its hidden position without any animation.
//                // The hidden position is its full height negated, moving it off-screen upwards.
//                offsetY.snapTo(-viewModel.overlayHeightPx.floatValue * 2)
//            }
//        }

        LaunchedEffect(saveTrigger) {
            if (saveTrigger > 0) {
                viewModel.tabManager.saveTabs(
                    viewModel.activeProfileId.value,
                    viewModel.tabs,
                    activeTabIndex
                )
                saveTrigger = 0
            }
        }

        LaunchedEffect(Unit) {
            newUrlFlow.collect { url ->
                if (url != null) {
                    val insertIndex = (activeTabIndex + 1).coerceAtMost(viewModel.tabs.size)
                    viewModel.createNewTab(insertIndex, url)
                    context.newUrlFromIntent.update { null }
                }
            }
        }

        LaunchedEffect(Unit) {
            focusManager.clearFocus()
        }

        LaunchedEffect(Unit) {
            viewModel.keyboardShortcutManager.shortcutEvents.collect { shortcut ->
                when (shortcut) {
                    BrowserShortcut.CLOSE_TAB -> {
                        viewModel.activeTab?.let { viewModel.setTabLoading(it.id, false) }
                        viewModel.closeActiveTab {
                            exitWindowCleanly()
                        }
                    }

                    BrowserShortcut.GO_HOME -> {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        activity.startActivity(homeIntent)
                    }

                    else -> {}
                }
            }
        }
        //endregion

        BackHandler(enabled = true) {
            when {

                // when full screen video
                uiState.value.isOnFullscreenVideo -> activeSession.exitFullScreen()

                viewModel.confirmationState.value != null -> {
                    viewModel.confirmationState.value = null
                }

                uiState.value.appState == AppState.BUILD -> {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    confirmationPopup(
                        message = R.string.confirm_exit_build_mode,
                        onConfirm = {
                            viewModel.updateUI {
                                it.copy(
                                    appState = AppState.REGULAR,
                                    isBuildPreview = false
                                )
                            }
                        }
                    )
                }


                // back the webview
                viewModel.activeTab!!.canGoBack -> {
                    activeSession.goBack(true)
                }

                !viewModel.activeTab!!.canGoBack -> {
                    if (viewModel.isStandaloneMode.value) {
                        activity.moveTaskToBack(true)

                    } else {
                        // In Normal Browser Mode, ask the user


                        if (viewModel.tabs.size > 1) {
                            confirmationPopup(
                                message = R.string.confirm_beginning_of_history,
                                onConfirm = {
                                    viewModel.closeActiveTab {
                                        exitWindowCleanly()
                                    }
                                },
                            )
                        } else {
                            activity.moveTaskToBack(true)
                        }

                    }
                }

                else -> {
                    // not back to home screen
                }
            }
        }


        //region Layout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    viewModel.windowSize.value = size
                    with(density) {
                        val wDp = size.width.toDp().value.roundToInt()
                        val hDp = size.height.toDp().value.roundToInt()
                        viewModel.windowSizeDp.value = IntSize(wDp, hDp)
                        viewModel.geckoManager.activeWindowWidthDp = wDp.toDouble()
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(animatedTopBarColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(animatedBottomBarColor)
                )
            }
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .focusable() // CRITICAL: It must be focusable
            )


            // Adjust Device Corner Radius Screen
            AnimatedVisibility(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.ime)
                    .align(Alignment.BottomCenter),
                visible = isFirstModeLoad,
                enter = fadeIn(tween(settings.animationSpeedForLayer(0))),
                exit = slideOutVertically(
                    animationSpec = tween(settings.animationSpeedForLayer(0) * 4),
                    targetOffsetY = { -it }
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(
                            RoundedCornerShape(
                                settings.cornerRadiusForLayer(0).dp
                            )
                        )
                        .background(MaterialTheme.colorScheme.onSurface),
                    contentAlignment = Alignment.Center

                ) {
                    Text(
                        text = "match device corner radius",
                        color = MaterialTheme.colorScheme.surfaceContainer
                    )
                }
            }

            AnimatedVisibility(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.ime)
                    .align(Alignment.BottomCenter),
                visible = isFirstModeLoad,
                enter = fadeIn(tween(settings.animationSpeedForLayer(0))),
                exit = fadeOut(animationSpec = tween(settings.animationSpeedForLayer(0) * 4))
            ) {
                Box(
                    modifier = Modifier
                        .padding(settings.padding.dp)
                        .padding(webViewPaddingValue)
                        .clip(
                            RoundedCornerShape(
                                settings.cornerRadiusForLayer(1).dp
                            )
                        )
                        .windowInsetsPadding(WindowInsets.ime)
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)

                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(bottom = settings.padding.dp)
                ) {
                    SettingsPanel(
                        confirmationPopup = ::confirmationPopup,
                        onCloseAllTabs = {
                            confirmationPopup(
                                message = R.string.confirm_close_all_tab,
                                onConfirm = {
                                    closeAllTabs()
                                },
                                onCancel = {}
                            )
                        },
                        targetSetting = SettingPanelView.CORNER_RADIUS,
                    )
                }
            }

            // webview
            AnimatedVisibility(
                visible = !isFirstModeLoad,
                enter = slideInVertically(
                    animationSpec = tween(settings.animationSpeedForLayer(0) * 4),
                    initialOffsetY = { it }
                ),
                exit = fadeOut(
                    tween(
                        settings.animationSpeedForLayer(
                            0
                        )
                    )
                )
            ) {

                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                if (isShakeHighlightActive) {
                                    // clear dim immediately on finger down anywhere on screen without consuming touch
                                    isShakeHighlightActive = false
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                    } while (event.changes.any { it.pressed })

                                    if (!uiState.value.isBottomPanelVisible && !uiState.value.isCursorPadVisible) {
                                        coroutineScope.launch {
                                            squareAlpha.animateTo(
                                                settingsState.value.backSquareIdleOpacity,
                                                animationSpec = tween(400)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                ) {

                    var imeAnimPhase by remember { mutableIntStateOf(0) }
                    LaunchedEffect(imeAnimPhase) {
                        if (imeAnimPhase != 0) {
                            delay(600.milliseconds)
                            imeAnimPhase = 0
                        }
                    }

                    val imeExcessBottom = if (viewModel.isApplyImePaddingToWebView.value && uiState.value.appState != AppState.BUILD) {
                        (keyboardHeight - webViewBottomPadding).coerceAtLeast(0.dp)
                    } else {
                        0.dp
                    }
                    val imeExcessBottomPx = with(density) { imeExcessBottom.roundToPx() }
                    val effectiveBottomCornerRadius = if (
                        viewModel.isApplyImePaddingToWebView.value &&
                        uiState.value.appState != AppState.BUILD &&
                        !uiState.value.isFocusOnTextField &&
                        animatedBottomCornerRadius > 0.dp
                    ) {
                        val cornerFraction = (imeExcessBottom / animatedBottomCornerRadius).coerceIn(0f, 1f)
                        animatedBottomCornerRadius * (1f - cornerFraction)
                    } else {
                        animatedBottomCornerRadius
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(webViewPaddingValue)
                            .onSizeChanged {
                                viewModel.screenSize.value = it
                                with(density) {
                                    viewModel.screenSizeDp.value = IntSize(
                                        it.width.toDp().value.roundToInt(),
                                        it.height.toDp().value.roundToInt()
                                    )
                                }
                            },
                    ) {
                        // webview container
                        key(viewModel.sessionRefreshTrigger.intValue, geckoDisplayKey, geckoDensityKey) {
                            if (viewModel.activeTab!!.errorState == null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(bottom = imeExcessBottom)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = animatedTopCornerRadius,
                                                topEnd = animatedTopCornerRadius,
                                                bottomEnd = effectiveBottomCornerRadius,
                                                bottomStart = effectiveBottomCornerRadius
                                            )
                                        )
                                        .onSizeChanged { newSize ->
                                            if (isPipMode) {
                                                if (lastPipSize != IntSize.Zero && newSize != lastPipSize && pipResizeArmed) {
                                                    isPipResizing = true
                                                    pipResizeTrigger++
                                                }
                                                lastPipSize = newSize
                                            }
                                        }
                                        .testTag("WebViewContainer")


                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                    ) {
                                        if (isBrowserVisible) {
                                            val isChatMode =
                                                uiState.value.appState == AppState.BUILD && !uiState.value.isBuildPreview
                                            val speed = settings.animationSpeedForLayer(1)

                                            // Single shared driver: 0f = Preview (Gecko), -1f = Chat
                                            val offsetFraction by animateFloatAsState(
                                                targetValue = if (isChatMode) -1f else 0f,
                                                animationSpec = tween(speed),
                                                label = "CarouselSlide"
                                            )

// 1. GeckoView (Only composed when visible or animating)
                                            if (isBrowserVisible && (offsetFraction > -1f || !isChatMode)) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .blur(pipBlurRadius)
                                                        .graphicsLayer {
                                                            translationX =
                                                                offsetFraction * size.width
                                                        }
                                                ) {
                                                    AndroidView(
                                                        modifier = Modifier
                                                            .layout { measurable, constraints ->
                                                                // freeze SurfaceView height during IME animation so Gecko only resizes once
                                                                val shouldFreeze = imeAnimPhase != 0 &&
                                                                    viewModel.isApplyImePaddingToWebView.value &&
                                                                    uiState.value.appState != AppState.BUILD
                                                                val targetHeight = if (shouldFreeze) {
                                                                    (constraints.maxHeight + imeExcessBottomPx)
                                                                        .coerceAtLeast(constraints.maxHeight)
                                                                } else {
                                                                    constraints.maxHeight
                                                                }
                                                                val placeable = measurable.measure(
                                                                    constraints.copy(
                                                                        minHeight = targetHeight,
                                                                        maxHeight = targetHeight
                                                                    )
                                                                )
                                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                                    placeable.place(0, 0)
                                                                }
                                                            }
                                                            .fillMaxSize()
                                                            .focusProperties { canFocus = false },
                                                        factory = { context ->
                                                            // Create the View ONCE.
                                                            // We never need to recreate this View during tab switching.
                                                            SafeGeckoView(context).apply {
                                                                setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                                                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                                                coverUntilFirstPaint(android.graphics.Color.TRANSPARENT)
                                                                layoutParams =
                                                                    ViewGroup.LayoutParams(
                                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                                        ViewGroup.LayoutParams.MATCH_PARENT
                                                                    )
                                                                isSaveEnabled = false
                                                                onImeAnimationStateChanged = { phase ->
                                                                    imeAnimPhase = phase
                                                                }
                                                                onPreImeKeyEvent = { event ->
                                                                    viewModel.keyboardShortcutManager.handlePreImeKeyEvent(event, viewModel)
                                                                }
                                                                shouldSuppressPointerIcon = { winX, winY ->
                                                                    viewModel.isPointOverComposeOverlay(winX, winY)
                                                                }
                                                                shouldKeepSessionActive = {
                                                                    settingsState.value.isEnabledBackgroundPlayback &&
                                                                        session?.let { s ->
                                                                            viewModel.geckoManager.isSessionProtectedMedia(s)
                                                                        } == true
                                                                }
                                                                activityContextDelegate =
                                                                    GeckoView.ActivityContextDelegate { context }
                                                                setOnTouchListener { _, event ->

                                                                    if (event.source == InputDevice.SOURCE_UNKNOWN) {
                                                                        return@setOnTouchListener false
                                                                    }

                                                                    if (event.action == MotionEvent.ACTION_DOWN) {
                                                                        // the user touched the web content
                                                                        if (uiState.value.isUrlBarVisible) {
                                                                            viewModel.updateUI {
                                                                                val keepBottomOpen = it.isPermissionPanelVisible ||
                                                                                    it.isPromptPanelVisible ||
                                                                                    viewModel.confirmationState.value != null
                                                                                // flip both flags together so url bar never hides before the close morph starts
                                                                                it.copy(
                                                                                    isUrlBarVisible = false,
                                                                                    isTabsPanelVisible = if (keepBottomOpen) false else it.isTabsPanelVisible,
                                                                                    isBottomPanelVisible = if (keepBottomOpen) it.isBottomPanelVisible else false
                                                                                )
                                                                            }
                                                                        }
                                                                        if (uiState.value.isMediaControlPanelVisible) viewModel.updateUI {
                                                                            it.copy(
                                                                                isMediaControlPanelVisible = false
                                                                            )
                                                                        }

                                                                        if (viewModel.contextMenuData.value != null) viewModel.contextMenuData.value =
                                                                            null
                                                                        if (viewModel.choiceState.value != null) viewModel.choiceState.value =
                                                                            null
                                                                        if (viewModel.colorState.value != null) {
                                                                            viewModel.colorState.value?.result?.complete(
                                                                                viewModel.colorState.value?.prompt?.dismiss()
                                                                            )

                                                                            viewModel.colorState.value =
                                                                                null
                                                                        }
                                                                    }
                                                                    if (event.action == MotionEvent.ACTION_UP) {
                                                                        sampleTrigger++
                                                                    }
                                                                    false
                                                                }
                                                                geckoViewRef.value = this
                                                                mainActivity.activeGeckoView = this
                                                            }
                                                        },
                                                        update = { geckoView ->
                                                            val currentTab = viewModel.activeTab
                                                            val isStaleSession = currentTab != null && (
                                                                viewModel.geckoManager.peekSession(currentTab.id) !== activeSession ||
                                                                    viewModel.geckoManager.isSessionDead(activeSession)
                                                                )
                                                            if (isStaleSession) {
                                                                geckoView.post {
                                                                    viewModel.sessionRefreshTrigger.intValue++
                                                                }
                                                            } else if (geckoView.session != activeSession) {
                                                                if (currentTab != null) {
                                                                    ensureSessionReady(activeSession, currentTab)
                                                                }
                                                                val previousSession = geckoView.session
                                                                geckoView.releaseSession()
                                                                if (previousSession != null &&
                                                                    settingsState.value.isEnabledBackgroundPlayback &&
                                                                    viewModel.geckoManager.isSessionProtectedMedia(previousSession)
                                                                ) {
                                                                    previousSession.setActive(true)
                                                                }
                                                                geckoView.setSession(activeSession)
                                                                activeSession.setActive(true)
                                                                geckoView.resetSurfaceUpdateGate()
                                                                geckoView.wakeCompositor()
                                                            }
                                                            if (currentTab != null) {
                                                                if (viewModel.geckoManager.consumeTabNeedsExitFullscreen(currentTab.id)) {
                                                                    geckoView.post {
                                                                        if (activeSession.isOpen) {
                                                                            activeSession.exitFullScreen()
                                                                        }
                                                                    }
                                                                }
                                                                val reclaimedWasPlaying = viewModel.geckoManager.consumeTabReclaimedFromPip(currentTab.id)
                                                                if (reclaimedWasPlaying != null) {
                                                                    geckoView.post {
                                                                        if (activeSession.isOpen) {
                                                                            activeSession.exitFullScreen()
                                                                        }
                                                                        viewModel.updateUI {
                                                                            it.copy(
                                                                                isOnFullscreenVideo = false,
                                                                                isMediaControlPanelDisplayed = false,
                                                                                isMediaControlPanelVisible = false
                                                                            )
                                                                        }
                                                                        mainActivity.isCurrentlyFullscreen = false
                                                                        mainActivity.updatePipParams(false)
                                                                    }
                                                                    if (reclaimedWasPlaying) {
                                                                        geckoView.postDelayed({
                                                                            if (activeSession.isOpen && viewModel.geckoManager.isTabMediaPaused(currentTab.id)) {
                                                                                viewModel.geckoManager.sendVideoCommandForTab(currentTab.id, "play")
                                                                            }
                                                                        }, 150L)
                                                                    }
                                                                }
                                                            }
                                                            geckoView.onImeAnimationStateChanged = { phase ->
                                                                imeAnimPhase = phase
                                                            }
                                                            geckoView.onPreImeKeyEvent = { event ->
                                                                viewModel.keyboardShortcutManager.handlePreImeKeyEvent(event, viewModel)
                                                            }
                                                            geckoView.shouldSuppressPointerIcon = { winX, winY ->
                                                                viewModel.isPointOverComposeOverlay(winX, winY)
                                                            }
                                                            geckoViewRef.value = geckoView
                                                            mainActivity.activeGeckoView = geckoView
                                                        },
                                                        onRelease = { geckoView ->
                                                            if (geckoViewRef.value === geckoView) {
                                                                geckoViewRef.value = null
                                                            }
                                                            if (mainActivity.activeGeckoView === geckoView) {
                                                                mainActivity.activeGeckoView = null
                                                            }
                                                            val releasedSession = geckoView.session
                                                            val keepActive = releasedSession != null &&
                                                                settingsState.value.isEnabledBackgroundPlayback &&
                                                                viewModel.geckoManager.isSessionProtectedMedia(releasedSession)
                                                            geckoView.releaseSession()
                                                            if (keepActive && releasedSession.isOpen) {
                                                                releasedSession.setActive(true)
                                                            }
                                                        }
                                                    )
                                                }
                                            }

                                            if (offsetFraction < 0f || isChatMode) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer {
                                                            // exactly touching geckoview at all times
                                                            translationX =
                                                                (1f + offsetFraction) * size.width
                                                        }
                                                ) {
                                                    ChatView(modifier = Modifier.fillMaxSize())
                                                }
                                            }
                                        }

                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = isPipMode && isPipResizing,
                                            enter = androidx.compose.animation.EnterTransition.None,
                                            exit = fadeOut(tween(220))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.45f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_change_size),
                                                    contentDescription = "resizing",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }

                                        // --- PWA NATIVE SPLASH SCREEN ---
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            AnimatedVisibility(
                                                visible = uiState.value.isFirstLoadPWA && viewModel.isStandaloneMode.value,
                                                enter = fadeIn(
                                                    tween(
                                                        settings.animationSpeedForLayer(
                                                            0
                                                        )
                                                    )
                                                ),
                                                exit = fadeOut(
                                                    tween(
                                                        settings.animationSpeedForLayer(
                                                            0
                                                        )
                                                    )
                                                )
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(MaterialTheme.colorScheme.onSurface),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    // Grab the exact high-res URL passed from the WebAPK shell
                                                    val pwaIconUrl =
                                                        activity.intent?.getStringExtra("pwa_icon_url")
                                                            ?: ""

                                                    val imageSizePx =
                                                        with(density) { 192.dp.roundToPx() }

                                                    // --- NEW: Handle raw SVG text for the Splash Screen ---
                                                    val fallbackUrl =
                                                        viewModel.activeTab?.currentURL ?: ""
                                                    val dataPayload: Any = if (pwaIconUrl.trim()
                                                            .startsWith("<svg", ignoreCase = true)
                                                    ) {
                                                        java.nio.ByteBuffer.wrap(
                                                            pwaIconUrl.toByteArray(
                                                                Charsets.UTF_8
                                                            )
                                                        )
                                                    } else {
                                                        pwaIconUrl.ifBlank { fallbackUrl }
                                                    }

                                                    val imageRequest =
                                                        coil.request.ImageRequest.Builder(context)
                                                            .addHeader(
                                                                "User-Agent",
                                                                "Mozilla/5.0 (Android 14; Mobile; rv:130.0) Gecko/130.0 Firefox/130.0"
                                                            )
                                                            .data(dataPayload)
                                                            .size(imageSizePx)
                                                            .crossfade(true)
                                                            .build()

                                                    val painter =
                                                        coil.compose.rememberAsyncImagePainter(
                                                            model = imageRequest,
                                                            imageLoader = coil.Coil.imageLoader(
                                                                context
                                                            ) // Use global loader for SVG support!
                                                        )

                                                    androidx.compose.foundation.Image(
                                                        painter = painter,
                                                        contentDescription = "PWA Splash Screen",
                                                        modifier = Modifier.size(96.dp) // Large center icon
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }


                    val isControlsOnRight = remember { mutableStateOf(false) }
                    val isStatusAtTop = remember { mutableStateOf(false) }
                    val isGestureStatusOnRight = remember { mutableStateOf(false) }

                    if (!isPipMode) {


                        val useCursorOverlayFade = viewModel.lastMousePosition.value != null
                        AnimatedVisibility(
                            visible = viewModel.dateTimeState.value != null,
                            enter = if (useCursorOverlayFade) fadeIn(tween(settings.animationSpeedForLayer(0))) else slideInVertically { (it * 1.5).toInt() },
                            exit = if (useCursorOverlayFade) fadeOut(tween(settings.animationSpeedForLayer(0))) else slideOutVertically { (it * 1.5).toInt() },
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.ime)
                                .align(Alignment.BottomCenter)
                                .padding(bottom = settings.padding.dp)
                                .padding(bottom = floatingPanelBottomPadding)

                        ) {
                            Box(
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Default)
                                    .registerPointerIconOverlay(viewModel, "date_time_picker", enabled = viewModel.dateTimeState.value != null)
                            ) {
                                DateTimePickerPanel()
                            }
                        }

                        AnimatedVisibility(
                            visible = viewModel.choiceState.value != null,
                            enter = if (useCursorOverlayFade) fadeIn(tween(settings.animationSpeedForLayer(0))) else slideInVertically { (it * 1.5).toInt() },
                            exit = if (useCursorOverlayFade) fadeOut(tween(settings.animationSpeedForLayer(0))) else slideOutVertically { (it * 1.5).toInt() },
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.ime)
                                .align(Alignment.BottomCenter)
                                .padding(bottom = settings.padding.dp)
                                .padding(bottom = floatingPanelBottomPadding)

                        ) {
                            Box(
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Default)
                                    .registerPointerIconOverlay(viewModel, "choice_panel", enabled = viewModel.choiceState.value != null)
                            ) {
                                ChoicePanel()
                            }
                        }

                        AnimatedVisibility(
                            visible = viewModel.colorState.value != null,
                            enter = if (useCursorOverlayFade) fadeIn(tween(settings.animationSpeedForLayer(0))) else slideInVertically { (it * 1.5).toInt() },
                            exit = if (useCursorOverlayFade) fadeOut(tween(settings.animationSpeedForLayer(0))) else slideOutVertically { (it * 1.5).toInt() },
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.ime)
                                .align(Alignment.BottomCenter)
                                .padding(bottom = settings.padding.dp)
                                .padding(bottom = floatingPanelBottomPadding)
                        ) {
                            Box(
                                modifier = Modifier
                                    .pointerHoverIcon(PointerIcon.Default)
                                    .registerPointerIconOverlay(viewModel, "color_picker", enabled = viewModel.colorState.value != null)
                            ) {
                                ColorPickerPanel()
                            }
                        }

                        val controlOption = remember { mutableStateOf(MediaControlOption.TIME) }
                        val pendingSeekSeconds = remember { mutableDoubleStateOf(0.0) }
                        val interactionTrigger = remember { mutableIntStateOf(0) }
                        val statusAction = remember { mutableStateOf<VideoStatusAction?>(null) }
                        val temporaryEscapeSeconds = remember { mutableIntStateOf(0) }

                        LaunchedEffect(
                            temporaryEscapeSeconds.intValue,
                            uiState.value.isOnFullscreenVideo
                        ) {
                            if (!uiState.value.isOnFullscreenVideo) {
                                temporaryEscapeSeconds.intValue = 0
                                return@LaunchedEffect
                            }
                            if (temporaryEscapeSeconds.intValue > 0) {
                                delay(1000.milliseconds)
                                if (temporaryEscapeSeconds.intValue > 0) {
                                    temporaryEscapeSeconds.intValue -= 1
                                }
                            }
                        }

                        MediaControlPanel(
                            modifier = Modifier
                                .align(if (isControlsOnRight.value) Alignment.CenterEnd else Alignment.CenterStart),
                            hapticFeedback = hapticFeedback,
                            onExitFullscreen = {
                                activeSession.exitFullScreen()
                            },
                            gestureManager = gestureManager,
                            controlOption = controlOption,
                            pendingSeekSeconds = pendingSeekSeconds,
                            interactionTrigger = interactionTrigger,
                            statusAction = statusAction,
                            isControlsOnRight = isControlsOnRight.value,
                            webViewPadding = webViewPaddingValue,
                        )

                        GestureMediaControlOverlay(
                            modifier = Modifier.padding(webViewPaddingValue),
                            hapticFeedback = hapticFeedback,
                            gestureManager = gestureManager,
                            controlOption = controlOption,
                            pendingSeekSeconds = pendingSeekSeconds,
                            interactionTrigger = interactionTrigger,
                            statusAction = statusAction,
                            isTemporarilyHidden = temporaryEscapeSeconds.intValue > 0,
                        )

                        val isGestureMode =
                            settings.currentMediaControlMode() == MediaControlMode.GESTURE
                        val effectiveStatusAtTop = if (isGestureMode) true else isStatusAtTop.value
                        val effectiveStatusOnRight =
                            if (isGestureMode) isGestureStatusOnRight.value else !isControlsOnRight.value

                        VideoStatusPanel(
                            modifier = Modifier
                                .align(
                                    when {
                                        effectiveStatusAtTop && !effectiveStatusOnRight -> Alignment.TopStart
                                        effectiveStatusAtTop && effectiveStatusOnRight -> Alignment.TopEnd
                                        !effectiveStatusAtTop && !effectiveStatusOnRight -> Alignment.BottomStart
                                        else -> Alignment.BottomEnd
                                    }
                                )
                                .padding(webViewPaddingValue),
                            gestureManager = gestureManager,
                            controlOption = controlOption,
                            pendingSeekSeconds = pendingSeekSeconds,
                            interactionTrigger = interactionTrigger,
                            statusAction = statusAction,
                            temporaryEscapeSeconds = temporaryEscapeSeconds,
                            onSwapLayout = { isControlsOnRight.value = !isControlsOnRight.value },
                            onMoveHorizontal = { moveToLeft ->
                                if (isGestureMode) {
                                    isGestureStatusOnRight.value = !moveToLeft
                                } else {
                                    isControlsOnRight.value = moveToLeft
                                }
                            },
                            onExitFullscreen = { activeSession.exitFullScreen() },
                            isStatusAtTop = isStatusAtTop,
                        )

                        VideoSeekBar(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(webViewPaddingValue),
                            controlOption = controlOption,
                            pendingSeekSeconds = pendingSeekSeconds,
                            interactionTrigger = interactionTrigger,
                            isTemporarilyHidden = temporaryEscapeSeconds.intValue > 0,
                            onTemporaryEscape = { temporaryEscapeSeconds.intValue = 10 },
                        )
                        CursorPointer(
                            isCursorPadVisible = uiState.value.isCursorPadVisible,
                            position = viewModel.cursorPointerPosition.value,
                            isMouseDown = uiState.value.isLongPressDrag,
                        )


                        // 3. The Error Overlay (NEW)

                        val targetState = viewModel.activeTab!!.errorState
                        if (targetState != null) {
                            ErrorScreen(
                                modifier = Modifier
                                    .padding(webViewPaddingValue),
                                errorState = targetState // Safe, no !! needed
                            )
                        }
                        val renderBottomPanel: @Composable (Modifier, Dp, Dp?, FloatingPanelAnchor) -> Unit =
                            { panelModifier, bottomPad, maxHeightDp, anchor ->
                                BottomPanel(
                                    modifier = panelModifier,
                                    geckoViewRef = geckoViewRef,
                                    floatingPanelBottomPadding = bottomPad,
                                    floatingPanelStartPadding = floatingPanelStartPadding,
                                    floatingPanelEndPadding = floatingPanelEndPadding,
                                    isFloatingLayout = isFloatingLayout,
                                    floatingMaxHeightDp = maxHeightDp,
                                    floatingAnchor = anchor,
                                    draggableState = draggableState,
                                    flingBehavior = flingBehavior,
                                    onDownload = { url ->
                                        // simple generic download for images found via context menu
                                        confirmationPopup(
                                            message = R.string.confirm_download_file_on,
                                            url = url,
                                            onConfirm = {
                                                startDownload(
                                                    url,
                                                    activeSession.settings.userAgentOverride ?: "",
                                                    null,
                                                    null,
                                                    null,
                                                )
                                            },
                                            onCancel = {}
                                        )
                                    },
                                    textFieldState = textFieldState,
                                    onCloseAllTabs = {
                                        confirmationPopup(
                                            message = R.string.confirm_close_all_tab,
                                            onConfirm = { closeAllTabs() },
                                            onCancel = {}
                                        )
                                    },
                                    onSuggestionClick = { suggestion ->
                                        if (viewModel.keyboardShortcutManager.consumePendingNewTab()) {
                                            viewModel.createNewTab(activeTabIndex + 1, suggestion.url)
                                        } else {
                                            val targetUrl = suggestion.url
                                            viewModel.activeTab?.let { tab ->
                                                val cachedIcon = tab.faviconCache[targetUrl] ?: ""
                                                viewModel.updateTabById(tab.id) {
                                                    it.copy(
                                                        currentURL = targetUrl,
                                                        currentFaviconUrl = cachedIcon,
                                                        errorState = null
                                                    )
                                                }
                                            }
                                            textFieldState.setTextAndPlaceCursorAtEnd(targetUrl.toDomain())
                                            viewModel.updateUI {
                                                it.copy(
                                                    isFocusOnUrlTextField = false,
                                                    isUrlOverlayBoxVisible = true
                                                )
                                            }
                                            val (liveSession, _) = resolveLiveActiveSession()
                                            webViewLoad(liveSession, targetUrl, context)
                                        }

                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    },
                                    onRemoveSuggestion = { suggestionToRemove ->
                                        confirmationPopup(
                                            message = R.string.confirm_remove_suggestion,
                                            onConfirm = {
                                                viewModel.removeSuggestionFromHistory(suggestionToRemove)
                                            },
                                            onCancel = {}
                                        )
                                    },
                                    activeSession = activeSession,
                                    confirmationPopup = ::confirmationPopup,
                                    urlBarFocusRequester = urlBarFocusRequester,
                                    updateInspectingTab = { tab ->
                                        if (tab.id != 0L) {
                                            viewModel.updateUI { it.copy(inspectingTabId = tab.id) }
                                        } else {
                                            viewModel.updateUI { it.copy(isTabDataPanelVisible = false) }
                                        }
                                    },
                                    isTabDataPanelVisible = uiState.value.isTabDataPanelVisible,
                                    handleCloseInspectedTab = handleCloseInspectedTab,
                                    handleClearInspectedTabData = handleClearInspectedTabData,
                                    handlePermissionToggle = handlePermissionToggle,
                                    onDownloadRowClicked = handleOpenFile,
                                    onOpenFolderClicked = handleOpenDownloadsFolder,
                                    navigateWebView = { navigateWebView() },
                                    hapticFeedback = hapticFeedback,
                                    setActiveNavAction = { viewModel.activeNavAction.value = it },
                                    state = if (viewModel.jsDialogState.value != null) viewModel.jsDialogState.value!! else null,
                                    onDismiss = { viewModel.jsDialogState.value = null },
                                    permissionLauncher = permissionLauncher,
                                    focusManager = focusManager,
                                    keyboardController = keyboardController,
                                    onNewUrl = { newUrl ->
                                        val virtualUrl = marcinlowercase.a.core.server.LocalAppServer.toVirtualUrl(newUrl)
                                        viewModel.activeTab?.let { tab ->
                                            val cachedIcon = tab.faviconCache[virtualUrl] ?: ""
                                            viewModel.updateTabById(tab.id) {
                                                it.copy(
                                                    currentURL = virtualUrl,
                                                    currentFaviconUrl = cachedIcon,
                                                    errorState = null
                                                )
                                            }
                                        }
                                        textFieldState.setTextAndPlaceCursorAtEnd(virtualUrl.toDomain())
                                        val (liveSession, _) = resolveLiveActiveSession()
                                        webViewLoad(liveSession, newUrl, context)
                                    },
                                )
                            }

                        LaunchedEffect(isFloatingLayout) {
                            if (!isFloatingLayout) {
                                viewModel.floatingDragAnchor.value = null
                            }
                        }

                        if (isFloatingLayout) {
                            var floatingContainerSize by remember { mutableStateOf(IntSize.Zero) }
                            var floatingContainerOriginInWindow by remember { mutableStateOf(Offset.Zero) }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(backSquarePaddingValue)
                                    .onGloballyPositioned { coords ->
                                        floatingContainerSize = coords.size
                                        floatingContainerOriginInWindow = coords.positionInWindow()
                                        viewModel.floatingContainerBoundsWin = coords.boundsInWindow()
                                    }
                            ) {
                                val containerW = when {
                                    floatingContainerSize.width > 0 -> floatingContainerSize.width.toFloat()
                                    viewModel.windowSize.value.width > 0 -> viewModel.windowSize.value.width.toFloat()
                                    else -> with(density) { configuration.screenWidthDp.dp.toPx() }
                                }
                                val containerH = when {
                                    floatingContainerSize.height > 0 -> floatingContainerSize.height.toFloat()
                                    viewModel.windowSize.value.height > 0 -> viewModel.windowSize.value.height.toFloat()
                                    else -> with(density) { configuration.screenHeightDp.dp.toPx() }
                                }
                                val padPx = with(density) { settings.padding.dp.toPx() }
                                val minRenderableSizePx = (padPx * 2f) + 2f
                                if (containerW >= minRenderableSizePx && containerH >= minRenderableSizePx) {
                                    val containerBottomPadPx = with(density) {
                                        backSquarePaddingValue.calculateBottomPadding().toPx()
                                    }
                                    val imeOverlapPx = (with(density) { keyboardHeight.toPx() } - containerBottomPadPx).coerceAtLeast(0f)
                                    val maxAvailableHeightPx = (containerH - imeOverlapPx).coerceAtLeast(0f)
                                    SideEffect {
                                        viewModel.floatingContainerMaxBottomWinPx = floatingContainerOriginInWindow.y + maxAvailableHeightPx
                                    }
                                    val maxPanelWidthPx = with(density) { 420.dp.toPx() }
                                    val panelOuterWidthPx = minOf(maxPanelWidthPx, containerW).coerceAtLeast(minRenderableSizePx)
                                    val cursorAnchor = viewModel.bottomPanelCursorAnchor.value
                                    val dragAnchor = viewModel.floatingDragAnchor.value

                                    val floatingModifier: Modifier
                                    val maxInnerHeightDp: Dp
                                    val floatingAnchor: FloatingPanelAnchor

                                    if (dragAnchor != null) {
                                        // preserve opening anchor type so close animation matches how panel appeared
                                        floatingAnchor = if (cursorAnchor != null) {
                                            FloatingPanelAnchor.CURSOR
                                        } else {
                                            val atLeft = settings.backSquareX <= 0.01f
                                            val atRight = settings.backSquareX >= 0.99f
                                            val atTop = settings.backSquareY <= 0.01f
                                            val atBottom = settings.backSquareY >= 0.99f
                                            when {
                                                atTop -> FloatingPanelAnchor.TOP
                                                atBottom -> FloatingPanelAnchor.BOTTOM
                                                atLeft -> FloatingPanelAnchor.LEFT
                                                atRight -> FloatingPanelAnchor.RIGHT
                                                settings.backSquareY < 0.5f -> FloatingPanelAnchor.TOP
                                                else -> FloatingPanelAnchor.BOTTOM
                                            }
                                        }
                                        maxInnerHeightDp = with(density) {
                                            (maxAvailableHeightPx - (padPx * 2)).coerceAtLeast(0f).toDp()
                                        }
                                        val desiredLeftPx = dragAnchor.x - floatingContainerOriginInWindow.x
                                        val desiredBottomPx = dragAnchor.y - floatingContainerOriginInWindow.y
                                        floatingModifier = Modifier
                                            .align(Alignment.TopStart)
                                            .layout { measurable, constraints ->
                                                val panelW = panelOuterWidthPx.roundToInt().coerceIn(0, constraints.maxWidth)
                                                val maxH = maxAvailableHeightPx.roundToInt().coerceIn(0, constraints.maxHeight)
                                                val placeable = measurable.measure(
                                                    constraints.copy(
                                                        minWidth = panelW,
                                                        maxWidth = panelW,
                                                        minHeight = 0,
                                                        maxHeight = maxH
                                                    )
                                                )
                                                val x = desiredLeftPx.roundToInt()
                                                    .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
                                                val clampedTopPx = (desiredBottomPx - placeable.height)
                                                    .coerceIn(0f, (maxH - placeable.height).coerceAtLeast(0).toFloat())
                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                    placeable.place(x, clampedTopPx.roundToInt())
                                                }
                                            }
                                    } else if (cursorAnchor != null) {
                                        val cursorX = (cursorAnchor.x - floatingContainerOriginInWindow.x).coerceIn(0f, containerW)
                                        val cursorY = (cursorAnchor.y - floatingContainerOriginInWindow.y).coerceIn(0f, containerH)
                                        val urlBarH = viewModel.floatingUrlBarHeightPx.floatValue.takeIf { it > 0f }
                                            ?: with(density) { settings.heightForLayer(1).dp.toPx() }
                                        val panelStartPx = (cursorX - (panelOuterWidthPx / 2f))
                                            .coerceIn(0f, (containerW - panelOuterWidthPx).coerceAtLeast(0f))
                                        val maxAvailableH = (containerH - imeOverlapPx).coerceAtLeast(0f)
                                        val halfUrlBarFromBottomPx = padPx + (urlBarH / 2f)
                                        floatingAnchor = FloatingPanelAnchor.CURSOR
                                        // give cursor panel full screen height so edges clamp position instead of distorting size
                                        maxInnerHeightDp = with(density) {
                                            (maxAvailableH - (padPx * 2)).coerceAtLeast(0f).toDp()
                                        }
                                        floatingModifier = Modifier
                                            .align(Alignment.TopStart)
                                            .layout { measurable, constraints ->
                                                val panelW = panelOuterWidthPx.roundToInt().coerceIn(0, constraints.maxWidth)
                                                val maxH = maxAvailableH.roundToInt().coerceIn(0, constraints.maxHeight)
                                                val placeable = measurable.measure(
                                                    constraints.copy(
                                                        minWidth = panelW,
                                                        maxWidth = panelW,
                                                        minHeight = 0,
                                                        maxHeight = maxH
                                                    )
                                                )
                                                val desiredBottomPx = (cursorY + halfUrlBarFromBottomPx).coerceIn(0f, maxH.toFloat())
                                                val clampedTopPx = (desiredBottomPx - placeable.height)
                                                    .coerceIn(0f, (maxH - placeable.height).coerceAtLeast(0).toFloat())
                                                val x = panelStartPx.roundToInt()
                                                    .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                    placeable.place(x, clampedTopPx.roundToInt())
                                                }
                                            }
                                    } else {

                                        val bsSizePx = with(density) { settings.heightForLayer(1).dp.toPx() }
                                        val bsVisibleW = (containerW - bsSizePx - (padPx * 2)).coerceAtLeast(0f)
                                        val bsVisibleH = (containerH - bsSizePx - (padPx * 2)).coerceAtLeast(0f)
                                        val bsLeftPx = bsVisibleW * settings.backSquareX + padPx
                                        val bsRightPx = bsLeftPx + bsSizePx
                                        val bsTopPx = bsVisibleH * settings.backSquareY + padPx
                                        val bsBottomPx = bsTopPx + bsSizePx

                                        val panelStartPx = when {
                                            settings.backSquareX <= 0.15f -> 0f
                                            settings.backSquareX >= 0.85f -> (containerW - panelOuterWidthPx).coerceAtLeast(0f)
                                            else -> (((bsLeftPx + bsRightPx) / 2f) - (panelOuterWidthPx / 2f))
                                                .coerceIn(0f, (containerW - panelOuterWidthPx).coerceAtLeast(0f))
                                        }

                                        val atLeft = settings.backSquareX <= 0.01f
                                        val atRight = settings.backSquareX >= 0.99f
                                        val atTop = settings.backSquareY <= 0.01f
                                        val atBottom = settings.backSquareY >= 0.99f
                                        floatingAnchor = when {
                                            atTop -> FloatingPanelAnchor.TOP
                                            atBottom -> FloatingPanelAnchor.BOTTOM
                                            atLeft -> FloatingPanelAnchor.LEFT
                                            atRight -> FloatingPanelAnchor.RIGHT
                                            settings.backSquareY < 0.5f -> FloatingPanelAnchor.TOP
                                            else -> FloatingPanelAnchor.BOTTOM
                                        }
                                        // always align bottom edge of inner panel to bottom edge of back square and clamp to screen bounds
                                        maxInnerHeightDp = with(density) {
                                            (maxAvailableHeightPx - (padPx * 2)).coerceAtLeast(0f).toDp()
                                        }
                                        floatingModifier = Modifier
                                            .align(Alignment.TopStart)
                                            .layout { measurable, constraints ->
                                                val panelW = panelOuterWidthPx.roundToInt().coerceIn(0, constraints.maxWidth)
                                                val maxH = maxAvailableHeightPx.roundToInt().coerceIn(0, constraints.maxHeight)
                                                val placeable = measurable.measure(
                                                    constraints.copy(
                                                        minWidth = panelW,
                                                        maxWidth = panelW,
                                                        minHeight = 0,
                                                        maxHeight = maxH
                                                    )
                                                )
                                                val desiredBottomPx = (bsBottomPx + padPx).coerceIn(0f, maxH.toFloat())
                                                val clampedTopPx = (desiredBottomPx - placeable.height)
                                                    .coerceIn(0f, (maxH - placeable.height).coerceAtLeast(0).toFloat())
                                                val x = panelStartPx.roundToInt()
                                                    .coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0))
                                                layout(constraints.maxWidth, constraints.maxHeight) {
                                                    placeable.place(x, clampedTopPx.roundToInt())
                                                }
                                            }
                                    }

                                    renderBottomPanel(floatingModifier, 0.dp, maxInnerHeightDp, floatingAnchor)
                                }
                            }
                        } else {
                            renderBottomPanel(
                                Modifier
                                    .padding(
                                        PaddingValues(
                                            start = floatingPanelStartPadding,
                                            end = floatingPanelEndPadding,
                                            bottom = 0.dp,
                                            top = 0.dp
                                        )
                                    )
                                    .windowInsetsPadding(WindowInsets.ime)
                                    .align(Alignment.BottomCenter),
                                floatingPanelBottomPadding,
                                null,
                                FloatingPanelAnchor.BOTTOM
                            )
                        }

                        BuildPanel(
                            modifier = Modifier
                                .padding(
                                    PaddingValues(
                                        start = floatingPanelStartPadding,
                                        end = floatingPanelEndPadding,
                                        bottom = 0.dp,
                                        top = 0.dp
                                    )
                                )
                                .windowInsetsPadding(WindowInsets.ime)
                                .align(Alignment.BottomCenter),
                            floatingPanelBottomPadding = floatingPanelBottomPadding,
                            confirmationPopup = ::confirmationPopup
                        )

                              AnimatedVisibility(
                            visible = isShakeHighlightActive &&
                                    !uiState.value.isBottomPanelVisible &&
                                    !uiState.value.isOnFullscreenVideo &&
                                    !uiState.value.isOtherPanelVisible &&
                                    !viewModel.isStandaloneMode.value,
                            enter = fadeIn(tween(200)),
                            exit = fadeOut(tween(300)),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.65f))
                            )
                        }

                        BackSquare(
                            modifier = modifier,
                            activeSession = activeSession,
                            geckoViewRef = geckoViewRef,
                            squareAlpha = squareAlpha,
                            cutoutTop = cutoutTop,
                            webViewPaddingValue = webViewPaddingValue,
                            backSquarePaddingValue = backSquarePaddingValue,
                            hideBackSquare = ::hideBackSquare
                        )

                        LandscapeTextInputOverlay(
                            webViewPaddingValue = webViewPaddingValue,
                            onClearWebViewFocus = { geckoViewRef.value?.clearFocus() }
                        )

                    }
                }
            }
        }
        //endregion
    }

}


//endregion
