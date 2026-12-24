package marcinlowercase.a.core.manager

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import marcinlowercase.a.R
import marcinlowercase.a.core.constant.google_drive_access_permission
import marcinlowercase.a.core.custom_class.CustomPermissionDelegate
import marcinlowercase.a.core.data_class.BrowserSettings
import marcinlowercase.a.core.data_class.ContextMenuData
import marcinlowercase.a.core.data_class.CustomPermissionRequest
import marcinlowercase.a.core.data_class.JsChoiceState
import marcinlowercase.a.core.data_class.JsColorState
import marcinlowercase.a.core.data_class.JsDateTimeState
import marcinlowercase.a.core.data_class.SiteSettings
import marcinlowercase.a.core.data_class.Tab
import marcinlowercase.a.core.enum_class.ContextMenuType
import marcinlowercase.a.core.function.formatArgbToCss
import marcinlowercase.a.core.function.saveBase64ToStorage
import marcinlowercase.a.core.function.toDomain
import marcinlowercase.a.core.service.MediaPlaybackService
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.serialization.json.Json
import androidx.compose.runtime.mutableFloatStateOf
import marcinlowercase.a.core.constant.leave_site_permission
import marcinlowercase.a.core.function.copyImageToClipboard
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds

private const val UBLOCK_ID = "uBlock0@raymondhill.net"
private const val FAVICON_ID = "browser_core_extension@marcinlowercase"
private var coreExtension: WebExtension? = null

private const val INIT = -1.0
private const val RESET = -2.0
private const val MEDIA_TRANSITION_GRACE_MS = 45_000L

class GeckoManager(private val context: Context) {

    private val driveSyncManager = DriveSyncManager(context)
    private val driveFileManager = DriveFileManager()

    var activeGeckoMediaSession: MediaSession? = null
    var activeMediaGeckoSession: GeckoSession? = null
    var currentFullscreenSession: GeckoSession? = null
    private var lastFullscreenSession: GeckoSession? = null
    var activeSilentVideoSession: GeckoSession? = null
    var activeMediaProfileId by mutableStateOf<String?>(null)

    var lastPositionSnapshot = mutableDoubleStateOf(INIT)
    var lastPositionSnapshotByGecko = mutableDoubleStateOf(INIT)
    var lastDuration = mutableDoubleStateOf(INIT)
    var lastPlaybackRate = mutableDoubleStateOf(1.0)
    var lastSnapshotTime = mutableLongStateOf(0L)

    private var exitDuration: Double = INIT
    private var exitPosition: Double = INIT
    private var resetStartedAtMs: Long = 0L

    private var isInit = true

    private data class SessionMediaState(
        var title: String = "",
        var artist: String = "",
        var artworkImage: org.mozilla.geckoview.Image? = null,
        var artworkBitmap: Bitmap? = null,
        var fallbackArtworkUrl: String = "",
        var features: Long = 0L,
        var duration: Double = INIT,
        var position: Double = INIT,
        var playbackRate: Double = 1.0,
        var snapshotTimeMs: Long = 0L
    )

    var lastTitle = mutableStateOf("")
    var lastArtist = mutableStateOf("")
    var currentArtworkBitmap: Bitmap? = null
    private var lastArtworkImage: org.mozilla.geckoview.Image? = null
    private var lastFallbackArtworkUrl: String = ""
    private val sessionMediaMap = mutableMapOf<MediaSession, SessionMediaState>()
    private val sessionPageTitleMap = mutableMapOf<GeckoSession, String>()
    private val sessionUrlMap = mutableMapOf<GeckoSession, String>()

    @Volatile
    var activeWindowWidthDp: Double = 0.0

    var isActiveMediaSessionPaused by mutableStateOf(true)
    private var isNotificationPlayPauseHidden = false
    var activePlaybackSpeed by mutableFloatStateOf(1.0f)
    var mediaSeekStepSeconds: Double = 5.0
    private var isHolding2xSpeed = false
    private val mediaPlaybackStateListeners = CopyOnWriteArraySet<() -> Unit>()
    private var activeMediaFeatures: Long = 0L

    fun addMediaPlaybackStateListener(listener: () -> Unit) {
        mediaPlaybackStateListeners.add(listener)
    }

    fun removeMediaPlaybackStateListener(listener: () -> Unit) {
        mediaPlaybackStateListeners.remove(listener)
    }

    private fun notifyMediaPlaybackStateChanged() {
        mediaPlaybackStateListeners.forEach { it.invoke() }
    }
    private var domHasPrevTrack: Boolean = false
    private var domHasNextTrack: Boolean = false
    private val handledSeekCmdIds = mutableSetOf<Long>()

//    val runtime: GeckoRuntime by lazy {
//        GeckoRuntime.getDefault(context)
//    }

    val runtime: GeckoRuntime by lazy {
        val configFile = File(context.filesDir, "geckoview-config.yaml").apply {
            writeText(
                """
                prefs:
                  dom.webgpu.enabled: true
                  dom.webgpu.workers.enabled: true
                  layers.gpu-process.enabled: false
                  layers.gpu-process.force-enabled: false
                  widget.android.use-surfacecontrol: false
                  media.block-autoplay-until-in-foreground: false
                  media.autoplay.blocking_policy: 0
                  dom.suspend_inactive.enabled: false
                  dom.audiochannel.audioCompeting: false
                  dom.audiochannel.audioCompeting.allAgents: false
                  dom.ipc.processPrelaunch.enabled: true
                  fission.webContentIsolationStrategy: 0
                  security.webauthn.related_origin_requests_mode: 1
                """.trimIndent()
            )
        }

        val contentBlocking = org.mozilla.geckoview.ContentBlocking.Settings.Builder()
            .antiTracking(
                org.mozilla.geckoview.ContentBlocking.AntiTracking.AD or
                    org.mozilla.geckoview.ContentBlocking.AntiTracking.ANALYTIC or
                    org.mozilla.geckoview.ContentBlocking.AntiTracking.SOCIAL or
                    org.mozilla.geckoview.ContentBlocking.AntiTracking.CRYPTOMINING or
                    org.mozilla.geckoview.ContentBlocking.AntiTracking.FINGERPRINTING
            )
            .cookieBehavior(
                org.mozilla.geckoview.ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
            )
            .cookieBehaviorPrivateMode(
                org.mozilla.geckoview.ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
            )
            .enhancedTrackingProtectionLevel(
                org.mozilla.geckoview.ContentBlocking.EtpLevel.DEFAULT
            )
            .allowListBaselineTrackingProtection(true)
            .allowListConvenienceTrackingProtection(true)
            .safeBrowsing(org.mozilla.geckoview.ContentBlocking.SafeBrowsing.DEFAULT)
            .build()

        val settings = GeckoRuntimeSettings.Builder()
            .configFilePath(configFile.absolutePath)
            .aboutConfigEnabled(true)
            .enterpriseRootsEnabled(true)
            .inputAutoZoomEnabled(false)
            .contentBlocking(contentBlocking)
            .consoleOutput(marcinlowercase.a.BuildConfig.DEBUG)
            .build()
        GeckoRuntime.create(context, settings).apply {
            this.settings.setWebContentIsolationStrategy(
                GeckoRuntimeSettings.STRATEGY_ISOLATE_NOTHING
            )
        }
    }
    private val tabManager = TabManager(context)
    private val stateIoDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val stateIoScope = CoroutineScope(SupervisorJob() + stateIoDispatcher)
    private val stateCache = ConcurrentHashMap<Long, GeckoSession.SessionState>()
    private val pendingPersistStates = ConcurrentHashMap<Long, GeckoSession.SessionState>()
    private val dirtyStateTabIds = ConcurrentHashMap.newKeySet<Long>()
    private val flushAckMap = ConcurrentHashMap<Long, CompletableDeferred<Unit>>()
    private val pendingRestoreStates = mutableMapOf<GeckoSession, GeckoSession.SessionState>()
    private val sessionsAwaitingRestorePaint = mutableSetOf<GeckoSession>()
    private val closedSessions = Collections.newSetFromMap(WeakHashMap<GeckoSession, Boolean>())

    fun isSessionDead(session: GeckoSession?): Boolean =
        session != null && closedSessions.contains(session)

    private val engineManagedSessionIds = mutableSetOf<Long>()
    private val loadedOrRestoredSessionIds = mutableSetOf<Long>()
    private val liveSessionStack = mutableListOf<Long>()
    var activeTabId: Long? = null
    private var lastGeneratedTabId = 0L

    private val sessionPool = mutableStateMapOf<Long, GeckoSession>()
    private val sessionTabIdMap = mutableMapOf<GeckoSession, Long>()
    private val sessionProfileMap = mutableMapOf<GeckoSession, String>()
    private val sessionDelegateOwnerIds = mutableMapOf<GeckoSession, Int>()
    private val playingMediaSessions = mutableSetOf<GeckoSession>()
    private val mediaGraceDeadlinesMs = mutableMapOf<GeckoSession, Long>()
    private val sessionLatestMediaSession = mutableMapOf<GeckoSession, MediaSession>()
    var isBackgroundPlaybackEnabled: Boolean = true
        private set
    val sessionPoolSize: Int
        get() = sessionPool.size
    private val killedSessionIds = mutableSetOf<Long>()
    private val pipIsolatedTabIds = ConcurrentHashMap.newKeySet<Long>()
    private val activePipSessions = mutableSetOf<GeckoSession>()
    private val fullscreenSessions = mutableSetOf<GeckoSession>()
    private val pendingReclaimedPipTabs = ConcurrentHashMap<Long, Boolean>()
    private val pendingExitFullscreenTabIds = ConcurrentHashMap.newKeySet<Long>()

    fun markTabNeedsExitFullscreen(tabId: Long) {
        pendingExitFullscreenTabIds.add(tabId)
    }

    fun consumeTabNeedsExitFullscreen(tabId: Long): Boolean {
        return pendingExitFullscreenTabIds.remove(tabId)
    }

    fun registerPipIsolatedTab(tabId: Long) {
        pipIsolatedTabIds.add(tabId)
    }

    fun unmarkPipIsolatedTab(tabId: Long) {
        pipIsolatedTabIds.remove(tabId)
    }

    fun getPipIsolatedTabIds(): Set<Long> = pipIsolatedTabIds.toSet()

    fun clearMediaProtectionForClosedPipTab(tabId: Long) {
        pipIsolatedTabIds.remove(tabId)
        val session = sessionPool[tabId] ?: return
        playingMediaSessions.remove(session)
        mediaGraceDeadlinesMs.remove(session)
        activePipSessions.remove(session)
        fullscreenSessions.remove(session)
        if (currentFullscreenSession == session) {
            currentFullscreenSession = fullscreenSessions.lastOrNull()
        }
        if (activeSilentVideoSession == session) {
            activeSilentVideoSession = null
        }
    }

    fun markTabReclaimedFromPip(tabId: Long, wasPlaying: Boolean) {
        pendingReclaimedPipTabs[tabId] = wasPlaying
    }

    fun consumeTabReclaimedFromPip(tabId: Long): Boolean? {
        return pendingReclaimedPipTabs.remove(tabId)
    }

    private fun nextUniqueTabId(): Long {
        val now = System.currentTimeMillis()
        lastGeneratedTabId = maxOf(now, lastGeneratedTabId + 1)
        return lastGeneratedTabId
    }

    private fun touchLiveSession(tabId: Long) {
        liveSessionStack.remove(tabId)
        liveSessionStack.add(tabId)
    }

    fun maxSessionsFor(memoryUsage: Int, hasMediaTab: Boolean): Int {
        return when (memoryUsage) {
            0 -> if (hasMediaTab) 3 else 2
            1 -> 4
            else -> 6
        }
    }

    fun isSessionBoundToOwner(session: GeckoSession, owner: Any): Boolean {
        return sessionDelegateOwnerIds[session] == System.identityHashCode(owner)
    }

    fun prewarmTabStateIfMissing(tabId: Long, inlineSavedState: String?) {
        if (stateCache.containsKey(tabId) || pendingPersistStates.containsKey(tabId)) return
        val rawState = inlineSavedState ?: tabManager.loadTabState(tabId) ?: return
        val parsed = restoreStateFromString(rawState) ?: return
        stateCache.putIfAbsent(tabId, parsed)
    }

    fun shouldLoadInitialUrl(tabId: Long): Boolean {
        if (isEngineManaged(tabId)) return false
        return loadedOrRestoredSessionIds.add(tabId)
    }

    fun touchSession(tabId: Long) {
        activeTabId = tabId
        if (sessionPool.containsKey(tabId)) {
            touchLiveSession(tabId)
        }
    }

    fun clearSavedState(tabId: Long) {
        stateCache.remove(tabId)
        pendingPersistStates.remove(tabId)
        dirtyStateTabIds.remove(tabId)
        loadedOrRestoredSessionIds.remove(tabId)
        tabManager.deleteTabState(tabId)
    }

    fun clearStateCacheEntry(tabId: Long) {
        stateCache.remove(tabId)
        pendingPersistStates.remove(tabId)
        dirtyStateTabIds.remove(tabId)
        loadedOrRestoredSessionIds.remove(tabId)
    }

    fun saveTabStateOffMainThread(tabId: Long, clearFromCacheAfterWrite: Boolean = false) {
        val shouldClear = clearFromCacheAfterWrite && !sessionPool.containsKey(tabId)
        val state = if (shouldClear) {
            stateCache.remove(tabId)
        } else {
            stateCache[tabId]
        } ?: return

        pendingPersistStates[tabId] = state
        stateIoScope.launch {
            try {
                tabManager.saveTabStateSync(tabId, state.toString())
                if (stateCache[tabId] === state || !stateCache.containsKey(tabId)) {
                    dirtyStateTabIds.remove(tabId)
                }
            } catch (_: Exception) {
            } finally {
                pendingPersistStates.remove(tabId, state)
            }
        }
    }

    suspend fun flushSessionStateAwait(tabId: Long, timeoutMs: Long = 150L) {
        val session = sessionPool[tabId] ?: return
        if (!session.isOpen || isSessionAwaitingRestorePaint(session)) return
        val ack = CompletableDeferred<Unit>()
        flushAckMap[tabId] = ack
        try {
            session.flushSessionState()
            withTimeoutOrNull(timeoutMs) { ack.await() }
        } catch (_: Exception) {
        } finally {
            flushAckMap.remove(tabId, ack)
        }
    }

    fun flushAndCloseSession(tab: Tab) {
        liveSessionStack.remove(tab.id)
        loadedOrRestoredSessionIds.remove(tab.id)
        engineManagedSessionIds.remove(tab.id)
        pendingExitFullscreenTabIds.remove(tab.id)
        pendingReclaimedPipTabs.remove(tab.id)
        pipIsolatedTabIds.remove(tab.id)
        val sessionToClose = sessionPool.remove(tab.id)
        if (sessionToClose == null) {
            saveTabStateOffMainThread(tab.id, clearFromCacheAfterWrite = true)
            return
        }

        if (!sessionToClose.isOpen || isSessionAwaitingRestorePaint(sessionToClose)) {
            closedSessions.add(sessionToClose)
            cleanupMediaTrackingForSession(sessionToClose)
            sessionProfileMap.remove(sessionToClose)
            sessionPageTitleMap.remove(sessionToClose)
            sessionUrlMap.remove(sessionToClose)
            if (sessionToClose == activeMediaGeckoSession ||
                sessionToClose == activeSilentVideoSession ||
                sessionToClose == currentFullscreenSession
            ) {
                if (sessionToClose == activeMediaGeckoSession) {
                    activeGeckoMediaSession = null
                    activeMediaGeckoSession = null
                }
                if (sessionToClose == activeSilentVideoSession) activeSilentVideoSession = null
                if (sessionToClose == currentFullscreenSession) currentFullscreenSession = null
                if (!promoteFallbackMediaSessionIfAny(sessionToClose) &&
                    activeMediaGeckoSession == null &&
                    activeSilentVideoSession == null &&
                    currentFullscreenSession == null
                ) {
                    activeMediaProfileId = null
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                }
            }
            if (sessionToClose.isOpen) {
                sessionToClose.close()
            }
            saveTabStateOffMainThread(tab.id, clearFromCacheAfterWrite = true)
            return
        }

        // wait briefly for flushSessionState IPC before closing so recent history is saved
        val ack = CompletableDeferred<Unit>()
        flushAckMap[tab.id] = ack
        try {
            sessionToClose.flushSessionState()
        } catch (_: Exception) {
            flushAckMap.remove(tab.id, ack)
            ack.complete(Unit)
        }
        MainScope().launch {
            try {
                withTimeoutOrNull(150L) { ack.await() }
            } finally {
                flushAckMap.remove(tab.id, ack)
                closedSessions.add(sessionToClose)
                cleanupMediaTrackingForSession(sessionToClose)
                sessionProfileMap.remove(sessionToClose)
                sessionPageTitleMap.remove(sessionToClose)
                sessionUrlMap.remove(sessionToClose)
                if (sessionToClose == activeMediaGeckoSession ||
                    sessionToClose == activeSilentVideoSession ||
                    sessionToClose == currentFullscreenSession
                ) {
                    if (sessionToClose == activeMediaGeckoSession) {
                        activeGeckoMediaSession = null
                        activeMediaGeckoSession = null
                    }
                    if (sessionToClose == activeSilentVideoSession) activeSilentVideoSession = null
                    if (sessionToClose == currentFullscreenSession) currentFullscreenSession = null
                    if (!promoteFallbackMediaSessionIfAny(sessionToClose) &&
                        activeMediaGeckoSession == null &&
                        activeSilentVideoSession == null &&
                        currentFullscreenSession == null
                    ) {
                        activeMediaProfileId = null
                        context.stopService(Intent(context, MediaPlaybackService::class.java))
                    }
                }
                if (sessionToClose.isOpen) {
                    sessionToClose.close()
                }
                saveTabStateOffMainThread(tab.id, clearFromCacheAfterWrite = true)
            }
        }
    }

    fun flushSessionStateIfOpen(tabId: Long) {
        val session = sessionPool[tabId] ?: return
        if (session.isOpen && !isSessionAwaitingRestorePaint(session)) {
            try {
                session.flushSessionState()
            } catch (_: Exception) {
            }
        }
    }

    fun flushAndPersistTabState(tabId: Long) {
        flushSessionStateIfOpen(tabId)
        if (dirtyStateTabIds.contains(tabId)) {
            saveTabStateOffMainThread(tabId)
        }
    }

    fun flushOpenSessionStates() {
        sessionPool.values.forEach { session ->
            if (session.isOpen && !isSessionAwaitingRestorePaint(session)) {
                try {
                    session.flushSessionState()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun flushStateCacheOffMainThread() {
        val dirtyIds = dirtyStateTabIds.toList()
        dirtyIds.forEach { tabId ->
            saveTabStateOffMainThread(tabId)
        }
    }

    fun flushStateCacheToDisk() {
        val dirtyIds = dirtyStateTabIds.toList()
        dirtyIds.forEach { tabId ->
            val state = stateCache[tabId] ?: pendingPersistStates[tabId]
            if (state != null) {
                tabManager.saveTabStateSync(tabId, state.toString())
                if (stateCache[tabId] === state) {
                    dirtyStateTabIds.remove(tabId)
                }
            } else {
                dirtyStateTabIds.remove(tabId)
            }
        }
    }

    fun touchAndTrimSessions(activeId: Long, memoryUsage: Int) {
        activeTabId = activeId
        if (sessionPool.containsKey(activeId)) {
            touchLiveSession(activeId)
        }
        trimToLimit(memoryUsage, activeId)
    }

    private fun markSessionPlaying(session: GeckoSession) {
        playingMediaSessions.add(session)
        mediaGraceDeadlinesMs.remove(session)
        if (isBackgroundPlaybackEnabled && session.isOpen) {
            session.setActive(true)
        }
    }

    private fun markSessionPausedOrStopped(session: GeckoSession, keepTransitionGrace: Boolean = true) {
        val wasPlaying = playingMediaSessions.remove(session)
        if (keepTransitionGrace && (wasPlaying ||
                session == activeMediaGeckoSession ||
                session == activeSilentVideoSession ||
                session == currentFullscreenSession)
        ) {
            mediaGraceDeadlinesMs[session] = System.currentTimeMillis() + MEDIA_TRANSITION_GRACE_MS
        }
    }

    private fun cleanupMediaTrackingForSession(session: GeckoSession) {
        playingMediaSessions.remove(session)
        mediaGraceDeadlinesMs.remove(session)
        sessionLatestMediaSession.remove(session)?.let { sessionMediaMap.remove(it) }
        sessionTabIdMap.remove(session)
        sessionDelegateOwnerIds.remove(session)
        pendingRestoreStates.remove(session)
        sessionsAwaitingRestorePaint.remove(session)
        activePipSessions.remove(session)
        fullscreenSessions.remove(session)
    }

    fun isSessionProtectedMedia(session: GeckoSession?): Boolean {
        if (session == null) return false
        val tabId = sessionTabIdMap[session]
        if (tabId != null && pipIsolatedTabIds.contains(tabId)) return true
        val now = System.currentTimeMillis()
        val inGrace = mediaGraceDeadlinesMs[session]?.let { it > now } == true
        if (!inGrace) {
            mediaGraceDeadlinesMs.remove(session)
        }
        return playingMediaSessions.contains(session) ||
            inGrace ||
            session == activeMediaGeckoSession ||
            session == activeSilentVideoSession ||
            session == currentFullscreenSession
    }

    fun isTabProtectedMedia(tabId: Long?): Boolean {
        if (tabId == null) return false
        if (pipIsolatedTabIds.contains(tabId)) return true
        val session = sessionPool[tabId] ?: return false
        return isSessionProtectedMedia(session)
    }

    fun getProtectedMediaTabIds(includePausedActiveSession: Boolean = true): Set<Long> {
        val now = System.currentTimeMillis()
        mediaGraceDeadlinesMs.entries.removeAll { it.value <= now }

        val protectedIds = mutableSetOf<Long>()
        protectedIds.addAll(pipIsolatedTabIds)
        for ((tabId, session) in sessionPool) {
            val isPlaying = playingMediaSessions.contains(session)
            val inGrace = mediaGraceDeadlinesMs.containsKey(session)
            val isCurrentNotificationMedia = includePausedActiveSession && (
                session == activeMediaGeckoSession ||
                    session == activeSilentVideoSession ||
                    session == currentFullscreenSession
                )
            if (isPlaying || inGrace || isCurrentNotificationMedia) {
                protectedIds.add(tabId)
            }
        }
        return protectedIds
    }

    fun ensureMediaSessionsActive() {
        if (!isBackgroundPlaybackEnabled) return
        val now = System.currentTimeMillis()
        for ((tabId, session) in sessionPool) {
            val inGrace = mediaGraceDeadlinesMs[session]?.let { it > now } == true
            val isProtected = pipIsolatedTabIds.contains(tabId) ||
                playingMediaSessions.contains(session) ||
                inGrace ||
                session == activeMediaGeckoSession ||
                session == activeSilentVideoSession ||
                session == currentFullscreenSession
            if (isProtected && session.isOpen) {
                session.setActive(true)
            }
        }
    }

    private fun promoteFallbackMediaSessionIfAny(excludedSession: GeckoSession? = null): Boolean {
        val fallbackSession = playingMediaSessions.lastOrNull { it != excludedSession && it.isOpen }
            ?: return false
        val fallbackMediaSession = sessionLatestMediaSession[fallbackSession] ?: return false
        activeSilentVideoSession = null
        activeGeckoMediaSession = fallbackMediaSession
        activeMediaGeckoSession = fallbackSession
        activeMediaProfileId = sessionProfileMap[fallbackSession] ?: fallbackSession.settings.contextId
        isActiveMediaSessionPaused = false
        domHasPrevTrack = false
        domHasNextTrack = false
        isHolding2xSpeed = false
        applyMediaStateToUi(fallbackSession, fallbackMediaSession, null)
        syncMediaNotification()
        return true
    }

    fun trimToLimit(memoryUsage: Int, currentActiveId: Long? = activeTabId) {
        val protectedMediaTabIds = getProtectedMediaTabIds(includePausedActiveSession = true)
        val maxSessions = maxSessionsFor(memoryUsage, hasMediaTab = false)
        val nonProtectedCount = sessionPool.keys.count { !protectedMediaTabIds.contains(it) }
        val excess = nonProtectedCount - maxSessions
        if (excess > 0) {
            evictOldestInactiveSessions(excess, currentActiveId, protectedMediaTabIds)
        }
    }

    fun onTrimMemory(level: Int) {
        val includePausedActive = level < ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val protectedMediaTabIds = getProtectedMediaTabIds(includePausedActiveSession = includePausedActive)
        when {
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
                evictOldestInactiveSessions(liveSessionStack.size, activeTabId, protectedMediaTabIds)
            }

            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                val inactiveCount = liveSessionStack.count {
                    it != activeTabId && !protectedMediaTabIds.contains(it)
                }
                if (inactiveCount > 0) {
                    val toEvict = ((inactiveCount + 1) / 2).coerceAtLeast(1)
                    evictOldestInactiveSessions(toEvict, activeTabId, protectedMediaTabIds)
                }
            }

            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                evictOldestInactiveSessions(1, activeTabId, protectedMediaTabIds)
            }
        }
    }

    private fun evictOldestInactiveSessions(
        countToEvict: Int,
        currentActiveId: Long?,
        protectedMediaTabIds: Set<Long>
    ) {
        if (countToEvict <= 0) return
        var evicted = 0
        val candidates = liveSessionStack.toList()
        for (candidateId in candidates) {
            if (evicted >= countToEvict) break
            if (candidateId == currentActiveId || protectedMediaTabIds.contains(candidateId)) continue
            if (evictSession(candidateId)) {
                evicted++
            }
        }
    }

    private fun evictSession(tabId: Long): Boolean {
        liveSessionStack.remove(tabId)
        loadedOrRestoredSessionIds.remove(tabId)
        pendingExitFullscreenTabIds.remove(tabId)
        pendingReclaimedPipTabs.remove(tabId)
        saveTabStateOffMainThread(tabId, clearFromCacheAfterWrite = true)

        val sessionToClose = sessionPool.remove(tabId) ?: return false
        closedSessions.add(sessionToClose)
        sessionToClose.apply {
            cleanupMediaTrackingForSession(this)
            sessionProfileMap.remove(this)
            sessionPageTitleMap.remove(this)
            sessionUrlMap.remove(this)
            if (this == activeMediaGeckoSession || this == activeSilentVideoSession || this == currentFullscreenSession) {
                if (this == activeMediaGeckoSession) {
                    activeGeckoMediaSession = null
                    activeMediaGeckoSession = null
                }
                if (this == activeSilentVideoSession) activeSilentVideoSession = null
                if (this == currentFullscreenSession) currentFullscreenSession = null
                if (!promoteFallbackMediaSessionIfAny(this) &&
                    activeMediaGeckoSession == null &&
                    activeSilentVideoSession == null &&
                    currentFullscreenSession == null
                ) {
                    activeMediaProfileId = null
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                }
            }
            if (isOpen) {
                setActive(false)
                close()
            }
        }
        engineManagedSessionIds.remove(tabId)
        return true
    }

    private var coreExtensionFuture: GeckoResult<WebExtension>? = null

    private var uBlockExtension: WebExtension? = null
    private val cachedExtensions = CopyOnWriteArraySet<WebExtension>()
    var isAdBlockEnabledTarget = true
    private val webNotificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "marcinlowercase.a.WEB_NOTIFICATION_DISMISS") {
                try {
                    val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra("web_notification", WebNotification::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra("web_notification")
                    }
                    // Tells the website JavaScript that the user dismissed/swiped it away
                    notification?.dismiss()
                } catch (e: Exception) {
                    Log.e("GeckoExt", "Failed to dismiss WebNotification", e)
                }
            }
        }
    }
    fun notifyThemeChanged() {
        // this payload fires the custom event in the dom
        val jsPayload = "javascript:void(window.dispatchEvent(new Event('update_theme_from_kotlin')));"

        // broadcast to every open tab
        sessionPool.values.forEach { session ->
            if (session.isOpen) {
                session.load(GeckoSession.Loader().uri(jsPayload))
            }
        }
    }

    fun setPipMode(inPip: Boolean, targetSession: GeckoSession? = null) {
        val jsPayload = "javascript:void(window.dispatchEvent(new CustomEvent('browser_pip_state', { detail: $inPip })));"
        if (targetSession != null) {
            val changed = if (inPip) {
                activePipSessions.add(targetSession)
            } else {
                activePipSessions.remove(targetSession)
            }
            if (!changed) return
            if (targetSession.isOpen) {
                targetSession.load(GeckoSession.Loader().uri(jsPayload))
            }
            return
        }

        val mediaSession = activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession
        if (inPip) {
            if (mediaSession != null && activePipSessions.add(mediaSession) && mediaSession.isOpen) {
                mediaSession.load(GeckoSession.Loader().uri(jsPayload))
            }
        } else {
            val toNotify = activePipSessions.toList()
            activePipSessions.clear()
            toNotify.forEach { session ->
                if (session.isOpen) {
                    session.load(GeckoSession.Loader().uri(jsPayload))
                }
            }
        }
    }

    fun setBackgroundPlaybackEnabled(enabled: Boolean) {
        isBackgroundPlaybackEnabled = enabled
        val jsPayload = "javascript:void(window.dispatchEvent(new CustomEvent('browser_bg_playback_state', { detail: $enabled })));"
        sessionPool.values.forEach { session ->
            if (session.isOpen) {
                session.load(GeckoSession.Loader().uri(jsPayload))
            }
        }
    }

    init {

        ContextCompat.registerReceiver(
            context,
            webNotificationReceiver,
            IntentFilter("marcinlowercase.a.WEB_NOTIFICATION_DISMISS"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setupExtensionPrompts()
        installFaviconFetcher()
        ensureUblockOrigin()

        setupWebNotifications()


        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        cameraManager?.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                isTorchOn = enabled
            }
        }, null)

    }


    // --- 1. FLASHLIGHT CONTROLLER ---
    private var isTorchOn = false

    private fun setFlashlight(enable: Boolean? = null): String {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return "FAIL"
        return try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val characteristics = cameraManager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "NO_FLASH_HARDWARE"

            // If enable is null, toggle state
            val targetState = enable ?: !isTorchOn
            cameraManager.setTorchMode(cameraId, targetState)
            isTorchOn = targetState
            if (isTorchOn) "ON" else "OFF"
        } catch (e: Exception) {
            Log.e("GeckoHardware", "Flashlight toggle failed", e)
            "ERROR"
        }
    }

    private fun getTorchCameraId(cameraManager: CameraManager): String? {
        return cameraManager.cameraIdList.firstOrNull { id ->
            val characteristics = cameraManager.getCameraCharacteristics(id)
            characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }

    private fun getFlashlightMaxStrength(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return 1
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return 1
        return try {
            val cameraId = getTorchCameraId(cameraManager) ?: return 1
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        } catch (_: Exception) {
            1
        }
    }

    private fun setFlashlightStrength(level: Int): String {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return "FAIL"
        return try {
            val cameraId = getTorchCameraId(cameraManager) ?: return "NO_FLASH_HARDWARE"
            if (level <= 0) {
                cameraManager.setTorchMode(cameraId, false)
                isTorchOn = false
                "OFF"
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val characteristics = cameraManager.getCameraCharacteristics(cameraId)
                    val maxLevel = characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                    if (maxLevel > 1) {
                        val clamped = level.coerceIn(1, maxLevel)
                        cameraManager.turnOnTorchWithStrengthLevel(cameraId, clamped)
                        isTorchOn = true
                        "ON"
                    } else {
                        cameraManager.setTorchMode(cameraId, true)
                        isTorchOn = true
                        "ON"
                    }
                } else {
                    cameraManager.setTorchMode(cameraId, true)
                    isTorchOn = true
                    "ON"
                }
            }
        } catch (e: Exception) {
            Log.e("GeckoHardware", "Flashlight strength failed", e)
            "ERROR"
        }
    }

    // --- 2. SCREEN STATE (POWER INTERACTIVE) ---
    private fun isScreenOn(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return powerManager.isInteractive
    }

    // --- 3. NETWORK CONNECTIVITY STATUS ---
    private fun isConnectedToInternet(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false

        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }


    private var toneGenerator: ToneGenerator? = null


    private suspend fun decodeBarcodeFromBase64(base64Data: String): String = suspendCancellableCoroutine { continuation ->
        if (base64Data.isBlank()) {
            if (continuation.isActive) continuation.resume("")
            return@suspendCancellableCoroutine
        }
        try {
            val cleanBase64 = if (base64Data.contains(",")) base64Data.substringAfter(",") else base64Data
            val imageBytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
            if (bitmap == null) {
                if (continuation.isActive) continuation.resume("ERROR_INVALID_IMAGE")
                return@suspendCancellableCoroutine
            }
            val image = InputImage.fromBitmap(bitmap, 0)
            val scanner = BarcodeScanning.getClient()
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val result = barcodes.firstOrNull()?.rawValue ?: ""
                    if (continuation.isActive) continuation.resume(result)
                }
                .addOnFailureListener { e ->
                    Log.e("GeckoScanner", "Barcode decode failed", e)
                    if (continuation.isActive) continuation.resume("ERROR")
                }
        } catch (e: Exception) {
            Log.e("GeckoScanner", "Failed to parse base64 for barcode", e)
            if (continuation.isActive) continuation.resume("ERROR")
        }
    }
    private fun playAudioEffect(type: String) {
        try {
            when (type.lowercase()) {
                // Scanner beep (Standard 100ms high-pitch tone)
                "beep" -> {
                    if (toneGenerator == null) toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                }
                // Success / Acknowledge chime
                "success" -> {
                    if (toneGenerator == null) toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                }
                // Error buzzer
                "error" -> {
                    if (toneGenerator == null) toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
                }
                // System Notification chime
                "notification" -> {
                    val notificationUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    val ringtone = RingtoneManager.getRingtone(context, notificationUri)
                    ringtone?.play()
                }
            }
        } catch (e: Exception) {
            Log.e("GeckoAudio", "Failed to play audio effect", e)
        }
    }

    private fun setupWebNotifications() {
        // Ensure Android Notification Channel Exists
        val channel = NotificationChannel(
            "web_notifications",
            "Web Notifications",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)

        runtime.webNotificationDelegate = object : WebNotificationDelegate {
            @SuppressLint("WrongThread")
            override fun onShowNotification(notification: WebNotification) {
                // Ensure a unique tag/ID for stacking notifications
                val tag = notification.tag.ifEmpty { notification.title } ?: notification.title
                val notifId = tag.hashCode()

                // route web notification click to active non-pip browser instance
                val clickIntent = Intent().apply {
                    setClassName(context, "marcinlowercase.a.LauncherActivity")
                    action = "marcinlowercase.a.WEB_NOTIFICATION_CLICK"
                    putExtra("web_notification", notification)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }

                val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                val pendingClick = PendingIntent.getActivity(context, notifId, clickIntent, pendingFlags)

                // 2. Dismiss Intent (Hits our BroadcastReceiver)
                val deleteIntent = Intent("marcinlowercase.a.WEB_NOTIFICATION_DISMISS").apply {
                    setPackage(context.packageName)
                    putExtra("web_notification", notification)
                }
                val pendingDelete = PendingIntent.getBroadcast(context, notifId, deleteIntent, pendingFlags)


                var siteDomain = "web"
                try {
                    // 'source' is the URL of the page/ServiceWorker that triggered this (e.g., "https://example.com/...")
                    val sourceUrl = notification.source
                    siteDomain = sourceUrl?.toDomain() ?: "web"
                } catch (e: Exception) {
                    Log.e("GeckoExt", "Failed to parse notification source URL", e)
                }

                // 3. Build the Android Notification
                val builder = NotificationCompat.Builder(context, "web_notifications")
                    .setSmallIcon(R.drawable.ic_empty_logo) // Use your icon here
                    .setContentTitle(notification.title)
                    .setContentText(notification.text)
                    .setContentIntent(pendingClick)
                    .setSubText(siteDomain)
                    .setDeleteIntent(pendingDelete)
                    .setAutoCancel(true)

                val manager = NotificationManagerCompat.from(context)
                val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

                // 4. Send the Notification to the OS
                if (hasPermission) {
                    manager.notify(tag, notifId, builder.build())
                    try {
                        notification.show() // VERY IMPORTANT: Tells JS the notification successfully appeared
                    } catch (_: Exception) {}
                } else {
                    try {
                        notification.dismiss() // Tells JS the notification was blocked by OS
                    } catch (_: Exception) {}
                }
            }

            @SuppressLint("WrongThread")
            override fun onCloseNotification(notification: WebNotification) {
                // Fires if the website's JS calls `notification.close()`
                val tag = notification.tag.ifEmpty { notification.title } ?: notification.title
                val manager = NotificationManagerCompat.from(context)
                manager.cancel(tag, tag.hashCode()) // Close the native Android popup

                try {
                    notification.dismiss() // Clean up the GeckoView IPC resource
                } catch (_: Exception) {}
            }
        }
    }
    var onDomainCameraPermissionRequested: ((domain: String, onDecision: (Boolean) -> Unit) -> Unit)? = null

    private suspend fun checkOrRequestCameraPermission(domain: String, siteSettings: Map<String, SiteSettings>): Boolean {
        val existingDecision = siteSettings[domain]?.permissionDecisions?.get(Manifest.permission.CAMERA)
        if (existingDecision != null) {
            return existingDecision
        }

        return suspendCancellableCoroutine { continuation ->
            val requestPrompt = onDomainCameraPermissionRequested
            if (requestPrompt != null) {
                requestPrompt(domain) { isAllowed ->
                    if (continuation.isActive) continuation.resume(isAllowed)
                }
            } else {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }

    /* extracts clean folder slug without schemes or paths */
    private fun extractAppId(url: String?): String {
        if (url.isNullOrBlank()) return "standalone_app"
        val virtual = marcinlowercase.a.core.server.LocalAppServer.toVirtualUrl(url)
        return when {
            virtual.startsWith("local://apps/", ignoreCase = true) -> {
                virtual.removePrefix("local://apps/")
                    .removeSuffix("/index.html")
                    .removeSuffix("/index.htm")
                    .trim('/')
                    .replace("/", "_")
                    .ifBlank { "app" }
            }
            virtual.startsWith("local://draft", ignoreCase = true) -> {
                "draft"
            }
            else -> {
                virtual.toDomain().replace(".", "_").replace("/", "_").replace(":", "_")
            }
        }
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val appManager = AppManager(context)

    /* purges previous test files from the draft folder on drive to prevent storage bloat */
    private suspend fun cleanOldDraftFiles(token: String, currentFilename: String) {
        try {
            val existingFiles = driveFileManager.listFiles(token, "draft")
            for (fileMap in existingFiles) {
                val fileName = fileMap["name"] as? String ?: continue
                if (fileName != currentFilename) {
                    driveFileManager.deleteFile(token, "draft", fileName)
                    Log.i("DriveSync", "purged old draft file from drive: $fileName")
                }
            }
        } catch (e: Exception) {
            Log.e("DriveSync", "failed to clean old draft files", e)
        }
    }

    /* ensures app HTML code and icon are present on drive for pinned apps */
    private suspend fun ensureAppHtmlSyncedToDrive(token: String, appId: String) {
        if (appId == "draft") return

        try {
            val cloudHtml = driveFileManager.readText(token, appId, "index.html")
            if (!cloudHtml.isNullOrBlank() && !cloudHtml.startsWith("ERROR")) {
                return
            }

            val appsDir = File(context.filesDir, "apps")
            val singleFile = File(appsDir, "$appId.html")
            val nestedFile = File(File(appsDir, appId), "index.html")

            val localHtml = when {
                singleFile.exists() -> singleFile.readText(Charsets.UTF_8)
                nestedFile.exists() -> nestedFile.readText(Charsets.UTF_8)
                else -> ""
            }

            if (localHtml.isNotBlank()) {
                driveFileManager.saveText(token, appId, "index.html", localHtml, "text/html")
                Log.i("DriveSync", "auto-synced app html to drive: $appId/index.html")
            }

            val iconFile = File(appsDir, "${appId}_icon.png")
            if (iconFile.exists()) {
                val iconBytes = iconFile.readBytes()
                val iconBase64 = Base64.encodeToString(iconBytes, Base64.NO_WRAP)
                driveFileManager.saveText(token, appId, "icon.png", iconBase64, "image/png")
            }
        } catch (e: Exception) {
            Log.e("DriveSync", "failed to auto-sync app html for $appId", e)
        }
    }

    /* ensures pinned app metadata is attached to the cloud profile payload for device b */
    private suspend fun ensureAppInCloudSyncPayload(token: String, profileId: String, appId: String) {
        try {
            val localApps = appManager.loadApps(profileId)
            val matchingLocalApp = localApps.find { it.url.contains(appId, ignoreCase = true) } ?: return

            val cloudJson = driveSyncManager.downloadFromDrive(token)
            if (!cloudJson.isNullOrBlank()) {
                val cloudPayload = jsonParser.decodeFromString<marcinlowercase.a.core.data_class.SyncPayload>(cloudJson)
                val targetProfile = cloudPayload.profiles.find { it.id == profileId }
                val alreadyInCloud = targetProfile?.pinnedApps?.any { it.url.contains(appId, ignoreCase = true) } == true

                if (!alreadyInCloud && targetProfile != null) {
                    val appDto = marcinlowercase.a.core.data_class.AppSyncDTO(
                        id = matchingLocalApp.id,
                        label = matchingLocalApp.label,
                        url = matchingLocalApp.url,
                        iconUrl = matchingLocalApp.iconUrl
                    )
                    val updatedPinned = targetProfile.pinnedApps + appDto
                    val updatedProfile = targetProfile.copy(pinnedApps = updatedPinned)
                    val updatedProfiles = cloudPayload.profiles.map {
                        if (it.id == profileId) updatedProfile else it
                    }
                    val updatedPayload = cloudPayload.copy(
                        timestamp = System.currentTimeMillis(),
                        profiles = updatedProfiles
                    )
                    val newJson = jsonParser.encodeToString(updatedPayload)
                    driveSyncManager.uploadToDrive(token, newJson)
                    Log.i("DriveSync", "attached $appId to cloud profile payload")
                }
            }
        } catch (e: Exception) {
            Log.e("DriveSync", "failed to update cloud sync payload for $appId", e)
        }
    }

    var onDomainDrivePermissionRequested: ((domain: String, onDecision: (Boolean) -> Unit) -> Unit)? = null

    private suspend fun checkOrRequestDrivePermission(domain: String, siteSettings: Map<String, SiteSettings>): Boolean {
        // 1. Check if the user already made a decision for this domain
        val existingDecision = siteSettings[domain]?.permissionDecisions?.get(
            google_drive_access_permission
        )
        if (existingDecision != null) {
            return existingDecision
        }

        // 2. First time: Pause the web request and ask the user in Compose UI
        return suspendCancellableCoroutine { continuation ->
            val requestPrompt = onDomainDrivePermissionRequested
            if (requestPrompt != null) {
                requestPrompt(domain) { isAllowed ->
                    if (continuation.isActive) continuation.resume(isAllowed)
                }
            } else {
                // Default to deny if no UI prompt is attached
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }

    var onDomainFileStoragePermissionRequested: ((domain: String, onDecision: (Boolean) -> Unit) -> Unit)? = null

    var onDomainLeavePermissionRequested: ((domain: String, targetUrl: String, onDecision: (Boolean) -> Unit) -> Unit)? = null
    private var pendingLeaveCallback: ((Boolean) -> Unit)? = null

    fun cancelPendingLeaveRequest() {
        pendingLeaveCallback?.invoke(false)
        pendingLeaveCallback = null
    }

    private suspend fun checkOrRequestFileStoragePermission(domain: String, siteSettings: Map<String, SiteSettings>): Boolean {
        val existingDecision = siteSettings[domain]?.permissionDecisions?.get(
            marcinlowercase.a.core.constant.local_file_storage_permission
        )
        if (existingDecision != null) {
            return existingDecision
        }

        return suspendCancellableCoroutine { continuation ->
            val requestPrompt = onDomainFileStoragePermissionRequested
            if (requestPrompt != null) {
                requestPrompt(domain) { isAllowed ->
                    if (continuation.isActive) continuation.resume(isAllowed)
                }
            } else {
                if (continuation.isActive) continuation.resume(false)
            }
        }
    }

    private fun ensureUblockOrigin() {
        runtime.webExtensionController.list().accept(
            { extensions ->
                if (extensions != null) {
                    cachedExtensions.addAll(extensions)
                }
                val existing = extensions?.find { it.id == UBLOCK_ID }
                if (existing != null) {
                    configureExtension(existing)
                } else {
                    val latestUblockUrl =
                        "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
                    installRemoteExtension(latestUblockUrl)
                }
            },
            { e -> Log.e("GeckoExt", "Failed to list extensions", e) }
        )
    }

    private fun installRemoteExtension(url: String) {
        runtime.webExtensionController.install(url).accept(
            { extension ->
                if (extension != null) {
                    cachedExtensions.add(extension)
                    configureExtension(extension)
                }
            },
            { e ->
                Log.e("GeckoExt", "Failed to install ublock from web", e)
            }
        )
    }

    fun setAdBlockEnabled(isEnabled: Boolean) {
        isAdBlockEnabledTarget = isEnabled
        uBlockExtension?.let { ext ->
            if (isEnabled) {
                runtime.webExtensionController.enable(ext, WebExtensionController.EnableSource.APP)
            } else {
                runtime.webExtensionController.disable(ext, WebExtensionController.EnableSource.APP)
            }
        }
    }

    fun getEstimatedLivePosition(): Double {
        val base = lastPositionSnapshot.doubleValue
        if (base < 0.0) return 0.0
        if (isActiveMediaSessionPaused || lastPlaybackRate.doubleValue == 0.0) return base
        val elapsedSeconds = ((System.currentTimeMillis() - lastSnapshotTime.longValue).coerceAtLeast(0L)) / 1000.0
        val estimated = base + (elapsedSeconds * lastPlaybackRate.doubleValue)
        return if (lastDuration.doubleValue > 0.0) {
            estimated.coerceIn(0.0, lastDuration.doubleValue)
        } else {
            estimated.coerceAtLeast(0.0)
        }
    }

    fun tickLivePosition() {
        if (lastPositionSnapshot.doubleValue >= 0.0) {
            lastPositionSnapshot.doubleValue = getEstimatedLivePosition()
            lastSnapshotTime.longValue = System.currentTimeMillis()
        }
    }

    private fun installFaviconFetcher() {
        val uri = "resource://android/assets/extensions/core/"

        coreExtensionFuture = runtime.webExtensionController
            .ensureBuiltIn(uri, FAVICON_ID)

//        runtime.webExtensionController
//            .ensureBuiltIn(uri, FAVICON_ID)
        coreExtensionFuture?.accept(
            { ext ->
                if (ext != null) {
                    coreExtension = ext
                    cachedExtensions.add(ext)
                }
            },
            { _ -> }
        )
    }

    fun wipeProfileData(profileId: String) {
        // Tells GeckoView to permanently delete all cookies/data for this specific partition
        runtime.storageController.clearDataForSessionContext(profileId)
    }

    private fun setupExtensionPrompts() {
        runtime.webExtensionController.promptDelegate = object :
            WebExtensionController.PromptDelegate {

            // 1. MATCHING THE NEW SIGNATURE
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {

                //Log.i(
    //                    "GeckoExt", "Auto-confirming install for: ${
    //                        extension.metaData
    //                            .name
    //                    }"
    //                )

                // 2. BUILD THE RESPONSE
                // true = Allow installation
                val response = WebExtension.PermissionPromptResponse(
                    true,
                    true,
                    true
                )

                // 3. RETURN GECKO RESULT
                return GeckoResult.fromValue(response)
            }

            override fun onUpdatePrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<AllowOrDeny> {
                //Log.i("GeckoExt", "Auto-confirming update for: ${extension.metaData.name}")

                // AllowOrDeny.ALLOW = 1, DENY = 0
                // We return the integer value for ALLOW (usually 1) or use AllowOrDeny.ALLOW if available enum
                val result = AllowOrDeny.ALLOW
                return GeckoResult.fromValue(result)  // 1 = Allow
            }
        }

    }

    private fun configureExtension(extension: WebExtension) {

        if (extension.id == UBLOCK_ID) {
            uBlockExtension = extension
            if (isAdBlockEnabledTarget) {
                runtime.webExtensionController.enable(
                    extension,
                    WebExtensionController.EnableSource.APP
                )
            } else {
                runtime.webExtensionController.disable(
                    extension,
                    WebExtensionController.EnableSource.APP
                )
            }
        } else {
            // Default behavior for Favicon or other extensions
            runtime.webExtensionController.enable(
                extension,
                WebExtensionController.EnableSource.APP
            )
        }

    }

    fun optimizeMemoryExcept(activeTabId: Long) {
        val idsToClose = sessionPool.keys.filter { it != activeTabId }

        for (id in idsToClose) {
            liveSessionStack.remove(id)
            loadedOrRestoredSessionIds.remove(id)
            pendingExitFullscreenTabIds.remove(id)
            pendingReclaimedPipTabs.remove(id)
            pipIsolatedTabIds.remove(id)
            val cachedState = stateCache.remove(id)
            if (cachedState != null) {
                tabManager.saveTabStateAsync(id, cachedState.toString())
            }
            val sessionToClose = sessionPool.remove(id)
            if (sessionToClose != null) {
                closedSessions.add(sessionToClose)
            }
            sessionToClose?.apply {
                cleanupMediaTrackingForSession(this)
                sessionProfileMap.remove(this)
                sessionPageTitleMap.remove(this)
                sessionUrlMap.remove(this)
                if (this == activeMediaGeckoSession || this == activeSilentVideoSession || this == currentFullscreenSession) {
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                    if (this == activeMediaGeckoSession) {
                        activeGeckoMediaSession = null
                        activeMediaGeckoSession = null
                    }
                    if (this == activeSilentVideoSession) activeSilentVideoSession = null
                    if (this == currentFullscreenSession) currentFullscreenSession = null
                    if (activeMediaGeckoSession == null && activeSilentVideoSession == null && currentFullscreenSession == null) {
                        activeMediaProfileId = null
                    }
                }
                close()
            }
            engineManagedSessionIds.remove(id)
        }
    }

    fun peekSession(tabId: Long): GeckoSession? = sessionPool[tabId]

    fun getSession(
        tab: Tab,
        isDesktopMode: Boolean = false,
        isEnabledBackgroundPlayback: Boolean = this.isBackgroundPlaybackEnabled
    ): GeckoSession {
        // drop explicitly closed sessions so callers never reuse a dead session
        val existing = sessionPool[tab.id]
        if (existing != null && isSessionDead(existing)) {
            cleanupMediaTrackingForSession(existing)
            sessionProfileMap.remove(existing)
            sessionPageTitleMap.remove(existing)
            sessionUrlMap.remove(existing)
            sessionPool.remove(tab.id)
            loadedOrRestoredSessionIds.remove(tab.id)
        }

        val session = sessionPool.getOrPut(tab.id) {
            createAndConfigureSession(tab, isDesktopMode, isEnabledBackgroundPlayback)
        }
        sessionTabIdMap[session] = tab.id
        touchLiveSession(tab.id)
        killedSessionIds.remove(tab.id)

        return session
    }

    fun pauseSessionIfExists(tabId: Long) {
        val session = sessionPool[tabId]
        session?.setActive(false)
    }

    fun stopAllMediaImmediate() {
        cancelPendingMediaServiceStop()
        try {
            activeGeckoMediaSession?.pause()
            activeGeckoMediaSession?.stop()
        } catch (_: Exception) {
        }
        isActiveMediaSessionPaused = true
        lastPlaybackRate.doubleValue = 0.0
        activePlaybackSpeed = 1.0f
        isHolding2xSpeed = false

        sessionPool.values.toList().forEach { session ->
            closedSessions.add(session)
            try {
                if (session.isOpen) {
                    session.setActive(false)
                    session.close()
                }
            } catch (_: Exception) {
            }
        }
        sessionPool.clear()
        sessionTabIdMap.clear()
        playingMediaSessions.clear()
        mediaGraceDeadlinesMs.clear()
        sessionLatestMediaSession.clear()
        sessionMediaMap.clear()
        sessionDelegateOwnerIds.clear()
        activePipSessions.clear()
        fullscreenSessions.clear()
        pipIsolatedTabIds.clear()
        pendingReclaimedPipTabs.clear()
        pendingExitFullscreenTabIds.clear()
        handledSeekCmdIds.clear()
        pendingRestoreStates.clear()
        sessionsAwaitingRestorePaint.clear()
        liveSessionStack.clear()
        loadedOrRestoredSessionIds.clear()
        sessionProfileMap.clear()
        sessionPageTitleMap.clear()
        sessionUrlMap.clear()
        engineManagedSessionIds.clear()

        activeGeckoMediaSession = null
        activeMediaGeckoSession = null
        activeSilentVideoSession = null
        currentFullscreenSession = null
        activeMediaProfileId = null
        currentArtworkBitmap = null
        lastArtworkImage = null
        lastFallbackArtworkUrl = ""
        isNotificationPlayPauseHidden = false

        context.stopService(Intent(context, MediaPlaybackService::class.java))
    }

    fun closeSession(tab: Tab) {
        liveSessionStack.remove(tab.id)
        loadedOrRestoredSessionIds.remove(tab.id)
        pendingExitFullscreenTabIds.remove(tab.id)
        pendingReclaimedPipTabs.remove(tab.id)
        pipIsolatedTabIds.remove(tab.id)
        val sessionToClose = sessionPool.remove(tab.id)
        if (sessionToClose != null) {
            closedSessions.add(sessionToClose)
        }
        sessionToClose?.apply {
            cleanupMediaTrackingForSession(this)
            sessionProfileMap.remove(this)
            sessionPageTitleMap.remove(this)
            sessionUrlMap.remove(this)
            if (this == activeMediaGeckoSession || this == activeSilentVideoSession || this == currentFullscreenSession) {
                if (this == activeMediaGeckoSession) {
                    activeGeckoMediaSession = null
                    activeMediaGeckoSession = null
                }
                if (this == activeSilentVideoSession) activeSilentVideoSession = null
                if (this == currentFullscreenSession) currentFullscreenSession = null
                if (!promoteFallbackMediaSessionIfAny(this) &&
                    activeMediaGeckoSession == null &&
                    activeSilentVideoSession == null &&
                    currentFullscreenSession == null
                ) {
                    activeMediaProfileId = null
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                }
            }
            close()
        }
        engineManagedSessionIds.remove(tab.id)
    }

    private fun getSessionSettings(tab: Tab, isDesktopMode: Boolean, isEnabledBackgroundPlayback: Boolean): GeckoSessionSettings {
        return GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .userAgentMode(if (isDesktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .viewportMode(if (isDesktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .suspendMediaWhenInactive(!isEnabledBackgroundPlayback)
            .allowJavascript(true)
            .contextId(tab.profileId)
            .build()
    }

    private fun createAndConfigureSession(tab: Tab, isDesktopMode: Boolean, isEnabledBackgroundPlayback: Boolean): GeckoSession {
        val session = GeckoSession(getSessionSettings(tab, isDesktopMode, isEnabledBackgroundPlayback))
        sessionProfileMap[session] = tab.profileId

        // defer restoreState until session is open and delegates are attached
        val cachedState = stateCache[tab.id] ?: pendingPersistStates[tab.id]
        if (cachedState != null) {
            stateCache[tab.id] = cachedState
            pendingRestoreStates[session] = cachedState
            loadedOrRestoredSessionIds.add(tab.id)
        } else {
            val rawState = tab.savedState ?: tabManager.loadTabState(tab.id)
            val stateToRestore = rawState?.let { restoreStateFromString(it) }
            if (stateToRestore != null) {
                stateCache[tab.id] = stateToRestore
                pendingRestoreStates[session] = stateToRestore
                loadedOrRestoredSessionIds.add(tab.id)
            }
        }

        return session
    }

    fun applyPendingRestore(session: GeckoSession): Boolean {
        val pendingState = pendingRestoreStates.remove(session) ?: return false
        if (session.isOpen) {
            sessionsAwaitingRestorePaint.add(session)
            session.restoreState(pendingState)
            return true
        }
        return false
    }

    fun markSessionRestoredPainted(session: GeckoSession?) {
        if (session != null) {
            sessionsAwaitingRestorePaint.remove(session)
        }
    }

    fun isSessionAwaitingRestorePaint(session: GeckoSession?): Boolean {
        return session != null &&
            (pendingRestoreStates.containsKey(session) || sessionsAwaitingRestorePaint.contains(session))
    }

    fun getSessionState(tabId: Long): GeckoSession.SessionState? {
        return stateCache[tabId] ?: pendingPersistStates[tabId]
    }

    fun getSessionStateString(tabId: Long): String? {
        val state = getSessionState(tabId) ?: return null
        return state.toString()
    }

    fun restoreStateFromString(stateString: String): GeckoSession.SessionState? {
        return try {
            GeckoSession.SessionState.fromString(stateString)
        } catch (_: Exception) {
            null
        }
    }

    private fun handleSessionDeath(session: GeckoSession, tabId: Long) {
        closedSessions.add(session)
        engineManagedSessionIds.remove(tabId)
        liveSessionStack.remove(tabId)
        loadedOrRestoredSessionIds.remove(tabId)
        pendingExitFullscreenTabIds.remove(tabId)
        pendingReclaimedPipTabs.remove(tabId)
        saveTabStateOffMainThread(tabId)
        cleanupMediaTrackingForSession(session)
        if (session == activeMediaGeckoSession || session == activeSilentVideoSession || session == currentFullscreenSession) {
            if (session == activeMediaGeckoSession) {
                activeGeckoMediaSession = null
                activeMediaGeckoSession = null
            }
            if (session == activeSilentVideoSession) activeSilentVideoSession = null
            if (session == currentFullscreenSession) currentFullscreenSession = null
            if (!promoteFallbackMediaSessionIfAny(session) &&
                activeMediaGeckoSession == null &&
                activeSilentVideoSession == null &&
                currentFullscreenSession == null
            ) {
                activeMediaProfileId = null
                context.stopService(Intent(context, MediaPlaybackService::class.java))
            }
        }
        sessionPool.remove(tabId)
        sessionProfileMap.remove(session)
        sessionPageTitleMap.remove(session)
        sessionUrlMap.remove(session)
        session.close()
        killedSessionIds.add(tabId)
    }

    fun forceKillSession(tabId: Long) {
        engineManagedSessionIds.remove(tabId)
        liveSessionStack.remove(tabId)
        loadedOrRestoredSessionIds.remove(tabId)
        pendingExitFullscreenTabIds.remove(tabId)
        pendingReclaimedPipTabs.remove(tabId)
        pipIsolatedTabIds.remove(tabId)
        saveTabStateOffMainThread(tabId)
        val session = sessionPool.remove(tabId)
        if (session != null) {
            closedSessions.add(session)
            cleanupMediaTrackingForSession(session)
            sessionProfileMap.remove(session)
            sessionPageTitleMap.remove(session)
            sessionUrlMap.remove(session)
        }

        if (session == activeMediaGeckoSession || session == activeSilentVideoSession || session == currentFullscreenSession) {
            if (session == activeMediaGeckoSession) {
                activeGeckoMediaSession = null
                activeMediaGeckoSession = null
            }
            if (session == activeSilentVideoSession) activeSilentVideoSession = null
            if (session == currentFullscreenSession) currentFullscreenSession = null
            if (!promoteFallbackMediaSessionIfAny(session) &&
                activeMediaGeckoSession == null &&
                activeSilentVideoSession == null &&
                currentFullscreenSession == null
            ) {
                activeMediaProfileId = null
                context.stopService(Intent(context, MediaPlaybackService::class.java))
            }
        }
        if (session?.isOpen == true) {
            session.close()
        }
        killedSessionIds.add(tabId)
    }

    fun startReset() {
        // save where video a was when switching videos
        currentArtworkBitmap = null
        lastArtworkImage = null
        lastFallbackArtworkUrl = ""
        if (!isInit) {
            if (lastDuration.doubleValue != RESET) exitDuration = lastDuration.doubleValue
            if (lastPositionSnapshot.doubleValue != INIT) exitPosition = getEstimatedLivePosition()
            resetStartedAtMs = System.currentTimeMillis()
            lastDuration.doubleValue = RESET
            lastPositionSnapshot.doubleValue = INIT
        } else {
            isInit = false
        }
    }

    private fun dispatchSilentVideoCommand(session: GeckoSession, cmd: String, value: Double) {
        if (!session.isOpen) return
        val cmdId = System.nanoTime()
        val detailJson = JSONObject().apply {
            put("id", cmdId)
            put("cmd", cmd)
            put("value", value)
        }.toString()
        val escaped = JSONObject.quote(detailJson)
        val js = "javascript:void(window.dispatchEvent(new CustomEvent('browser_video_cmd', { detail: $escaped })));"
        session.load(GeckoSession.Loader().uri(js))
    }

    fun sendVideoCommand(command: String, value: Double = 0.0) {
        if (command == "enter_fullscreen") {
            val target = activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession ?: return
            dispatchSilentVideoCommand(target, command, 0.0)
            return
        }

        if (command == "start_2x") {
            tickLivePosition()
            isHolding2xSpeed = true
            lastPlaybackRate.doubleValue = 2.0
            val target = activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession ?: return
            dispatchSilentVideoCommand(target, command, 0.0)
            return
        }

        if (command == "stop_2x") {
            tickLivePosition()
            isHolding2xSpeed = false
            lastPlaybackRate.doubleValue = activePlaybackSpeed.toDouble()
            val target = activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession ?: return
            dispatchSilentVideoCommand(target, command, 0.0)
            return
        }

        if (command == "set_speed") {
            val target = activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession ?: return
            activePlaybackSpeed = value.toFloat()
            lastPlaybackRate.doubleValue = value
            dispatchSilentVideoCommand(target, "set_speed", value)
            syncMediaNotification()
            return
        }

        if (command == "enter_fullscreen_speed") {
            isHolding2xSpeed = false
            activePlaybackSpeed = 1.0f
            lastPlaybackRate.doubleValue = 1.0
            val target = currentFullscreenSession ?: activeMediaGeckoSession ?: activeSilentVideoSession ?: return
            dispatchSilentVideoCommand(target, "enter_fullscreen_speed", 0.0)
            syncMediaNotification()
            return
        }

        if (command == "exit_fullscreen_speed") {
            isHolding2xSpeed = false
            val target = lastFullscreenSession ?: activeMediaGeckoSession ?: activeSilentVideoSession ?: return
            dispatchSilentVideoCommand(target, "exit_fullscreen_speed", 0.0)
            return
        }

        val controller = activeGeckoMediaSession
        if (controller == null) {
            val targetSession = currentFullscreenSession ?: activeSilentVideoSession ?: return
            when (command) {
                "play" -> {
                    if (isBackgroundPlaybackEnabled && targetSession.isOpen) {
                        targetSession.setActive(true)
                    }
                    dispatchSilentVideoCommand(targetSession, "play", 0.0)
                }
                "pause" -> dispatchSilentVideoCommand(targetSession, "pause", 0.0)
                "next_5" -> dispatchSilentVideoCommand(targetSession, "seek_delta", mediaSeekStepSeconds)
                "prev_5" -> dispatchSilentVideoCommand(targetSession, "seek_delta", -mediaSeekStepSeconds)
                "seek_relative" -> dispatchSilentVideoCommand(targetSession, "seek_delta", value)
                "seek_to" -> dispatchSilentVideoCommand(targetSession, "seek_to", value)
            }
            return
        }

        val currentLivePos = getEstimatedLivePosition()
        val totalDuration = lastDuration.doubleValue
        val domSession = activeMediaGeckoSession ?: currentFullscreenSession

        when (command) {
            "play" -> {
                if (isBackgroundPlaybackEnabled) {
                    (activeMediaGeckoSession ?: currentFullscreenSession ?: activeSilentVideoSession)
                        ?.takeIf { it.isOpen }
                        ?.setActive(true)
                }
                controller.play()
            }
            "pause" -> controller.pause()
            "next_track" -> {
                if ((activeMediaFeatures and MediaSession.Feature.NEXT_TRACK) != 0L) {
                    controller.nextTrack()
                } else if (domSession != null && domSession.isOpen) {
                    dispatchSilentVideoCommand(domSession, "next_track_fallback", 0.0)
                } else {
                    controller.nextTrack()
                }
            }
            "prev_track" -> {
                if ((activeMediaFeatures and MediaSession.Feature.PREVIOUS_TRACK) != 0L) {
                    controller.previousTrack()
                } else if (domSession != null && domSession.isOpen) {
                    dispatchSilentVideoCommand(domSession, "prev_track_fallback", 0.0)
                } else {
                    controller.previousTrack()
                }
            }
            "next_5" -> {
                if (domSession != null && domSession.isOpen) {
                    dispatchSilentVideoCommand(domSession, "seek_delta_native_fallback", mediaSeekStepSeconds)
                } else {
                    val target = if (totalDuration > 0.0) {
                        (currentLivePos + mediaSeekStepSeconds).coerceAtMost(totalDuration)
                    } else {
                        (currentLivePos + mediaSeekStepSeconds).coerceAtLeast(0.0)
                    }
                    controller.seekTo(target, false)
                    updateLocalSnapshotOptimistically(target)
                    syncMediaNotification()
                }
            }

            "prev_5" -> {
                if (domSession != null && domSession.isOpen) {
                    dispatchSilentVideoCommand(domSession, "seek_delta_native_fallback", -mediaSeekStepSeconds)
                } else {
                    val target = (currentLivePos - mediaSeekStepSeconds).coerceAtLeast(0.0)
                    controller.seekTo(target, false)
                    updateLocalSnapshotOptimistically(target)
                    syncMediaNotification()
                }
            }

            "seek_relative" -> {
                if (domSession != null && domSession.isOpen) {
                    dispatchSilentVideoCommand(domSession, "seek_delta_native_fallback", value)
                } else {
                    val target = (currentLivePos + value).coerceAtLeast(0.0)
                    controller.seekTo(target, true)
                    updateLocalSnapshotOptimistically(target)
                    syncMediaNotification()
                }
            }

            "seek_to" -> {
                val target = if (totalDuration > 0.0) {
                    value.coerceIn(0.0, totalDuration)
                } else {
                    value.coerceAtLeast(0.0)
                }
                controller.seekTo(target, false)
                updateLocalSnapshotOptimistically(target)
                syncMediaNotification()
            }
        }
    }

    private fun updateLocalSnapshotOptimistically(newTime: Double) {
        lastPositionSnapshot.doubleValue = newTime
        lastSnapshotTime.longValue = System.currentTimeMillis()
    }

    private var pendingServiceStopJob: kotlinx.coroutines.Job? = null

    private fun scheduleMediaServiceStop() {
        pendingServiceStopJob?.cancel()
        pendingServiceStopJob = MainScope().launch {
            while (true) {
                val now = System.currentTimeMillis()
                val maxGraceDeadline = mediaGraceDeadlinesMs.values.maxOrNull() ?: 0L
                val remainingGraceMs = (maxGraceDeadline - now).coerceAtLeast(0L)
                val waitMs = maxOf(15_000L, remainingGraceMs)
                kotlinx.coroutines.delay(waitMs.milliseconds)

                val nowAfter = System.currentTimeMillis()
                mediaGraceDeadlinesMs.entries.removeAll { it.value <= nowAfter }
                val hasActiveSession = activeGeckoMediaSession != null ||
                    activeSilentVideoSession != null ||
                    currentFullscreenSession != null ||
                    playingMediaSessions.isNotEmpty()
                if (!hasActiveSession && mediaGraceDeadlinesMs.isEmpty()) {
                    currentArtworkBitmap = null
                    lastArtworkImage = null
                    lastFallbackArtworkUrl = ""
                    isNotificationPlayPauseHidden = false
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                    break
                } else if (hasActiveSession) {
                    break
                }
            }
        }
    }

    private fun syncMediaNotificationForGrace() {
        notifyMediaPlaybackStateChanged()
        if (mediaGraceDeadlinesMs.isEmpty()) return
        val intent = Intent(context, MediaPlaybackService::class.java).apply {
            putExtra("TITLE", lastTitle.value.ifBlank { "Browser Video" })
            putExtra("ARTIST", lastArtist.value)
            putExtra("IS_PAUSED", true)
            putExtra("HIDE_PLAY_PAUSE", isNotificationPlayPauseHidden)
            putExtra("POSITION_MS", 0L)
            putExtra("DURATION_MS", -1L)
            putExtra("SPEED", 0f)
            putExtra("SEEK_STEP_SEC", mediaSeekStepSeconds.toInt())
            putExtra("CAN_PREV", false)
            putExtra("CAN_NEXT", false)
        }
        try {
            context.startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    private fun loadFallbackArtworkFromUrl(url: String, forSession: GeckoSession) {
        if (url.isBlank() || url == lastFallbackArtworkUrl || currentArtworkBitmap != null) return
        lastFallbackArtworkUrl = url
        MainScope().launch(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(512)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request)
                val bitmap = (result as? SuccessResult)?.drawable.let { it as? BitmapDrawable }?.bitmap
                if (bitmap != null) {
                    withContext(Dispatchers.Main) {
                        activeGeckoMediaSession?.let { activeMs ->
                            if (activeMediaGeckoSession == forSession) {
                                sessionMediaMap[activeMs]?.artworkBitmap = bitmap
                            }
                        }
                        val isSameActiveSession = activeMediaGeckoSession == forSession ||
                            activeSilentVideoSession == forSession ||
                            currentFullscreenSession == forSession
                        if (isSameActiveSession && currentArtworkBitmap == null) {
                            currentArtworkBitmap = bitmap
                            syncMediaNotification()
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun cancelPendingMediaServiceStop() {
        pendingServiceStopJob?.cancel()
        pendingServiceStopJob = null
    }

    private fun applyMediaStateToUi(session: GeckoSession, mediaSession: MediaSession, fallbackTab: Tab?) {
        val state = sessionMediaMap.getOrPut(mediaSession) { SessionMediaState() }
        val pageUrl = sessionUrlMap[session] ?: fallbackTab?.currentURL ?: ""
        val domain = pageUrl.toDomain()
        val pageTitle = sessionPageTitleMap[session] ?: fallbackTab?.currentTitle ?: ""

        lastTitle.value = state.title.ifBlank { pageTitle.ifBlank { domain } }
        lastArtist.value = state.artist.ifBlank { domain }
        currentArtworkBitmap = state.artworkBitmap
        lastArtworkImage = state.artworkImage
        lastFallbackArtworkUrl = state.fallbackArtworkUrl
        activeMediaFeatures = state.features
        lastDuration.doubleValue = state.duration
        lastPositionSnapshot.doubleValue = if (state.position >= 0.0) state.position else INIT
        if (state.snapshotTimeMs > 0L) {
            lastSnapshotTime.longValue = state.snapshotTimeMs
        }
    }

    fun getActiveMediaTabId(): Long? {
        val targetSession = activeMediaGeckoSession
            ?: currentFullscreenSession
            ?: activeSilentVideoSession
            ?: playingMediaSessions.lastOrNull()
            ?: return null
        return sessionTabIdMap[targetSession]
            ?: sessionPool.entries.firstOrNull { it.value == targetSession }?.key
    }

    fun isTabMediaPaused(tabId: Long?): Boolean {
        val session = tabId?.let { sessionPool[it] } ?: return isActiveMediaSessionPaused
        if (session == activeMediaGeckoSession) {
            return isActiveMediaSessionPaused
        }
        if (activeMediaGeckoSession == null && session == activeSilentVideoSession) {
            return isActiveMediaSessionPaused
        }
        return !playingMediaSessions.contains(session)
    }

    fun sendVideoCommandForTab(tabId: Long?, command: String, value: Double = 0.0) {
        if (tabId == null) {
            sendVideoCommand(command, value)
            return
        }
        val targetSession = sessionPool[tabId] ?: return
        val isActiveNotificationTarget =
            targetSession == activeMediaGeckoSession ||
                (activeMediaGeckoSession == null &&
                    (targetSession == activeSilentVideoSession || targetSession == currentFullscreenSession))
        if (isActiveNotificationTarget) {
            sendVideoCommand(command, value)
            return
        }

        val controller = sessionLatestMediaSession[targetSession]
        when (command) {
            "play" -> {
                if (isBackgroundPlaybackEnabled && targetSession.isOpen) {
                    targetSession.setActive(true)
                }
                if (controller != null) controller.play()
                else dispatchSilentVideoCommand(targetSession, "play", 0.0)
            }
            "pause" -> {
                if (controller != null) controller.pause()
                else dispatchSilentVideoCommand(targetSession, "pause", 0.0)
            }
            "next_track" -> {
                val features = controller?.let { sessionMediaMap[it]?.features } ?: 0L
                if (controller != null && (features and MediaSession.Feature.NEXT_TRACK) != 0L) {
                    controller.nextTrack()
                } else if (targetSession.isOpen) {
                    dispatchSilentVideoCommand(targetSession, "next_track_fallback", 0.0)
                } else {
                    controller?.nextTrack()
                }
            }
            "prev_track" -> {
                val features = controller?.let { sessionMediaMap[it]?.features } ?: 0L
                if (controller != null && (features and MediaSession.Feature.PREVIOUS_TRACK) != 0L) {
                    controller.previousTrack()
                } else if (targetSession.isOpen) {
                    dispatchSilentVideoCommand(targetSession, "prev_track_fallback", 0.0)
                } else {
                    controller?.previousTrack()
                }
            }
            "next_5" -> dispatchSilentVideoCommand(targetSession, "seek_delta_native_fallback", mediaSeekStepSeconds)
            "prev_5" -> dispatchSilentVideoCommand(targetSession, "seek_delta_native_fallback", -mediaSeekStepSeconds)
            "seek_relative" -> dispatchSilentVideoCommand(targetSession, "seek_delta_native_fallback", value)
            else -> dispatchSilentVideoCommand(targetSession, command, value)
        }
    }

    fun setNotificationPlayPauseHidden(hidden: Boolean, forSession: GeckoSession? = null) {
        if (forSession != null) {
            val isTargetActive = if (activeMediaGeckoSession != null) {
                activeMediaGeckoSession == forSession
            } else {
                activeSilentVideoSession == forSession || currentFullscreenSession == forSession
            }
            if (!isTargetActive) return
        }
        if (isNotificationPlayPauseHidden == hidden) return
        isNotificationPlayPauseHidden = hidden
        if (hidden) {
            tickLivePosition()
            isActiveMediaSessionPaused = true
            lastPlaybackRate.doubleValue = 0.0
        }
        if (activeGeckoMediaSession != null || currentFullscreenSession != null || activeSilentVideoSession != null) {
            syncMediaNotification()
        } else if (mediaGraceDeadlinesMs.isNotEmpty()) {
            syncMediaNotificationForGrace()
        }
    }

    fun syncMediaNotification() {
        notifyMediaPlaybackStateChanged()
        if (activeGeckoMediaSession == null && currentFullscreenSession == null && activeSilentVideoSession == null) return
        cancelPendingMediaServiceStop()
        val title = lastTitle.value.ifBlank { "Browser Video" }
        val artist = lastArtist.value
        val canPrev = activeGeckoMediaSession != null &&
            ((activeMediaFeatures and MediaSession.Feature.PREVIOUS_TRACK) != 0L || domHasPrevTrack)
        val canNext = activeGeckoMediaSession != null &&
            ((activeMediaFeatures and MediaSession.Feature.NEXT_TRACK) != 0L || domHasNextTrack)

        val posMs = (lastPositionSnapshot.doubleValue.coerceAtLeast(0.0) * 1000.0).toLong()
        val durMs = if (lastDuration.doubleValue > 0.0) (lastDuration.doubleValue * 1000.0).toLong() else -1L
        val intent = Intent(context, MediaPlaybackService::class.java).apply {
            putExtra("TITLE", title)
            putExtra("ARTIST", artist)
            putExtra("IS_PAUSED", isActiveMediaSessionPaused)
            putExtra("HIDE_PLAY_PAUSE", isNotificationPlayPauseHidden)
            putExtra("POSITION_MS", posMs)
            putExtra("DURATION_MS", durMs)
            putExtra("SPEED", lastPlaybackRate.doubleValue.toFloat())
            putExtra("SEEK_STEP_SEC", mediaSeekStepSeconds.toInt())
            putExtra("CAN_PREV", canPrev)
            putExtra("CAN_NEXT", canNext)
        }
        try {
            context.startForegroundService(intent)
        } catch (_: Exception) {
        }
    }

    private fun isExternalScheme(uri: String): Boolean {
        if (uri.isBlank()) return false

        val lowerUri = uri.lowercase()
        // These are standard web schemes. Everything else should likely be handled by an external app.
        return !(lowerUri.startsWith("http://") ||
                lowerUri.startsWith("https://") ||
                lowerUri.startsWith("file://") ||
                lowerUri.startsWith("content://") ||
                lowerUri.startsWith("about:") ||
                lowerUri.startsWith("resource://") ||
                lowerUri.startsWith("javascript:") ||
                lowerUri.startsWith("blob:") ||
                lowerUri.startsWith("data:") ||
                lowerUri.startsWith("moz-extension://") || // <-- THE FIX: Allow uBlock Origin's block pages!
                lowerUri.startsWith("chrome-extension://") ||
                lowerUri.startsWith("extension://")) // <-- THE FIX: Allow uBlock Origin's block pages!
    }

    fun isEngineManaged(tabId: Long): Boolean {
        return engineManagedSessionIds.contains(tabId)
    }


    private fun triggerHaptic(type: String) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vibrator.hasVibrator()) return

        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // --- MODERN ANDROID 11+ COMPOSITIONS (Pixel 8a) ---
            when (type.lowercase()) {
                // Micro interactions
                "tick" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.4f)
                    .compose()

                "click" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f)
                    .compose()

                "heavy" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                    .compose()

                "double_click" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.6f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 60)
                    .compose()

                // --- DUOLINGO-STYLE EXPRESSIVE PATTERNS ---

                // Correct / Complete (Ascending 3-beat fanfare: tick -> click -> punch)
                "success" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.5f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 70)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 90)
                    .compose()

                // Mistake / Reject (Two heavy, dull thuds in quick succession)
                "error" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.7f, 80)
                    .compose()

                // Long Swell / Anticipation (Rising tension before an event)
                "rise" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, 1.0f)
                    .compose()

                // Level Up / Streak / Celebration (Long multi-beat fanfare: rise -> spin -> explosion)
                "celebration" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.6f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 0.8f, 40)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 80)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 120)
                    .compose()

                // Warning / Ripple (Two soft swells)
                "warning" -> VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.5f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.8f, 100)
                    .compose()

                else -> VibrationEffect.createOneShot(20L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
        } else {
            // --- CLEAN ANDROID 10 (API 29) WAVEFORM FALLBACKS ---
            when (type.lowercase()) {
                "tick" -> VibrationEffect.createOneShot(8L, 60)
                "click" -> VibrationEffect.createOneShot(20L, 160)
                "heavy" -> VibrationEffect.createOneShot(45L, 255)
                "double_click" -> VibrationEffect.createWaveform(longArrayOf(0, 15, 60, 20), intArrayOf(0, 160, 0, 255), -1)
                "success" -> VibrationEffect.createWaveform(longArrayOf(0, 15, 70, 25, 90, 45), intArrayOf(0, 100, 0, 180, 0, 255), -1)
                "error" -> VibrationEffect.createWaveform(longArrayOf(0, 40, 80, 40), intArrayOf(0, 255, 0, 200), -1)
                "celebration" -> VibrationEffect.createWaveform(longArrayOf(0, 60, 40, 60, 80, 40, 120, 25), intArrayOf(0, 120, 0, 180, 0, 255, 0, 200), -1)
                "rise" -> VibrationEffect.createWaveform(longArrayOf(0, 20, 20, 40, 20, 80, 20, 120), intArrayOf(0, 50, 0, 100, 0, 180, 0, 255), -1)
                "warning" -> VibrationEffect.createWaveform(longArrayOf(0, 30, 100, 30), intArrayOf(0, 150, 0, 220), -1)
                else -> VibrationEffect.createOneShot(20L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
        }

        vibrator.vibrate(effect)
    }
    fun clearDelegatesForOwner(owner: Any) {
        val ownerId = System.identityHashCode(owner)
        val targets = sessionPool.entries.filter { (_, session) ->
            sessionDelegateOwnerIds[session] == ownerId
        }
        if (targets.isEmpty()) return

        targets.forEach { (tabId, session) ->
            sessionDelegateOwnerIds.remove(session)
            session.navigationDelegate = null
            session.progressDelegate = null
            session.historyDelegate = null
            session.compositorScrollDelegate = null
            session.permissionDelegate = null
            session.promptDelegate = null
            if (!isSessionProtectedMedia(session)) {
                session.mediaSessionDelegate = null
            }
            session.contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onCrash(s: GeckoSession) {
                    handleSessionDeath(s, tabId)
                }

                override fun onKill(s: GeckoSession) {
                    handleSessionDeath(s, tabId)
                }
            }
            coreExtension?.let { ext ->
                session.webExtensionController.setMessageDelegate(ext, null, "browser")
            }
        }

        runtime.webExtensionController.list().accept(
            { extensions ->
                extensions?.forEach { ext ->
                    targets.forEach { (_, session) ->
                        if (sessionDelegateOwnerIds[session] == null && !isSessionDead(session) && session.isOpen) {
                            session.webExtensionController.setTabDelegate(ext, null)
                        }
                    }
                }
            },
            { }
        )
    }

    fun setupDelegates(
        session: GeckoSession,
        tab: MutableState<Tab>,
        isStandaloneMode: Boolean,
        siteSettings: Map<String, SiteSettings>,
        browserSettings: androidx.compose.runtime.State<BrowserSettings>,
        activeOnHighlight: androidx.compose.runtime.State<Int>,
        activeOffHighlight: androidx.compose.runtime.State<Int>,
        onFaviconChanged: (Long, String) -> Unit,
        onTitleChangeFun: (Long, GeckoSession, String) -> Unit,
        onNewSessionFunWithId: (id: Long, uri: String) -> Unit,
        onProgressChange: (Long, Int) -> Unit,
        onLocationChangeFun: (eventTabId: Long, session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, userGesture: Boolean) -> Unit,
        onFullScreenFun: (Boolean) -> Unit,
        onChoicePromptFun: (JsChoiceState) -> Unit,
        onHistoryStateChangeFun: (
            eventTabId: Long,
            session: GeckoSession,
            realtimeHistory: GeckoSession.HistoryDelegate.HistoryList
        ) -> Unit,
        onSessionStateChangeFun: (
            eventTabId: Long,
            session: GeckoSession,
            state: GeckoSession.SessionState
        ) -> Unit,
        onCanGoBackFun: (eventTabId: Long, session: GeckoSession, canGoBack: Boolean) -> Unit,
        onCanGoForwardFun: (eventTabId: Long, session: GeckoSession, canGoForward: Boolean) -> Unit,
        setPermissionDelegate: (request: CustomPermissionRequest) -> Unit,

        onPageStartFun: (eventTabId: Long, session: GeckoSession, url: String) -> Unit,
        onPageStopFun: (eventTabId: Long, session: GeckoSession, success: Boolean) -> Unit,
        onContextMenuFun: (data: ContextMenuData) -> Unit,
        onDownloadRequested: (url: String, userAgent: String, contentDisposition: String?, mimeType: String?, stream: java.io.InputStream?) -> Unit,
        onJsAlert: (Long, String) -> Unit,
        onJsConfirm: (Long, String, (Boolean) -> Unit) -> Unit,
        onJsPrompt: (Long, String, String, (String?) -> Unit) -> Unit,
        onLoadErrorFun: (eventTabId: Long, session: GeckoSession, uri: String?, error: WebRequestError) -> Unit,
        onSessionCrash: (Long) -> Unit,

        onFilePromptFun: (prompt: GeckoSession.PromptDelegate.FilePrompt, result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>) -> Unit,
        onColorPromptFun: (JsColorState) -> Unit,
        onDateTimePromptFun: (JsDateTimeState) -> Unit,
        onCloseTabFun: (Long) -> Unit,
        onExternalAppRequest: (Long, String) -> Unit,
        onContentPaintedFun: (Long) -> Unit = {},
        onScrollChangedFun: (Long) -> Unit = {},
        onVisualChangeFun: (tabId: Long, topBgHex: String?, bottomBgHex: String?) -> Unit = { _, _, _ -> },
        onVideoAspectRatioFun: (width: Int, height: Int) -> Unit = { _, _ -> },
        onShortcutCheckFun: (tabId: Long, shortcutName: String, handled: Boolean) -> Unit = { _, _, _ -> },
        delegateOwner: Any? = null
    ) {
        val eventTabId = tab.value.id
        val ownerId = delegateOwner?.let { System.identityHashCode(it) }
        if (ownerId != null) {
            sessionDelegateOwnerIds[session] = ownerId
        } else {
            sessionDelegateOwnerIds.remove(session)
        }

//

        // message delegate to get favicon message from the web

        val messageDelegate = object : WebExtension.MessageDelegate {
            override fun onMessage(
                nativeApp: String,
                message: Any,
                sender: WebExtension.MessageSender
            ): GeckoResult<Any> {

                Log.d("OutSyncNative", "Message received from JS! Payload: $message")

                if (nativeApp == "browser") {
                    try {
                        val type = when (message) {
                            is JSONObject -> message.optString("type")
                            is Map<*, *> -> message["type"] as? String
                            else -> null
                        }

                        when (type) {
                            "favicon" -> {
                                val iconUrl = when (message) {
                                    is JSONObject -> message.optString("url")
                                    is Map<*, *> -> message["url"] as? String
                                    else -> ""
                                }
                                if (!iconUrl.isNullOrEmpty()) {
                                    onFaviconChanged(eventTabId, iconUrl)
                                }
                                // bypass bug: return a simple primitive string
                                return GeckoResult.fromValue("OK")
                            }
                            "visualChange" -> {
                                val topBg = when (message) {
                                    is JSONObject -> message.optString("topBg").takeIf { it.isNotBlank() && it != "null" }
                                    is Map<*, *> -> message["topBg"] as? String
                                    else -> null
                                }
                                val bottomBg = when (message) {
                                    is JSONObject -> message.optString("bottomBg").takeIf { it.isNotBlank() && it != "null" }
                                    is Map<*, *> -> message["bottomBg"] as? String
                                    else -> null
                                }
                                onVisualChangeFun(eventTabId, topBg, bottomBg)
                                return GeckoResult.fromValue("OK")
                            }
                            "videoAspectRatio" -> {
                                val w = when (message) {
                                    is JSONObject -> message.optInt("width", 0)
                                    is Map<*, *> -> (message["width"] as? Number)?.toInt() ?: 0
                                    else -> 0
                                }
                                val h = when (message) {
                                    is JSONObject -> message.optInt("height", 0)
                                    is Map<*, *> -> (message["height"] as? Number)?.toInt() ?: 0
                                    else -> 0
                                }
                                if (w > 0 && h > 0) {
                                    onVideoAspectRatioFun(w, h)
                                }
                                return GeckoResult.fromValue("OK")
                            }
                            "shortcutCheck" -> {
                                val shortcutName = when (message) {
                                    is JSONObject -> message.optString("shortcut", "")
                                    is Map<*, *> -> message["shortcut"] as? String ?: ""
                                    else -> ""
                                }
                                val handled = when (message) {
                                    is JSONObject -> message.optBoolean("handled", false)
                                    is Map<*, *> -> (message["handled"] as? Boolean) ?: false
                                    else -> false
                                }
                                if (shortcutName.isNotBlank()) {
                                    onShortcutCheckFun(eventTabId, shortcutName, handled)
                                }
                                return GeckoResult.fromValue("OK")
                            }
                            "silentVideoState" -> {
                                val ev = when (message) {
                                    is JSONObject -> message.optString("event", "")
                                    is Map<*, *> -> message["event"] as? String ?: ""
                                    else -> ""
                                }
                                val paused = when (message) {
                                    is JSONObject -> message.optBoolean("paused", false)
                                    is Map<*, *> -> (message["paused"] as? Boolean) ?: false
                                    else -> false
                                }
                                if (activeGeckoMediaSession == null) {
                                    if (fullscreenSessions.contains(session) || ev == "play" || activeSilentVideoSession == session) {
                                        activeSilentVideoSession = session
                                        activeMediaProfileId = sessionProfileMap[session] ?: session.settings.contextId ?: tab.value.profileId
                                        val pos = when (message) {
                                            is JSONObject -> message.optDouble("position", 0.0)
                                            is Map<*, *> -> (message["position"] as? Number)?.toDouble() ?: 0.0
                                            else -> 0.0
                                        }
                                        val dur = when (message) {
                                            is JSONObject -> message.optDouble("duration", -1.0)
                                            is Map<*, *> -> (message["duration"] as? Number)?.toDouble() ?: -1.0
                                            else -> -1.0
                                        }
                                        val rate = when (message) {
                                            is JSONObject -> message.optDouble("playbackRate", 1.0)
                                            is Map<*, *> -> (message["playbackRate"] as? Number)?.toDouble() ?: 1.0
                                            else -> 1.0
                                        }
                                        val title = when (message) {
                                            is JSONObject -> message.optString("title", "")
                                            is Map<*, *> -> message["title"] as? String ?: ""
                                            else -> ""
                                        }
                                        val artworkUrl = when (message) {
                                            is JSONObject -> message.optString("artworkUrl", "")
                                            is Map<*, *> -> message["artworkUrl"] as? String ?: ""
                                            else -> ""
                                        }
                                        if (!paused) {
                                            markSessionPlaying(session)
                                        } else {
                                            markSessionPausedOrStopped(session, keepTransitionGrace = true)
                                        }
                                        isActiveMediaSessionPaused = paused
                                        lastPositionSnapshot.doubleValue = pos.coerceAtLeast(0.0)
                                        lastSnapshotTime.longValue = System.currentTimeMillis()
                                        lastPlaybackRate.doubleValue = if (paused) 0.0 else rate
                                        if (!isHolding2xSpeed && !paused && rate > 0.0) {
                                            activePlaybackSpeed = rate.toFloat()
                                        }
                                        if (!dur.isNaN() && dur > 0.0) {
                                            lastDuration.doubleValue = dur
                                        }
                                        val domain = tab.value.currentURL.toDomain()
                                        lastTitle.value = title.ifBlank { tab.value.currentTitle.ifBlank { domain } }
                                        lastArtist.value = domain
                                        if (artworkUrl.isNotBlank() && currentArtworkBitmap == null) {
                                            loadFallbackArtworkFromUrl(artworkUrl, session)
                                        }
                                        syncMediaNotification()
                                    }
                                } else if (session != activeMediaGeckoSession && (fullscreenSessions.contains(session) || ev == "play" || ev == "pause" || ev == "ended")) {
                                    if (!paused) {
                                        markSessionPlaying(session)
                                    } else {
                                        markSessionPausedOrStopped(session, keepTransitionGrace = true)
                                    }
                                    notifyMediaPlaybackStateChanged()
                                }
                                return GeckoResult.fromValue("OK")
                            }
                            "mediaSeekResult" -> {
                                val cmdId = when (message) {
                                    is JSONObject -> message.optLong("id", 0L)
                                    is Map<*, *> -> (message["id"] as? Number)?.toLong() ?: 0L
                                    else -> 0L
                                }
                                val found = when (message) {
                                    is JSONObject -> message.optBoolean("found", false)
                                    is Map<*, *> -> (message["found"] as? Boolean) ?: false
                                    else -> false
                                }
                                val isActiveGlobal = session == activeMediaGeckoSession ||
                                    (activeMediaGeckoSession == null && session == activeSilentVideoSession)
                                if (found) {
                                    if (cmdId != 0L) {
                                        if (handledSeekCmdIds.size > 32) handledSeekCmdIds.clear()
                                        handledSeekCmdIds.add(cmdId)
                                    }
                                    if (isActiveGlobal) {
                                        val pos = when (message) {
                                            is JSONObject -> message.optDouble("position", 0.0)
                                            is Map<*, *> -> (message["position"] as? Number)?.toDouble() ?: 0.0
                                            else -> 0.0
                                        }
                                        val dur = when (message) {
                                            is JSONObject -> message.optDouble("duration", -1.0)
                                            is Map<*, *> -> (message["duration"] as? Number)?.toDouble() ?: -1.0
                                            else -> -1.0
                                        }
                                        if (!dur.isNaN() && dur > 0.0) {
                                            lastDuration.doubleValue = dur
                                        }
                                        updateLocalSnapshotOptimistically(pos.coerceAtLeast(0.0))
                                        syncMediaNotification()
                                    }
                                } else if (cmdId == 0L || !handledSeekCmdIds.contains(cmdId)) {
                                    val delta = when (message) {
                                        is JSONObject -> message.optDouble("delta", 0.0)
                                        is Map<*, *> -> (message["delta"] as? Number)?.toDouble() ?: 0.0
                                        else -> 0.0
                                    }
                                    val controller = sessionLatestMediaSession[session]
                                        ?: if (isActiveGlobal) activeGeckoMediaSession else null
                                    if (controller != null && delta != 0.0) {
                                        val mediaState = sessionMediaMap[controller]
                                        val currentPos = if (isActiveGlobal) {
                                            getEstimatedLivePosition()
                                        } else {
                                            (mediaState?.position ?: 0.0).coerceAtLeast(0.0)
                                        }
                                        val totalDuration = if (isActiveGlobal) {
                                            lastDuration.doubleValue
                                        } else {
                                            mediaState?.duration ?: -1.0
                                        }
                                        val target = if (delta > 0.0 && totalDuration > 0.0) {
                                            (currentPos + delta).coerceAtMost(totalDuration)
                                        } else {
                                            (currentPos + delta).coerceAtLeast(0.0)
                                        }
                                        controller.seekTo(target, false)
                                        if (mediaState != null) {
                                            mediaState.position = target
                                            mediaState.snapshotTimeMs = System.currentTimeMillis()
                                        }
                                        if (isActiveGlobal) {
                                            updateLocalSnapshotOptimistically(target)
                                            syncMediaNotification()
                                        }
                                    }
                                }
                                return GeckoResult.fromValue("OK")
                            }
                            "trackCaps" -> {
                                val prev = when (message) {
                                    is JSONObject -> message.optBoolean("canPrev", false)
                                    is Map<*, *> -> (message["canPrev"] as? Boolean) ?: false
                                    else -> false
                                }
                                val next = when (message) {
                                    is JSONObject -> message.optBoolean("canNext", false)
                                    is Map<*, *> -> (message["canNext"] as? Boolean) ?: false
                                    else -> false
                                }
                                val artworkUrl = when (message) {
                                    is JSONObject -> message.optString("artworkUrl", "")
                                    is Map<*, *> -> message["artworkUrl"] as? String ?: ""
                                    else -> ""
                                }
                                if (artworkUrl.isNotBlank() && currentArtworkBitmap == null) {
                                    loadFallbackArtworkFromUrl(artworkUrl, session)
                                }
                                if (domHasPrevTrack != prev || domHasNextTrack != next) {
                                    domHasPrevTrack = prev
                                    domHasNextTrack = next
                                    syncMediaNotification()
                                }
                                return GeckoResult.fromValue("OK")
                            }
                            "getSettings" -> {
                                // BYPASS THE STALE CONTEXT:
                                // Get the absolute LIVE screen dimensions from the Android System
                                val displayMetrics =
                                    android.content.res.Resources.getSystem().displayMetrics
                                val liveScreenWidthDp = activeWindowWidthDp.takeIf { it > 0.0 }
                                    ?: (displayMetrics.widthPixels / displayMetrics.density.toDouble())

                                val responseObj = JSONObject().apply {
                                    put("enabled", browserSettings.value.isEnabledOutSync)
                                    put("backgroundPlayback", browserSettings.value.isEnabledBackgroundPlayback)
                                    put("radius", browserSettings.value.cornerRadiusForLayer(0).toDouble())
                                    put("padding", browserSettings.value.padding.toDouble())
                                    put("lineHeight", browserSettings.value.singleLineHeight.toDouble())
                                    put(
                                        "color",
                                        formatArgbToCss(browserSettings.value.highlightColor.toHexString())
                                    )
                                    put(
                                        "onHighlight",
                                        formatArgbToCss(activeOnHighlight.value.toHexString())
                                    )
                                    put(
                                        "offHighlight",
                                        formatArgbToCss(activeOffHighlight.value.toHexString())
                                    )
                                    val currentDomain = tab.value.currentURL.toDomain()
                                    val isDesktop = siteSettings[currentDomain]?.isDesktopMode ?: false
                                    put("isDesktop", isDesktop)
                                    // Send the LIVE width to JavaScript
                                    put("screenWidth", liveScreenWidthDp)
                                    put("animationSpeed", browserSettings.value.animationSpeed.toInt())
                                }

                                val responseString = responseObj.toString()
                                return GeckoResult.fromValue(responseString)
                            }
                            "clipboardWriteText" -> {
                                if (eventTabId == tab.value.id) {
                                    val text = when (message) {
                                        is JSONObject -> message.optString("text", "")
                                        is Map<*, *> -> message["text"] as? String ?: ""
                                        else -> ""
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
                                    return GeckoResult.fromValue("SUCCESS")
                                }
                                return GeckoResult.fromValue("DENIED")
                            }
                            "clipboardWriteImage" -> {
                                if (eventTabId == tab.value.id) {
                                    val base64Data = when (message) {
                                        is JSONObject -> message.optString("base64Data", "")
                                        is Map<*, *> -> message["base64Data"] as? String ?: ""
                                        else -> ""
                                    }
                                    if (base64Data.isNotBlank()) {
                                        val result = GeckoResult<Any>()
                                        MainScope().launch {
                                            copyImageToClipboard(context, base64Data)
                                            result.complete("SUCCESS")
                                        }
                                        return result
                                    }
                                }
                                return GeckoResult.fromValue("DENIED")
                            }
                            "saveFile" -> {
                                val filename = (when (message) {
                                    is JSONObject -> message.optString("filename")
                                    is Map<*, *> -> message["filename"] as? String
                                    else -> null
                                } ?: "download").replace("/", "_")

                                val base64Data = when (message) {
                                    is JSONObject -> message.optString("base64Data")
                                    is Map<*, *> -> message["base64Data"] as? String ?: ""
                                    else -> ""
                                }

                                val mimeType = when (message) {
                                    is JSONObject -> message.optString("mimeType")
                                    is Map<*, *> -> message["mimeType"] as? String ?: "application/octet-stream"
                                    else -> "application/octet-stream"
                                }

                                val folder = when (message) {
                                    is JSONObject -> message.optString("folder")
                                    is Map<*, *> -> message["folder"] as? String ?: "DOWNLOADS"
                                    else -> "DOWNLOADS"
                                }

                                if (base64Data.isEmpty()) {
                                    return GeckoResult.fromValue("ERROR_EMPTY_DATA")
                                }

                                val domain = sender.url.toDomain()
                                val result = GeckoResult<Any>()

                                MainScope().launch(Dispatchers.IO) {
                                    val isAllowed = checkOrRequestFileStoragePermission(domain, siteSettings)
                                    if (!isAllowed) {
                                        result.complete("ERROR_PERMISSION_DENIED")
                                        return@launch
                                    }

                                    val success = saveBase64ToStorage(context, filename, base64Data, mimeType, folder)
                                    result.complete(if (success) "SUCCESS" else "ERROR_SAVING")
                                }

                                return result
                            }
                            "driveSaveText" -> {
                                val filename = (when (message) {
                                    is JSONObject -> message.optString("filename")
                                    is Map<*, *> -> message["filename"] as? String
                                    else -> null
                                } ?: "").replace("/", "_")

                                val content = (when (message) {
                                    is JSONObject -> message.optString("content")
                                    is Map<*, *> -> message["content"] as? String
                                    else -> null
                                } ?: "")

                                val mimeType = when (message) {
                                    is JSONObject -> message.optString("mimeType", "application/json")
                                    is Map<*, *> -> message["mimeType"] as? String ?: "application/json"
                                    else -> "application/json"
                                }

                                val sourceUrl = sender.url
                                val domain = sourceUrl.toDomain()
                                val appId = extractAppId(sourceUrl)

                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.IO) {
                                    val isDomainAllowed = checkOrRequestDrivePermission(domain, siteSettings)
                                    if (!isDomainAllowed) {
                                        result.complete("ERROR_PERMISSION_DENIED")
                                        return@launch
                                    }

                                    val token = driveSyncManager.getFreshAccessToken()
                                    if (token.isNullOrBlank()) {
                                        result.complete("ERROR_NOT_AUTHENTICATED")
                                        return@launch
                                    }

                                    val isDraft = appId == "draft" || sourceUrl.startsWith("local://draft", ignoreCase = true)

                                    if (isDraft) {
                                        /* draft mode: purge old files from drive draft folder, never upload HTML */
                                        cleanOldDraftFiles(token, filename)
                                    } else {
                                        /* pinned app: auto-sync HTML and register app to cloud profile payload */
                                        if (filename != "index.html" && filename != "index.htm") {
                                            ensureAppHtmlSyncedToDrive(token, appId)
                                            ensureAppInCloudSyncPayload(token, tab.value.profileId, appId)
                                        }
                                    }

                                    val success = driveFileManager.saveText(token, appId, filename, content, mimeType)
                                    result.complete(if (success) "SUCCESS" else "ERROR_SAVING")
                                }
                                return result
                            }

                            "driveReadText" -> {
                                val filename = (when (message) {
                                    is JSONObject -> message.optString("filename")
                                    is Map<*, *> -> message["filename"] as? String
                                    else -> null
                                } ?: "").replace("/", "_")

                                val sourceUrl = sender.url
                                val domain = sourceUrl.toDomain()
                                val appId = extractAppId(sourceUrl)

                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.IO) {
                                    val isDomainAllowed = checkOrRequestDrivePermission(domain, siteSettings)
                                    if (!isDomainAllowed) {
                                        result.complete("ERROR_PERMISSION_DENIED")
                                        return@launch
                                    }

                                    val token = driveSyncManager.getFreshAccessToken()
                                    if (token.isNullOrBlank()) {
                                        result.complete("ERROR_NOT_AUTHENTICATED")
                                        return@launch
                                    }

                                    val content = driveFileManager.readText(token, appId, filename)
                                    result.complete(content ?: "ERROR_NOT_FOUND")
                                }
                                return result
                            }

                            "driveListFiles" -> {
                                val sourceUrl = sender.url
                                val domain = sourceUrl.toDomain()
                                val appId = extractAppId(sourceUrl)

                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.IO) {
                                    if (!checkOrRequestDrivePermission(domain, siteSettings)) {
                                        result.complete("ERROR_PERMISSION_DENIED")
                                        return@launch
                                    }

                                    val token = driveSyncManager.getFreshAccessToken()
                                    if (token.isNullOrBlank()) {
                                        result.complete("ERROR_NOT_AUTHENTICATED")
                                        return@launch
                                    }

                                    val files = driveFileManager.listFiles(token, appId)
                                    val jsonArray = org.json.JSONArray(files)
                                    result.complete(jsonArray.toString())
                                }
                                return result
                            }

                            "driveDeleteFile" -> {
                                val filename = (when (message) {
                                    is JSONObject -> message.optString("filename")
                                    is Map<*, *> -> message["filename"] as? String
                                    else -> null
                                } ?: "").replace("/", "_")

                                val sourceUrl = sender.url
                                val domain = sourceUrl.toDomain()
                                val appId = extractAppId(sourceUrl)

                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.IO) {
                                    if (!checkOrRequestDrivePermission(domain, siteSettings)) {
                                        result.complete("ERROR_PERMISSION_DENIED")
                                        return@launch
                                    }

                                    val token = driveSyncManager.getFreshAccessToken()
                                    if (token.isNullOrBlank()) {
                                        result.complete("ERROR_NOT_AUTHENTICATED")
                                        return@launch
                                    }

                                    val success = driveFileManager.deleteFile(token, appId, filename)
                                    result.complete(if (success) "SUCCESS" else "ERROR_DELETING")
                                }
                                return result
                            }

                            "hapticVibrate" -> {
                                val hapticType = when (message) {
                                    is JSONObject -> message.optString("hapticType", "click")
                                    is Map<*, *> -> message["hapticType"] as? String ?: "click"
                                    else -> "click"
                                }

                                triggerHaptic(hapticType)
                                return GeckoResult.fromValue("SUCCESS")
                            }
                            "audioPlay" -> {
                                val soundType = when (message) {
                                    is JSONObject -> message.optString("sound", "beep")
                                    is Map<*, *> -> message["sound"] as? String ?: "beep"
                                    else -> "beep"
                                }

                                playAudioEffect(soundType)
                                return GeckoResult.fromValue("SUCCESS")
                            }
                            "scannerBarcode", "scannerDecode" -> {
                                val base64Data = when (message) {
                                    is JSONObject -> message.optString("base64Data", "")
                                    is Map<*, *> -> message["base64Data"] as? String ?: ""
                                    else -> ""
                                }
                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.Default) {
                                    val code = decodeBarcodeFromBase64(base64Data)
                                    result.complete(code)
                                }
                                return result
                            }

                            "cameraStart" -> {
                                val torch = when (message) {
                                    is JSONObject -> message.optBoolean("torch", false)
                                    is Map<*, *> -> (message["torch"] as? Boolean) ?: false
                                    else -> false
                                }
                                val app = context.applicationContext as? marcinlowercase.a.CustomApplication
                                val activity = marcinlowercase.a.MainActivity.currentFullBrowserInstance?.get()
                                val domain = sender.url.toDomain()

                                Log.i("GeckoManager", "cameraStart received for domain: $domain, torch: $torch")

                                val result = GeckoResult<Any>()
                                MainScope().launch(Dispatchers.Main) {
                                    // 1. Check or prompt for website-level camera permission
                                    val isAllowedBySite = checkOrRequestCameraPermission(domain, siteSettings)
                                    if (!isAllowedBySite) {
                                        Log.i("GeckoManager", "Camera denied by site permission for domain: $domain")
                                        result.complete("PERMISSION_DENIED")
                                        return@launch
                                    }

                                    if (app == null || activity == null) {
                                        Log.e("GeckoManager", "cameraStart failed: app or activity was null")
                                        result.complete("FAIL")
                                        return@launch
                                    }

                                    // 2. Check Android OS-level camera permission
                                    val hasCamera = ContextCompat.checkSelfPermission(
                                        activity,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED

                                    if (!hasCamera) {
                                        Log.i("GeckoManager", "Requesting OS CAMERA permission from Activity...")
                                        ActivityCompat.requestPermissions(
                                            activity,
                                            arrayOf(Manifest.permission.CAMERA),
                                            101
                                        )
                                        result.complete("PERMISSION_REQUESTED")
                                        return@launch
                                    }

                                    // 3. Both site and OS permission granted -> Start stream
                                    app.cameraStreamManager.onBarcodeScanned = { code ->
                                        val escaped = code.replace("\\", "\\\\").replace("'", "\\'")
                                        val js = "javascript:void(window.dispatchEvent(new CustomEvent('outsync_barcode', { detail: '$escaped' })));"
                                        session.load(GeckoSession.Loader().uri(js))
                                    }
                                    app.cameraStreamManager.start(activity, torch) {
                                        Log.i("GeckoManager", "CameraStreamManager start callback completed")
                                        result.complete("SUCCESS")
                                    }
                                }
                                return result
                            }

                            "cameraStop" -> {
                                val app = context.applicationContext as? marcinlowercase.a.CustomApplication
                                app?.cameraStreamManager?.stop()
                                return GeckoResult.fromValue("SUCCESS")
                            }

                            "flashlightToggle" -> {
                                val app = context.applicationContext as? marcinlowercase.a.CustomApplication
                                val cameraMgr = app?.cameraStreamManager

                                // 1. If CameraX is actively streaming, control the flash directly via CameraX
                                if (cameraMgr?.isRunning == true) {
                                    val state = when (message) {
                                        is JSONObject -> if (!message.isNull("enabled")) message.optBoolean("enabled") else null
                                        is Map<*, *> -> message["enabled"] as? Boolean
                                        else -> null
                                    }
                                    val newTorch = state ?: !cameraMgr.isTorchOn
                                    cameraMgr.setTorch(newTorch)
                                    return GeckoResult.fromValue(if (cameraMgr.isTorchOn) "ON" else "OFF")
                                }

                                // 2. If camera is stopped, use native CameraManager (100% uptime)
                                val state = when (message) {
                                    is JSONObject -> if (!message.isNull("enabled")) message.optBoolean("enabled") else null
                                    is Map<*, *> -> message["enabled"] as? Boolean
                                    else -> null
                                }
                                val result = setFlashlight(state)
                                return GeckoResult.fromValue(result)
                            }

                            "deviceGetScreenState" -> {
                                val screenState = if (isScreenOn()) "ON" else "OFF"
                                return GeckoResult.fromValue(screenState)
                            }

                            "deviceGetNetworkState" -> {
                                val isConnected = isConnectedToInternet()
                                val responseObj = JSONObject().apply {
                                    put("connected", isConnected)
                                }
                                return GeckoResult.fromValue(responseObj.toString())
                            }

                            "flashlightGetMaxStrength" -> {
                                val max = getFlashlightMaxStrength()
                                return GeckoResult.fromValue(max.toString())
                            }

                            "flashlightSetStrength" -> {
                                val level = when (message) {
                                    is JSONObject -> message.optInt("level", 1)
                                    is Map<*, *> -> (message["level"] as? Number)?.toInt() ?: 1
                                    else -> 1
                                }
                                val result = setFlashlightStrength(level)
                                return GeckoResult.fromValue(result)
                            }
                        }

                    } catch (e: Exception) {
                        Log.e("OutSyncNative", "Error parsing JS message", e)
                    }
                }

                // Fallback: return primitive string instead of object
                return GeckoResult.fromValue("IGNORE")
            }
        }

        @SuppressLint("WrongThread")
        fun ensureDelegateAttached() {
            // Note: This prints to the MAIN App Process logcat, not the Isolated Web Content logcat!
            Log.d("OutSyncNative", "Attempting to attach message delegate to session...")

            if (coreExtension != null) {
                session.webExtensionController.setMessageDelegate(
                    coreExtension!!,
                    messageDelegate,
                    "browser"
                )
            } else {
                coreExtensionFuture?.accept { ext ->
                    if (ext != null && (ownerId == null || sessionDelegateOwnerIds[session] == ownerId)) {
                        session.webExtensionController.setMessageDelegate(
                            ext,
                            messageDelegate,
                            "browser"
                        )
                    }
                }
            }
        }

        ensureDelegateAttached()
        val tabDelegate = object : WebExtension.SessionTabDelegate {
            override fun onUpdateTab(
                extension: WebExtension,
                sess: GeckoSession,
                details: WebExtension.UpdateTabDetails
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onCloseTab(
                source: WebExtension?,
                sess: GeckoSession
            ): GeckoResult<AllowOrDeny> {
                onCloseTabFun(eventTabId)
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }
        if (cachedExtensions.isNotEmpty()) {
            cachedExtensions.forEach { ext ->
                session.webExtensionController.setTabDelegate(ext, tabDelegate)
            }
        } else {
            runtime.webExtensionController.list().accept(
                { extensions ->
                    if (extensions != null) {
                        cachedExtensions.addAll(extensions)
                    }
                    if (ownerId != null && sessionDelegateOwnerIds[session] != ownerId) return@accept
                    extensions?.forEach { ext ->
                        session.webExtensionController.setTabDelegate(ext, tabDelegate)
                    }
                },
                { e -> Log.e("GeckoManager", "Failed to list extensions", e) }
            )
        }
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                userGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    sessionUrlMap[session] = url
                }
                onLocationChangeFun(eventTabId, session, url, perms, userGesture)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {


                //Log.d("NewTabFlow", "onNewSession")
                val newTabId = nextUniqueTabId()

                val newSession =
                    GeckoSession(getSessionSettings(tab.value, browserSettings.value.isDesktopMode, browserSettings.value.isEnabledBackgroundPlayback))
                sessionProfileMap[newSession] = tab.value.profileId

                newSession.contentDelegate = object : GeckoSession.ContentDelegate {
                    override fun onCloseRequest(s: GeckoSession) {
                        onCloseTabFun(newTabId)
                    }
                }
                engineManagedSessionIds.add(newTabId)

                sessionPool[newTabId] = newSession
                sessionTabIdMap[newSession] = newTabId
                touchLiveSession(newTabId)

                MainScope().launch {
                    // Pass the ID to the UI so it doesn't generate a random one
                    onNewSessionFunWithId(newTabId, uri)
                }

                return GeckoResult.fromValue(newSession)
            }


            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                onCanGoBackFun(eventTabId, session, canGoBack)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                onCanGoForwardFun(eventTabId, session, canGoForward)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                sessionsAwaitingRestorePaint.remove(session)
                onLoadErrorFun(eventTabId, session, uri, error)
                return null
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri

                // check if this is an external app scheme (mailto, tel, intent, market)
                if (isExternalScheme(uri)) {
                    onExternalAppRequest(eventTabId, uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    if (isStandaloneMode) {
                        session.loadUri(uri)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }

                    val currentDomain = tab.value.currentURL.toDomain()
                    val targetDomain = uri.toDomain()
                    if (currentDomain.isNotBlank() &&
                        currentDomain != "about:blank" &&
                        targetDomain != currentDomain
                    ) {
                        val existingDecision = siteSettings[currentDomain]
                            ?.permissionDecisions
                            ?.get(leave_site_permission)

                        when (existingDecision) {
                            true -> return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                            false -> return GeckoResult.fromValue(AllowOrDeny.DENY)
                            null -> {
                                // drop duplicate rapid popup requests while prompt is open
                                if (pendingLeaveCallback != null) {
                                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                                }
                                val result = GeckoResult<AllowOrDeny>()
                                val callback: (Boolean) -> Unit = { isAllowed ->
                                    pendingLeaveCallback = null
                                    result.complete(if (isAllowed) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                                }
                                pendingLeaveCallback = callback
                                val promptHandler = onDomainLeavePermissionRequested
                                if (promptHandler != null) {
                                    promptHandler(currentDomain, uri, callback)
                                } else {
                                    callback(false)
                                }
                                return result
                            }
                        }
                    }
                }

                // allow normal web pages to load
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            // EQUIVALENT TO onPageStarted on WebView
            override fun onPageStart(session: GeckoSession, url: String) {
                // ignore JavaScript injection
                if (url.startsWith("javascript:")) return

                if (session == activeMediaGeckoSession || session == activeSilentVideoSession) {
                    domHasPrevTrack = false
                    domHasNextTrack = false
                }
                if (playingMediaSessions.contains(session)) {
                    markSessionPausedOrStopped(session, keepTransitionGrace = true)
                }
                if (session == activeSilentVideoSession && activeGeckoMediaSession == null) {
                    activeSilentVideoSession = null
                    currentFullscreenSession = null
                    isHolding2xSpeed = false
                    activePlaybackSpeed = 1.0f
                    isActiveMediaSessionPaused = true
                    if (!promoteFallbackMediaSessionIfAny(session)) {
                        activeMediaProfileId = null
                        notifyMediaPlaybackStateChanged()
                        scheduleMediaServiceStop()
                    }
                }

                onPageStartFun(eventTabId, session, url)
            }


            override fun onPageStop(session: GeckoSession, success: Boolean) {
                val currentUrl = sessionUrlMap[session]
                val expectedBlankRestore = stateCache[eventTabId]?.let {
                    it.isEmpty() || (it.size == 1 && it[0].uri == "about:blank")
                } == true
                if (!success || expectedBlankRestore || (!currentUrl.isNullOrBlank() && currentUrl != "about:blank")) {
                    sessionsAwaitingRestorePaint.remove(session)
                }
                onPageStopFun(eventTabId, session, success)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                onProgressChange(eventTabId, progress)
            }

            override fun onSessionStateChange(
                session: GeckoSession,
                state: GeckoSession.SessionState
            ) {
                if (isSessionDead(session) || pendingRestoreStates.containsKey(session)) return
                val isBlankState = state.isEmpty() || (state.size == 1 && state[0].uri == "about:blank")
                val hasNonBlankCached = stateCache[eventTabId]?.let {
                    it.size > 1 || (it.size == 1 && it[0].uri != "about:blank")
                } == true
                if (sessionsAwaitingRestorePaint.contains(session) && isBlankState && hasNonBlankCached) {
                    return
                }
                // save state to restore every session state change
                stateCache[eventTabId] = state
                dirtyStateTabIds.add(eventTabId)
                flushAckMap.remove(eventTabId)?.complete(Unit)

                onSessionStateChangeFun(eventTabId, session, state)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {

            override fun onCloseRequest(session: GeckoSession) {
                // This fires when JS window.close() is called
                //Log.i("GeckoNav", "Website requested to close tab: $eventTabId")
                onCloseTabFun(eventTabId)
            }

            override fun onFirstContentfulPaint(session: GeckoSession) {
                val currentUrl = sessionUrlMap[session]
                val expectedBlankRestore = stateCache[eventTabId]?.let {
                    it.isEmpty() || (it.size == 1 && it[0].uri == "about:blank")
                } == true
                if (expectedBlankRestore || (!currentUrl.isNullOrBlank() && currentUrl != "about:blank")) {
                    sessionsAwaitingRestorePaint.remove(session)
                }
                onContentPaintedFun(eventTabId)
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (fullScreen) {
                    lastFullscreenSession = session
                    fullscreenSessions.add(session)
                    currentFullscreenSession = session
                } else {
                    fullscreenSessions.remove(session)
                    currentFullscreenSession = fullscreenSessions.lastOrNull()
                }
                if (fullScreen && activeGeckoMediaSession == null) {
                    dispatchSilentVideoCommand(session, "query", 0.0)
                } else if (!fullScreen && activeGeckoMediaSession == null && activeSilentVideoSession == null && fullscreenSessions.isEmpty()) {
                    activeMediaProfileId = null
                    lastPositionSnapshot.doubleValue = INIT
                    lastDuration.doubleValue = INIT
                    isActiveMediaSessionPaused = true
                    notifyMediaPlaybackStateChanged()
                    context.stopService(Intent(context, MediaPlaybackService::class.java))
                }
                onFullScreenFun(fullScreen)
            }

            // handle download request
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                // Extract metadata from the WebResponse object
                val url = response.uri
                val contentDisposition = response.headers.entries
                    .firstOrNull { it.key.equals("Content-Disposition", ignoreCase = true) }?.value
                val mimeType = response.headers.entries
                    .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value

                // Get the User Agent (needed for the system DownloadManager to match the browser's request)
                val userAgent = if (!session.settings.userAgentOverride.isNullOrBlank()) {
                    session.settings.userAgentOverride!!
                } else {
                    // A standard modern Android User Agent
                    "Mozill9a/5.0 (Android 14; Mobile; rv:131.0) Gecko/131.0 Firefox/131.0"
                }

                onDownloadRequested(url, userAgent, contentDisposition, mimeType, response.body)
            }

            override fun onTitleChange(session: GeckoSession, title: String?) {
                title?.let { title ->
                    sessionPageTitleMap[session] = title
                    onTitleChangeFun(eventTabId, session, title)

                    // discontinue media section
//                    if (session == activeMediaGeckoSession) {
//                        context.startService(Intent(context, MediaPlaybackService::class.java).apply {
//                            putExtra("TITLE", title)
//                            putExtra("IS_PAUSED", isActiveMediaSessionPaused)
//                        })
//                    }
                }
            }

            // FavIcon from Manifest
            override fun onWebAppManifest(session: GeckoSession, manifest: JSONObject) {
                try {

                    if (manifest.has("icons")) {
                        val icons = manifest.getJSONArray("icons")
                        if (icons.length() > 0) {
                            val iconObj = icons.getJSONObject(0)
                            val iconPath = iconObj.getString("src")

                            val iconUrl = if (iconPath.startsWith("http")) {
                                iconPath
                            } else {
                                java.net.URI(
                                    session.navigationDelegate?.toString() ?: ""
                                )
                                iconPath
                            }
                            // pass the favicon url out
                            onFaviconChanged(eventTabId, iconUrl)
                        }
                    }


                } catch (_: Exception) {
                    //Log.e("GeckoIcons", "Error parsing manifest", e)
                }
            }


            // This is the latest reason why We change from webview to geckoview
            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val linkUri = element.linkUri
                val srcUri = element.srcUri
                val mediaType = element.type

                // determine the Type
                val myType = when (mediaType) {
                    GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO ->
                        ContextMenuType.VIDEO

                    GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE -> {
                        if (!linkUri.isNullOrEmpty()) ContextMenuType.IMAGE_LINK
                        else ContextMenuType.IMAGE
                    }

                    GeckoSession.ContentDelegate.ContextElement.TYPE_AUDIO ->
                        ContextMenuType.VIDEO

                    else -> {
                        if (!linkUri.isNullOrEmpty()) ContextMenuType.LINK
                        else ContextMenuType.NONE
                    }
                }

                if (myType != ContextMenuType.NONE) {
                    val data = ContextMenuData(
                        type = myType,
                        linkUrl = linkUri,
                        srcUrl = srcUri
                    )

                    onContextMenuFun(data)
                }
            }

            override fun onCrash(session: GeckoSession) {
                handleSessionDeath(session, eventTabId)
                onSessionCrash(eventTabId)
            }

            override fun onKill(session: GeckoSession) {
                handleSessionDeath(session, eventTabId)
                onSessionCrash(eventTabId)
            }

        }

        session.historyDelegate = object : GeckoSession.HistoryDelegate {
            override fun onHistoryStateChange(
                session: GeckoSession,
                realtimeHistory: GeckoSession.HistoryDelegate.HistoryList
            ) {
                //Log.i("GeckoNav","onHistoryStateChange")
                onHistoryStateChangeFun(eventTabId, session, realtimeHistory)
            }
        }

        session.compositorScrollDelegate = object : GeckoSession.CompositorScrollDelegate {
            override fun onScrollChanged(
                session: GeckoSession,
                update: GeckoSession.ScrollPositionUpdate
            ) {
                onScrollChangedFun(eventTabId)
            }
        }

        session.permissionDelegate = CustomPermissionDelegate(
            context = context,
            onShowRequest = { request ->
                setPermissionDelegate(request)
            },
            tab = tab,
            siteSettings = siteSettings,
            canAllowAudibleAutoplay = {
                isBackgroundPlaybackEnabled && isTabProtectedMedia(eventTabId)
            }
        )

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onPopupPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.PopupPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {

                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val targetUrl = prompt.targetUri ?: ""

                // We use onJsPrompt instead to give the user an editable OutlinedTextField!
                onJsPrompt(
                    eventTabId,
                    context.getString(R.string.confirm_open_pop_up),
                    targetUrl
                ) { editedUrl ->

                    if (editedUrl != null) {
                        if (editedUrl == targetUrl) {
                            // 1. User kept the original URL.
                            // We ALLOW the native popup so it keeps its connection to the parent tab
                            // (crucial so things like "Sign in with Google" popups don't break).
                            result.complete(prompt.confirm(AllowOrDeny.ALLOW))
                        } else {
                            // 2. User typed a custom URL!
                            // We DENY the native popup, and trick the app into opening a brand-new tab with their URL.
                            result.complete(prompt.confirm(AllowOrDeny.DENY))

                            val dummyId = System.currentTimeMillis()
                            MainScope().launch {
                                // This triggers MainActivity to open a new tab seamlessly
                                onNewSessionFunWithId(dummyId, editedUrl)
                            }
                        }
                    } else {
                        // 3. User clicked Dismiss.
                        result.complete(prompt.confirm(AllowOrDeny.DENY))
                    }
                }

                return result
            }
            override fun onDateTimePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.DateTimePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                onDateTimePromptFun(JsDateTimeState(prompt, result))
                return result
            }

            override fun onColorPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ColorPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()

                // Pass the prompt to the UI layer
                onColorPromptFun(JsColorState(prompt, result))

                return result
            }


            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()

                // Pass the request to the Activity to handle the Intent
                onFilePromptFun(prompt, result)

                return result
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {

                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()


                onChoicePromptFun(JsChoiceState(prompt, result))
                return result
            }

            override fun onSharePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.SharePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {

                val uri = prompt.uri
                val text = prompt.text
                val title = prompt.title

                // link or text
                val isLink =
                    !uri.isNullOrBlank() || (text != null && android.webkit.URLUtil.isNetworkUrl(
                        text
                    ))
                val shareContent = uri ?: text ?: ""

                val displayTitle = title ?: if (isLink) "Share Link" else "Share Text"

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TITLE, displayTitle)
                    putExtra(Intent.EXTRA_TEXT, shareContent)
                }

                try {
                    val chooser = Intent.createChooser(shareIntent, null)
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    chooser.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)

                    context.startActivity(chooser)
                } catch (_: Exception) {
                    //Log.e("GeckoShare", "Failed to start share sheet", e)
                }
                return GeckoResult.fromValue(prompt.dismiss())
            }

            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val message = prompt.message ?: ""

                // Show UI
                onJsAlert(eventTabId, message)
                return GeckoResult.fromValue(prompt.dismiss())
            }

            override fun onBeforeUnloadPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
            }

            override fun onRepostConfirmPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                if (!browserSettings.value.isEnabledConfirmation) {
                    return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                var completed = false
                onJsConfirm(eventTabId, context.getString(R.string.confirm_repost_data)) { confirmed ->
                    if (!completed) {
                        completed = true
                        result.complete(
                            prompt.confirm(if (confirmed) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
                        )
                    }
                }
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val message = prompt.message ?: ""

                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                var completed = false

                onJsConfirm(eventTabId, message) { confirmed ->
                    if (!completed) {
                        completed = true
                        val buttonType = if (confirmed)
                            GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
                        else
                            GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
                        result.complete(prompt.confirm(buttonType))
                    }
                }

                // return the pending result to GeckoView
                return result
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {

                val message = prompt.message ?: ""
                val defaultValue = prompt.defaultValue ?: ""

                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                var completed = false

                onJsPrompt(eventTabId, message, defaultValue) { input ->
                    if (!completed) {
                        completed = true
                        if (input != null) {
                            result.complete(prompt.confirm(input))
                        } else {
                            result.complete(prompt.dismiss())
                        }
                    }
                }

                return result
            }
        }

        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                cancelPendingMediaServiceStop()
                sessionLatestMediaSession[session] = mediaSession
                markSessionPlaying(session)
                activeSilentVideoSession = null
                activeGeckoMediaSession = mediaSession
                activeMediaGeckoSession = session
                activeMediaProfileId = sessionProfileMap[session] ?: session.settings.contextId ?: tab.value.profileId
                domHasPrevTrack = false
                domHasNextTrack = false
                isHolding2xSpeed = false
                activePlaybackSpeed = 1.0f
                isActiveMediaSessionPaused = false
                applyMediaStateToUi(session, mediaSession, tab.value)
                lastSnapshotTime.longValue = System.currentTimeMillis()
                if (lastPositionSnapshot.doubleValue == INIT) {
                    lastPositionSnapshot.doubleValue = 0.0
                }
                syncMediaNotification()
                dispatchSilentVideoCommand(session, "query_track_caps", 0.0)
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                sessionMediaMap.remove(mediaSession)
                if (sessionLatestMediaSession[session] == mediaSession) {
                    sessionLatestMediaSession.remove(session)
                }
                markSessionPausedOrStopped(session, keepTransitionGrace = true)
                if (isBackgroundPlaybackEnabled && session.isOpen) {
                    session.setActive(true)
                }
                if (activeGeckoMediaSession == mediaSession) {
                    if (!promoteFallbackMediaSessionIfAny(session)) {
                        activeGeckoMediaSession = null
                        activeMediaGeckoSession = null
                        activeMediaProfileId = null
                        activeMediaFeatures = 0L
                        domHasPrevTrack = false
                        domHasNextTrack = false
                        isActiveMediaSessionPaused = true
                        lastPositionSnapshot.doubleValue = INIT
                        lastDuration.doubleValue = INIT
                        lastPlaybackRate.doubleValue = 1.0
                        activePlaybackSpeed = 1.0f
                        isHolding2xSpeed = false
                        isInit = true
                        // keep foreground service and locks alive across track transitions
                        syncMediaNotificationForGrace()
                        scheduleMediaServiceStop()
                    }
                } else {
                    notifyMediaPlaybackStateChanged()
                }
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: MediaSession,
                metadata: MediaSession.Metadata
            ) {
                val state = sessionMediaMap.getOrPut(mediaSession) { SessionMediaState() }
                val newTitle = metadata.title
                val newArtist = metadata.artist
                var changed = false

                if (!newTitle.isNullOrBlank() && newTitle != state.title) {
                    val hadOldTitle = state.title.isNotBlank()
                    state.title = newTitle
                    if (hadOldTitle) {
                        state.artworkBitmap = null
                        state.artworkImage = null
                        state.fallbackArtworkUrl = ""
                    }
                    if (activeGeckoMediaSession == mediaSession) {
                        lastTitle.value = newTitle
                        if (hadOldTitle) startReset()
                        changed = true
                    }
                }
                if (!newArtist.isNullOrBlank() && newArtist != state.artist) {
                    state.artist = newArtist
                    if (activeGeckoMediaSession == mediaSession) {
                        lastArtist.value = newArtist
                        changed = true
                    }
                }
                val artwork = metadata.artwork
                if (artwork != null && artwork != state.artworkImage) {
                    state.artworkImage = artwork
                    artwork.getBitmap(512).accept(
                        { bitmap ->
                            if (bitmap != null) {
                                state.artworkBitmap = bitmap
                                if (activeGeckoMediaSession == mediaSession) {
                                    currentArtworkBitmap = bitmap
                                    syncMediaNotification()
                                }
                            }
                        },
                        { }
                    )
                }

                if (activeGeckoMediaSession == mediaSession) {
                    if (changed) {
                        syncMediaNotification()
                    }
                    if ((activeMediaFeatures and MediaSession.Feature.NEXT_TRACK) == 0L || artwork == null) {
                        dispatchSilentVideoCommand(session, "query_track_caps", 0.0)
                    }
                }
            }

            override fun onFeatures(
                session: GeckoSession,
                mediaSession: MediaSession,
                features: Long
            ) {
                sessionMediaMap.getOrPut(mediaSession) { SessionMediaState() }.features = features
                if (activeGeckoMediaSession == mediaSession) {
                    val prevTrackChanged = ((activeMediaFeatures xor features) and
                        (MediaSession.Feature.PREVIOUS_TRACK or MediaSession.Feature.NEXT_TRACK)) != 0L
                    activeMediaFeatures = features
                    if (prevTrackChanged) {
                        syncMediaNotification()
                    }
                }
            }

            override fun onPause(session: GeckoSession, mediaSession: MediaSession) {
                val wasProtected = isSessionProtectedMedia(session)
                markSessionPausedOrStopped(session, keepTransitionGrace = wasProtected)
                if (isBackgroundPlaybackEnabled && session.isOpen && (session == activeMediaGeckoSession || isSessionProtectedMedia(session))) {
                    session.setActive(true)
                }
                if (activeGeckoMediaSession == mediaSession || activeGeckoMediaSession == null) {
                    val switchedSession = activeGeckoMediaSession != mediaSession
                    activeGeckoMediaSession = mediaSession
                    activeMediaGeckoSession = session
                    activeMediaProfileId = sessionProfileMap[session] ?: session.settings.contextId ?: tab.value.profileId
                    if (switchedSession) {
                        applyMediaStateToUi(session, mediaSession, tab.value)
                    }
                    tickLivePosition()
                    sessionMediaMap[mediaSession]?.let { st ->
                        st.position = lastPositionSnapshot.doubleValue
                        st.snapshotTimeMs = lastSnapshotTime.longValue
                    }
                    isActiveMediaSessionPaused = true
                    syncMediaNotification()
                } else {
                    notifyMediaPlaybackStateChanged()
                }
                super.onPause(session, mediaSession)
            }

            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) {
                cancelPendingMediaServiceStop()
                sessionLatestMediaSession[session] = mediaSession
                markSessionPlaying(session)
                val switchedSession = activeGeckoMediaSession != mediaSession
                activeSilentVideoSession = null
                activeGeckoMediaSession = mediaSession
                activeMediaGeckoSession = session
                activeMediaProfileId = sessionProfileMap[session] ?: session.settings.contextId ?: tab.value.profileId
                if (switchedSession) {
                    domHasPrevTrack = false
                    domHasNextTrack = false
                    applyMediaStateToUi(session, mediaSession, tab.value)
                }
                lastSnapshotTime.longValue = System.currentTimeMillis()
                if (lastPositionSnapshot.doubleValue == INIT) {
                    lastPositionSnapshot.doubleValue = 0.0
                }
                if (lastPlaybackRate.doubleValue == 0.0) {
                    lastPlaybackRate.doubleValue = 1.0
                }
                isActiveMediaSessionPaused = false
                syncMediaNotification()
                if (switchedSession) {
                    dispatchSilentVideoCommand(session, "query_track_caps", 0.0)
                }
                super.onPlay(session, mediaSession)
            }

            override fun onStop(session: GeckoSession, mediaSession: MediaSession) {
                markSessionPausedOrStopped(session, keepTransitionGrace = true)
                if (isBackgroundPlaybackEnabled && session.isOpen) {
                    session.setActive(true)
                }
                if (activeGeckoMediaSession == mediaSession) {
                    if (!promoteFallbackMediaSessionIfAny(session)) {
                        activeGeckoMediaSession = null
                        activeMediaGeckoSession = null
                        activeMediaProfileId = null
                        activeMediaFeatures = 0L
                        domHasPrevTrack = false
                        domHasNextTrack = false
                        isActiveMediaSessionPaused = true
                        lastPositionSnapshot.doubleValue = INIT
                        lastDuration.doubleValue = INIT
                        lastPlaybackRate.doubleValue = 1.0
                        activePlaybackSpeed = 1.0f
                        isHolding2xSpeed = false
                        isInit = true
                        syncMediaNotificationForGrace()
                        scheduleMediaServiceStop()
                    }
                } else {
                    notifyMediaPlaybackStateChanged()
                }
                super.onStop(session, mediaSession)
            }

            override fun onPositionState(
                session: GeckoSession,
                mediaSession: MediaSession,
                state: MediaSession.PositionState
            ) {
                val mediaState = sessionMediaMap.getOrPut(mediaSession) { SessionMediaState() }
                mediaState.position = state.position
                mediaState.playbackRate = state.playbackRate
                mediaState.snapshotTimeMs = System.currentTimeMillis()
                if (!state.duration.isNaN()) {
                    mediaState.duration = state.duration
                }

                if (activeGeckoMediaSession != mediaSession) return

                // checking if user change from video a -> b
                if (lastDuration.doubleValue == RESET) {
                    val durationChanged = abs(state.duration - exitDuration) > 0.0001
                    val isAtStart = state.position < 1.0
                    val positionJumpedBack = state.position < (exitPosition - 1.0)
                    val resetExpired = (System.currentTimeMillis() - resetStartedAtMs) > 1500L
                    val isDataFresh = durationChanged || isAtStart || positionJumpedBack || resetExpired
                    if (!isDataFresh) return
                }

                val prevPos = lastPositionSnapshot.doubleValue
                val prevDur = lastDuration.doubleValue
                val prevRate = lastPlaybackRate.doubleValue

                if (state.position != lastPositionSnapshotByGecko.doubleValue || lastPositionSnapshot.doubleValue == INIT) {
                    lastPositionSnapshotByGecko.doubleValue = state.position
                    lastPositionSnapshot.doubleValue = state.position
                    lastSnapshotTime.longValue = System.currentTimeMillis()
                } else if (prevRate != state.playbackRate) {
                    tickLivePosition()
                }
                val resolvedRate = if (!isActiveMediaSessionPaused && state.playbackRate == 0.0) {
                    1.0
                } else {
                    state.playbackRate
                }
                lastPlaybackRate.doubleValue = resolvedRate
                if (!isHolding2xSpeed && !isActiveMediaSessionPaused && resolvedRate > 0.0) {
                    activePlaybackSpeed = resolvedRate.toFloat()
                }

                if (!state.duration.isNaN()) {
                    lastDuration.doubleValue = state.duration
                    if (exitDuration != state.duration) exitDuration = state.duration
                }

                val durationUpdated = !state.duration.isNaN() && abs(state.duration - prevDur) > 0.5
                val positionJumped = prevPos < 0.0 || abs(state.position - prevPos) > 2.0
                val rateChanged = abs(state.playbackRate - prevRate) > 0.01

                if (durationUpdated || positionJumped || rateChanged) {
                    syncMediaNotification()
                }
            }
        }
    }
}



