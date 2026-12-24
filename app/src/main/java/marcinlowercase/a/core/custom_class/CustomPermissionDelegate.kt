package marcinlowercase.a.core.custom_class

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.MutableState
import androidx.core.content.ContextCompat
import marcinlowercase.a.R
import marcinlowercase.a.core.constant.drm_access_permission
import marcinlowercase.a.core.constant.generic_location_permission
import marcinlowercase.a.core.constant.generic_notification_permission
import marcinlowercase.a.core.constant.persistent_storage_permission
import marcinlowercase.a.core.constant.storage_access_permission
import marcinlowercase.a.core.data_class.CustomPermissionRequest
import marcinlowercase.a.core.data_class.SiteSettings
import marcinlowercase.a.core.data_class.Tab
import marcinlowercase.a.core.function.toDomain
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import java.util.concurrent.atomic.AtomicBoolean

class CustomPermissionDelegate(
    // The callback to trigger the UI update in the Composable remains the same
    val context: android.content.Context,
    val tab: MutableState<Tab>,
    private val onShowRequest: (CustomPermissionRequest) -> Unit,
    private val siteSettings: Map<String, SiteSettings>,
    private val canAllowAudibleAutoplay: () -> Boolean = { false },
) : GeckoSession.PermissionDelegate {

    override fun onContentPermissionRequest(
        session: GeckoSession,
        perm: GeckoSession.PermissionDelegate.ContentPermission
    ): GeckoResult<Int?>? {

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE) {
            return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE) {
            val decision = if (canAllowAudibleAutoplay()) {
                GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
            } else {
                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
            }
            return GeckoResult.fromValue(decision)
        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION) {
            val domain = perm.uri.toDomain()
            Log.e("marcPerm", "domain : $domain")
            val decision = siteSettings[domain]?.permissionDecisions?.get(generic_location_permission)

            Log.e("marcPerm", "decision : $decision")

            if (decision == false) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else if (decision == true) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            // Create an asynchronous result to wait for the user's interaction
            val result = GeckoResult<Int?>()
            val completed = AtomicBoolean(false)
            val permissionName = context.getString(R.string.desc_permission_location)

            val customRequest = CustomPermissionRequest(
                origin = perm.uri,
                title = permissionName,
                rationale = "This site wants to use your device's location.",
                iconResAllow = R.drawable.ic_location_on,
                iconResDeny = R.drawable.ic_location_off,
                permissionsToRequest = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                onResult = { permissionsMap, pendingRequest ->
                    if (completed.compareAndSet(false, true)) {
                        val isGranted = permissionsMap[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                                permissionsMap[Manifest.permission.ACCESS_COARSE_LOCATION] == true

                        if (isGranted) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                    }

                    pendingRequest.value = null
                },
                isSystemRequest = false
            )

            // Trigger the Compose panel to slide up
            onShowRequest(customRequest)
            return result
        }
//        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION) {
//
//            Log.e("marcPerm", "domain : ${perm.uri.toDomain()}")
//            val decision = siteSettings[perm.uri.toDomain()]?.permissionDecisions?.get(generic_location_permission)
//
//            Log.e("marcPerm", "decision : $decision")
//
//            if (decision == false) {
//                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
//            }
//            return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
//        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION) {
            val domain = perm.uri.toDomain()

            // Define the key so the ViewModel's automatic saver aligns perfectly with our checker.
            val notificationPermissionKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.POST_NOTIFICATIONS
            } else {
                // Android 12 and below don't use OS-level notification permissions.
                generic_notification_permission
            }

            // Check if the ViewModel already remembered this decision in memory/disk
            val decision = siteSettings[domain]?.permissionDecisions?.get(notificationPermissionKey)

            if (decision == false) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else if (decision == true) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            val result = GeckoResult<Int?>()
            val completed = AtomicBoolean(false)

            val permissionName = context.getString(R.string.desc_permission_notifications)

            val customRequest = CustomPermissionRequest(
                origin = perm.uri,
                title = permissionName,
                rationale = "This site wants to send you notifications.",
                iconResAllow = R.drawable.ic_notifications,
                iconResDeny = R.drawable.ic_notifications_off,
                permissionsToRequest = listOf(notificationPermissionKey),
                onResult = { permissionsMap, pendingRequest ->
                    if (completed.compareAndSet(false, true)) {
                        val isGranted = permissionsMap[notificationPermissionKey] == true

                        if (isGranted) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                    }

                    pendingRequest.value = null
                },
                isSystemRequest = false
            )

            onShowRequest(customRequest)
            return result
        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE) {
            val domain = perm.uri.toDomain()

            // We use a benign, auto-granted Android permission as a unique "key" so your ViewModel
            // automatically saves it without triggering an actual OS permission popup.
            val storagePermissionKey = persistent_storage_permission

            // Check if the ViewModel already remembered this decision
            val decision = siteSettings[domain]?.permissionDecisions?.get(storagePermissionKey)

            if (decision == false) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else if (decision == true) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            val result = GeckoResult<Int?>()
            val completed = AtomicBoolean(false)

            val permissionName = context.getString(R.string.desc_permission_storage)

            val customRequest = CustomPermissionRequest(
                origin = perm.uri,
                title = permissionName,
                rationale = "This site wants to store data persistently to work offline or save local data.",
                iconResAllow = R.drawable.ic_persistent_storage,
                iconResDeny = R.drawable.ic_persistent_storage_deny,
                permissionsToRequest = listOf(storagePermissionKey),
                onResult = { permissionsMap, pendingRequest ->
                    if (completed.compareAndSet(false, true)) {
                        val isGranted = permissionsMap[storagePermissionKey] == true

                        if (isGranted) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                    }

                    pendingRequest.value = null
                },
                isSystemRequest = false
            )

            onShowRequest(customRequest)
            return result
        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS) {
            val domain = perm.uri.toDomain()

            // We use another benign, auto-granted Android permission as a unique "key"
            // so your ViewModel auto-saves it without triggering an OS permission popup.
            val drmPermissionKey = drm_access_permission

            // Check if the ViewModel already remembered this decision
            val decision = siteSettings[domain]?.permissionDecisions?.get(drmPermissionKey)

            if (decision == false) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else if (decision == true) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            val result = GeckoResult<Int?>()
            val completed = AtomicBoolean(false)

            val permissionTitle = context.getString(R.string.desc_permission_drm)

            val customRequest = CustomPermissionRequest(
                origin = perm.uri,
                title = permissionTitle,
                rationale = "This site wants to play protected/encrypted media (DRM).",
                iconResAllow = R.drawable.ic_media_output,
                iconResDeny = R.drawable.ic_media_output_off,
                permissionsToRequest = listOf(drmPermissionKey),
                onResult = { permissionsMap, pendingRequest ->
                    if (completed.compareAndSet(false, true)) {
                        val isGranted = permissionsMap[drmPermissionKey] == true

                        if (isGranted) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                    }

                    pendingRequest.value = null
                },
                isSystemRequest = false
            )

            onShowRequest(customRequest)
            return result
        }

        if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS) {
            val domain = perm.uri.toDomain()
            val decision = siteSettings[domain]?.permissionDecisions?.get(storage_access_permission)

            if (decision == false) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            } else if (decision == true) {
                return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
            }

            val result = GeckoResult<Int?>()
            val completed = AtomicBoolean(false)
            val permissionTitle = context.getString(R.string.desc_permission_storage_access)

            val customRequest = CustomPermissionRequest(
                origin = perm.uri,
                title = permissionTitle,
                rationale = "allow $domain to access cookies and site data while embedded.",
                iconResAllow = R.drawable.ic_link,
                iconResDeny = R.drawable.ic_link_off,
                permissionsToRequest = listOf(storage_access_permission),
                onResult = { permissionsMap, pendingRequest ->
                    if (completed.compareAndSet(false, true)) {
                        val isGranted = permissionsMap[storage_access_permission] == true
                        if (isGranted) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                        } else {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        }
                    }
                    pendingRequest.value = null
                },
                isSystemRequest = false
            )

            onShowRequest(customRequest)
            return result
        }

        return super.onContentPermissionRequest(session, perm)
    }


    override fun onAndroidPermissionsRequest(
        session: GeckoSession,
        permissions: Array<out String>?,
        callback: GeckoSession.PermissionDelegate.Callback
    ) {
        var requestTitle = "Default title"
        var requestRationale = "Default Rationale"
        var requestAllowIcon = R.drawable.ic_bug
        var requestDenyIcon = R.drawable.ic_bug

        if (permissions.isNullOrEmpty()) {
            callback.reject()
            return
        }
        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }


        var decision: Boolean? = false
        val domain = tab.value.currentURL.toDomain()
        if (permissions.contains("android.permission.ACCESS_FINE_LOCATION") || permissions.contains(
                "android.permission.ACCESS_COARSE_LOCATION"
            )
        ) {

//            checkSavedSiteSettings("android.permission.CAMERA")
            decision = siteSettings[domain]?.permissionDecisions?.get(generic_location_permission)
            Log.i("marcPerm", "location decision: ${decision}")


            // Show the UI that will eventually trigger the system permission launcher
            requestTitle = context.getString(R.string.desc_permission_location)

            requestRationale = "This site wants to use your device's location."
            requestAllowIcon = R.drawable.ic_location_on
            requestDenyIcon = R.drawable.ic_location_off
        }

        if (permissions.contains("android.permission.CAMERA")) {
            // Show the UI that will eventually trigger the system permission launcher
            decision = siteSettings[domain]?.permissionDecisions?.get(Manifest.permission.CAMERA)

            requestTitle = context.getString(R.string.desc_permission_camera)

            requestRationale = "This site wants to use your device's camera."
            requestAllowIcon = R.drawable.ic_camera_on
            requestDenyIcon = R.drawable.ic_camera_off


        }
        if (permissions.contains("android.permission.RECORD_AUDIO")) {

            decision = siteSettings[domain]?.permissionDecisions?.get(Manifest.permission.RECORD_AUDIO)

            // Show the UI that will eventually trigger the system permission launcher
            requestTitle = context.getString(R.string.desc_permission_microphone)

            requestRationale = "This site wants to use your device's microphone."
            requestAllowIcon = R.drawable.ic_mic_on
            requestDenyIcon = R.drawable.ic_mic_off
        }


        if (decision == true && allGranted) { // && is granted android already
            Log.i("marcPerm", "onAndroidPermissionsRequest: granted")
            callback.grant()
            return
        }
//        else if (decision == false) {
//            callback.reject()
//            return
//
//        }

        val completed = AtomicBoolean(false)
        val customRequest = CustomPermissionRequest(
            origin = tab.value.currentURL,
            title = requestTitle,
            rationale = requestRationale,
            iconResAllow = requestAllowIcon,
            iconResDeny = requestDenyIcon,
            permissionsToRequest = permissions.toList(),
            onResult = { permissionsMap, pendingRequest ->
                if (completed.compareAndSet(false, true)) {
                    if (permissionsMap.any { it.value }) {
                        callback.grant()
                        Log.i("marcPerm", "onAndroidPermissionsRequest: granted")
                    } else {
                        callback.reject()
                        pendingRequest.value = null
                    }
                } else {
                    pendingRequest.value = null
                }
            }
        )
        onShowRequest(customRequest)


    }

    private var pendingMediaCallback: GeckoSession.PermissionDelegate.MediaCallback? = null
    private var originalVideoSources: Array<out GeckoSession.PermissionDelegate.MediaSource>? = null
    private var originalAudioSources: Array<out GeckoSession.PermissionDelegate.MediaSource>? = null
    private var cameraPermissionGranted: Boolean = false


    private fun getEffectiveDomain(uri: String): String {
        val isLoopback = uri.startsWith("http://127.0.0.1", ignoreCase = true) ||
                uri.startsWith("http://localhost", ignoreCase = true) ||
                uri.startsWith("local://", ignoreCase = true)

        return if (isLoopback) {
            tab.value.currentURL.toDomain()
        } else {
            uri.toDomain()
        }
    }

    override fun onMediaPermissionRequest(
        session: GeckoSession,
        uri: String,
        video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
        callback: GeckoSession.PermissionDelegate.MediaCallback
    ) {

        var videoSource : GeckoSession.PermissionDelegate.MediaSource? = null
        var audioSource : GeckoSession.PermissionDelegate.MediaSource? = null


        val context = context
        val hasAudio = if (audio != null) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        val hasVideo = if (video != null) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!hasAudio || !hasVideo) {
            // We don't have OS permission, so we can't give Site permission.
            callback.reject()
            return
        }
        val domain = getEffectiveDomain(uri)

        val videoDecision = siteSettings[domain]?.permissionDecisions?.get(Manifest.permission.CAMERA)
        val audioDecision = siteSettings[domain]?.permissionDecisions?.get(Manifest.permission.RECORD_AUDIO)





        val isRequestingVideo = !video.isNullOrEmpty()
        val isRequestingAudio = !audio.isNullOrEmpty()

//        if ( isRequestingVideo && isRequestingAudio && videoDecision == true && audioDecision == true) {
//            callback.grant(video?.first(), audio?.first())
//
//            return
//        }

        if (isRequestingVideo && !isRequestingAudio && videoDecision == false) {
            callback.reject()
            return
        } else if (isRequestingAudio && !isRequestingVideo && audioDecision == false) {
            callback.reject()
            return
        } else if (isRequestingVideo && isRequestingAudio && (videoDecision == false || audioDecision == false)) {
            callback.reject()
            return
        }

        if (videoDecision == true && isRequestingVideo) {

//            callback.grant(video?.first(), audio?.first())
            videoSource = video.first()
//            isRequestingVideo = false

        }
        if (isRequestingAudio && audioDecision == true) {
//            callback.grant( null, audio?.first())
            audioSource = audio.first()
//            isRequestingAudio = false

        }
     
        if (!isRequestingVideo && !isRequestingAudio) {
            callback.reject()
            return
        }


        // SCENARIO 1 & 2: Only one permission is requested (simple case)
        if (isRequestingVideo && !isRequestingAudio) {


            if (videoDecision == true) {
                callback.grant(videoSource, null)
                return
            }

            askForSinglePermission(
                uri,
                "camera",
                Manifest.permission.CAMERA
            ) { granted ->
                val videoSource = if (granted) video.first() else null
                callback.grant(videoSource, null)
            }
            return
        }
        if (!isRequestingVideo && isRequestingAudio) {
            if (audioDecision == true) {
                callback.grant(null, audioSource)
                return
            }

            askForSinglePermission(uri, "microphone", Manifest.permission.RECORD_AUDIO) { granted ->
                val audioSource = if (granted) audio.first() else null
                callback.grant(null, audioSource)
            }
            return
        }

        // SCENARIO 3: Both are requested (orchestrated case)
        if (isRequestingVideo && isRequestingAudio) {
            // Store the state needed for the multistep flow
            if (videoDecision == true && audioDecision == true) {
                callback.grant(videoSource, audioSource)
                return
            }
            pendingMediaCallback = callback
            originalVideoSources = video
            originalAudioSources = audio
            cameraPermissionGranted = false // Reset state

            //Log.i("PermissionRelated", "onMediaPermissionRequest: BOTH")

            // Start the flow by asking for the camera first
            askForCameraThenMicrophone(uri, videoDecision, audioDecision)
        }
    }

    private fun askForSinglePermission(
        uri: String,
        type: String,
        permission: String,
        onResult: (Boolean) -> Unit
    ) {
        var permissionName = context.getString(R.string.desc_permission_camera)

        var allowIcon = R.drawable.ic_camera_on
        var denyIcon = R.drawable.ic_camera_off
        if (type == "microphone") {
            permissionName = context.getString(R.string.desc_permission_microphone)

            allowIcon = R.drawable.ic_mic_on
            denyIcon = R.drawable.ic_mic_off
        }
        val targetOrigin = if (uri.startsWith("http://127.0.0.1", ignoreCase = true) ||
            uri.startsWith("http://localhost", ignoreCase = true)) {
            tab.value.currentURL
        } else {
            uri
        }

        val customRequest = CustomPermissionRequest(
            origin = targetOrigin,
            title = permissionName,
            rationale = "$targetOrigin wants to use your $type.",
            iconResAllow = allowIcon,
            iconResDeny = denyIcon,
            permissionsToRequest = listOf(permission),
            onResult = { permissionsMap, pendingRequest ->
                onResult(permissionsMap.any { it.value })
                pendingRequest.value = null
            },
            isSystemRequest = false,
        )
        onShowRequest(customRequest)
    }

    private fun askForCameraThenMicrophone(uri: String, videoDecision: Boolean?, audioDecision: Boolean?) {

        if (videoDecision == true ){
            this.cameraPermissionGranted = true
            askForMicrophone(uri, audioDecision)
            return

        }
        val permissionName = context.getString(R.string.desc_permission_camera)
        val completed = AtomicBoolean(false)
        lateinit var cameraRequest: CustomPermissionRequest

        cameraRequest = CustomPermissionRequest(
            origin = uri,
            title = permissionName,
            rationale = "$uri wants to use your camera.",
            iconResAllow = R.drawable.ic_camera_on,
            iconResDeny = R.drawable.ic_camera_off,
            permissionsToRequest = listOf(Manifest.permission.CAMERA),
            onResult = { permissionsMap, pendingRequest ->
                if (!completed.compareAndSet(false, true)) return@CustomPermissionRequest
                val wasSuperseded = pendingRequest.value !== cameraRequest
                if (!wasSuperseded) {
                    pendingRequest.value = null
                } else {
                    // reject without advancing to microphone when replaced by another request
                    pendingMediaCallback?.reject()
                    pendingMediaCallback = null
                    originalVideoSources = null
                    originalAudioSources = null
                    return@CustomPermissionRequest
                }
                this.cameraPermissionGranted = permissionsMap.any { it.value }
                askForMicrophone(uri, audioDecision)
            },
            isSystemRequest = false,
        )

        onShowRequest(cameraRequest)
    }

    private fun askForMicrophone(uri: String, audioDecision: Boolean?) {
        if (audioDecision == true) {
            val microphonePermissionGranted = true

            // FINAL STEP: Combine results and call the original callback
            val videoSource =
                if (cameraPermissionGranted) originalVideoSources?.first() else null
            val audioSource =
                if (microphonePermissionGranted) originalAudioSources?.first() else null

            if (videoSource != null || audioSource != null) {
                pendingMediaCallback?.grant(videoSource, audioSource)
            } else {
                pendingMediaCallback?.reject()
            }

            // Clean up state to prevent memory leaks
            pendingMediaCallback = null
            originalVideoSources = null
            originalAudioSources = null
            return
        }
        val permissionName = context.getString(R.string.desc_permission_microphone)
        val completed = AtomicBoolean(false)
        lateinit var microphoneRequest: CustomPermissionRequest

        microphoneRequest = CustomPermissionRequest(
            origin = uri,
            title = permissionName,
            rationale = "$uri wants to use your microphone.",
            iconResAllow = R.drawable.ic_mic_on,
            iconResDeny = R.drawable.ic_mic_off,
            permissionsToRequest = listOf(Manifest.permission.RECORD_AUDIO),
            onResult = { permissionsMap, pendingRequest ->
                if (!completed.compareAndSet(false, true)) return@CustomPermissionRequest
                val microphonePermissionGranted = permissionsMap.any { it.value }

                val videoSource =
                    if (cameraPermissionGranted) originalVideoSources?.first() else null
                val audioSource =
                    if (microphonePermissionGranted) originalAudioSources?.first() else null

                if (videoSource != null || audioSource != null) {
                    pendingMediaCallback?.grant(videoSource, audioSource)
                } else {
                    pendingMediaCallback?.reject()
                }

                pendingMediaCallback = null
                originalVideoSources = null
                originalAudioSources = null

                if (pendingRequest.value === microphoneRequest) {
                    pendingRequest.value = null
                }
            },
            isSystemRequest = false,
        )
        onShowRequest(microphoneRequest)
    }

}