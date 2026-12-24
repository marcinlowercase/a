package marcinlowercase.a.core.data_class

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.Serializable
import marcinlowercase.a.core.constant.DefaultSettingValues
import marcinlowercase.a.core.enum_class.WindowMode
import marcinlowercase.a.ui.panel.isColorDark
import kotlin.math.ceil
import kotlin.math.round
import kotlin.math.roundToInt
import marcinlowercase.a.core.enum_class.SharpMode
import marcinlowercase.a.core.enum_class.PipAction
import marcinlowercase.a.core.enum_class.MediaControlMode

const val BASE_RADIUS = 28f
@Serializable
data class BrowserSettings(
    val isFirstAppLoad: Boolean,
    val isFirstSplitLoad: Boolean = true,
    val isFirstFloatLoad: Boolean = true,
    val padding: Float,
    val currentCornerRadius: Float,
    val floatCornerRadius: Float,
    val splitCornerRadius: Float,
    val hardwareCornerRadius: Float,
    val displayCornerRadii: Map<String, Float> = emptyMap(),
    val configuredCornerRadiusKeys: Set<String> = emptySet(),
    val defaultUrl: String,
    val animationSpeed: Float,
    val singleLineHeight: Float,
    val isAdBlockEnabled: Boolean = true,
    val isDesktopMode: Boolean,
    val sharpMode: Int = DefaultSettingValues.SHARP_MODE,
    val cursorContainerSize: Float,
    val cursorPointerSize: Float,
    val cursorTrackingSpeed: Float,
    val showSuggestions: Boolean,
    val closedTabHistorySize: Float,
//    val backSquareOffsetX: Float = -1f,
//    val backSquareOffsetY: Float = 0f,
    val backSquareX: Float = 1f,
    val backSquareY: Float = 1f,
    // changed the offset into percentage/ratio base on the orbit of the backsquare
    // PROBLEM: we need to calculate the value every single time we open the app ???
    val backSquareIdleOpacity: Float = 0.2f,
    val maxListHeight: Float =  2f,
    val searchEngine: Int = 0,
    val isFullscreenMode: Boolean,
    val highlightColor: Int,
    val isGuideModeEnabled: Boolean = true,
    val optionsOrder: String,
    val settingsOrder: String,
    val hiddenOptions: String,
    val isEnabledConfirmation: Boolean,
    val isEnabledBackgroundPlayback: Boolean,
    val isEnabledMaterialYou: Boolean,
    val isTabsPanelLock: Boolean = true,
    val isLandscapeUrlBarOnRight: Boolean = false,

    val isEnabledMediaControl: Boolean,
    val mediaControlMode: Int = DefaultSettingValues.MEDIA_CONTROL_MODE,
    val mediaSeekStep: Float = DefaultSettingValues.MEDIA_SEEK_STEP,
    val pipActions: String = DefaultSettingValues.PIP_ACTIONS,
    val isEnabledOutSync: Boolean,
    val isEnabledImmersiveWebview: Boolean = DefaultSettingValues.IS_ENABLED_IMMERSIVE_WEBVIEW,
    val memoryUsage: Int,
) {


    fun cornerRadiusForLayer(layer: Int): Float {
        if (layer == 0) return currentCornerRadius
        if (layer == 1) return (maxOf(currentCornerRadius, BASE_RADIUS) - padding).coerceAtLeast(0f)
        return (cornerRadiusForLayer(layer - 1) - padding).coerceAtLeast(0f)

//        // DON'T USE THIS LOGIC --> THE REASON is That some OEM can HIDE the nav bar that lead to the bottom edge of software touch hardware line so better keep the corner radius of software always match hardware's
//        // if it is fullscreen mode, because the corner radius of the app will touch the real hardware corner radius, so we gonna return the set corner radius to match software radius with hardware radius
//        if (isFullscreenMode) {
//            if (layer == 0) return currentCornerRadius
//            if (layer == 1) return (maxOf(currentCornerRadius, BASE_RADIUS) - padding).coerceAtLeast(0f)
//            return (cornerRadiusForLayer(layer - 1) - padding).coerceAtLeast(0f)
//        }
//        // if it is not fullscreen mode
//        // on standard current android 17, there is still no options to hide the bottom nav bar( but on other oem ROMs they have it)
//        // so the screen gonna have status bar on top and nav bar on bottom
//        // that means the corner of the app (software) does not touch the hardware
//        // so we can use base radius for app corner radius
//        else {
//            if (layer == 0) return maxOf(currentCornerRadius, BASE_RADIUS)
//            return (cornerRadiusForLayer(layer - 1) - padding).coerceAtLeast(0f)
//        }

    }

    fun heightForLayer(layer: Int): Float {

        return if ((cornerRadiusForLayer(layer) * 2f) > minHeightForLayer(layer)) {
            cornerRadiusForLayer(layer) * 2f
        } else {
            minHeightForLayer(layer)
        }
    }
    fun minHeightForLayer(layer: Int) : Float {
        return singleLineHeight - (padding * layer* 2)
    }

    fun getMaxListHeight(
        mode: WindowMode,
        isDoubleLayout: Boolean = false,
        ignoreSplitClamp: Boolean = false
    ): Float {
        return if ((mode == WindowMode.SPLIT && !ignoreSplitClamp) || isDoubleLayout) {
            minOf(maxListHeight, 1.0f)
        } else {
            maxListHeight
        }
    }
    fun getAppsListHeight(
        mode: WindowMode,
        isDoubleLayout: Boolean = false,
        ignoreSplitClamp: Boolean = false
    ): Float {
        return when {
            mode == WindowMode.SPLIT && !ignoreSplitClamp -> 1.0f
            isDoubleLayout -> 2.0f
            else -> maxListHeight
        }
    }
    fun maxContainerSizeForLayer(
        layer: Int,
        mode: WindowMode = WindowMode.FULLSCREEN,
        isDoubleLayout: Boolean = false,
        listHeightOverride: Float? = null,
        ignoreSplitClamp: Boolean = false
    ): Float {
        val listHeight = listHeightOverride ?: getMaxListHeight(mode, isDoubleLayout, ignoreSplitClamp)
        val fullyDisplayRow = round(listHeight)
        val numberOfPaddings = fullyDisplayRow + if (ceil(listHeight) > listHeight) 2 else 1

        return (heightForLayer(layer) * listHeight) + (padding * numberOfPaddings)
    }
//    fun maxContainerSizeForLayer(layer: Int): Float {
//        return (heightForLayer(layer) * maxListHeight) + (padding * (maxListHeight.toInt()  + 1))
//    }

    fun animationSpeedForLayer(layer: Int): Int {
        val adjusted = animationSpeed - 50f * layer
        return adjusted.coerceAtLeast(0f).roundToInt()
    }
    fun onHighlight(): Int {
        return if (isColorDark(highlightColor)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    }
    fun offHighlight(): Int {
        return if (!isColorDark(highlightColor)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    }

    fun isMaterialYou() : Boolean {
        return isEnabledMaterialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
    fun isFirstLoadForMode(mode: WindowMode): Boolean = isFirstLoadFor(0, mode)

    fun isFirstLoadFor(displayId: Int, mode: WindowMode): Boolean {
        return cornerRadiusKey(displayId, mode) !in configuredCornerRadiusKeys
    }

    fun cornerRadiusFor(displayId: Int, mode: WindowMode): Float {
        val key = cornerRadiusKey(displayId, mode)
        return displayCornerRadii[key] ?: when {
            displayId == 0 && mode == WindowMode.FULLSCREEN -> hardwareCornerRadius
            displayId == 0 && mode == WindowMode.SPLIT -> splitCornerRadius
            displayId == 0 && mode == WindowMode.FLOAT -> floatCornerRadius
            else -> 0f
        }
    }

    companion object {
        fun cornerRadiusKey(displayId: Int, mode: WindowMode): String = "$displayId:${mode.name}"
    }

    fun currentSharpMode(): SharpMode = SharpMode.entries.getOrElse(sharpMode) { SharpMode.ROUND }

    fun currentMediaControlMode(): MediaControlMode =
        MediaControlMode.entries.getOrElse(mediaControlMode) { MediaControlMode.NONE }

    fun getPipActionList(): List<PipAction> {
        return pipActions.split(",")
            .mapNotNull { token ->
                try {
                    PipAction.valueOf(token.trim())
                } catch (_: Exception) {
                    null
                }
            }
            .take(3)
    }
}
@Composable
fun BrowserSettings.activeOnHighlight(): Int {
    return if (isMaterialYou()) {
        MaterialTheme.colorScheme.background.toArgb()
    } else {
        // Fallback to your custom math
        onHighlight()
    }
}

@Composable
fun BrowserSettings.activeOffHighlight(): Int {
    return if (isMaterialYou()) {
        MaterialTheme.colorScheme.onBackground.toArgb()
    } else {
        // Fallback to your custom math
        offHighlight()
    }
}
