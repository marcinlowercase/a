package marcinlowercase.a.ui.viewmodel

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import android.webkit.URLUtil
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import marcinlowercase.a.CustomApplication
import marcinlowercase.a.R
import marcinlowercase.a.core.constant.DefaultSettingValues
import marcinlowercase.a.core.constant.generic_location_permission
import marcinlowercase.a.core.data_class.App
import marcinlowercase.a.core.data_class.AppSyncDTO
import marcinlowercase.a.core.data_class.BrowserSettings
import marcinlowercase.a.core.data_class.BrowserUIState
import marcinlowercase.a.core.data_class.ConfirmationDialogState
import marcinlowercase.a.core.data_class.ContextMenuData
import marcinlowercase.a.core.data_class.CustomPermissionRequest
import marcinlowercase.a.core.data_class.DownloadItem
import marcinlowercase.a.core.data_class.DownloadParams
import marcinlowercase.a.core.data_class.JsAlert
import marcinlowercase.a.core.data_class.JsChoiceState
import marcinlowercase.a.core.data_class.JsColorState
import marcinlowercase.a.core.data_class.JsConfirm
import marcinlowercase.a.core.data_class.JsDateTimeState
import marcinlowercase.a.core.data_class.JsDialogState
import marcinlowercase.a.core.data_class.JsPrompt
import marcinlowercase.a.core.data_class.LandscapeInputSession
import marcinlowercase.a.core.data_class.PollData
import marcinlowercase.a.core.data_class.Profile
import marcinlowercase.a.core.data_class.ProfileSyncDTO
import marcinlowercase.a.core.data_class.SiteSettings
import marcinlowercase.a.core.data_class.Suggestion
import marcinlowercase.a.core.data_class.SyncPayload
import marcinlowercase.a.core.data_class.Tab
import marcinlowercase.a.core.data_class.VisitedUrlSyncDTO
import marcinlowercase.a.core.enum_class.BrowserOption
import marcinlowercase.a.core.enum_class.BrowserSettingField
import marcinlowercase.a.core.enum_class.DownloadStatus
import marcinlowercase.a.core.enum_class.GestureNavAction
import marcinlowercase.a.core.enum_class.SearchEngine
import marcinlowercase.a.core.enum_class.SharpMode
import marcinlowercase.a.core.enum_class.SuggestionSource
import marcinlowercase.a.core.enum_class.TabState
import marcinlowercase.a.core.enum_class.WindowMode
import marcinlowercase.a.core.function.toDomain
import marcinlowercase.a.core.manager.AppManager
import marcinlowercase.a.core.manager.BrowserDownloadManager
import marcinlowercase.a.core.manager.GeminiManager
import marcinlowercase.a.core.manager.ProfileManager
import marcinlowercase.a.core.manager.SiteSettingsManager
import marcinlowercase.a.core.manager.TabManager
import marcinlowercase.a.core.manager.VisitedUrlManager
import java.io.File
import java.net.URLEncoder
import java.util.Collections
import java.util.regex.Pattern
import kotlin.time.Duration.Companion.milliseconds
import marcinlowercase.a.core.manager.KeyboardShortcutManager
import marcinlowercase.a.core.data_class.SiteSettingSyncDTO
import marcinlowercase.a.core.enum_class.MediaControlMode

val LocalBrowserViewModel = staticCompositionLocalOf<BrowserViewModel> {
    error("No BrowserViewModel provided! Check your root Composable.")
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    //region Manager
    private val jsonParser = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    val tabManager = TabManager(application)
    val geckoManager = (application as CustomApplication).geckoManager
    val appManager = AppManager(application)
    val downloadTracker = BrowserDownloadManager(application)
    val siteSettingsManager = SiteSettingsManager(application)
    val visitedUrlManager = VisitedUrlManager(application)

    val profileManager = ProfileManager(application)

    val geminiManager = GeminiManager(application)
    val keyboardShortcutManager = KeyboardShortcutManager(application)

    //endregion


    //region PWA Logic

    val isStandaloneMode = mutableStateOf(false)
    val isPipIsolatedMode = mutableStateOf(false)
    val pwaTab = mutableStateOf<Tab?>(null)
    val pwaProfileId = mutableStateOf("")

    fun ownsTab(tabId: Long): Boolean {
        return if (isStandaloneMode.value) {
            pwaTab.value?.id == tabId
        } else {
            tabs.any { it.id == tabId }
        }
    }


    fun initPwa(url: String, targetProfileId: String) {
        // 1. Set the isolated PWA Profile ID
        pwaProfileId.value = targetProfileId
        setupPrefsListener(targetProfileId)

        // 2. Load settings for this profile into RAM (Padding, Corner Radius, AdBlock, etc.)
        _browserSettings.value = loadSettingsFromPrefs(targetProfileId)
        geckoManager.setAdBlockEnabled(_browserSettings.value.isAdBlockEnabled)

        // 3. Load the necessary memory lists (Site Permissions)
        siteSettings.clear()
        siteSettings.putAll(siteSettingsManager.loadSettings(targetProfileId))

        // 4. Launch the PWA Tab
        val currentPwa = pwaTab.value

        // Prevent reloading if we already spun up this PWA
        if (currentPwa != null && (currentPwa.currentURL.startsWith(url) || url.startsWith(
                currentPwa.currentURL
            ))
        ) {
            return
        }

        val newTab = Tab(
            profileId = currentProfileId,
            currentURL = url,
            state = TabState.ACTIVE,
        )

        geckoManager.getSession(newTab) // Boot the engine
        pwaTab.value = newTab // Set it as the active standalone app
    }

    //endregion
    // region Profile Logic
    val profiles = mutableStateListOf<Profile>().apply {
        addAll(profileManager.loadProfiles())
    }

    val activeProfileId = mutableStateOf(profileManager.getActiveProfileId())

    val currentProfileId: String
        get() = if (isStandaloneMode.value && pwaProfileId.value.isNotEmpty()) pwaProfileId.value else activeProfileId.value

    // --- ON-THE-FLY SYNC ---
    private var globalPrefs: SharedPreferences? = null
    private var currentProfilePrefs: SharedPreferences? = null
    private var syncJob: Job? = null // The debounce tracker

    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            // DEBOUNCE: Cancel the previous job if the user is still actively dragging a slider!
            syncJob?.cancel()
            syncJob = viewModelScope.launch(Dispatchers.IO) {
                // Wait 300ms for the user to finish dragging/typing before we do heavy disk reads
                delay(1000.milliseconds)

                // Do the heavy lifting on a background thread so the UI never drops a frame
                val newSettings = loadSettingsFromPrefs(currentProfileId)
                val newSiteSettings = siteSettingsManager.loadSettings(currentProfileId)

                // Push the fresh data to the UI on the Main thread
                withContext(Dispatchers.Main) {
                    _browserSettings.value = newSettings
                    geckoManager.setAdBlockEnabled(newSettings.isAdBlockEnabled)

                    siteSettings.clear()
                    siteSettings.putAll(newSiteSettings)
                }
            }
        }

    private fun setupPrefsListener(profileId: String) {
        val context = getApplication<Application>()

        globalPrefs?.unregisterOnSharedPreferenceChangeListener(prefsListener)
        globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
        globalPrefs?.registerOnSharedPreferenceChangeListener(prefsListener)

        // Listen to Profile Prefs (AdBlock, Theme, etc.)
        currentProfilePrefs?.unregisterOnSharedPreferenceChangeListener(prefsListener)
        currentProfilePrefs =
            context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)
        currentProfilePrefs?.registerOnSharedPreferenceChangeListener(prefsListener)
    }


    fun switchProfile(newProfileId: String) {
        if (activeProfileId.value == newProfileId) return

        if (inspectingAppId.longValue != 0L) inspectingAppId.longValue = 0L

        // identify active tab and keep all media-playing tabs alive across profile switch
        val currentActiveTabId = activeTab?.id
        val allowBackground = _browserSettings.value.isEnabledBackgroundPlayback

        // persist live tab states into per-tab files and manage ram
        val memoryUsage = _browserSettings.value.memoryUsage

        tabs.forEach { tab ->
            geckoManager.flushSessionStateIfOpen(tab.id)
            geckoManager.saveTabStateOffMainThread(tab.id)

            val isProtectedMedia = allowBackground && geckoManager.isTabProtectedMedia(tab.id)
            if (isProtectedMedia) {
                geckoManager.ensureMediaSessionsActive()
            } else {
                when (memoryUsage) {
                    0 -> {
                        loadingTabIds.remove(tab.id)
                        geckoManager.closeSession(tab)
                    }

                    1 -> {
                        if (tab.id == currentActiveTabId) {
                            geckoManager.pauseSessionIfExists(tab.id)
                        } else {
                            loadingTabIds.remove(tab.id)
                            geckoManager.closeSession(tab)
                        }
                    }

                    2 -> {
                        geckoManager.pauseSessionIfExists(tab.id)
                    }
                }
            }
        }

        if (!isPipIsolatedMode.value) {
            tabManager.saveTabs(activeProfileId.value, tabs.toList(), _activeTabIndex.value)
            tabManager.saveRecentlyClosedTabsSync(activeProfileId.value, recentlyClosedTabs.toList())
        }

        // reset domain tracking so switching profiles does not copy across profiles
        lastObservedTabId = null
        lastObservedDomain = null
        lastObservedSharpMode = SharpMode.ROUND

        // preserve current profile mode in cache before switching away
        otherProfileMediaModes[activeProfileId.value] = _browserSettings.value.mediaControlMode
        otherProfileMediaModes.remove(newProfileId)

        // update profile id
        activeProfileId.value = newProfileId
        profileManager.saveActiveProfileId(newProfileId)
        setupPrefsListener(newProfileId)

        // reload settings
        _browserSettings.value = loadSettingsFromPrefs(newProfileId)
        geckoManager.setAdBlockEnabled(_browserSettings.value.isAdBlockEnabled)

        recentlyClosedTabs.clear()
        recentlyClosedTabs.addAll(tabManager.loadRecentlyClosedTabs(newProfileId))
        trimRecentlyClosedHistory(forceSave = false)

        // 6. Reload auxiliary data (Apps, History, Settings)
        apps.clear()
        apps.addAll(appManager.loadApps(newProfileId))

        visitedUrlMap.clear()
        visitedUrlMap.putAll(visitedUrlManager.loadUrlMap(newProfileId))

        siteSettings.clear()
        siteSettings.putAll(siteSettingsManager.loadSettings(newProfileId))

        // reload tabs for the new profile
        val loadedTabs = tabManager.loadTabs(newProfileId, null)
        tabs.clear()
        tabs.addAll(loadedTabs)

        _activeTabIndex.value = tabManager.getActiveTabIndex(newProfileId).coerceAtLeast(0)
        activeTab?.id?.let { reclaimPipTabIfActive(it) }
        geckoManager.activeTabId = activeTab?.id
        enforceLiveSessionLimit()
        prewarmTabStatesOffMainThread(tabs.toList())

        // force ui to update session and reflect the newly active tab's loading state
        sessionRefreshTrigger.intValue++
        syncActiveTabLoadingState()
        notifySettingsProviderChanged()
    }


    fun createNewProfile(name: String = "new profile") {
        // Default to: (Active Profile Index) + 1
        val targetIndex =
            (profiles.indexOfFirst { it.id == activeProfileId.value }.coerceAtLeast(0) + 1)

        val newProfile = Profile(
            id = "profile_${System.currentTimeMillis()}",
            name = name
        )

        // Ensure the index is within valid bounds (0 to current size)
        val safeIndex = targetIndex.coerceIn(0, profiles.size)

        // Insert at the specific index
        profiles.add(safeIndex, newProfile)

        profileManager.saveProfiles(profiles)

        val currentSettings = _browserSettings.value
        saveSettingsToPrefs(newProfile.id, currentSettings)


        // Switch to the newly created profile immediately
        switchProfile(newProfile.id)
    }

    fun renameProfile(newName: String) {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return // Optional: prevent empty names

        val currentId = activeProfileId.value
        val currentIndex = profiles.indexOfFirst { it.id == currentId }

        if (currentIndex != -1) {
            // 1. Update the profile in memory (triggers UI recomposition)
            profiles[currentIndex] = profiles[currentIndex].copy(name = trimmedName)

            // 2. Save the updated list to disk
            profileManager.saveProfiles(profiles)
        }
    }

    fun moveInspectedTabToNextProfile() {
        val tabToMove = currentInspectingTab ?: return
        reclaimPipTabIfActive(tabToMove.id)
        if (geckoManager.consumeTabReclaimedFromPip(tabToMove.id) != null) {
            geckoManager.peekSession(tabToMove.id)?.takeIf { it.isOpen }?.exitFullScreen()
        }
        val currentProfileIdStr = activeProfileId.value

        // 1. Determine Target Profile
        val targetProfileId: String
        if (profiles.size <= 1) {
            // Case: Only 1 profile exists. Create a new one.
            val newProfile = Profile(
                id = "profile_${System.currentTimeMillis()}",
                name = "${application.getString(R.string.placeholder_profile)} ${profiles.size + 1}"
            )
            profiles.add(newProfile)
            profileManager.saveProfiles(profiles)
            targetProfileId = newProfile.id
        } else {
            // Case: Multiple profiles. Find the next one in the list (circular).
            val currentIndex = profiles.indexOfFirst { it.id == currentProfileIdStr }
            val nextIndex = (currentIndex + 1) % profiles.size
            targetProfileId = profiles[nextIndex].id
        }

        val targetTabs = tabManager.loadTabs(targetProfileId, null).toMutableList()
        geckoManager.flushSessionStateIfOpen(tabToMove.id)
        val liveState = geckoManager.getSessionStateString(tabToMove.id)
            ?: tabToMove.savedState
            ?: tabManager.loadTabState(tabToMove.id)

        val newTabId = System.currentTimeMillis()
        if (liveState != null) {
            tabManager.saveTabStateSync(newTabId, liveState)
        }
        tabManager.deleteTabState(tabToMove.id)

        val newTabForTarget = tabToMove.copy(
            profileId = targetProfileId,
            id = newTabId,
            savedState = liveState,
            state = TabState.ACTIVE
        )

        // Deactivate whatever was previously active in the target profile
        for (i in targetTabs.indices) {
            if (targetTabs[i].state == TabState.ACTIVE) {
                targetTabs[i] = targetTabs[i].copy(state = TabState.BACKGROUND)
            }
        }

        targetTabs.add(newTabForTarget)
        val newTargetActiveIndex = targetTabs.lastIndex

        // Save Target to Disk
        tabManager.saveTabs(targetProfileId, targetTabs, newTargetActiveIndex)

        // 3. Remove from Current Profile (Memory Operation)
        val indexToRemove = tabs.indexOf(tabToMove)
        if (indexToRemove != -1) {
            val wasActive = (indexToRemove == _activeTabIndex.value)

            loadingTabIds.remove(tabToMove.id)
            geckoManager.closeSession(tabToMove)

            // Remove from list
            tabs.removeAt(indexToRemove)

            // Safely adjust Active Index for the current profile to prevent OutOfBounds crashes
            if (tabs.isEmpty()) {
                val defaultTab = Tab(
                    profileId = currentProfileIdStr,
                    currentURL = DefaultSettingValues.URL,
                    state = TabState.ACTIVE
                )
                tabs.add(defaultTab)
                _activeTabIndex.value = 0
            } else {
                if (wasActive) {
                    // Moving the active tab: focus the one to its left
                    val nextActiveIndex = (indexToRemove - 1).coerceAtLeast(0)
                    _activeTabIndex.value = nextActiveIndex
                    tabs[nextActiveIndex] = tabs[nextActiveIndex].copy(state = TabState.ACTIVE)
                } else if (indexToRemove < _activeTabIndex.value) {
                    // Moving a background tab to the left of the active tab: shift the index down
                    _activeTabIndex.value -= 1
                }
            }
        }

        // 4. Perform Switch
        // This wipes memory and reloads the target profile from disk
        switchProfile(targetProfileId)

        // 5. Cleanup UI
        // CRITICAL: Point the UI to the newly loaded tab's actual ID (which is now the activeTab)
        updateUI { it.copy(inspectingTabId = activeTab?.id, isTabDataPanelVisible = false) }
    }

    fun deleteProfile() {
        // Prevent deleting if it's the only profile left
        if (profiles.size <= 1) return

        val idToDelete = activeProfileId.value
        val currentIndex = profiles.indexOfFirst { it.id == idToDelete }

        if (currentIndex == -1) return // Safety check if not found

        // --- Clean up local apps that belong exclusively to this profile ---
        // 1. Read live in-memory apps if deleting active profile, otherwise load from disk
        val appsInDeletedProfile = if (idToDelete == activeProfileId.value) apps.toList() else appManager.loadApps(idToDelete)

        // 2. Extract slugs from all OTHER remaining profiles
        val otherProfiles = profiles.filter { it.id != idToDelete }
        val slugsInOtherProfiles = otherProfiles
            .flatMap { appManager.loadApps(it.id) }
            .filter { it.url.startsWith("local://", ignoreCase = true) }
            .map {
                it.url.removePrefix("local://apps/")
                    .removePrefix("local://")
                    .removeSuffix("/index.html")
                    .removeSuffix("/index.htm")
                    .trim('/')
            }.toSet()

        val context = getApplication<Application>()
        val appsDir = File(context.filesDir, "apps")

        // 3. Delete only if the slug does not exist in ANY other profile
        appsInDeletedProfile.forEach { app ->
            if (app.url.startsWith("local://", ignoreCase = true)) {
                val slug = app.url.removePrefix("local://apps/")
                    .removePrefix("local://")
                    .removeSuffix("/index.html")
                    .removeSuffix("/index.htm")
                    .trim('/')

                if (!slugsInOtherProfiles.contains(slug)) {
                    val htmlFile = File(appsDir, "$slug.html")
                    val iconFile = File(appsDir, "${slug}_icon.png")

                    if (htmlFile.exists()) htmlFile.delete()
                    if (iconFile.exists()) iconFile.delete()

                    recordDeletedAppSlug(slug)
                    Log.i("DeleteProfile", "Deleted local app: $slug.html")
                }
            }
        }

        val targetIndex = if (currentIndex > 0) currentIndex - 1 else 1
        val profileIdToSwitchTo = profiles[targetIndex].id

        // close all live sessions and delete state files of the deleted profile
        tabs.toList().forEach { tab ->
            loadingTabIds.remove(tab.id)
            geckoManager.closeSession(tab)
            geckoManager.clearSavedState(tab.id)
        }
        tabManager.loadRecentlyClosedTabs(idToDelete).forEach { closedTab ->
            geckoManager.clearSavedState(closedTab.id)
        }
        tabManager.clearRecentlyClosedTabs(idToDelete)

        // wipe the container data from geckoview
        geckoManager.wipeProfileData(idToDelete)

        // 2. Remove from list and save
        profiles.removeAt(currentIndex)
        profileManager.saveProfiles(profiles)

        // 3. Switch to the newly determined profile
        switchProfile(profileIdToSwitchTo)
    }

    // endregion
    //region Gecko
    fun handleExternalIntent(activity: Activity, url: String) {
        if (url.isBlank()) return

        try {
            val intent: Intent
            val isIntentScheme = url.startsWith("intent://")

            if (isIntentScheme) {
                try {
                    intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    // Security: Do not allow the target app to access your browser's components
                    intent.addCategory(Intent.CATEGORY_BROWSABLE)
                    intent.component = null
                    intent.selector = null
                } catch (_: Exception) {
                    //Log.e("Intent", "Bad intent URI: $url", e)
                    return
                }
            } else {
                // Standard schemes (mailto, tel, market)
                intent = Intent(Intent.ACTION_VIEW, url.toUri())
            }

            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            // --- THE FIX: Try to launch immediately ---
            // Don't check resolveActivity() first. It returns null on Android 11+
            // unless you declare <queries> in Manifest. Just try to start it.
            try {
                activity.startActivity(intent)
                return // Success! We are done.
            } catch (_: ActivityNotFoundException) {
                // App not installed. Now we handle the fallback.
            }

            // --- FALLBACK LOGIC (Only runs if startActivity failed) ---
            if (isIntentScheme) {
                val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                if (!fallbackUrl.isNullOrEmpty()) {
                    // 1. Load Fallback URL (Mobile Website)
                    activeTab?.let { tab ->
                        val session = geckoManager.getSession(tab)
                        session.loadUri(fallbackUrl)
                    }
                } else {
                    // 2. Open Play Store
                    val pack = intent.`package`
                    if (!pack.isNullOrEmpty()) {
                        val marketIntent =
                            Intent(Intent.ACTION_VIEW, "market://details?id=$pack".toUri())
                        marketIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            activity.startActivity(marketIntent)
                        } catch (_: Exception) {
                            //Log.e("Intent", "Play Store not found", e)
                        }
                    }
                }
            } else {
                showCustomNotification(application.getString(R.string.toast_no_app_to_open_link))
            }

        } catch (_: Exception) {
            //Log.e("Intent", "Failed to handle intent", e)
        }
    }

    //endregion
    //region Browser Settings
    private val _browserSettings = MutableStateFlow(loadSettingsFromPrefs(activeProfileId.value))
    val browserSettings = _browserSettings.asStateFlow()

    private fun loadSettingsFromPrefs(profileId: String): BrowserSettings {
        val context = getApplication<Application>()
        // 1. Global Preferences (Always shared)
        val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
        // 2. Profile-specific Preferences
        val profilePrefs =
            context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)

        // Fallback for migration (if the profile doesn't exist yet, pull from global)
        val prefsToUse = if (profilePrefs.contains("default_url")) profilePrefs else globalPrefs
        val d = DefaultSettingValues

        val rawOptionsOrder =
            prefsToUse.getString("options_order", d.OPTIONS_ORDER) ?: d.OPTIONS_ORDER
        val rawSettingsOrder =
            prefsToUse.getString("settings_order", d.SETTINGS_ORDER) ?: d.SETTINGS_ORDER

        val allSavedTokens = (rawOptionsOrder.split(",") + rawSettingsOrder.split(","))
            .filter { it.isNotBlank() }
            .toSet()

        // place move panel button first in options panel by default for existing installs
        val finalOptionsOrder = if (BrowserOption.MOVE_PANEL.name !in allSavedTokens) {
            if (rawOptionsOrder.isBlank()) BrowserOption.MOVE_PANEL.name
            else "${BrowserOption.MOVE_PANEL.name},$rawOptionsOrder"
        } else {
            rawOptionsOrder
        }

        val missingTokens = BrowserOption.entries
            .map { it.name }
            .filter { it !in allSavedTokens && it != BrowserOption.MOVE_PANEL.name }

        val finalSettingsOrder = if (missingTokens.isNotEmpty()) {
            val updated = rawSettingsOrder.split(",").filter { it.isNotBlank() }.toMutableList()
            updated.addAll(missingTokens)
            updated.joinToString(",")
        } else {
            rawSettingsOrder
        }
        val isFirstAppLoad = globalPrefs.getBoolean("is_first_app_load", true)
        val isFirstSplitLoad = globalPrefs.getBoolean("is_first_split_load", true)
        val isFirstFloatLoad = globalPrefs.getBoolean("is_first_float_load", true)
        val hardwareCornerRadius = globalPrefs.getFloat("hardware_corner_radius", d.CORNER_RADIUS)
        val floatCornerRadius = globalPrefs.getFloat("float_corner_radius", d.CORNER_RADIUS)
        val splitCornerRadius = globalPrefs.getFloat("split_corner_radius", d.CORNER_RADIUS)

        // migrate legacy built-in corner radii into display and mode map
        val rawRadiiJson = globalPrefs.getString("display_corner_radii_json", null)
        val displayCornerRadii = if (rawRadiiJson != null) {
            try {
                jsonParser.decodeFromString<Map<String, Float>>(rawRadiiJson)
            } catch (_: Exception) {
                emptyMap()
            }
        } else {
            buildMap {
                put(BrowserSettings.cornerRadiusKey(0, WindowMode.FULLSCREEN), hardwareCornerRadius)
                put(BrowserSettings.cornerRadiusKey(0, WindowMode.SPLIT), splitCornerRadius)
                put(BrowserSettings.cornerRadiusKey(0, WindowMode.FLOAT), floatCornerRadius)
            }
        }

        val savedConfiguredKeys = globalPrefs.getStringSet("configured_corner_radius_keys", null)
        val configuredCornerRadiusKeys = if (savedConfiguredKeys != null) {
            savedConfiguredKeys.toSet()
        } else {
            buildSet {
                if (!isFirstAppLoad) add(BrowserSettings.cornerRadiusKey(0, WindowMode.FULLSCREEN))
                if (!isFirstSplitLoad) add(BrowserSettings.cornerRadiusKey(0, WindowMode.SPLIT))
                if (!isFirstFloatLoad) add(BrowserSettings.cornerRadiusKey(0, WindowMode.FLOAT))
            }
        }
        return BrowserSettings(
            // global settings shared across all profiles
            isFirstAppLoad = isFirstAppLoad,
            isFirstSplitLoad = isFirstSplitLoad,
            isFirstFloatLoad = isFirstFloatLoad,
            padding = globalPrefs.getFloat("padding", d.PADDING),
            currentCornerRadius = globalPrefs.getFloat("current_corner_radius", d.CORNER_RADIUS),
            hardwareCornerRadius = hardwareCornerRadius,
            floatCornerRadius = floatCornerRadius,
            splitCornerRadius = splitCornerRadius,
            displayCornerRadii = displayCornerRadii,
            configuredCornerRadiusKeys = configuredCornerRadiusKeys,

            singleLineHeight = globalPrefs.getFloat("single_line_height", d.SINGLE_LINE_HEIGHT),
            maxListHeight = globalPrefs.getFloat("max_list_height", d.MAX_LIST_HEIGHT),
            memoryUsage = globalPrefs.getInt("memory_usage", d.MEMORY_USAGE),
            backSquareY = globalPrefs.getFloat("back_square_y", 1f),
            backSquareX = globalPrefs.getFloat("back_square_x", 1f),

            isTabsPanelLock = globalPrefs.getBoolean("is_tabs_panel_lock", true),
            isLandscapeUrlBarOnRight = globalPrefs.getBoolean("is_landscape_url_bar_on_right", false),




            // --- PROFILE-SPECIFIC SETTINGS ---
            defaultUrl = prefsToUse.getString("default_url", d.URL) ?: d.URL,
            animationSpeed = prefsToUse.getFloat("animation_speed", d.ANIMATION_SPEED),
            sharpMode = if (prefsToUse.contains("sharp_mode")) {
                prefsToUse.getInt("sharp_mode", d.SHARP_MODE)
            } else {
                if (prefsToUse.getBoolean("is_sharp_mode", false)) SharpMode.SHARP.ordinal else SharpMode.ROUND.ordinal
            },
            cursorContainerSize = prefsToUse.getFloat(
                "cursor_container_size",
                d.CURSOR_CONTAINER_SIZE
            ),
            cursorPointerSize = prefsToUse.getFloat("cursor_pointer_size", d.CURSOR_POINTER_SIZE),
            cursorTrackingSpeed = prefsToUse.getFloat(
                "cursor_tracking_speed",
                d.CURSOR_TRACKING_SPEED
            ),
            showSuggestions = prefsToUse.getBoolean("show_suggestions", d.SHOW_SUGGESTIONS),
            closedTabHistorySize = prefsToUse.getFloat(
                "closed_tab_history_size",
                d.CLOSED_TAB_HISTORY_SIZE
            ),
            backSquareIdleOpacity = prefsToUse.getFloat(
                "back_square_idle_opacity",
                d.BACK_SQUARE_IDLE_OPACITY
            ),
            searchEngine = prefsToUse.getInt("search_engine", d.SEARCH_ENGINE),
            isFullscreenMode = prefsToUse.getBoolean("is_fullscreen_mode", d.IS_FULLSCREEN_MODE),
            highlightColor = prefsToUse.getInt("highlight_color", d.HIGHLIGHT_COLOR),
            isAdBlockEnabled = prefsToUse.getBoolean("is_ad_block_enabled", d.IS_AD_BLOCK_ENABLED),
            isDesktopMode = prefsToUse.getBoolean("is_desktop_mode", d.IS_DESKTOP_MODE),
            optionsOrder = finalOptionsOrder,
            settingsOrder = finalSettingsOrder,
            hiddenOptions = prefsToUse.getString("hidden_options", d.HIDDEN_OPTIONS)
                ?: d.HIDDEN_OPTIONS,
            mediaControlMode = if (prefsToUse.contains("media_control_mode")) {
                prefsToUse.getInt("media_control_mode", d.MEDIA_CONTROL_MODE)
            } else {
                if (prefsToUse.getBoolean("is_enabled_media_control", false)) {
                    MediaControlMode.ONE_HAND.ordinal
                } else {
                    MediaControlMode.NONE.ordinal
                }
            },
            isEnabledMediaControl = (if (prefsToUse.contains("media_control_mode")) {
                prefsToUse.getInt("media_control_mode", d.MEDIA_CONTROL_MODE)
            } else {
                if (prefsToUse.getBoolean("is_enabled_media_control", false)) 1 else 0
            }) != MediaControlMode.NONE.ordinal,
            mediaSeekStep = prefsToUse.getFloat("media_seek_step", d.MEDIA_SEEK_STEP).coerceIn(1f, 60f),
            pipActions = prefsToUse.getString("pip_actions", d.PIP_ACTIONS) ?: d.PIP_ACTIONS,
            isEnabledOutSync = prefsToUse.getBoolean("is_enabled_out_sync", d.IS_ENABLED_OUT_SYNC),
            isEnabledImmersiveWebview = prefsToUse.getBoolean("is_enabled_immersive_webview", d.IS_ENABLED_IMMERSIVE_WEBVIEW),
            isEnabledConfirmation = prefsToUse.getBoolean("is_enabled_confirmation", d.IS_ENABLED_CONFIRMATION),
            isEnabledBackgroundPlayback = prefsToUse.getBoolean("is_enabled_background_playback", d.IS_ENABLED_BACKGROUND_PLAYBACK),
            isEnabledMaterialYou = prefsToUse.getBoolean("is_enabled_material_you", d.IS_ENABLED_MATERIAL_YOU),




            // Settings that don't have constants yet (or are dynamic)
            isGuideModeEnabled = prefsToUse.getBoolean("is_guide_mode_enabled", true),
        )
    }

    fun updateSettings(mutation: (BrowserSettings) -> BrowserSettings) {
        _browserSettings.update(mutation)
        // Persist the resulting value after the update for the CURRENT active profile
        saveSettingsToPrefs(currentProfileId, _browserSettings.value)
        geckoManager.notifyThemeChanged()

    }

    fun updateField(field: BrowserSettingField, value: Any) {
        updateSettings { current ->
            when (field) {
                BrowserSettingField.CORNER_RADIUS -> {
                    val newRadius = value as Float
                    val displayId = activeDisplayId.intValue
                    val mode = _uiState.value.windowMode
                    val key = BrowserSettings.cornerRadiusKey(displayId, mode)
                    val updatedRadii = current.displayCornerRadii.toMutableMap().apply {
                        put(key, newRadius)
                    }
                    when {
                        displayId == 0 && mode == WindowMode.FULLSCREEN -> current.copy(
                            hardwareCornerRadius = newRadius,
                            currentCornerRadius = newRadius,
                            displayCornerRadii = updatedRadii
                        )
                        displayId == 0 && mode == WindowMode.FLOAT -> current.copy(
                            floatCornerRadius = newRadius,
                            currentCornerRadius = newRadius,
                            displayCornerRadii = updatedRadii
                        )
                        displayId == 0 && mode == WindowMode.SPLIT -> current.copy(
                            splitCornerRadius = newRadius,
                            currentCornerRadius = newRadius,
                            displayCornerRadii = updatedRadii
                        )
                        else -> current.copy(
                            currentCornerRadius = newRadius,
                            displayCornerRadii = updatedRadii
                        )
                    }
                }
                BrowserSettingField.PADDING -> current.copy(padding = value as Float)
                BrowserSettingField.ANIMATION_SPEED -> current.copy(animationSpeed = value as Float)
                BrowserSettingField.CURSOR_CONTAINER_SIZE -> current.copy(cursorContainerSize = value as Float)
                BrowserSettingField.CURSOR_TRACKING_SPEED -> current.copy(cursorTrackingSpeed = value as Float)
                BrowserSettingField.BACK_SQUARE_OPACITY -> current.copy(backSquareIdleOpacity = value as Float)
                BrowserSettingField.DEFAULT_URL -> current.copy(defaultUrl = value as String)
                BrowserSettingField.CLOSED_TAB_HISTORY_SIZE -> current.copy(closedTabHistorySize = value as Float)
                BrowserSettingField.MAX_LIST_HEIGHT -> current.copy(maxListHeight = value as Float)
                BrowserSettingField.SINGLE_LINE_HEIGHT -> current.copy(singleLineHeight = value as Float)
                BrowserSettingField.SEARCH_ENGINE -> {
                    val index = when (value) {
                        is Float -> value.toInt()
                        is Int -> value
                        else -> current.searchEngine
                    }
                    current.copy(searchEngine = index)
                }

                BrowserSettingField.HIGHLIGHT_COLOR -> {
                    val color = when (value) {
                        is Int -> value
                        is Long -> value.toInt()
                        else -> current.highlightColor
                    }
                    current.copy(highlightColor = color)
                }

                BrowserSettingField.AD_BLOCK_ENABLED -> {
                    val isEnabled = value as Boolean
                    geckoManager.setAdBlockEnabled(isEnabled)

                    activeTab?.let { tab ->
                        geckoManager.getSession(tab).reload()
                    }

                    current.copy(isAdBlockEnabled = isEnabled)
                }

                BrowserSettingField.GUIDE_MODE -> current.copy(isGuideModeEnabled = value as Boolean)
                BrowserSettingField.MEMORY_USAGE -> {
                    val index = when (value) {
                        is Float -> value.toInt()
                        is Int -> value
                        else -> current.memoryUsage
                    }
                    geckoManager.trimToLimit(index, activeTab?.id)
                    current.copy(memoryUsage = index)
                }

                BrowserSettingField.INFO -> current
                BrowserSettingField.OPTIONS_ORDER -> current.copy(optionsOrder = value as String)
                BrowserSettingField.SETTINGS_ORDER -> current.copy(settingsOrder = value as String)
                BrowserSettingField.HIDDEN_OPTIONS -> current.copy(hiddenOptions = value as String)
                BrowserSettingField.MEDIA_SEEK_STEP -> {
                    val step = (value as Float).coerceIn(1f, 60f)
                    geckoManager.mediaSeekStepSeconds = step.toDouble()
                    current.copy(mediaSeekStep = step)
                }
                BrowserSettingField.PIP_ACTIONS -> current.copy(pipActions = value as String)
            }
        }
        if (field == BrowserSettingField.CLOSED_TAB_HISTORY_SIZE) {
            trimRecentlyClosedHistory(forceSave = false)
        }
    }

    fun resetSettings() {
        updateSettings {
            val d = DefaultSettingValues
            it.copy(
                padding = d.PADDING,
                currentCornerRadius = d.CORNER_RADIUS,
                singleLineHeight = d.SINGLE_LINE_HEIGHT,
                maxListHeight = d.MAX_LIST_HEIGHT,
                defaultUrl = d.URL,
                showSuggestions = d.SHOW_SUGGESTIONS,
                animationSpeed = d.ANIMATION_SPEED,
                sharpMode = d.SHARP_MODE,
                isDesktopMode = d.IS_DESKTOP_MODE,
                cursorContainerSize = d.CURSOR_CONTAINER_SIZE,
                cursorPointerSize = d.CURSOR_POINTER_SIZE,
                cursorTrackingSpeed = d.CURSOR_TRACKING_SPEED,
                backSquareIdleOpacity = d.BACK_SQUARE_IDLE_OPACITY,
                highlightColor = d.HIGHLIGHT_COLOR,
                isAdBlockEnabled = d.IS_AD_BLOCK_ENABLED,
                isFullscreenMode = d.IS_FULLSCREEN_MODE,
                closedTabHistorySize = d.CLOSED_TAB_HISTORY_SIZE,
                searchEngine = d.SEARCH_ENGINE,
                optionsOrder = d.OPTIONS_ORDER,
                settingsOrder = d.SETTINGS_ORDER,
                hiddenOptions = d.HIDDEN_OPTIONS,
                mediaControlMode = d.MEDIA_CONTROL_MODE,
                isEnabledMediaControl = false,
                mediaSeekStep = d.MEDIA_SEEK_STEP,
                pipActions = d.PIP_ACTIONS,
                isEnabledOutSync = d.IS_ENABLED_OUT_SYNC,
                isEnabledImmersiveWebview = d.IS_ENABLED_IMMERSIVE_WEBVIEW,
                memoryUsage = d.MEMORY_USAGE,
                isEnabledConfirmation = d.IS_ENABLED_CONFIRMATION,
                isEnabledBackgroundPlayback = d.IS_ENABLED_BACKGROUND_PLAYBACK,
                isEnabledMaterialYou = d.IS_ENABLED_MATERIAL_YOU
            )
        }
        trimRecentlyClosedHistory(forceSave = false)
    }

    private fun saveSettingsToPrefs(profileId: String, settings: BrowserSettings) {
        val context = getApplication<Application>()
        val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
        val profilePrefs =
            context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)

        // --- Save GLOBAL Settings ---
        globalPrefs.edit().apply {
            putBoolean("is_first_app_load", settings.isFirstAppLoad)
            putBoolean("is_first_split_load", settings.isFirstSplitLoad)
            putBoolean("is_first_float_load", settings.isFirstFloatLoad)
            putInt("active_display_id", activeDisplayId.intValue)
            putFloat("padding", settings.padding)
            putFloat("current_corner_radius", settings.currentCornerRadius)
            putFloat("hardware_corner_radius", settings.hardwareCornerRadius)
            putFloat("float_corner_radius", settings.floatCornerRadius)
            putFloat("split_corner_radius", settings.splitCornerRadius)
            putString("display_corner_radii_json", jsonParser.encodeToString(settings.displayCornerRadii))
            putStringSet("configured_corner_radius_keys", settings.configuredCornerRadiusKeys.toSet())
            putFloat("single_line_height", settings.singleLineHeight)
            putFloat("max_list_height", settings.maxListHeight)
            putInt("memory_usage", settings.memoryUsage)
            putFloat("back_square_x", settings.backSquareX)
            putFloat("back_square_y", settings.backSquareY)
            putBoolean("is_tabs_panel_lock", settings.isTabsPanelLock)
            putBoolean("is_landscape_url_bar_on_right", settings.isLandscapeUrlBarOnRight)
            apply()
        }

        // --- Save PROFILE-SPECIFIC Settings ---
        profilePrefs.edit().apply {
            putString("default_url", settings.defaultUrl)
            putFloat("animation_speed", settings.animationSpeed)
            putInt("sharp_mode", settings.sharpMode)
            putFloat("cursor_container_size", settings.cursorContainerSize)
            putFloat("cursor_pointer_size", settings.cursorPointerSize)
            putFloat("cursor_tracking_speed", settings.cursorTrackingSpeed)
            putBoolean("show_suggestions", settings.showSuggestions)
            putFloat("closed_tab_history_size", settings.closedTabHistorySize)

            putFloat("back_square_idle_opacity", settings.backSquareIdleOpacity)
            putInt("search_engine", settings.searchEngine)
            putBoolean("is_fullscreen_mode", settings.isFullscreenMode)
            putInt("highlight_color", settings.highlightColor)
            putBoolean("is_ad_block_enabled", settings.isAdBlockEnabled)
            putBoolean("is_guide_mode_enabled", settings.isGuideModeEnabled)
            putBoolean("is_desktop_mode", settings.isDesktopMode)
            putInt("media_control_mode", settings.mediaControlMode)
            putBoolean("is_enabled_media_control", settings.mediaControlMode != MediaControlMode.NONE.ordinal)
            putFloat("media_seek_step", settings.mediaSeekStep)
            putString("pip_actions", settings.pipActions)
            putBoolean("is_enabled_out_sync", settings.isEnabledOutSync)
            putBoolean("is_enabled_immersive_webview", settings.isEnabledImmersiveWebview)
            putBoolean("is_enabled_confirmation", settings.isEnabledConfirmation)
            putBoolean("is_enabled_background_playback", settings.isEnabledBackgroundPlayback)
            putBoolean("is_enabled_material_you", settings.isEnabledMaterialYou)
            putString("options_order", settings.optionsOrder)
            putString("settings_order", settings.settingsOrder)
            putString("hidden_options", settings.hiddenOptions)
            apply()
        }
        notifySettingsProviderChanged()
    }

    private fun notifySettingsProviderChanged() {
        val context = getApplication<Application>()
        val uri = "content://${context.packageName}.settingsprovider/design".toUri()
        context.contentResolver.notifyChange(uri, null)
    }



    //endregion
    //region UI State
    private val _uiState = MutableStateFlow(
        BrowserUIState(
            isSettingsPanelVisible = _browserSettings.value.isFirstAppLoad
        )
    )
    val uiState = _uiState.asStateFlow()

    /**
     * Generic update function.
     * Usage in Compose: viewModel.updateUI { it.copy(isUrlBarVisible = false) }
     */
    fun updateUI(mutation: (BrowserUIState) -> BrowserUIState) {
        _uiState.update(mutation)
    }

    //    /**
//     * Helper to save current panel state before entering "Search Mode" (Focusing URL bar)
//     */
//    fun saveCurrentPanelState() {
//        val current = _uiState.value
//        val snapshot = PanelVisibilityState(
//            options = false, // Assuming options panel isn't part of this main state yet
//            tabs = current.isTabsPanelVisible,
//            downloads = current.isDownloadPanelVisible,
//            tabData = current.isTabDataPanelVisible,
//            nav = current.isNavPanelVisible
//        )
//        updateUI { it.copy(savedPanelState = snapshot) }
//    }
//
//    /**
//     * Helper to restore panel state (e.g. when clicking out of URL bar without searching)
//     */
//    fun restorePanelState() {
//        val saved = _uiState.value.savedPanelState
//        if (saved != null) {
//            updateUI {
//                it.copy(
//                    isTabsPanelVisible = saved.tabs,
//                    isDownloadPanelVisible = saved.downloads,
//                    isTabDataPanelVisible = saved.tabData,
//                    isNavPanelVisible = saved.nav,
//                    savedPanelState = null // Clear after restore
//                )
//            }
//        }
//    }
    //endregion


    //region Sync Logic

    private fun extractAppAssetSlug(url: String, iconUrl: String): String? {
        if (url.startsWith("local://apps/", ignoreCase = true)) {
            return url.removePrefix("local://apps/")
                .removeSuffix("/index.html")
                .removeSuffix("/index.htm")
                .trim('/')
                .takeIf { it.isNotBlank() }
        }
        if (iconUrl.contains("/apps/") && iconUrl.endsWith("_icon.png")) {
            return iconUrl.substringAfterLast("/apps/")
                .removeSuffix("_icon.png")
                .takeIf { it.isNotBlank() }
        }
        return null
    }

    // uploads active on-device apps and custom local png icons to google drive on io thread
    private suspend fun syncLocalAppsToDriveOnIO(token: String) {
        val context = getApplication<Application>()
        val appsDir = File(context.filesDir, "apps")
        if (!appsDir.exists()) return

        val activeSlugs = profileManager.loadProfiles()
            .flatMap { appManager.loadApps(it.id) }
            .mapNotNull { extractAppAssetSlug(it.url, it.iconUrl) }
            .toSet()

        val driveFileManager = marcinlowercase.a.core.manager.DriveFileManager()

        appsDir.listFiles()?.forEach { file ->
            val fileName = file.name
            try {
                // Upload HTML code files only if pinned in at least one profile
                if (fileName.endsWith(".html")) {
                    val slug = fileName.removeSuffix(".html")
                    if (activeSlugs.contains(slug)) {
                        val htmlContent = file.readText()
                        driveFileManager.saveText(token, slug, "index.html", htmlContent, "text/html")
                    }
                }
                // Upload icon image files only if pinned in at least one profile
                else if (fileName.endsWith("_icon.png")) {
                    val slug = fileName.removeSuffix("_icon.png")
                    if (activeSlugs.contains(slug)) {
                        val iconBytes = file.readBytes()
                        val iconBase64 = android.util.Base64.encodeToString(iconBytes, android.util.Base64.NO_WRAP)
                        driveFileManager.saveText(token, slug, "icon.png", iconBase64, "image/png")
                    }
                }
            } catch (e: Exception) {
                Log.e("DriveSync", "Failed to upload local app asset: $fileName", e)
            }
        }
    }

    // Downloads missing .html code and icons from Google Drive into filesDir/apps on IO thread
    private suspend fun pullCloudAppsToDiskOnIO(token: String, cloudData: SyncPayload) {
        val context = getApplication<Application>()
        val appsDir = File(context.filesDir, "apps").apply { if (!exists()) mkdirs() }
        val driveFileManager = marcinlowercase.a.core.manager.DriveFileManager()

        val deletedSlugs = getDeletedAppSlugs()

        cloudData.profiles.forEach { profile ->
            profile.pinnedApps.forEach { app ->
                val isLocalWebApp = app.url.startsWith("local://apps/", ignoreCase = true)
                val slug = extractAppAssetSlug(app.url, app.iconUrl) ?: return@forEach

                // skip downloading if deleted locally
                if (deletedSlugs.contains(slug)) return@forEach

                if (isLocalWebApp) {
                    val localHtmlFile = File(appsDir, "$slug.html")
                    if (!localHtmlFile.exists()) {
                        val cloudCode = driveFileManager.readText(token, slug, "index.html")
                        if (!cloudCode.isNullOrBlank() && !cloudCode.startsWith("ERROR")) {
                            localHtmlFile.writeText(cloudCode)
                        }
                    }
                }

                // pull missing custom png icon for both local apps and regular pinned sites
                val localIconFile = File(appsDir, "${slug}_icon.png")
                if (!localIconFile.exists()) {
                    val cloudIconBase64 = driveFileManager.readText(token, slug, "icon.png")
                    if (!cloudIconBase64.isNullOrBlank() && !cloudIconBase64.startsWith("ERROR")) {
                        try {
                            val bytes = android.util.Base64.decode(cloudIconBase64, android.util.Base64.DEFAULT)
                            localIconFile.writeBytes(bytes)
                        } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    // PUSH RECONCILIATION: Finds any app folders on Google Drive that were deleted locally and permanently deletes them
    private suspend fun deleteOrphanedDriveAppFoldersOnIO(token: String) {
        try {
            val allLocalSlugs = profileManager.loadProfiles().flatMap { appManager.loadApps(it.id) }
                .mapNotNull { extractAppAssetSlug(it.url, it.iconUrl) }
                .toSet()

            val service = com.google.api.services.drive.Drive.Builder(
                com.google.api.client.http.javanet.NetHttpTransport(),
                com.google.api.client.json.gson.GsonFactory.getDefaultInstance()
            ) { request ->
                request.headers.authorization = "Bearer $token"
            }.setApplicationName("browser").build()

            val folderList = service.files().list()
                .setQ("mimeType = 'application/vnd.google-apps.folder' and trashed = false")
                .setFields("files(id, name)")
                .execute()

            folderList.files?.forEach { folder ->
                val folderName = folder.name
                // If this is an app folder that was deleted locally, delete it from Google Drive
                if (folderName != null && !allLocalSlugs.contains(folderName) && folderName != "the_browser_of_oo1_studio") {
                    try {
                        service.files().delete(folder.id).execute()
                        Log.i("DriveSync", "Permanently deleted orphan app folder from Drive: $folderName")
                    } catch (e: Exception) {
                        Log.e("DriveSync", "Failed to delete orphan folder: $folderName", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("DriveSync", "Failed to reconcile orphaned Drive folders", e)
        }
    }

    val driveSyncManager = marcinlowercase.a.core.manager.DriveSyncManager(application)
    val userEmail = mutableStateOf(driveSyncManager.getSavedEmail())

    // Callback holder in case Google requires Drive Scope Consent
    var pendingDriveAuthResolution = mutableStateOf<androidx.activity.result.IntentSenderRequest?>(null)
    private var pendingActionAfterAuth: (() -> Unit)? = null

    fun isLoggedIn(): Boolean {
        return userEmail.value.isNotBlank()
    }

    fun getLoggedInEmail(): String {
        return userEmail.value.ifBlank { "Unknown User" }
    }

    fun logout() {
        driveSyncManager.signOut {
            userEmail.value = ""
            showCustomNotification(getApplication<Application>().getString(R.string.desc_logout))
        }
    }

    fun onSignInSuccess(email: String) {
        userEmail.value = email
        showCustomNotification(getApplication<Application>().getString(R.string.ui_login_successful))
        updateUI { it.copy(isSyncPanelVisible = true) }
    }

    fun onDriveAuthResult(token: String?) {
        if (token != null) {
            pendingActionAfterAuth?.invoke()
        } else {
            setSyncLoading(false)
            showCustomNotification(getApplication<Application>().getString(R.string.ui_sync_failed))
        }
        pendingActionAfterAuth = null
    }

    private fun executeWithDriveToken(action: suspend (accessToken: String) -> Unit) {
        driveSyncManager.getDriveAccessToken(
            onResolutionRequired = { intentSenderRequest ->
                pendingActionAfterAuth = {
                    val savedToken = driveSyncManager.getSavedAccessToken()
                    if (savedToken != null) {
                        viewModelScope.launch(Dispatchers.IO) {
                            try {
                                action(savedToken)
                            } finally {
                                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                                    setSyncLoading(false)
                                }
                            }
                        }
                    } else {
                        setSyncLoading(false)
                    }
                }
                pendingDriveAuthResolution.value = intentSenderRequest
            },
            onSuccess = { token ->
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        action(token)
                    } finally {
                        withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                            setSyncLoading(false)
                        }
                    }
                }
            },
            onFailure = {
                setSyncLoading(false)
                showCustomNotification(getApplication<Application>().getString(R.string.ui_sync_failed))
            }
        )
    }

    fun toggleProfileSync(profileId: String) {
        val index = profiles.indexOfFirst { it.id == profileId }
        if (index != -1) {
            val updated = profiles[index].copy(isSyncEnabled = !profiles[index].isSyncEnabled)
            profiles[index] = updated
            profileManager.saveProfiles(profiles)
        }
    }

    // Runs on Dispatchers.IO
    private fun buildSyncPayloadOnIO(): SyncPayload {
        val allProfiles = profileManager.loadProfiles()

        val syncProfiles = allProfiles.filter { it.isSyncEnabled }.map { profile ->
            val apps = appManager.loadApps(profile.id).map { app ->
                AppSyncDTO(id = app.id, label = app.label, url = app.url, iconUrl = app.iconUrl)
            }
            val historyMap = visitedUrlManager.loadUrlMap(profile.id)
            val historyList = historyMap.map { VisitedUrlSyncDTO(url = it.key, title = it.value) }
            val settingsObj = loadSettingsFromPrefs(profile.id)
            val settingsJsonString = jsonParser.encodeToString(settingsObj)
            val siteSettingsList = siteSettingsManager.loadSettings(profile.id).values
                .filter { it.sharpMode != null || it.isDesktopMode }
                .map {
                    SiteSettingSyncDTO(
                        domain = it.domain,
                        sharpMode = it.sharpMode,
                        isDesktopMode = it.isDesktopMode
                    )
                }

            ProfileSyncDTO(
                id = profile.id,
                name = profile.name,
                settings = settingsJsonString,
                pinnedApps = apps,
                visitedUrls = historyList,
                siteSettings = siteSettingsList
            )
        }

        return SyncPayload(
            timestamp = System.currentTimeMillis(),
            profiles = syncProfiles
        )
    }

    // --- MANUAL SYNC ACTIONS (GOOGLE DRIVE) ---

    fun triggerManualPush() {
        val context = getApplication<Application>()
        setSyncLoading(true)

        executeWithDriveToken { token ->
            // 1. Reconcile deletions: permanently remove apps from Google Drive that were deleted locally
            deleteOrphanedDriveAppFoldersOnIO(token)

            // 2. Upload remaining local .html apps and icons to Google Drive
            syncLocalAppsToDriveOnIO(token)

            // 3. Heavy operations happen on background IO thread
            val payload = buildSyncPayloadOnIO()
            // Guard: Don't push an empty payload if user unchecked all profiles
            if (payload.profiles.isEmpty()) {
                withContext(Dispatchers.Main) {
                    setSyncLoading(false)
                    showCustomNotification("No profiles selected for sync")
                }
                return@executeWithDriveToken
            }

            val jsonString = jsonParser.encodeToString(payload)
            val success = driveSyncManager.uploadToDrive(token, jsonString)

            withContext(Dispatchers.Main) {
                setSyncLoading(false)
                if (success) {
                    showCustomNotification(context.getString(R.string.ui_sync_successful))
                } else {
                    showCustomNotification(context.getString(R.string.ui_sync_failed))
                }
            }
        }
    }

    fun triggerManualPull() {
        val context = getApplication<Application>()
        setSyncLoading(true)

        executeWithDriveToken { token ->
            val jsonString = driveSyncManager.downloadFromDrive(token)

            if (!jsonString.isNullOrBlank()) {
                try {
                    val cloudData = jsonParser.decodeFromString<SyncPayload>(jsonString)

                    if (cloudData.profiles.isEmpty()) {
                        withContext(Dispatchers.Main) {
                            setSyncLoading(false)
                            showCustomNotification(context.getString(R.string.ui_cloud_empty))
                        }
                        return@executeWithDriveToken
                    }

                    // Clear local tombstones so Pull acts as a complete cloud restore
                    clearDeletedAppSlugs()

                    // Download missing .html code and icons from Drive on IO thread
                    pullCloudAppsToDiskOnIO(token, cloudData)

                    // directly restore on main without withMutableSnapshot
                    withContext(Dispatchers.Main) {
                        restoreFromCloud(cloudData, isMerge = false)
                        setSyncLoading(false)
                        showCustomNotification(context.getString(R.string.ui_sync_successful))
                    }
                } catch (e: Exception) {
                    Log.e("BrowserSync", "Pull failed", e)
                    withContext(Dispatchers.Main) {
                        setSyncLoading(false)
                        showCustomNotification(context.getString(R.string.ui_sync_failed))
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    setSyncLoading(false)
                    showCustomNotification(context.getString(R.string.ui_cloud_empty))
                }
            }
        }
    }



    // Preserves cloud apps in Google Drive so Merge never deletes other devices' apps
    private fun buildMergedSyncPayloadOnIO(cloudData: SyncPayload): SyncPayload {
        val allProfiles = profileManager.loadProfiles()
        val syncProfiles = allProfiles.filter { it.isSyncEnabled }.map { profile ->
            val localApps = appManager.loadApps(profile.id).map { app ->
                AppSyncDTO(id = app.id, label = app.label, url = app.url, iconUrl = app.iconUrl)
            }

            // Find matching cloud profile and preserve its apps on Drive
            val cloudProfile = cloudData.profiles.find { it.id == profile.id }
            val mergedAppsList = localApps.toMutableList()
            val existingUrls = localApps.map { it.url }.toSet()

            cloudProfile?.pinnedApps?.forEach { cloudApp ->
                if (!existingUrls.contains(cloudApp.url)) {
                    mergedAppsList.add(cloudApp)
                }
            }

            val historyMap = visitedUrlManager.loadUrlMap(profile.id)
            val historyList = historyMap.map { VisitedUrlSyncDTO(url = it.key, title = it.value) }
            val settingsObj = loadSettingsFromPrefs(profile.id)
            val settingsJsonString = jsonParser.encodeToString(settingsObj)
            val siteSettingsList = siteSettingsManager.loadSettings(profile.id).values
                .filter { it.sharpMode != null || it.isDesktopMode }
                .map {
                    SiteSettingSyncDTO(
                        domain = it.domain,
                        sharpMode = it.sharpMode,
                        isDesktopMode = it.isDesktopMode
                    )
                }

            ProfileSyncDTO(
                id = profile.id,
                name = profile.name,
                settings = settingsJsonString,
                pinnedApps = mergedAppsList,
                visitedUrls = historyList,
                siteSettings = siteSettingsList
            )
        }

        return SyncPayload(
            timestamp = System.currentTimeMillis(),
            profiles = syncProfiles
        )
    }

    fun triggerSmartMerge() {
        val context = getApplication<Application>()
        setSyncLoading(true)

        executeWithDriveToken { token ->
            val jsonString = driveSyncManager.downloadFromDrive(token)

            if (!jsonString.isNullOrBlank()) {
                try {
                    val cloudData = jsonParser.decodeFromString<SyncPayload>(jsonString)

                    // download missing app files and png icons before updating ui
                    pullCloudAppsToDiskOnIO(token, cloudData)

                    withContext(Dispatchers.Main) {
                        restoreFromCloud(cloudData, isMerge = true)
                    }

                    // 2. Upload any new local apps to Google Drive (non-destructive)
                    syncLocalAppsToDriveOnIO(token)

                    // 3. Upload merged super-state preserving cloud apps
                    val mergedPayload = buildMergedSyncPayloadOnIO(cloudData)
                    val mergedJsonString = jsonParser.encodeToString(mergedPayload)
                    val pushSuccess = driveSyncManager.uploadToDrive(token, mergedJsonString)

                    withContext(Dispatchers.Main) {
                        setSyncLoading(false)
                        if (pushSuccess) {
                            showCustomNotification(context.getString(R.string.ui_sync_successful))
                        } else {
                            showCustomNotification(context.getString(R.string.ui_sync_failed))
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        setSyncLoading(false)
                        showCustomNotification(context.getString(R.string.ui_sync_failed))
                    }
                }
            } else {
                // cloud empty: upload local data
                val localPayload = buildSyncPayloadOnIO()
                val localJsonString = jsonParser.encodeToString(localPayload)
                val pushSuccess = driveSyncManager.uploadToDrive(token, localJsonString)

                withContext(Dispatchers.Main) {
                    setSyncLoading(false)
                    if (pushSuccess) {
                        showCustomNotification(context.getString(R.string.ui_sync_successful))
                    } else {
                        showCustomNotification(context.getString(R.string.ui_sync_failed))
                    }
                }
            }
        }
    }

    fun triggerDeleteAccount() {
        val context = getApplication<Application>()
        setSyncLoading(true)

        executeWithDriveToken { token ->
            val success = driveSyncManager.deleteFromDrive(token)
            withContext(Dispatchers.Main) {
                setSyncLoading(false)
                if (success) {
                    logout()
                    showCustomNotification(context.getString(R.string.ui_account_deleted))
                } else {
                    showCustomNotification(context.getString(R.string.ui_sync_failed))
                }
            }
        }
    }

    // --- HELPER LOGIC ---

    private fun wipeAllLocalData() {
        val context = getApplication<Application>()
        // 1. Wipe global lists
        context.getSharedPreferences("BrowserProfiles", Context.MODE_PRIVATE).edit { clear() }
        context.getSharedPreferences("BrowserHistory", Context.MODE_PRIVATE).edit { clear() }
        context.getSharedPreferences("BrowserApps", Context.MODE_PRIVATE).edit { clear() }
        context.getSharedPreferences("BrowserSiteSettings", Context.MODE_PRIVATE).edit { clear() }

        // 2. Wipe specific settings and tabs for all existing profiles
        profiles.forEach { profile ->
            context.getSharedPreferences("BrowserPrefs_${profile.id}", Context.MODE_PRIVATE).edit { clear() }
            context.getSharedPreferences("BrowserTabs", Context.MODE_PRIVATE).edit {
                remove("tabs_list_json_${profile.id}")
                remove("active_tab_index_${profile.id}")
            }
        }

        // 3. Clear RAM structures
        profiles.clear()
        visitedUrlMap.clear()
        apps.clear()
        siteSettings.clear()
    }

    private fun restoreFromCloud(cloudData: SyncPayload, isMerge: Boolean) {
        if (cloudData.profiles.isEmpty()) return

        // 1. Profiles List Union
        val localProfileIds = profiles.map { it.id }.toSet()
        val newProfiles = cloudData.profiles.map {
            Profile(id = it.id, name = it.name)
        }

        if (!isMerge) {
            profiles.clear()
            profiles.addAll(newProfiles)
            profileManager.saveProfiles(profiles)
        } else {
            val mergedProfiles = profiles.toMutableList()
            newProfiles.forEach { cp ->
                if (!localProfileIds.contains(cp.id)) {
                    mergedProfiles.add(cp)
                }
            }
            profiles.clear()
            profiles.addAll(mergedProfiles)
            profileManager.saveProfiles(profiles)
        }

        // 2. Loop through cloud profiles and apply Data
        cloudData.profiles.forEach { cloudProfile ->
            // Settings: Cloud profile settings win, but Local global settings are protected!
            try {
                val cloudSettings = jsonParser.decodeFromString<BrowserSettings>(cloudProfile.settings)

                // Read the device's current settings so we know its physical/global configuration
                val localSettings = loadSettingsFromPrefs(cloudProfile.id)

                // Merge them: Keep cloud profile settings, but preserve ALL local global settings
                val safeMergedSettings = cloudSettings.copy(
                    isFirstAppLoad = localSettings.isFirstAppLoad,
                    isFirstSplitLoad = localSettings.isFirstSplitLoad,
                    isFirstFloatLoad = localSettings.isFirstFloatLoad,
                    padding = localSettings.padding,
                    currentCornerRadius = localSettings.currentCornerRadius,
                    hardwareCornerRadius = localSettings.hardwareCornerRadius,
                    floatCornerRadius = localSettings.floatCornerRadius,
                    splitCornerRadius = localSettings.splitCornerRadius,
                    displayCornerRadii = localSettings.displayCornerRadii,
                    configuredCornerRadiusKeys = localSettings.configuredCornerRadiusKeys,
                    singleLineHeight = localSettings.singleLineHeight,
                    maxListHeight = localSettings.maxListHeight,
                    memoryUsage = localSettings.memoryUsage,
                    backSquareX = localSettings.backSquareX,
                    backSquareY = localSettings.backSquareY,
                    isLandscapeUrlBarOnRight = localSettings.isLandscapeUrlBarOnRight
                )

                // Save to disk
                saveSettingsToPrefs(cloudProfile.id, safeMergedSettings)
            } catch (e: Exception) {
                Log.e("BrowserSync", "Failed to parse cloud settings", e)
            }

            // History: Union
            cloudProfile.visitedUrls.forEach { urlDto ->
                visitedUrlManager.addUrl(cloudProfile.id, urlDto.url, urlDto.title)
            }

            // Apps: Union
            val localApps = if (isMerge) appManager.loadApps(cloudProfile.id).toMutableList() else mutableListOf()
            val localAppUrls = localApps.map { it.url }.toSet()

            val deletedSlugs = if (isMerge) getDeletedAppSlugs() else emptySet()

            val appsDir = File(getApplication<Application>().filesDir, "apps")
            cloudProfile.pinnedApps.forEach { cloudApp ->
                val slug = extractAppAssetSlug(cloudApp.url, cloudApp.iconUrl)
                val isDeletedLocally = slug != null && deletedSlugs.contains(slug)

                if (!isDeletedLocally && !localAppUrls.contains(cloudApp.url)) {
                    // remap local icon file path to this device's filesDir
                    val resolvedIconUrl = if (cloudApp.iconUrl.contains("/apps/") &&
                        cloudApp.iconUrl.endsWith("_icon.png") &&
                        slug != null
                    ) {
                        android.net.Uri.fromFile(File(appsDir, "${slug}_icon.png")).toString()
                    } else {
                        cloudApp.iconUrl
                    }
                    localApps.add(
                        App(
                            id = cloudApp.id,
                            label = cloudApp.label,
                            url = cloudApp.url,
                            iconUrl = resolvedIconUrl
                        )
                    )
                }
            }
            appManager.saveApps(cloudProfile.id, localApps)

            // sync per-site sharp mode and desktop mode while preserving device permissions
            val localSiteMap = siteSettingsManager.loadSettings(cloudProfile.id)
            if (!isMerge) {
                val iter = localSiteMap.entries.iterator()
                while (iter.hasNext()) {
                    val entry = iter.next()
                    if (entry.value.permissionDecisions.isEmpty()) {
                        iter.remove()
                    } else {
                        entry.setValue(entry.value.copy(sharpMode = null, isDesktopMode = false))
                    }
                }
            }
            cloudProfile.siteSettings.forEach { cloudSite ->
                val existing = localSiteMap[cloudSite.domain]
                if (existing == null) {
                    localSiteMap[cloudSite.domain] = SiteSettings(
                        domain = cloudSite.domain,
                        isDesktopMode = cloudSite.isDesktopMode,
                        sharpMode = cloudSite.sharpMode
                    )
                } else {
                    val mergedSharp = if (isMerge) {
                        existing.sharpMode ?: cloudSite.sharpMode
                    } else {
                        cloudSite.sharpMode
                    }
                    val mergedDesktop = if (isMerge) {
                        existing.isDesktopMode || cloudSite.isDesktopMode
                    } else {
                        cloudSite.isDesktopMode
                    }
                    localSiteMap[cloudSite.domain] = existing.copy(
                        sharpMode = mergedSharp,
                        isDesktopMode = mergedDesktop
                    )
                }
            }
            siteSettingsManager.saveSettings(cloudProfile.id, localSiteMap)
        }

        lastObservedTabId = null
        lastObservedDomain = null
        lastObservedSharpMode = SharpMode.ROUND

        // refresh ram so the ui instantly updates without restarting
        val currentActiveId = activeProfileId.value

        val targetProfileId = if (isMerge) {
            currentActiveId // Merge never deletes profiles, so the current one is always safe
        } else {
            // PULL: Check if the profile the user was just using exists in the downloaded cloud data
            val existsInCloud = newProfiles.any { it.id == currentActiveId }
            if (existsInCloud) {
                currentActiveId // Keep them in their current profile!
            } else {
                newProfiles.firstOrNull()?.id ?: currentActiveId // Fallback to the first cloud profile
            }
        }

        if (activeProfileId.value == targetProfileId) {
            // Force current profile reload since files changed under its feet
            _browserSettings.value = loadSettingsFromPrefs(targetProfileId)
            geckoManager.setAdBlockEnabled(_browserSettings.value.isAdBlockEnabled)
            apps.clear()
            apps.addAll(appManager.loadApps(targetProfileId))
            visitedUrlMap.clear()
            visitedUrlMap.putAll(visitedUrlManager.loadUrlMap(targetProfileId))
            siteSettings.clear()
            siteSettings.putAll(siteSettingsManager.loadSettings(targetProfileId))
            sessionRefreshTrigger.intValue++ // Tells Gecko to refresh
        } else {
            switchProfile(targetProfileId)
        }
    }

    //endregion
    //region Tab logic

    val tabs = mutableStateListOf<Tab>()
    val recentlyClosedTabs = mutableStateListOf<Tab>()

    private val _activeTabIndex = MutableStateFlow(0)
    val activeTabIndex = _activeTabIndex.asStateFlow()

    val activeTab: Tab?
        get() = if (isStandaloneMode.value) pwaTab.value else tabs.getOrNull(_activeTabIndex.value)
    private var isInitialized = false
    private var lastTabId = 0L

    private fun nextUniqueTabId(): Long {
        val now = System.currentTimeMillis()
        lastTabId = maxOf(now, lastTabId + 1)
        return lastTabId
    }

    private fun prewarmTabStatesOffMainThread(tabsToWarm: List<Tab>) {
        val snapshot = tabsToWarm.map { it.id to it.savedState }
        viewModelScope.launch(Dispatchers.IO) {
            snapshot.forEach { (tabId, inlineState) ->
                geckoManager.prewarmTabStateIfMissing(tabId, inlineState)
            }
        }
    }

    private var pendingTrimJob: Job? = null

    private fun enforceLiveSessionLimit() {
        val activeId = activeTab?.id ?: return
        geckoManager.touchAndTrimSessions(activeId, _browserSettings.value.memoryUsage)
    }

    private fun scheduleLiveSessionTrim() {
        pendingTrimJob?.cancel()
        val activeId = activeTab?.id ?: return
        geckoManager.touchSession(activeId)
        val mem = _browserSettings.value.memoryUsage
        if (geckoManager.sessionPoolSize > geckoManager.maxSessionsFor(mem, true) + 2) {
            geckoManager.trimToLimit(mem, activeId)
        } else {
            pendingTrimJob = viewModelScope.launch {
                // let flushSessionState IPC complete for leaving tab before evicting
                delay(120.milliseconds)
                geckoManager.trimToLimit(_browserSettings.value.memoryUsage, activeTab?.id)
            }
        }
    }

    private fun saveRecentlyClosedTabs() {
        if (!isStandaloneMode.value && !isPipIsolatedMode.value) {
            tabManager.saveRecentlyClosedTabsAsync(activeProfileId.value, recentlyClosedTabs.toList())
        }
    }

    private fun trimRecentlyClosedHistory(forceSave: Boolean = true) {
        val limit = _browserSettings.value.closedTabHistorySize.toInt().coerceAtLeast(0)
        var trimmed = false
        while (recentlyClosedTabs.size > limit) {
            val dropped = recentlyClosedTabs.removeAt(0)
            geckoManager.clearSavedState(dropped.id)
            trimmed = true
        }
        if (forceSave || trimmed) {
            saveRecentlyClosedTabs()
        }
    }

    private fun snapshotStateBeforeClose(tab: Tab) {
        if (isPipIsolatedMode.value) {
            geckoManager.unmarkPipIsolatedTab(tab.id)
            geckoManager.closeSession(tab)
            return
        }
        if (geckoManager.peekSession(tab.id) != null) {
            geckoManager.flushAndCloseSession(tab)
        } else if (geckoManager.getSessionState(tab.id) != null) {
            geckoManager.saveTabStateOffMainThread(tab.id, clearFromCacheAfterWrite = true)
        } else {
            val fallbackStr = tab.savedState ?: tabManager.loadTabState(tab.id)
            if (fallbackStr != null) {
                tabManager.saveTabStateAsync(tab.id, fallbackStr)
            }
            geckoManager.clearStateCacheEntry(tab.id)
        }
    }

    private val tabStateSaveJobs = mutableMapOf<Long, Job>()

    fun scheduleSaveTabState(tabId: Long) {
        tabStateSaveJobs[tabId]?.cancel()
        tabStateSaveJobs[tabId] = viewModelScope.launch {
            delay(400.milliseconds)
            geckoManager.saveTabStateOffMainThread(tabId)
        }
    }

    fun flushLiveTabStatesToDisk() {
        saveJob?.cancel()
        saveJob = null
        tabStateSaveJobs.values.forEach { it.cancel() }
        tabStateSaveJobs.clear()
        if (!isStandaloneMode.value && !isPipIsolatedMode.value) {
            if (tabs.isNotEmpty()) {
                tabManager.saveTabs(
                    activeProfileId.value,
                    tabs.toList(),
                    _activeTabIndex.value,
                    commit = false
                )
            }
            tabManager.saveRecentlyClosedTabsAsync(
                activeProfileId.value,
                recentlyClosedTabs.toList()
            )
        }
        geckoManager.flushStateCacheOffMainThread()
    }

    fun detachOtherTabsForNewInstance(
        preferredVideoTabId: Long? = null,
        hasIncomingIntentUrl: Boolean = false
    ) {
        if (isStandaloneMode.value || isPipIsolatedMode.value) return
        val videoTab = preferredVideoTabId?.let { id -> tabs.find { it.id == id } }
            ?: activeTab
            ?: return
        val videoIndex = tabs.indexOfFirst { it.id == videoTab.id }.coerceAtLeast(0)
        val profileId = videoTab.profileId

        saveJob?.cancel()
        saveJob = null
        profileManager.saveActiveProfileId(profileId)

        val transientMap = mutableMapOf<Long, marcinlowercase.a.MainActivity.TabTransientSnapshot>()
        tabs.forEach { tab ->
            transientMap[tab.id] = marcinlowercase.a.MainActivity.TabTransientSnapshot(
                canGoBack = tab.canGoBack,
                canGoForward = tab.canGoForward,
                errorState = tab.errorState
            )
            if (tab.id != videoTab.id) {
                tabStateSaveJobs.remove(tab.id)?.cancel()
                loadingTabIds.remove(tab.id)
                geckoManager.flushAndPersistTabState(tab.id)
                geckoManager.pauseSessionIfExists(tab.id)
            }
        }
        marcinlowercase.a.MainActivity.storePendingTabTransientStates(transientMap)

        val newInstanceTabs = tabs.map { it.copy(state = TabState.BACKGROUND) }.toMutableList()
        if (newInstanceTabs.size > 1) {
            val nextActiveIndex = if (videoIndex < newInstanceTabs.lastIndex) videoIndex + 1 else videoIndex - 1
            newInstanceTabs[nextActiveIndex] = newInstanceTabs[nextActiveIndex].copy(state = TabState.ACTIVE)
            tabManager.saveTabs(profileId, newInstanceTabs, nextActiveIndex, commit = false)
        } else if (hasIncomingIntentUrl) {
            tabManager.saveTabs(profileId, newInstanceTabs, 0, commit = false)
        } else {
            val defaultUrl = _browserSettings.value.defaultUrl.ifBlank { "about:blank" }
            val fallbackTab = Tab(
                id = nextUniqueTabId(),
                profileId = profileId,
                currentURL = defaultUrl,
                state = TabState.ACTIVE
            )
            newInstanceTabs.add(fallbackTab)
            tabManager.saveTabs(profileId, newInstanceTabs, 1, commit = false)
        }

        tabManager.saveRecentlyClosedTabsAsync(profileId, recentlyClosedTabs.toList())
        recentlyClosedTabs.clear()

        isPipIsolatedMode.value = true
        geckoManager.registerPipIsolatedTab(videoTab.id)
        tabs.clear()
        tabs.add(videoTab.copy(state = TabState.ACTIVE))
        _activeTabIndex.value = 0
        updateUI { it.copy(inspectingTabId = videoTab.id) }
        syncActiveTabLoadingState()
    }

    private fun reclaimPipTabIfActive(tabId: Long) {
        if (isStandaloneMode.value || isPipIsolatedMode.value) return
        val reclaimed = marcinlowercase.a.MainActivity.reclaimPipTabFromOtherInstances(tabId) ?: return
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx != -1) {
            val latest = reclaimed.tab
            tabs[idx] = tabs[idx].copy(
                currentURL = latest.currentURL,
                currentTitle = latest.currentTitle,
                currentFaviconUrl = latest.currentFaviconUrl,
                faviconCache = latest.faviconCache,
                canGoBack = latest.canGoBack,
                canGoForward = latest.canGoForward,
                errorState = latest.errorState
            )
        }
        geckoManager.markTabReclaimedFromPip(tabId, reclaimed.wasPlaying)
    }

    fun syncExternalTabSnapshot(latest: Tab) {
        if (isStandaloneMode.value || isPipIsolatedMode.value) return
        val idx = tabs.indexOfFirst { it.id == latest.id }
        if (idx != -1) {
            val current = tabs[idx]
            tabs[idx] = current.copy(
                currentURL = latest.currentURL,
                currentTitle = latest.currentTitle,
                currentFaviconUrl = latest.currentFaviconUrl,
                faviconCache = latest.faviconCache,
                canGoBack = latest.canGoBack,
                canGoForward = latest.canGoForward,
                errorState = latest.errorState
            )
            saveTabs()
        }
    }

    fun releaseStateForMergeIntoPipInstance(): marcinlowercase.a.MainActivity.ReleasedBrowserState {
        saveJob?.cancel()
        saveJob = null
        tabStateSaveJobs.values.forEach { it.cancel() }
        tabStateSaveJobs.clear()

        val profileId = activeProfileId.value
        tabs.forEach { tab ->
            loadingTabIds.remove(tab.id)
            geckoManager.flushAndPersistTabState(tab.id)
            if (!geckoManager.isTabProtectedMedia(tab.id)) {
                geckoManager.pauseSessionIfExists(tab.id)
            }
        }
        val tabsSnapshot = tabs.toList()
        val closedSnapshot = recentlyClosedTabs.toList()
        tabManager.saveTabs(profileId, tabsSnapshot, _activeTabIndex.value, commit = false)
        tabManager.saveRecentlyClosedTabsAsync(profileId, closedSnapshot)

        return marcinlowercase.a.MainActivity.ReleasedBrowserState(
            profileId = profileId,
            tabs = tabsSnapshot,
            recentlyClosedTabs = closedSnapshot
        )
    }

    fun mergeFromFullBrowserInstance(releasedState: marcinlowercase.a.MainActivity.ReleasedBrowserState?) {
        if (!isPipIsolatedMode.value) return
        val videoTab = activeTab ?: return
        val targetProfileId = videoTab.profileId

        geckoManager.unmarkPipIsolatedTab(videoTab.id)
        isPipIsolatedMode.value = false
        profileManager.saveActiveProfileId(targetProfileId)

        val (sourceTabs, sourceClosed) = if (releasedState != null && releasedState.profileId == targetProfileId) {
            releasedState.tabs to releasedState.recentlyClosedTabs
        } else {
            tabManager.loadTabs(targetProfileId, null).toList() to
                tabManager.loadRecentlyClosedTabs(targetProfileId).toList()
        }

        val mergedTabs = sourceTabs.map { tab ->
            if (tab.id == videoTab.id) {
                videoTab.copy(state = TabState.ACTIVE)
            } else {
                tab.copy(state = TabState.BACKGROUND)
            }
        }.toMutableList()

        if (mergedTabs.none { it.id == videoTab.id }) {
            mergedTabs.add(videoTab.copy(state = TabState.ACTIVE))
        }

        val videoIndex = mergedTabs.indexOfFirst { it.id == videoTab.id }.coerceAtLeast(0)

        recentlyClosedTabs.clear()
        recentlyClosedTabs.addAll(sourceClosed)
        trimRecentlyClosedHistory(forceSave = false)

        tabs.clear()
        tabs.addAll(mergedTabs)
        _activeTabIndex.value = videoIndex

        geckoManager.activeTabId = videoTab.id
        enforceLiveSessionLimit()
        updateUI { it.copy(inspectingTabId = videoTab.id) }
        syncActiveTabLoadingState()
        tabManager.saveTabs(targetProfileId, tabs.toList(), videoIndex, commit = false)
        tabManager.saveRecentlyClosedTabsAsync(targetProfileId, recentlyClosedTabs.toList())
    }

    fun promoteFromIsolatedToFullBrowser() {
        if (!isPipIsolatedMode.value) return
        val existingTabs = tabs.toList()
        existingTabs.forEach { geckoManager.unmarkPipIsolatedTab(it.id) }
        isPipIsolatedMode.value = false

        val targetProfileId = profileManager.getActiveProfileId()
        if (activeProfileId.value != targetProfileId) {
            lastObservedTabId = null
            lastObservedDomain = null
            lastObservedSharpMode = SharpMode.ROUND
            otherProfileMediaModes[activeProfileId.value] = _browserSettings.value.mediaControlMode
            otherProfileMediaModes.remove(targetProfileId)
            activeProfileId.value = targetProfileId
            setupPrefsListener(targetProfileId)
            _browserSettings.value = loadSettingsFromPrefs(targetProfileId)
            geckoManager.setAdBlockEnabled(_browserSettings.value.isAdBlockEnabled)
            apps.clear()
            apps.addAll(appManager.loadApps(targetProfileId))
            visitedUrlMap.clear()
            visitedUrlMap.putAll(visitedUrlManager.loadUrlMap(targetProfileId))
            siteSettings.clear()
            siteSettings.putAll(siteSettingsManager.loadSettings(targetProfileId))
        }

        val loadedTabs = tabManager.loadTabs(targetProfileId, null)
        marcinlowercase.a.MainActivity.applyPendingTabTransientStates(loadedTabs)

        existingTabs.forEach { oldTab ->
            if (oldTab.profileId == targetProfileId && loadedTabs.none { it.id == oldTab.id }) {
                loadedTabs.add(oldTab.copy(state = TabState.BACKGROUND))
            } else if (loadedTabs.none { it.id == oldTab.id }) {
                geckoManager.closeSession(oldTab)
            }
        }

        recentlyClosedTabs.clear()
        recentlyClosedTabs.addAll(tabManager.loadRecentlyClosedTabs(targetProfileId))
        trimRecentlyClosedHistory(forceSave = false)

        tabs.clear()
        tabs.addAll(loadedTabs)
        val loadedActiveIndex = tabManager.getActiveTabIndex(targetProfileId)
            .coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        _activeTabIndex.value = loadedActiveIndex
        tabs.forEachIndexed { idx, tab ->
            tabs[idx] = tab.copy(state = if (idx == loadedActiveIndex) TabState.ACTIVE else TabState.BACKGROUND)
        }

        activeTab?.id?.let { reclaimPipTabIfActive(it) }
        geckoManager.activeTabId = activeTab?.id
        enforceLiveSessionLimit()
        prewarmTabStatesOffMainThread(tabs.toList())
        updateUI { it.copy(inspectingTabId = activeTab?.id) }
        sessionRefreshTrigger.intValue++
        syncActiveTabLoadingState()
        saveTabs()
    }

    val initializeTabs = { initialUrl: String? ->
        if (!isInitialized) {
            val loadedTabs = tabManager.loadTabs(activeProfileId.value, initialUrl)
            marcinlowercase.a.MainActivity.applyPendingTabTransientStates(loadedTabs)
            tabs.clear()
            tabs.addAll(loadedTabs)

            recentlyClosedTabs.clear()
            recentlyClosedTabs.addAll(tabManager.loadRecentlyClosedTabs(activeProfileId.value))
            trimRecentlyClosedHistory(forceSave = false)

            _activeTabIndex.value =
                tabManager.getActiveTabIndex(activeProfileId.value).coerceAtLeast(0)
            geckoManager.activeTabId = activeTab?.id

            isInitialized = true
            prewarmTabStatesOffMainThread(tabs.toList())

            val activeIdsSnapshot = tabs.map { it.id }
            val activeClosedIdsSnapshot = recentlyClosedTabs.map { it.id }
            val activeProfileSnapshot = activeProfileId.value
            val profilesSnapshot = profiles.toList()
            val protectedPipIds = geckoManager.getPipIsolatedTabIds()
            viewModelScope.launch(Dispatchers.IO) {
                val validIds = profilesSnapshot.flatMap { profile ->
                    val openIds = if (profile.id == activeProfileSnapshot) {
                        activeIdsSnapshot
                    } else {
                        tabManager.loadTabs(profile.id, null).map { it.id }
                    }
                    val closedIds = if (profile.id == activeProfileSnapshot) {
                        activeClosedIdsSnapshot
                    } else {
                        tabManager.loadRecentlyClosedTabs(profile.id).map { it.id }
                    }
                    openIds + closedIds
                }.toSet() + protectedPipIds
                tabManager.pruneOrphanTabStates(validIds)
            }
        }
    }

    val currentInspectingTab: Tab?
        get() = _uiState.value.inspectingTabId?.let { id ->
            tabs.find { it.id == id }
        }

    val selectTab = { newIndex: Int ->
        val currentIndex = _activeTabIndex.value

        if (newIndex != currentIndex && newIndex in tabs.indices) {
            // flush and persist leaving tab state before pausing or switching
            if (currentIndex in tabs.indices) {
                val oldTab = tabs[currentIndex]
                geckoManager.flushAndPersistTabState(oldTab.id)
                val isPlayingTab = _browserSettings.value.isEnabledBackgroundPlayback &&
                    geckoManager.isTabProtectedMedia(oldTab.id)
                if (!isPlayingTab) {
                    geckoManager.pauseSessionIfExists(oldTab.id)
                }
                tabs[currentIndex] = tabs[currentIndex].copy(state = TabState.BACKGROUND)
            }

            val newlyActiveId = tabs[newIndex].id
            reclaimPipTabIfActive(newlyActiveId)
            val needsReload = consumeTabNeedsReload(newlyActiveId)
            if (needsReload) {
                tabs[newIndex] = tabs[newIndex].copy(errorState = null)
                geckoManager.forceKillSession(newlyActiveId)
            }
            val existingSession = geckoManager.peekSession(newlyActiveId)
            val willColdOpenOrLoad = (existingSession == null || !existingSession.isOpen || needsReload) &&
                tabs[newIndex].currentURL.let { it.isNotBlank() && it != "about:blank" }
            if (willColdOpenOrLoad) {
                loadingTabIds[newlyActiveId] = true
            }
            tabs[newIndex] = tabs[newIndex].copy(state = TabState.ACTIVE)
            _activeTabIndex.value = newIndex

            geckoManager.activeTabId = newlyActiveId
            scheduleLiveSessionTrim()

            updateUI { it.copy(inspectingTabId = newlyActiveId) }

            syncActiveTabLoadingState()
            saveTabs()
        }
    }

    private val otherProfileMediaModes = mutableStateMapOf<String, Int>()

    fun getMediaControlModeForProfile(profileId: String): MediaControlMode {
        if (profileId == currentProfileId) {
            return _browserSettings.value.currentMediaControlMode()
        }
        val ordinal = otherProfileMediaModes.getOrPut(profileId) {
            val context = getApplication<Application>()
            val profilePrefs = context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)
            val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
            when {
                profilePrefs.contains("media_control_mode") ->
                    profilePrefs.getInt("media_control_mode", DefaultSettingValues.MEDIA_CONTROL_MODE)
                profilePrefs.contains("is_enabled_media_control") ->
                    if (profilePrefs.getBoolean("is_enabled_media_control", false)) MediaControlMode.ONE_HAND.ordinal else MediaControlMode.NONE.ordinal
                globalPrefs.contains("media_control_mode") ->
                    globalPrefs.getInt("media_control_mode", DefaultSettingValues.MEDIA_CONTROL_MODE)
                else -> DefaultSettingValues.MEDIA_CONTROL_MODE
            }
        }
        return MediaControlMode.entries.getOrElse(ordinal) { MediaControlMode.NONE }
    }

    fun toggleMediaControlModeForProfile(profileId: String, targetMode: MediaControlMode) {
        val currentMode = getMediaControlModeForProfile(profileId)
        val nextMode = if (currentMode == targetMode) MediaControlMode.NONE else targetMode

        if (profileId == currentProfileId) {
            updateSettings {
                it.copy(
                    mediaControlMode = nextMode.ordinal,
                    isEnabledMediaControl = nextMode != MediaControlMode.NONE
                )
            }
        } else {
            otherProfileMediaModes[profileId] = nextMode.ordinal
            val context = getApplication<Application>()
            val profilePrefs = context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)
            profilePrefs.edit {
                putInt("media_control_mode", nextMode.ordinal)
                putBoolean("is_enabled_media_control", nextMode != MediaControlMode.NONE)
            }
        }
    }

    fun jumpToActiveMediaTab() {
        val mediaTabId = geckoManager.getActiveMediaTabId() ?: return
        val indexInCurrent = tabs.indexOfFirst { it.id == mediaTabId }
        if (indexInCurrent != -1) {
            selectTab(indexInCurrent)
            return
        }

        val knownProfileId = geckoManager.activeMediaProfileId
        if (knownProfileId != null && profiles.any { it.id == knownProfileId }) {
            switchProfile(knownProfileId)
            val newIndex = tabs.indexOfFirst { it.id == mediaTabId }
            if (newIndex != -1) {
                selectTab(newIndex)
                return
            }
        }

        val targetProfile = profiles.firstOrNull { profile ->
            tabManager.loadTabs(profile.id, null).any { it.id == mediaTabId }
        }
        if (targetProfile != null) {
            switchProfile(targetProfile.id)
            val newIndex = tabs.indexOfFirst { it.id == mediaTabId }
            if (newIndex != -1) {
                selectTab(newIndex)
            }
        }
    }

    val handleNewSession = { engineId: Long, uri: String ->
        val parentDomain = siteSettingsManager.getDomain(activeTab?.currentURL)
            ?.takeIf { it.isNotBlank() && it != "about:blank" }
        val parentSharpMode = parentDomain?.let { siteSettings[it]?.currentSharpMode() } ?: SharpMode.ROUND
        val newDomain = siteSettingsManager.getDomain(uri)
            ?.takeIf { it.isNotBlank() && it != "about:blank" }
        if (newDomain != null && siteSettings[newDomain]?.sharpMode == null && parentSharpMode != SharpMode.ROUND) {
            val base = siteSettings[newDomain] ?: SiteSettings(domain = newDomain)
            siteSettings[newDomain] = base.copy(sharpMode = parentSharpMode.ordinal)
            siteSettingsManager.saveSettings(currentProfileId, siteSettings)
        }

        // deactivate current active tab unless playing background media
        val currentIndex = _activeTabIndex.value
        if (currentIndex in tabs.indices) {
            val oldTab = tabs[currentIndex]
            geckoManager.flushAndPersistTabState(oldTab.id)
            val isPlayingTab = _browserSettings.value.isEnabledBackgroundPlayback &&
                geckoManager.isTabProtectedMedia(oldTab.id)
            if (!isPlayingTab) {
                geckoManager.pauseSessionIfExists(oldTab.id)
            }
            tabs[currentIndex] = tabs[currentIndex].copy(state = TabState.BACKGROUND)
        }

        val newTab = Tab(
            profileId = currentProfileId,
            id = engineId,
            currentURL = uri,
            state = TabState.ACTIVE
        )

        val insertIndex = (currentIndex + 1).coerceIn(0, tabs.size)
        tabs.add(insertIndex, newTab)

        _activeTabIndex.value = insertIndex
        geckoManager.activeTabId = engineId
        scheduleLiveSessionTrim()

        updateUI { it.copy(inspectingTabId = newTab.id) }
        syncActiveTabLoadingState()
        saveTabs()
    }

    val reopenClosedTab = {
        if (recentlyClosedTabs.isNotEmpty()) {
            val tabToReopen = recentlyClosedTabs.removeAt(recentlyClosedTabs.lastIndex)

            val currentIndex = _activeTabIndex.value
            if (currentIndex in tabs.indices) {
                val oldTab = tabs[currentIndex]
                geckoManager.flushAndPersistTabState(oldTab.id)
                val isPlayingTab = _browserSettings.value.isEnabledBackgroundPlayback &&
                    geckoManager.isTabProtectedMedia(oldTab.id)
                if (!isPlayingTab) {
                    geckoManager.pauseSessionIfExists(oldTab.id)
                }
                tabs[currentIndex] = tabs[currentIndex].copy(state = TabState.BACKGROUND)
            }

            tabs.add(tabToReopen)

            val newIndex = tabs.lastIndex
            _activeTabIndex.value = newIndex
            tabs[newIndex] = tabs[newIndex].copy(state = TabState.ACTIVE)

            geckoManager.activeTabId = tabToReopen.id
            scheduleLiveSessionTrim()

            syncActiveTabLoadingState()
            saveRecentlyClosedTabs()
            saveTabs()
        }
    }

    val duplicateInspectedTab = {
        val originalTab = currentInspectingTab

        if (originalTab != null) {
            geckoManager.flushSessionStateIfOpen(originalTab.id)
            val liveState = geckoManager.getSessionStateString(originalTab.id)
                ?: originalTab.savedState
                ?: tabManager.loadTabState(originalTab.id)

            val clonedId = nextUniqueTabId()
            if (liveState != null) {
                tabManager.saveTabStateAsync(clonedId, liveState)
            }

            val clonedTab = originalTab.copy(
                id = clonedId,
                savedState = liveState,
                state = TabState.BACKGROUND
            )

            val originalIndex = tabs.indexOf(originalTab)
            val insertIndex = (originalIndex + 1).coerceIn(0, tabs.size)

            val currentIndex = _activeTabIndex.value
            if (currentIndex in tabs.indices) {
                val oldTab = tabs[currentIndex]
                geckoManager.flushAndPersistTabState(oldTab.id)
                val isPlayingTab = _browserSettings.value.isEnabledBackgroundPlayback &&
                    geckoManager.isTabProtectedMedia(oldTab.id)
                if (!isPlayingTab) {
                    geckoManager.pauseSessionIfExists(oldTab.id)
                }
                tabs[currentIndex] = tabs[currentIndex].copy(state = TabState.BACKGROUND)
            }

            tabs.add(insertIndex, clonedTab)
            _activeTabIndex.value = insertIndex
            tabs[insertIndex] = tabs[insertIndex].copy(state = TabState.ACTIVE)

            geckoManager.activeTabId = clonedTab.id
            scheduleLiveSessionTrim()

            updateUI { it.copy(isTabDataPanelVisible = false) }
            syncActiveTabLoadingState()
            saveTabs()
        }
    }

    val closeTabById = { idToClose: Long ->
        val tabToClose = tabs.find { it.id == idToClose }
        if (tabToClose != null) {
            val indexToClose = tabs.indexOf(tabToClose)
            val wasActive = (indexToClose == _activeTabIndex.value)

            if (!isPipIsolatedMode.value) {
                marcinlowercase.a.MainActivity.finishIsolatedPipWindowForTab(tabToClose.id)
            }
            tabStateSaveJobs.remove(tabToClose.id)?.cancel()
            loadingTabIds.remove(tabToClose.id)
            snapshotStateBeforeClose(tabToClose)
            geckoManager.closeSession(tabToClose)

            recentlyClosedTabs.add(tabToClose)
            trimRecentlyClosedHistory()

            tabs.removeAt(indexToClose)

            if (wasActive) {
                val nextIndex = (indexToClose - 1).coerceAtLeast(0)
                if (tabs.isNotEmpty()) {
                    _activeTabIndex.value = nextIndex
                    reclaimPipTabIfActive(tabs[nextIndex].id)
                    tabs[nextIndex] = tabs[nextIndex].copy(state = TabState.ACTIVE)
                }
            } else if (indexToClose < _activeTabIndex.value) {
                _activeTabIndex.value -= 1
            }

            geckoManager.activeTabId = activeTab?.id
            syncActiveTabLoadingState()
            saveTabs()
        }
    }

    val closeInspectedTab = { onExitApp: () -> Unit ->
        val tabToClose = currentInspectingTab
        if (tabToClose != null) {
            val indexToClose = tabs.indexOf(tabToClose)

            if (indexToClose != -1) {
                if (tabs.size > 1) {
                    if (!isPipIsolatedMode.value) {
                        marcinlowercase.a.MainActivity.finishIsolatedPipWindowForTab(tabToClose.id)
                    }
                    tabStateSaveJobs.remove(tabToClose.id)?.cancel()
                    loadingTabIds.remove(tabToClose.id)
                    snapshotStateBeforeClose(tabToClose)
                    geckoManager.closeSession(tabToClose)

                    recentlyClosedTabs.add(tabToClose)
                    trimRecentlyClosedHistory()

                    tabs.removeAt(indexToClose)

                    val wasActive = (indexToClose == _activeTabIndex.value)

                    if (wasActive) {
                        val nextTabIndex = (indexToClose - 1).coerceAtLeast(0)
                        _activeTabIndex.value = nextTabIndex
                        reclaimPipTabIfActive(tabs[nextTabIndex].id)
                        tabs[nextTabIndex] = tabs[nextTabIndex].copy(state = TabState.ACTIVE)
                        updateUI { it.copy(inspectingTabId = tabs[nextTabIndex].id) }
                    } else {
                        if (indexToClose < _activeTabIndex.value) {
                            _activeTabIndex.value -= 1
                        }
                        updateUI { it.copy(inspectingTabId = activeTab?.id) }
                    }

                    geckoManager.activeTabId = activeTab?.id
                    syncActiveTabLoadingState()
                    saveTabs()
                } else {
                    closeAllTabsAndExit(onExitApp)
                }
            }
        }
    }

    fun closeAllTabsAndExit(onExitApp: () -> Unit) {
        saveJob?.cancel()
        saveJob = null
        tabStateSaveJobs.values.forEach { it.cancel() }
        tabStateSaveJobs.clear()
        loadingTabIds.clear()

        if (isPipIsolatedMode.value) {
            tabs.toList().forEach { tab ->
                geckoManager.unmarkPipIsolatedTab(tab.id)
                geckoManager.closeSession(tab)
            }
            tabs.clear()
            onExitApp()
            return
        }

        // archive background tabs first and active tab last so reopen restores active tab first
        val currentActive = activeTab
        val orderedTabs = tabs.filter { it.id != currentActive?.id } + listOfNotNull(currentActive)

        viewModelScope.launch {
            orderedTabs
                .filter { geckoManager.peekSession(it.id)?.isOpen == true }
                .map { tab -> async { geckoManager.flushSessionStateAwait(tab.id, 150L) } }
                .awaitAll()

            orderedTabs.forEach { tab ->
                marcinlowercase.a.MainActivity.finishIsolatedPipWindowForTab(tab.id)
                val stateStr = geckoManager.getSessionStateString(tab.id)
                    ?: tab.savedState
                    ?: tabManager.loadTabState(tab.id)
                if (stateStr != null) {
                    tabManager.saveTabStateSync(tab.id, stateStr)
                }
                geckoManager.clearStateCacheEntry(tab.id)
                geckoManager.closeSession(tab)
                recentlyClosedTabs.add(tab)
            }

            val limit = _browserSettings.value.closedTabHistorySize.toInt().coerceAtLeast(0)
            while (recentlyClosedTabs.size > limit) {
                val dropped = recentlyClosedTabs.removeAt(0)
                geckoManager.clearSavedState(dropped.id)
            }
            tabManager.saveRecentlyClosedTabsSync(activeProfileId.value, recentlyClosedTabs.toList())

            tabs.clear()
            tabManager.clearOpenTabs(activeProfileId.value)
            onExitApp()
        }
    }

    val closeActiveTab = { onExitApp: () -> Unit ->
        val indexToRemove = _activeTabIndex.value

        if (tabs.size > 1 && indexToRemove in tabs.indices) {
            val tabToRemove = tabs[indexToRemove]

            if (!isPipIsolatedMode.value) {
                marcinlowercase.a.MainActivity.finishIsolatedPipWindowForTab(tabToRemove.id)
            }
            tabStateSaveJobs.remove(tabToRemove.id)?.cancel()
            loadingTabIds.remove(tabToRemove.id)
            snapshotStateBeforeClose(tabToRemove)
            geckoManager.closeSession(tabToRemove)

            recentlyClosedTabs.add(tabToRemove)
            trimRecentlyClosedHistory()

            tabs.removeAt(indexToRemove)

            val nextTabIndex = (indexToRemove - 1).coerceAtLeast(0)
            _activeTabIndex.value = nextTabIndex
            reclaimPipTabIfActive(tabs[nextTabIndex].id)
            tabs[nextTabIndex] = tabs[nextTabIndex].copy(state = TabState.ACTIVE)

            geckoManager.activeTabId = tabs[nextTabIndex].id
            updateUI { it.copy(inspectingTabId = tabs[nextTabIndex].id) }

            syncActiveTabLoadingState()
            saveTabs()
        } else {
            closeAllTabsAndExit(onExitApp)
        }
    }

    val optimizeMemory = {
        val currentActiveTab = activeTab
        if (currentActiveTab != null) {
            val tabsToClose = tabs.filter { it.id != currentActiveTab.id }

            tabsToClose.forEach { tab ->
                marcinlowercase.a.MainActivity.finishIsolatedPipWindowForTab(tab.id)
                tabStateSaveJobs.remove(tab.id)?.cancel()
                snapshotStateBeforeClose(tab)
                recentlyClosedTabs.add(tab)
            }
            trimRecentlyClosedHistory()

            tabs.clear()
            tabs.add(currentActiveTab)
            _activeTabIndex.value = 0

            loadingTabIds.keys.toList().forEach { id ->
                if (id != currentActiveTab.id) loadingTabIds.remove(id)
            }

            geckoManager.activeTabId = currentActiveTab.id
            geckoManager.optimizeMemoryExcept(currentActiveTab.id)

            syncActiveTabLoadingState()
            saveTabs()

            sessionRefreshTrigger.intValue++
        }
    }

    fun createNewTab(insertAtIndex: Int, url: String) {
        val initialUrl = url.ifBlank { _browserSettings.value.defaultUrl }

        val newTab = Tab(
            id = nextUniqueTabId(),
            profileId = currentProfileId,
            currentURL = initialUrl.ifBlank { "about:blank" },
            state = TabState.ACTIVE,
        )

        val targetIndex = insertAtIndex.coerceIn(0, tabs.size)
        tabs.add(targetIndex, newTab)

        geckoManager.getSession(newTab)

        val currentIndex = _activeTabIndex.value
        if (targetIndex <= currentIndex) {
            _activeTabIndex.value = currentIndex + 1
        }
        selectTab(targetIndex)
    }

    val updateTabById = { tabId: Long, transform: (Tab) -> Tab ->
        // if we are in a pwa, apply the updates directly to the isolated pwa tab
        if (isStandaloneMode.value && pwaTab.value?.id == tabId) {
            val oldTab = pwaTab.value!!
            val newTab = transform(oldTab)
            if (oldTab.currentURL != newTab.currentURL) {
                onActiveDomainChanged(tabId, siteSettingsManager.getDomain(newTab.currentURL))
            }
            pwaTab.value = newTab
        } else {
            // normal browser tab update
            val index = tabs.indexOfFirst { it.id == tabId }
            if (index != -1) {
                val oldTab = tabs[index]
                val newTab = transform(oldTab)

                if (oldTab != newTab) {
                    if (tabId == activeTab?.id && oldTab.currentURL != newTab.currentURL) {
                        onActiveDomainChanged(tabId, siteSettingsManager.getDomain(newTab.currentURL))
                    }
                    tabs[index] = newTab
                    if (isPipIsolatedMode.value) {
                        marcinlowercase.a.MainActivity.syncIsolatedTabToOtherInstances(newTab)
                    }
                    saveTabs()
                }
            }
        }
    }
    private var saveJob: Job? = null
    val saveTabs = {
        if (!isStandaloneMode.value && !isPipIsolatedMode.value) {
            saveJob?.cancel()
            saveJob = viewModelScope.launch(Dispatchers.IO) {
                delay(500.milliseconds) // wait for rapid events like redirects to finish
                tabManager.saveTabs(activeProfileId.value, tabs.toList(), _activeTabIndex.value)
            }
        }
    }

    //endregion
    //region Pin Logic
    val apps = mutableStateListOf<App>().apply {
        addAll(appManager.loadApps(activeProfileId.value))
    }
    val inspectingAppId = mutableLongStateOf(0L)

    fun pinApp(title: String, url: String, iconUrl: String, onPinned: ((String) -> Unit)? = null) {
        val cleanTitle = title.ifBlank { "app" }
        val virtualSourceUrl = marcinlowercase.a.core.server.LocalAppServer.toVirtualUrl(url)
        val isLocalApp = virtualSourceUrl.startsWith("local://", ignoreCase = true) ||
                virtualSourceUrl.startsWith("<") ||
                virtualSourceUrl.startsWith("data:", ignoreCase = true)

        var slug = cleanTitle.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "app_${System.currentTimeMillis()}" }

        val baseVirtualUrl = if (isLocalApp) "local://apps/$slug/index.html" else virtualSourceUrl

        // Collision check
        if (apps.any { it.url == baseVirtualUrl }) {
            slug = "${slug}_${System.currentTimeMillis()}"
        }
        val finalVirtualUrl = if (isLocalApp) "local://apps/$slug/index.html" else virtualSourceUrl

        val context = getApplication<Application>()

        viewModelScope.launch(Dispatchers.IO) {
            // 1. Save custom icon locally if picked from gallery
            var finalPersistentIcon = iconUrl
            if (iconUrl.startsWith("content://", ignoreCase = true)) {
                try {
                    val appsDir = File(context.filesDir, "apps").apply { if (!exists()) mkdirs() }
                    val iconFile = File(appsDir, "${slug}_icon.png")
                    context.contentResolver.openInputStream(android.net.Uri.parse(iconUrl))?.use { input ->
                        iconFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (iconFile.exists()) {
                        finalPersistentIcon = android.net.Uri.fromFile(iconFile).toString()
                    }
                } catch (e: Exception) {
                    Log.e("PinApp", "Failed to persist icon locally", e)
                }
            }

            // 2. Save HTML code locally (Stays 100% on-device)
            if (isLocalApp) {
                val htmlContent = when {
                    url.startsWith("data:", ignoreCase = true) -> {
                        try {
                            val base64Part = url.substringAfter("base64,")
                            String(android.util.Base64.decode(base64Part, android.util.Base64.DEFAULT), Charsets.UTF_8)
                        } catch (_: Exception) { url }
                    }
                    url.startsWith("<") -> url
                    else -> (context as? CustomApplication)?.localAppServer?.currentDraftHtml ?: ""
                }

                if (htmlContent.isNotBlank()) {
                    val appsDir = File(context.filesDir, "apps").apply { if (!exists()) mkdirs() }
                    File(appsDir, "$slug.html").writeText(htmlContent)
                }
            }

            withContext(Dispatchers.Main) {
                val finalIconToUse = finalPersistentIcon.ifBlank { activeTab?.currentFaviconUrl ?: "" }

                // 3. Register in Apps Panel
                val newApp = App(
                    id = System.currentTimeMillis(),
                    label = cleanTitle,
                    url = finalVirtualUrl,
                    iconUrl = finalIconToUse
                )
                apps.add(newApp)
                saveApps()

                // 4. Update Active Tab URL only
                activeTab?.let { tab ->
                    updateTabById(tab.id) {
                        it.copy(currentURL = finalVirtualUrl)
                    }
                }
                onPinned?.invoke(finalVirtualUrl)
            }
        }
    }

    private fun getDeletedAppSlugs(): Set<String> {
        val prefs = getApplication<Application>().getSharedPreferences("BrowserApps", Context.MODE_PRIVATE)
        return prefs.getStringSet("deleted_app_slugs", emptySet())?.toSet() ?: emptySet()
    }

    private fun recordDeletedAppSlug(slug: String) {
        val prefs = getApplication<Application>().getSharedPreferences("BrowserApps", Context.MODE_PRIVATE)
        val current = getDeletedAppSlugs().toMutableSet()
        current.add(slug)
        prefs.edit().putStringSet("deleted_app_slugs", current).apply()
    }

    private fun clearDeletedAppSlugs() {
        val prefs = getApplication<Application>().getSharedPreferences("BrowserApps", Context.MODE_PRIVATE)
        prefs.edit().remove("deleted_app_slugs").apply()
    }

    fun removeApp(appId: Long) {
        val index = apps.indexOfFirst { it.id == appId }
        if (index != -1) {
            val app = apps[index]
            apps.removeAt(index)
            saveApps()

            // delete local on-device files and record tombstone
            val slug = extractAppAssetSlug(app.url, app.iconUrl)
            if (slug != null) {
                recordDeletedAppSlug(slug)

                val context = getApplication<Application>()
                val appsDir = File(context.filesDir, "apps")
                File(appsDir, "$slug.html").delete()
                File(appsDir, "${slug}_icon.png").delete()
            }
        }
    }

    fun swapApps(fromIndex: Int, toIndex: Int) {
        if (fromIndex in apps.indices && toIndex in apps.indices) {
            val temp = apps[fromIndex]
            apps[fromIndex] = apps[toIndex]
            apps[toIndex] = temp

            saveApps()
        }
    }

    private fun saveApps() {
        appManager.saveApps(activeProfileId.value, apps)
    }
    //endregion
    //region Download Logic
    val downloads =
        mutableStateListOf<DownloadItem>().apply { addAll(downloadTracker.loadDownloads()) }

    var pendingDownload: DownloadParams? = null
    private val lastPollData = mutableMapOf<Long, PollData>()


    private fun startDownloadPolling() {
        viewModelScope.launch(Dispatchers.IO) {
            val downloadManager =
                getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

            while (isActive) { // Runs as long as ViewModel is alive
                val activeDownloads = downloads.filter {
                    it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.PENDING
                }

                if (activeDownloads.isEmpty()) {
                    if (lastPollData.isNotEmpty()) lastPollData.clear()
                } else {
                    val currentTimeMs = System.currentTimeMillis()
                    var changed = false

                    activeDownloads.forEach { item ->
                        try {
                            val query = DownloadManager.Query().setFilterById(item.id)
                            downloadManager.query(query)?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val statusIndex =
                                        cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                                    val downloadedBytesIndex =
                                        cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                                    val totalBytesIndex =
                                        cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)

                                    if (statusIndex != -1 && downloadedBytesIndex != -1 && totalBytesIndex != -1) {
                                        val downloadedBytes = cursor.getLong(downloadedBytesIndex)
                                        val totalBytes = cursor.getLong(totalBytesIndex)
                                        val statusInt = cursor.getInt(statusIndex)

                                        var speedBps = item.downloadSpeedBps
                                        var etrMs = item.timeRemainingMs

                                        // Calculate Speed
                                        val lastData = lastPollData[item.id]
                                        if (lastData != null) {
                                            if (downloadedBytes > lastData.bytesDownloaded) {
                                                val timeDeltaMs =
                                                    currentTimeMs - lastData.timestampMs
                                                val bytesDelta =
                                                    downloadedBytes - lastData.bytesDownloaded
                                                if (timeDeltaMs > 0) {
                                                    speedBps = (bytesDelta * 1000f) / timeDeltaMs
                                                    if (totalBytes > 0L) {
                                                        val bytesRemaining =
                                                            totalBytes - downloadedBytes
                                                        etrMs =
                                                            ((bytesRemaining / speedBps) * 1000).toLong()
                                                    }
                                                    lastPollData[item.id] = PollData(
                                                        currentTimeMs,
                                                        downloadedBytes,
                                                        speedBps
                                                    )
                                                }
                                            } else if ((currentTimeMs - lastData.timestampMs) > 2000) {
                                                speedBps = 0f
                                                etrMs = 0L
                                                lastPollData[item.id] =
                                                    lastData.copy(lastSpeedBps = 0f)
                                            }
                                        } else {
                                            lastPollData[item.id] =
                                                PollData(currentTimeMs, downloadedBytes)
                                        }

                                        val status = when (statusInt) {
                                            DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                                            DownloadManager.STATUS_PAUSED -> DownloadStatus.PAUSED
                                            DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.SUCCESSFUL
                                            DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                                            else -> item.status
                                        }

                                        val progress =
                                            if (totalBytes > 0) ((downloadedBytes * 100) / totalBytes).toInt() else 0
                                        val itemIndex = downloads.indexOfFirst { it.id == item.id }

                                        if (itemIndex != -1) {
                                            // Only update if something actually changed to avoid recomposition spam
                                            val oldItem = downloads[itemIndex]
                                            if (oldItem.progress != progress || oldItem.status != status || oldItem.downloadSpeedBps != speedBps) {
                                                downloads[itemIndex] = oldItem.copy(
                                                    status = status,
                                                    progress = progress,
                                                    downloadedBytes = downloadedBytes,
                                                    totalBytes = totalBytes
                                                ).apply {
                                                    this.downloadSpeedBps = speedBps
                                                    this.timeRemainingMs = etrMs
                                                }
                                                changed = true
                                            }
                                        }

                                        if (status != DownloadStatus.RUNNING && status != DownloadStatus.PENDING) {
                                            lastPollData.remove(item.id)
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            //Log.e("Download", "Error querying download", e)
                        }
                    }
                    if (changed) {
                        downloadTracker.saveDownloads(downloads)
                    }
                }
                delay(500L.milliseconds)
            }
        }
    }

    fun performDownloadEnqueue(params: DownloadParams) {
        updateUI {
            it.copy(
                isUrlBarVisible = true,
                isDownloadPanelVisible = true,
                isSettingsPanelVisible = false,
                isAppsPanelVisible = false,
                isFindInPageVisible = false,
                isNavPanelVisible = false,
                savedPanelState = null
            )
        }

        val context = getApplication<Application>()
        val initialFilename =
            getBestGuessFilename(params.url, params.contentDisposition, params.mimeType)
        val finalFilename = generateUniqueFilename(initialFilename, downloads)

        val request = DownloadManager.Request(params.url.toUri()).apply {
            setTitle(finalFilename)
            setDescription("Downloading file...")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, finalFilename)
            addRequestHeader("User-Agent", params.userAgent)
        }

        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        try {
            val downloadId = downloadManager.enqueue(request)
            val newDownload = DownloadItem(
                id = downloadId,
                url = params.url,
                filename = finalFilename,
                mimeType = params.mimeType ?: "application/octet-stream",
                status = DownloadStatus.PENDING
            )
            downloads.add(0, newDownload)
            downloadTracker.saveDownloads(downloads)
        } catch (_: Exception) {
            //Log.e("Download", "Failed to enqueue", e)
            // Ideally, emit a UI Event here to show a Toast
        }
    }

    fun deleteDownload(item: DownloadItem) {
        if (item.isBlobDownload) {
            val downloadsDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloadsDir, item.filename)
            if (file.exists()) {
                if (file.delete()) {
                    MediaScannerConnection.scanFile(
                        getApplication(),
                        arrayOf(file.absolutePath),
                        null,
                        null
                    )
                }
            }
        } else {
            val downloadManager =
                getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.remove(item.id)
        }
        downloads.remove(item)
        downloadTracker.saveDownloads(downloads)
    }

    fun clearDownloadList() {
        downloads.clear()
        downloadTracker.saveDownloads(downloads)
    }

    fun getBestGuessFilename(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase()
        val mimeExt = cleanMime?.let {
            android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
        }

        fun sanitize(raw: String): String {
            return raw.trim()
                .replace('/', '_')
                .replace('\\', '_')
                .trim('.', ' ')
        }

        fun ensureExtension(name: String, forceMimeExt: Boolean = false): String {
            if (mimeExt.isNullOrBlank()) return name
            val hasExt = name.contains('.') && name.substringAfterLast('.').isNotBlank()
            return when {
                forceMimeExt -> "${name.substringBeforeLast('.')}.$mimeExt"
                !hasExt -> "$name.$mimeExt"
                else -> name
            }
        }

        if (!contentDisposition.isNullOrBlank()) {
            // check rfc 5987 filename* first
            val extPattern = Pattern.compile(
                "(?:^|[;\\s])filename\\*\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^;\\r\\n]+))",
                Pattern.CASE_INSENSITIVE
            )
            val extMatcher = extPattern.matcher(contentDisposition)
            if (extMatcher.find()) {
                val raw = (extMatcher.group(1) ?: extMatcher.group(2) ?: extMatcher.group(3))?.trim()
                if (!raw.isNullOrBlank()) {
                    val firstQuote = raw.indexOf('\'')
                    val secondQuote = if (firstQuote != -1) raw.indexOf('\'', firstQuote + 1) else -1
                    val encodedName = if (secondQuote != -1) raw.substring(secondQuote + 1) else raw
                    val clean = sanitize(android.net.Uri.decode(encodedName))
                    if (clean.isNotBlank()) return ensureExtension(clean)
                }
            }

            // fallback to standard filename parameter preserving spaces
            val stdPattern = Pattern.compile(
                "(?:^|[;\\s])filename\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^;\\r\\n]+))",
                Pattern.CASE_INSENSITIVE
            )
            val stdMatcher = stdPattern.matcher(contentDisposition)
            if (stdMatcher.find()) {
                val raw = (stdMatcher.group(1) ?: stdMatcher.group(2) ?: stdMatcher.group(3))?.trim()
                if (!raw.isNullOrBlank()) {
                    val decoded = if (raw.contains(Regex("%[0-9A-Fa-f]{2}"))) {
                        android.net.Uri.decode(raw)
                    } else {
                        raw
                    }
                    val clean = sanitize(decoded)
                    if (clean.isNotBlank()) return ensureExtension(clean)
                }
            }
        }

        // extract from url path
        try {
            val parsed = url.toUri()
            val lastSegment = parsed.path?.substringAfterLast('/')
            if (!lastSegment.isNullOrBlank()) {
                val clean = sanitize(android.net.Uri.decode(lastSegment))
                if (clean.isNotBlank()) {
                    // url extension is unreliable if url has a query string
                    val hasQuery = !parsed.query.isNullOrBlank()
                    return ensureExtension(clean, forceMimeExt = hasQuery)
                }
            }
        } catch (_: Exception) {
        }

        return URLUtil.guessFileName(url, contentDisposition, cleanMime)
    }

    private fun generateUniqueFilename(
        initialName: String,
        existingDownloads: List<DownloadItem>
    ): String {
        val existingFilenames = existingDownloads.map { it.filename }.toSet()
        if (!existingFilenames.contains(initialName)) return initialName

        val baseName = initialName.substringBeforeLast('.')
        val extension = initialName.substringAfterLast('.', "")
        val finalExtension = if (extension.isNotEmpty()) ".$extension" else ""
        var counter = 1
        while (true) {
            val newName = "$baseName ($counter)$finalExtension"
            if (!existingFilenames.contains(newName)) return newName
            counter++
        }
    }

    //endregion
    //region Site Settings logic
    val siteSettings = mutableStateMapOf<String, SiteSettings>().apply {
        putAll(siteSettingsManager.loadSettings(activeProfileId.value))
    }
//    val togglePermission = { domain: String?, permission: String, isGranted: Boolean ->
//        if (domain != null) {
//            val currentSettings = siteSettings[domain] ?: SiteSettings(domain = domain)
//
//            // Toggle the boolean
//            val updatedDecisions = currentSettings.permissionDecisions.toMutableMap().apply {
//                this[permission] = !(this[permission] ?: false)
//            }
//
//            val newSettings = currentSettings.copy(permissionDecisions = updatedDecisions)
//
//            // Update memory map and save to disk
//            siteSettings[domain] = newSettings
//            siteSettingsManager.saveSettings(activeProfileId.value, siteSettings)
//        }
//    }

    val visitedUrlMap = mutableStateMapOf<String, String>().apply {
        putAll(visitedUrlManager.loadUrlMap(activeProfileId.value))
    }

    val addHistory = { url: String, title: String ->
        visitedUrlManager.addUrl(currentProfileId, url, title)
        if (title.isNotBlank()) {
            visitedUrlMap[url] = title
        }
    }

    val clearDomainData = { domain: String ->
        siteSettings.remove(domain)
        siteSettingsManager.saveSettings(currentProfileId, siteSettings)
    }


    fun isCurrentTabDesktopMode(): Boolean {
        val domain = siteSettingsManager.getDomain(activeTab?.currentURL) ?: return false
        return siteSettings[domain]?.isDesktopMode ?: false
    }

    fun toggleDesktopModeForCurrentTab() {
        val domain = siteSettingsManager.getDomain(activeTab?.currentURL) ?: return
        val current = siteSettings[domain] ?: SiteSettings(domain = domain)
        val updated = current.copy(isDesktopMode = !current.isDesktopMode)
        siteSettings[domain] = updated
        siteSettingsManager.saveSettings(currentProfileId, siteSettings)
    }

    private var lastObservedTabId: Long? = null
    private var lastObservedDomain: String? = null
    private var lastObservedSharpMode: SharpMode = SharpMode.ROUND

    fun onActiveDomainChanged(tabId: Long?, newDomain: String?) {
        val cleanDomain = newDomain?.takeIf { it.isNotBlank() && it != "about:blank" }
        if (tabId == null || cleanDomain == null) {
            lastObservedTabId = tabId
            lastObservedDomain = cleanDomain
            lastObservedSharpMode = SharpMode.ROUND
            return
        }

        val isSameTab = (tabId == lastObservedTabId)
        val isDomainChanged = (cleanDomain != lastObservedDomain)

        val existingSite = siteSettings[cleanDomain]
        if (isSameTab && isDomainChanged && existingSite?.sharpMode == null && lastObservedSharpMode != SharpMode.ROUND) {
            val base = existingSite ?: SiteSettings(domain = cleanDomain)
            siteSettings[cleanDomain] = base.copy(sharpMode = lastObservedSharpMode.ordinal)
            siteSettingsManager.saveSettings(currentProfileId, siteSettings)
        }

        lastObservedTabId = tabId
        lastObservedDomain = cleanDomain
        lastObservedSharpMode = siteSettings[cleanDomain]?.currentSharpMode() ?: SharpMode.ROUND
    }

    fun cycleSharpModeForCurrentTab() {
        val domain = siteSettingsManager.getDomain(activeTab?.currentURL)
            ?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: return
        val current = siteSettings[domain] ?: SiteSettings(domain = domain)
        val nextMode = when (current.currentSharpMode()) {
            SharpMode.ROUND -> SharpMode.SEMI_SHARP
            SharpMode.SEMI_SHARP -> SharpMode.SHARP
            SharpMode.SHARP -> SharpMode.ROUND
        }
        val updated = current.copy(sharpMode = nextMode.ordinal)
        siteSettings[domain] = updated
        siteSettingsManager.saveSettings(currentProfileId, siteSettings)
        if (domain == lastObservedDomain) {
            lastObservedSharpMode = nextMode
        }
        syncActiveSharpModeForProvider(nextMode.ordinal)
    }

    fun syncActiveSharpModeForProvider(modeOrdinal: Int) {
        val context = getApplication<Application>()
        val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
        if (globalPrefs.getInt("current_sharp_mode", DefaultSettingValues.SHARP_MODE) != modeOrdinal) {
            globalPrefs.edit { putInt("current_sharp_mode", modeOrdinal) }
            notifySettingsProviderChanged()
        }
    }

    fun syncActiveDisplayIdForProvider(displayId: Int) {
        val context = getApplication<Application>()
        val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
        if (globalPrefs.getInt("active_display_id", 0) != displayId) {
            globalPrefs.edit { putInt("active_display_id", displayId) }
            notifySettingsProviderChanged()
        }
    }

    //endregion
    //region Permission Logic
    val pendingPermissionRequest = mutableStateOf<CustomPermissionRequest?>(null)
    val pendingMediaPermissionRequest = mutableStateOf<CustomPermissionRequest?>(null)

    val savePermissionDecision = { domain: String, permissions: Map<String, Boolean> ->
        val currentSettings = siteSettings.getOrPut(domain) { SiteSettings(domain = domain) }
        val updatedDecisions = currentSettings.permissionDecisions.toMutableMap()

        // 1. Add all results from the system dialog
        updatedDecisions.putAll(permissions)

        // 2. Location Consolidation Logic
        if (updatedDecisions.containsKey(Manifest.permission.ACCESS_FINE_LOCATION) ||
            updatedDecisions.containsKey(Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            val isGranted = updatedDecisions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    updatedDecisions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            updatedDecisions.remove(Manifest.permission.ACCESS_FINE_LOCATION)
            updatedDecisions.remove(Manifest.permission.ACCESS_COARSE_LOCATION)
            updatedDecisions[generic_location_permission] = isGranted
        }

        // 3. Update memory map and persist to disk
        val newSettings = currentSettings.copy(permissionDecisions = updatedDecisions)
        siteSettings[domain] = newSettings
        siteSettingsManager.saveSettings(currentProfileId, siteSettings)
    }

    val toggleSitePermission = { domain: String?, permission: String ->
        if (domain != null) {
            val currentSettings = siteSettings[domain] ?: SiteSettings(domain = domain)

            // Create a new map with the flipped boolean
            val updatedDecisions = currentSettings.permissionDecisions.toMutableMap().apply {
                this[permission] = !(this[permission] ?: false)
            }

            // Update state map and persist to disk
            val newSettings = currentSettings.copy(permissionDecisions = updatedDecisions)
            siteSettings[domain] = newSettings
            siteSettingsManager.saveSettings(currentProfileId, siteSettings)
        }
    }

    val denyCurrentPermissionRequest = {
        val request = pendingPermissionRequest.value
        if (request != null) {
            if (request.isPersistent) {
                val domain = siteSettingsManager.getDomain(request.origin) ?: request.origin.toDomain()
                if (domain.isNotBlank()) {
                    val deniedPermissions = request.permissionsToRequest.associateWith { false }
                    savePermissionDecision(domain, deniedPermissions)
                }
            }
            request.onResult.invoke(emptyMap(), pendingPermissionRequest)
        }
    }

    val allowMediaPermissionRequest = { permissions: Map<String, Boolean> ->
        val request = pendingPermissionRequest.value
        if (request != null) {
            val domain = siteSettingsManager.getDomain(request.origin) ?: request.origin.toDomain()
            if (domain.isNotBlank()) {
                savePermissionDecision(domain, permissions)
            }

            request.onResult.invoke(permissions, pendingPermissionRequest)
        }
    }

    //endregion
    //region Suggestions Logic
    val suggestions = mutableStateListOf<Suggestion>()
    fun fetchSuggestions(query: String, isPinning: Boolean) {
        val settings = _browserSettings.value
        val cleanQuery = query.trim()

        // 1. Guard clauses
        if (!settings.showSuggestions || cleanQuery.isBlank() || isPinning) {
            suggestions.clear()
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val finalSuggestions = mutableListOf<Suggestion>()
            val addedHistoryUrls = mutableSetOf<String>()

            // A. Process Local History
            val historyMatches = visitedUrlMap.entries
                .filter { (url, title) ->
                    url.contains(cleanQuery, ignoreCase = true) || title.contains(
                        cleanQuery,
                        ignoreCase = true
                    )
                }
                .map { (url, title) ->
                    val rank = when {
                        url.startsWith(cleanQuery, ignoreCase = true) -> 1
                        title.startsWith(cleanQuery, ignoreCase = true) -> 2
                        url.contains(cleanQuery, ignoreCase = true) -> 3
                        else -> 4
                    }
                    Triple(
                        Suggestion(text = title, source = SuggestionSource.HISTORY, url = url),
                        rank,
                        url
                    )
                }
                .sortedBy { it.second }
                .map { it.first }

            finalSuggestions.addAll(historyMatches)
            addedHistoryUrls.addAll(historyMatches.map { it.url })

            // B. Fetch Search Engine Suggestions
            try {
                val searchEngine = SearchEngine.entries[settings.searchEngine]
                val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
                val url = searchEngine.getSuggestionUrl(encodedQuery)

                val result = java.net.URL(url).readText(Charsets.UTF_8)
                val jsonArray = org.json.JSONArray(result)
                val suggestionsArray = jsonArray.getJSONArray(1)

                for (i in 0 until suggestionsArray.length()) {
                    val suggestionText = suggestionsArray.getString(i)
                    if (!addedHistoryUrls.contains(suggestionText)) {
                        finalSuggestions.add(
                            Suggestion(
                                text = suggestionText,
                                source = SuggestionSource.GOOGLE,
                                url = searchEngine.getSearchUrl(
                                    URLEncoder.encode(
                                        suggestionText,
                                        "UTF-8"
                                    )
                                )
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                //Log.e("Suggestions", "Network fetch failed", e)
            }

            // C. Update UI on Main Thread
            withContext(Dispatchers.Main) {
                // Ensure the query hasn't changed while we were fetching (simple verification)
                suggestions.clear()
                suggestions.addAll(finalSuggestions.take(10))
            }
        }

    }

    val removeSuggestionFromHistory = { suggestionToRemove: Suggestion ->
        if (suggestionToRemove.source == SuggestionSource.HISTORY) {
            visitedUrlManager.removeUrl(currentProfileId, suggestionToRemove.url)
            visitedUrlMap.remove(suggestionToRemove.url)
            suggestions.remove(suggestionToRemove)
        }
    }

    //endregion
    //region Single Purpose State
    val descriptionContent = mutableStateOf("")
    private var descriptionJob: Job? = null

    fun showCustomNotification(message: String) {
        // Cancel any existing timer so they don't overlap if the user clicks quickly
        descriptionJob?.cancel()
        descriptionJob = viewModelScope.launch {
            descriptionContent.value = message
            delay(1000.milliseconds) // Wait 3 seconds
            // Only clear it if a new message hasn't replaced it in the meantime
            if (descriptionContent.value == message) {
                descriptionContent.value = ""
            }
        }
    }

    val resetBottomPanelTrigger = mutableStateOf(false)
    val isApplyImePaddingToWebView = mutableStateOf(true)
    val sessionRefreshTrigger = mutableIntStateOf(0)
    val activeNavAction = mutableStateOf(GestureNavAction.REFRESH)
    val overlayHeightPx = mutableFloatStateOf(0f)
    val cursorPointerPosition = mutableStateOf(Offset.Zero)
    val lastMousePosition = mutableStateOf<Offset?>(null)
    val bottomPanelCursorAnchor = mutableStateOf<Offset?>(null)
    val floatingDragAnchor = mutableStateOf<Offset?>(null)
    var floatingPanelPlacedLeftWinPx: Float = 0f
    var floatingPanelPlacedBottomWinPx: Float = 0f
    var floatingPanelPlacedWidthPx: Float = 0f
    var floatingPanelPlacedHeightPx: Float = 0f
    var floatingContainerBoundsWin: androidx.compose.ui.geometry.Rect = androidx.compose.ui.geometry.Rect.Zero
    var floatingContainerMaxBottomWinPx: Float = 0f
    var floatingMoveHandleRectWin: androidx.compose.ui.geometry.Rect? = null
    var backSquareRectWin: androidx.compose.ui.geometry.Rect? = null
    var closingMorphPanelCenterWin: Offset? = null
    val bottomPanelMorphProgress = mutableFloatStateOf(0f)
    val bottomPanelOpenRequestSeq = mutableIntStateOf(0)
    val isBottomPanelMorphMounted = mutableStateOf(false)
    var lastOpenHadUrlBar: Boolean = true
    val floatingUrlBarHeightPx = mutableFloatStateOf(0f)
    private val pointerIconOverlayRects = HashMap<String, androidx.compose.ui.geometry.Rect>()

    fun setPointerIconOverlayRect(key: String, rect: androidx.compose.ui.geometry.Rect?) {
        if (rect == null || rect.width <= 0f || rect.height <= 0f) {
            pointerIconOverlayRects.remove(key)
        } else {
            pointerIconOverlayRects[key] = rect
        }
    }

    fun isPointOverComposeOverlay(winX: Float, winY: Float): Boolean {
        val point = Offset(winX, winY)
        return pointerIconOverlayRects.values.any { it.contains(point) }
    }

    val windowSize = mutableStateOf(IntSize.Zero)
    val windowSizeDp = mutableStateOf(IntSize.Zero)
    val activeDisplayId = mutableIntStateOf(0)
    val screenSize = mutableStateOf(IntSize.Zero)
    val screenSizeDp = mutableStateOf(IntSize.Zero)

    var lastMouseWheelScrollMs: Long = 0L
    var lastMouseWheelDirection: Int = 0
    var lastOptionsPanelPage: Int = 0
    var lastSettingsPanelPage: Int = 0

    val landscapeInputSession = mutableStateOf<LandscapeInputSession?>(null)
    val isFocusOnPromptTextField = mutableStateOf(false)
    val requestedManualOrientation = mutableStateOf<Int?>(null)
    val preFullscreenOrientation = mutableStateOf<Int?>(null)
    val isLandscapeSettingsSubView = mutableStateOf(false)
    val resetSettingsToMainTrigger = mutableIntStateOf(0)
    val backgroundColor = mutableStateOf(Color.Black)
    val sampledTopBarColor = mutableStateOf(Color.Black)
    val sampledBottomBarColor = mutableStateOf(Color.Black)
    val jsTopBackgroundColor = mutableStateOf<Color?>(null)
    val jsBottomBackgroundColor = mutableStateOf<Color?>(null)


    //endregion
    //region JS/Complex State
    val jsDialogState = mutableStateOf<JsDialogState?>(null)
    val jsDialogDisplayState = mutableStateOf<JsDialogState?>(null)

    fun dismissJsDialog() {
        val current = jsDialogState.value ?: return
        jsDialogState.value = null
        when (current) {
            is JsConfirm -> current.onResult(false)
            is JsPrompt -> current.onResult(null)
            is JsAlert -> {}
        }
    }

    val choiceState = mutableStateOf<JsChoiceState?>(null)
    val choiceDisplayState = mutableStateOf<JsChoiceState?>(null)

    val colorState = mutableStateOf<JsColorState?>(null)
    val colorDisplayState = mutableStateOf<JsColorState?>(null)

    val dateTimeState = mutableStateOf<JsDateTimeState?>(null)
    val dateTimeDisplayState = mutableStateOf<JsDateTimeState?>(null)


    val contextMenuData = mutableStateOf<ContextMenuData?>(null)
    val contextMenuDisplayData = mutableStateOf<ContextMenuData?>(null)

    val findInPageTextFieldState = androidx.compose.foundation.text.input.TextFieldState("")
    val findInPageResult = mutableStateOf(0 to 0)

    //endregion
    //region Confirmation logic
    val confirmationState = mutableStateOf<ConfirmationDialogState?>(null)
    val confirmationDisplayState = mutableStateOf<ConfirmationDialogState?>(null)

    //endregion
    //region Sorting logic
    val isSortingButtons = mutableStateOf(false)
    val inspectingOption = mutableStateOf<BrowserOption?>(null)
    val topVisibleOptionsPanelItem = mutableStateOf<BrowserOption?>(null)

    // --- SORTING LOGIC ---
    fun canMoveOptionLeft(option: BrowserOption, currentSettings: BrowserSettings): Boolean {
        val opts = currentSettings.optionsOrder.split(",").filter { it.isNotBlank() }
        val sets = currentSettings.settingsOrder.split(",").filter { it.isNotBlank() }

        if (opts.contains(option.name)) return opts.indexOf(option.name) > 0
        if (sets.contains(option.name)) {
            val idx = sets.indexOf(option.name)
            if (idx > 0) return true
            // Can jump from Settings to Options ONLY if it's a Toggle!
            return option.type == marcinlowercase.a.core.enum_class.OptionType.TOGGLE_ACTION
        }
        return false
    }

    fun canMoveOptionRight(option: BrowserOption, currentSettings: BrowserSettings): Boolean {
        val opts = currentSettings.optionsOrder.split(",").filter { it.isNotBlank() }
        val sets = currentSettings.settingsOrder.split(",").filter { it.isNotBlank() }

        if (sets.contains(option.name)) return sets.indexOf(option.name) < sets.lastIndex
        if (opts.contains(option.name)) {
            val idx = opts.indexOf(option.name)
            if (idx < opts.lastIndex) return true
            // Can jump from Options to Settings ONLY if it's a Toggle!
            return option.type == marcinlowercase.a.core.enum_class.OptionType.TOGGLE_ACTION
        }
        return false
    }

    fun isOptionHidden(option: BrowserOption, currentSettings: BrowserSettings): Boolean {
        return currentSettings.hiddenOptions.split(",").contains(option.name)
    }

    fun moveOptionLeft() {
        val option = inspectingOption.value ?: return
        if (!canMoveOptionLeft(option, _browserSettings.value)) return

        val opts = _browserSettings.value.optionsOrder.split(",").filter { it.isNotBlank() }
            .toMutableList()
        val sets = _browserSettings.value.settingsOrder.split(",").filter { it.isNotBlank() }
            .toMutableList()

        if (opts.contains(option.name)) {
            val idx = opts.indexOf(option.name)
            Collections.swap(opts, idx, idx - 1)
        } else if (sets.contains(option.name)) {
            val idx = sets.indexOf(option.name)
            if (idx > 0) {
                Collections.swap(sets, idx, idx - 1)
            } else {
                sets.removeAt(0)
                opts.add(option.name)
            }
        }
        updateField(BrowserSettingField.OPTIONS_ORDER, opts.joinToString(","))
        updateField(BrowserSettingField.SETTINGS_ORDER, sets.joinToString(","))
    }

    fun moveOptionRight() {
        val option = inspectingOption.value ?: return
        if (!canMoveOptionRight(option, _browserSettings.value)) return

        val opts = _browserSettings.value.optionsOrder.split(",").filter { it.isNotBlank() }
            .toMutableList()
        val sets = _browserSettings.value.settingsOrder.split(",").filter { it.isNotBlank() }
            .toMutableList()

        if (sets.contains(option.name)) {
            val idx = sets.indexOf(option.name)
            Collections.swap(sets, idx, idx + 1)
        } else if (opts.contains(option.name)) {
            val idx = opts.indexOf(option.name)
            if (idx < opts.lastIndex) {
                Collections.swap(opts, idx, idx + 1)
            } else {
                opts.removeAt(opts.lastIndex)
                sets.add(0, option.name)
            }
        }
        updateField(BrowserSettingField.OPTIONS_ORDER, opts.joinToString(","))
        updateField(BrowserSettingField.SETTINGS_ORDER, sets.joinToString(","))
    }

    fun toggleOptionVisibility(option: BrowserOption? =  inspectingOption.value, isHidden: Boolean? = null) {
        if (option == null) return
//        val option = inspectingOption.value ?: return
        if (option == BrowserOption.SETTINGS ||
            option == BrowserOption.SORT_BUTTONS
        ) {
            return
        }
        val hidden = _browserSettings.value.hiddenOptions.split(",").filter { it.isNotBlank() }
            .toMutableSet()

        val shouldBeHidden = isHidden ?: !hidden.contains(option.name)

        if (shouldBeHidden) {
            hidden.add(option.name)
        } else {
            hidden.remove(option.name)
        }

        updateField(BrowserSettingField.HIDDEN_OPTIONS, hidden.joinToString(","))
    }

    //endregion

    //region Build
    // Conversation history: Pair(role, message) -> role is "user" or "model"
    val buildChatHistory = mutableStateListOf<Pair<String, String>>()
    var isChatThinking = mutableStateOf(false)

    fun sendBuildChatMessage(userText: String) {
        if (userText.isBlank() || isChatThinking.value) return

        buildChatHistory.add("user" to userText)
        isChatThinking.value = true

        viewModelScope.launch {
            // Pure multi-turn chat: no instructions, no constraints
            val result = geminiManager.sendChatMessage(
                history = buildChatHistory.toList()
            )

            isChatThinking.value = false
            result.onSuccess { responseText ->
                buildChatHistory.add("model" to responseText)
            }.onFailure { error ->
                buildChatHistory.add("model" to "Error: ${error.message ?: "Failed to get response"}")
            }
        }
    }

    private val loadingTabIds = mutableStateMapOf<Long, Boolean>()
    private val pendingReloadTabIds = mutableSetOf<Long>()
    private var isSyncLoading = false

    fun markTabNeedsReload(tabId: Long) {
        pendingReloadTabIds.add(tabId)
    }

    fun consumeTabNeedsReload(tabId: Long): Boolean {
        return pendingReloadTabIds.remove(tabId)
    }

    fun setTabLoading(tabId: Long, loading: Boolean) {
        if (loading) {
            loadingTabIds[tabId] = true
        } else {
            loadingTabIds.remove(tabId)
        }
        syncActiveTabLoadingState()
    }

    fun setSyncLoading(loading: Boolean) {
        isSyncLoading = loading
        syncActiveTabLoadingState()
    }

    fun syncActiveTabLoadingState() {
        val activeId = activeTab?.id
        val activeTabLoading = activeId != null && (loadingTabIds[activeId] == true)
        val effectiveLoading = isSyncLoading || activeTabLoading
        if (_uiState.value.isLoading != effectiveLoading) {
            updateUI { it.copy(isLoading = effectiveLoading) }
        }
    }
    //endregion

    override fun onCleared() {
        super.onCleared()
        syncJob?.cancel()
        saveJob?.cancel()
        descriptionJob?.cancel()
        pendingTrimJob?.cancel()
        tabStateSaveJobs.values.forEach { it.cancel() }
        tabStateSaveJobs.clear()
        globalPrefs?.unregisterOnSharedPreferenceChangeListener(prefsListener)
        currentProfilePrefs?.unregisterOnSharedPreferenceChangeListener(prefsListener)
    }

    init {
        geckoManager.setAdBlockEnabled(_browserSettings.value.isAdBlockEnabled)
        geckoManager.setBackgroundPlaybackEnabled(_browserSettings.value.isEnabledBackgroundPlayback)
        geckoManager.mediaSeekStepSeconds = _browserSettings.value.mediaSeekStep.toDouble()
        startDownloadPolling()
        setupPrefsListener(currentProfileId)
    }
}