package marcinlowercase.a.core.manager

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import marcinlowercase.a.core.constant.DefaultSettingValues
import marcinlowercase.a.core.data_class.Tab
import marcinlowercase.a.core.enum_class.TabState
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

@Serializable
private data class LegacyTabStateEntry(
    val id: Long,
    val savedState: String? = null
)

class TabManager(private val context: Context) {
    companion object {
        private val ioDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        private val ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        private val pendingStateWrites = ConcurrentHashMap<Long, String>()
        private val tabFileLocks = ConcurrentHashMap<Long, Any>()
        private val pendingRecentlyClosedWrites = ConcurrentHashMap<String, String>()
        private val recentlyClosedLock = Any()
    }

    private fun lockForTab(tabId: Long): Any = tabFileLocks.computeIfAbsent(tabId) { Any() }

    private val prefs = context.getSharedPreferences("BrowserTabs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val globalPrefs = context.getSharedPreferences("BrowserPrefs", Context.MODE_PRIVATE)
    private val tabStatesDir: File by lazy {
        File(context.filesDir, "tab_states").apply {
            if (!exists()) mkdirs()
        }
    }
    private val recentlyClosedDir: File by lazy {
        File(context.filesDir, "recently_closed_tabs").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun getTabsKey(profileId: String) = "tabs_list_json_$profileId"
    private fun getActiveTabIndexKey(profileId: String) = "active_tab_index_$profileId"
    private fun getStateFile(tabId: Long): File = File(tabStatesDir, "$tabId.state")
    private fun getRecentlyClosedFile(profileId: String): File {
        val safeId = profileId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(recentlyClosedDir, "$safeId.json")
    }

    fun getActiveTabIndex(profileId: String): Int = prefs.getInt(getActiveTabIndexKey(profileId), 0)

    private fun writeStateFileAtomically(tabId: Long, stateString: String) {
        synchronized(lockForTab(tabId)) {
            val target = getStateFile(tabId)
            val temp = File(tabStatesDir, "$tabId.state.tmp")
            temp.writeText(stateString)
            if (!temp.renameTo(target)) {
                target.writeText(stateString)
                temp.delete()
            }
        }
    }

    fun saveTabStateAsync(tabId: Long, stateString: String?) {
        if (stateString.isNullOrBlank()) {
            deleteTabState(tabId)
            return
        }
        pendingStateWrites[tabId] = stateString
        ioScope.launch {
            try {
                writeStateFileAtomically(tabId, stateString)
            } catch (_: Exception) {
            } finally {
                pendingStateWrites.remove(tabId, stateString)
            }
        }
    }

    fun saveTabStateSync(tabId: Long, stateString: String?) {
        if (stateString.isNullOrBlank()) {
            pendingStateWrites.remove(tabId)
            synchronized(lockForTab(tabId)) {
                try {
                    getStateFile(tabId).delete()
                    File(tabStatesDir, "$tabId.state.tmp").delete()
                } catch (_: Exception) {
                }
            }
            return
        }
        pendingStateWrites[tabId] = stateString
        try {
            writeStateFileAtomically(tabId, stateString)
        } catch (_: Exception) {
        } finally {
            pendingStateWrites.remove(tabId, stateString)
        }
    }

    fun loadTabState(tabId: Long): String? {
        pendingStateWrites[tabId]?.let { return it }
        return synchronized(lockForTab(tabId)) {
            try {
                val file = getStateFile(tabId)
                if (file.exists()) file.readText() else null
            } catch (_: Exception) {
                null
            }
        }
    }

    fun deleteTabState(tabId: Long) {
        pendingStateWrites.remove(tabId)
        ioScope.launch {
            synchronized(lockForTab(tabId)) {
                try {
                    getStateFile(tabId).delete()
                    File(tabStatesDir, "$tabId.state.tmp").delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun pruneOrphanTabStates(validTabIds: Set<Long>) {
        ioScope.launch {
            try {
                tabStatesDir.listFiles()?.forEach { file ->
                    val name = file.name
                    if (name.endsWith(".state")) {
                        val id = name.removeSuffix(".state").toLongOrNull()
                        if (id != null && !validTabIds.contains(id) && !pendingStateWrites.containsKey(id)) {
                            synchronized(lockForTab(id)) {
                                if (!pendingStateWrites.containsKey(id)) {
                                    file.delete()
                                }
                            }
                        }
                    } else if (name.endsWith(".state.tmp")) {
                        file.delete()
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun saveTabs(
        profileId: String,
        tabs: List<Tab> = emptyList(),
        activeTabIndex: Int,
        commit: Boolean = false
    ) {
        prefs.edit(commit = commit) {
            putString(getTabsKey(profileId), json.encodeToString(tabs))
            putInt(getActiveTabIndexKey(profileId), activeTabIndex)
        }
    }

    fun freezeAllTabs(profileId: String) {
        val tabs = loadTabs(profileId, null)
        if (tabs.isNotEmpty()) {
            val activeIndex = getActiveTabIndex(profileId)
            saveTabs(profileId, tabs, activeIndex)
        }
    }

    private fun writeRecentlyClosedFileAtomically(profileId: String, jsonString: String) {
        synchronized(recentlyClosedLock) {
            val target = getRecentlyClosedFile(profileId)
            val temp = File(recentlyClosedDir, "${target.name}.tmp")
            temp.writeText(jsonString)
            if (!temp.renameTo(target)) {
                target.writeText(jsonString)
                temp.delete()
            }
        }
    }

    fun saveRecentlyClosedTabsAsync(profileId: String, tabs: List<Tab>) {
        if (tabs.isEmpty()) {
            clearRecentlyClosedTabs(profileId)
            return
        }
        val encoded = json.encodeToString(tabs)
        pendingRecentlyClosedWrites[profileId] = encoded
        ioScope.launch {
            try {
                writeRecentlyClosedFileAtomically(profileId, encoded)
            } catch (_: Exception) {
            } finally {
                pendingRecentlyClosedWrites.remove(profileId, encoded)
            }
        }
    }

    fun saveRecentlyClosedTabsSync(profileId: String, tabs: List<Tab>) {
        if (tabs.isEmpty()) {
            pendingRecentlyClosedWrites.remove(profileId)
            synchronized(recentlyClosedLock) {
                try {
                    val target = getRecentlyClosedFile(profileId)
                    target.delete()
                    File(recentlyClosedDir, "${target.name}.tmp").delete()
                } catch (_: Exception) {
                }
            }
            return
        }
        val encoded = json.encodeToString(tabs)
        pendingRecentlyClosedWrites[profileId] = encoded
        try {
            writeRecentlyClosedFileAtomically(profileId, encoded)
        } catch (_: Exception) {
        } finally {
            pendingRecentlyClosedWrites.remove(profileId, encoded)
        }
    }

    fun loadRecentlyClosedTabs(profileId: String): MutableList<Tab> {
        val raw = pendingRecentlyClosedWrites[profileId] ?: synchronized(recentlyClosedLock) {
            try {
                val file = getRecentlyClosedFile(profileId)
                if (file.exists()) file.readText() else null
            } catch (_: Exception) {
                null
            }
        }
        if (raw.isNullOrBlank()) return mutableListOf()
        return try {
            json.decodeFromString<MutableList<Tab>>(raw)
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun clearRecentlyClosedTabs(profileId: String) {
        pendingRecentlyClosedWrites.remove(profileId)
        ioScope.launch {
            synchronized(recentlyClosedLock) {
                try {
                    val target = getRecentlyClosedFile(profileId)
                    target.delete()
                    File(recentlyClosedDir, "${target.name}.tmp").delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun clearOpenTabs(profileId: String) {
        prefs.edit(commit = true) {
            remove(getTabsKey(profileId))
            remove(getActiveTabIndexKey(profileId))
        }
    }

    fun clearAllTabs(profileId: String) {
        val jsonString = prefs.getString(getTabsKey(profileId), null)
        if (jsonString != null) {
            try {
                val existingTabs = json.decodeFromString<List<Tab>>(jsonString)
                existingTabs.forEach { deleteTabState(it.id) }
            } catch (_: Exception) {
            }
        }
        loadRecentlyClosedTabs(profileId).forEach { deleteTabState(it.id) }
        clearRecentlyClosedTabs(profileId)
        prefs.edit {
            remove(getTabsKey(profileId))
            remove(getActiveTabIndexKey(profileId))
            commit()
        }
    }

    fun loadTabs(profileId: String, intentUrl: String?): MutableList<Tab> {
        val jsonString = prefs.getString(getTabsKey(profileId), null)
        return if (jsonString != null) {
            try {
                if (jsonString.contains("\"savedState\"")) {
                    // migrate legacy inline savedState strings into per-tab state files
                    try {
                        val legacyEntries = json.decodeFromString<List<LegacyTabStateEntry>>(jsonString)
                        legacyEntries.forEach { entry ->
                            if (!entry.savedState.isNullOrBlank()) {
                                saveTabStateAsync(entry.id, entry.savedState)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                val loadedTabs = json.decodeFromString<MutableList<Tab>>(jsonString)
                if (jsonString.contains("\"savedState\"") && loadedTabs.isNotEmpty()) {
                    saveTabs(profileId, loadedTabs, getActiveTabIndex(profileId))
                }
                if (intentUrl != null) {
                    val activeTabIndex = (getActiveTabIndex(profileId) + 1).coerceIn(0, loadedTabs.size)
                    loadedTabs.forEach { it.state = TabState.BACKGROUND }
                    loadedTabs.add(activeTabIndex, Tab(state = TabState.ACTIVE, currentURL = intentUrl, profileId = profileId))
                    prefs.edit { putInt(getActiveTabIndexKey(profileId), activeTabIndex) }
                }
                if (loadedTabs.isEmpty()) return createDefaultTabs(profileId, intentUrl)
                return loadedTabs
            } catch (_: Exception) {
                createDefaultTabs(profileId, intentUrl)
            }
        } else {
            createDefaultTabs(profileId, intentUrl)
        }
    }

    private fun createDefaultTabs(profileId: String, intentUrl: String?): MutableList<Tab> {
        val profilePrefs = context.getSharedPreferences("BrowserPrefs_$profileId", Context.MODE_PRIVATE)

        val customUrl = intentUrl
            ?: profilePrefs.getString("default_url", null)
            ?: globalPrefs.getString("default_url", DefaultSettingValues.URL)
            ?: DefaultSettingValues.URL
        val actualUrl = customUrl.ifBlank { "about:blank" }
        Log.d("marcBlank", "load blank from create default, $actualUrl")

        return mutableListOf(Tab(state = TabState.ACTIVE, currentURL = actualUrl, profileId = profileId))
    }
}