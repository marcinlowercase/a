package marcinlowercase.a.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import marcinlowercase.a.core.data_class.LandscapeInputSession
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import marcinlowercase.a.R
import marcinlowercase.a.core.enum_class.BrowserSettingField
import marcinlowercase.a.core.enum_class.LayoutMode
import marcinlowercase.a.core.enum_class.SearchEngine
import marcinlowercase.a.ui.viewmodel.LocalBrowserViewModel
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.res.stringResource
import marcinlowercase.a.ui.component.CustomIconButton
import androidx.compose.runtime.rememberUpdatedState

//
//enum class SettingPanelView {
//    MAIN, CORNER_RADIUS, PADDING, ANIMATION_SPEED, CURSOR_CONTAINER_SIZE,
//    CURSOR_TRACKING_SPEED, BACK_SQUARE_OPACITY, DEFAULT_URL, INFO,
//    CLOSED_TAB_HISTORY_SIZE, MAX_LIST_HEIGHT, SEARCH_ENGINE,
//    SINGLE_LINE_HEIGHT, HIGHLIGHT_COLOR,
//}

@Composable
fun SliderSetting(
    textEnabled: Boolean = true,
    field: BrowserSettingField,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onBackClick: () -> Unit,
    textFieldValueFun: (String) -> String,
    storeValueFun: (String) -> Float = {digits ->
        textFieldValueFun(digits).toFloatOrNull() ?: 0f
    },
    afterDecimal: Boolean = true,
    iconID: Int,
    digitCount: Int = 4,
) {
    val viewModel = LocalBrowserViewModel.current
    val settings = viewModel.browserSettings.collectAsState()
    val uiState = viewModel.uiState.collectAsState()

    val currentSettingOriginalValue = remember(settings, field) {
        when (field) {
            BrowserSettingField.CORNER_RADIUS -> settings.value.currentCornerRadius
            BrowserSettingField.PADDING -> settings.value.padding
            BrowserSettingField.ANIMATION_SPEED -> settings.value.animationSpeed
            BrowserSettingField.SINGLE_LINE_HEIGHT -> settings.value.singleLineHeight
            BrowserSettingField.CURSOR_CONTAINER_SIZE -> settings.value.cursorContainerSize
            BrowserSettingField.CURSOR_TRACKING_SPEED -> settings.value.cursorTrackingSpeed
            BrowserSettingField.CLOSED_TAB_HISTORY_SIZE -> settings.value.closedTabHistorySize
            BrowserSettingField.BACK_SQUARE_OPACITY -> settings.value.backSquareIdleOpacity
            BrowserSettingField.MAX_LIST_HEIGHT -> settings.value.maxListHeight
            BrowserSettingField.SEARCH_ENGINE -> settings.value.searchEngine.toFloat()
            BrowserSettingField.MEMORY_USAGE -> settings.value.memoryUsage.toFloat()
            BrowserSettingField.MEDIA_SEEK_STEP -> settings.value.mediaSeekStep
            else -> 0f
        }
    }


    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var digits by remember {
        mutableStateOf(
            ((currentSettingOriginalValue * if (afterDecimal) 100f else 1f).roundToInt())
                .toString()
                .padStart(digitCount, '0')

        )
    }


    // 1. The raw digits are the single source of truth.
    // Initialize it from the global browserSettings.value.


    val sliderValue = (digits.toIntOrNull() ?: 0) / if (afterDecimal) 100f else 1f


    val commitTextFieldValue = {
        val parsedValue = storeValueFun(digits)
        val coercedValue = parsedValue.coerceIn(valueRange)

        // Update the global settings with the coerced value.
        viewModel.updateField(field, coercedValue)

        // CRUCIAL: Update the 'digits' state based on the coerced value.
        // This forces the TextField to display the corrected number (e.g., "60.00").
        digits = ((coercedValue * if (afterDecimal) 100 else 1).roundToInt())
            .toString()
            .padStart(digitCount, '0')
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(
                settings.value.cornerRadiusForLayer(2).dp
            ))
            .padding(settings.value.padding.dp * 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    settings.value.heightForLayer( 3).dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {

            // Back button to return to the main settings view

            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurface)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )


            ) {
                Icon(
                    painter = painterResource(
                        id = if (settings.value.isFirstLoadFor(uiState.value.currentDisplayId, uiState.value.windowMode)) {
                            R.drawable.ic_check
                        } else {
                            R.drawable.ic_arrow_back
                        }
                    ),
                    contentDescription = "Back to Settings",
                    tint = MaterialTheme.colorScheme.surfaceContainer
                )
            }

            val isLandscapeLayout = uiState.value.useFullscreenTextInput
            val currentIsLandscapeLayout by rememberUpdatedState(isLandscapeLayout)
            var prevIsLandscapeLayout by remember { mutableStateOf(isLandscapeLayout) }
            val currentPrevIsLandscapeLayout by rememberUpdatedState(prevIsLandscapeLayout)
            var isSliderFieldFocused by remember { mutableStateOf(false) }

            val openSliderOverlay: () -> Unit = {
                var overlayDigits = digits
                val startingDigits = digits
                viewModel.landscapeInputSession.value = LandscapeInputSession(
                    initialText = textFieldValueFun(digits),
                    selectAllOnOpen = true,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    onFormatText = { oldStr, newStr ->
                        val oldDigitsOnly = oldStr.filter { it.isDigit() }
                        val newDigitsOnly = newStr.filter { it.isDigit() }

                        when {
                            newStr.isEmpty() -> {
                                overlayDigits = "0".repeat(digitCount)
                            }
                            oldStr.length > 1 && newStr.length == 1 -> {
                                if (newDigitsOnly.length == 1) {
                                    overlayDigits = newDigitsOnly.padStart(digitCount, '0')
                                }
                            }
                            newDigitsOnly.length == oldDigitsOnly.length + 1 -> {
                                var diffIdx = 0
                                while (diffIdx < oldStr.length && diffIdx < newStr.length && oldStr[diffIdx] == newStr[diffIdx]) {
                                    diffIdx++
                                }
                                val addedChar = newStr.getOrNull(diffIdx)?.takeIf { it.isDigit() }
                                    ?: newDigitsOnly.last()
                                overlayDigits = (overlayDigits + addedChar).takeLast(digitCount)
                            }
                            newStr.length < oldStr.length -> {
                                val delCount = (oldDigitsOnly.length - newDigitsOnly.length).coerceAtLeast(1)
                                repeat(delCount) {
                                    overlayDigits = ("0$overlayDigits").take(digitCount)
                                }
                            }
                            newDigitsOnly != oldDigitsOnly && newDigitsOnly.isNotEmpty() -> {
                                overlayDigits = newDigitsOnly.takeLast(digitCount).padStart(digitCount, '0')
                            }
                        }

                        digits = overlayDigits
                        val liveVal = storeValueFun(overlayDigits)
                        if (liveVal in valueRange) {
                            viewModel.updateField(field, liveVal)
                        }
                        textFieldValueFun(overlayDigits)
                    },
                    onCommit = { _, _ ->
                        digits = overlayDigits
                        commitTextFieldValue()
                    },
                    onCancel = {
                        digits = startingDigits
                        commitTextFieldValue()
                    }
                )
            }

            LaunchedEffect(isLandscapeLayout) {
                val turnedOn = isLandscapeLayout && !prevIsLandscapeLayout
                prevIsLandscapeLayout = isLandscapeLayout
                if (turnedOn && textEnabled && isSliderFieldFocused && viewModel.landscapeInputSession.value == null) {
                    isSliderFieldFocused = false
                    openSliderOverlay()
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                BasicTextField(
                    enabled = textEnabled && !isLandscapeLayout,
                    readOnly = isLandscapeLayout,
                    value = textFieldValueFun(digits),
                    onValueChange = {},
                    modifier = Modifier
                        .focusProperties { canFocus = !isLandscapeLayout }

                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyUp) {
                                // --- THIS IS THE CORRECTED LOGIC ---

                                // 1. Get the UniCode character as an Int.
                                val unicodeChar = event.nativeKeyEvent.unicodeChar

                                // 2. Check if it's a valid character (not 0) and then convert it to a Char.
                                if (unicodeChar != 0) {
                                    val typedChar = unicodeChar.toChar()

                                    // 3. Now, safely call digitToIntOrNull() on the Char.
                                    val digit = typedChar.digitToIntOrNull()

                                    if (digit != null) {
                                        // Append new digit and keep the last 4 characters.
                                        digits = (digits + digit.toString()).takeLast(digitCount)
                                        return@onKeyEvent true // Event handled
                                    }
                                }
                                // --- END OF CORRECTION ---

                                // Check for the Backspace key
                                if (event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DEL) {
                                    digits = ("0$digits").take(digitCount)
                                    return@onKeyEvent true // Event handled
                                }
                            }
                            false // Event not handled
                        }
                        .onFocusChanged { focusState ->
                            val wasFocused = isSliderFieldFocused
                            isSliderFieldFocused = focusState.hasFocus
                            viewModel.updateUI { it.copy(isFocusOnSettingTextField = focusState.hasFocus) }

                            commitTextFieldValue()
                            if (wasFocused &&
                                !focusState.hasFocus &&
                                textEnabled &&
                                currentIsLandscapeLayout &&
                                !currentPrevIsLandscapeLayout &&
                                viewModel.landscapeInputSession.value == null
                            ) {
                                openSliderOverlay()
                            }
                        },
                    cursorBrush = SolidColor(Color.Transparent),

                    textStyle = LocalTextStyle.current.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number, // Show the number pad
                        imeAction = ImeAction.Done // Show a "Done" button
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            commitTextFieldValue()
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    singleLine = true
                )
                if (isLandscapeLayout && textEnabled) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                openSliderOverlay()
                            }
                    )
                }
            }
            IconButton(
                onClick = { },
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )


            ) {
                Icon(
                    painter = painterResource(id = iconID),
                    contentDescription = "Back to Settings",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Slider(
            value = sliderValue,
            onValueChange = { newSliderValue ->

                val finalValue = newSliderValue.coerceIn(valueRange)

                // 2. Update the digits string based on this final, clean value.
                digits = ((finalValue * if (afterDecimal) 100 else 1).roundToInt())
                    .toString()
                    .padStart(digitCount, '0')

                // 3. Immediately pass the NEW, CORRECT finalValue to your update function.
                viewModel.updateField(field, finalValue)
            },
            valueRange = valueRange,
            steps = steps,

            modifier = Modifier
                .fillMaxWidth()
                .padding(top = settings.value.padding.dp)
                .heightIn(
                    min = settings.value.heightForLayer(3).dp
                )
                .padding(settings.value.padding.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainer,
                inactiveTickColor = MaterialTheme.colorScheme.onSurface,
                activeTickColor = MaterialTheme.colorScheme.surfaceContainer,


                )
        )

    }
}
@Composable
fun TextSetting(
    onBackClick: () -> Unit,
    iconID: Int,
    currentSettingOriginalValue: String,
    field: BrowserSettingField,
) {

    val viewModel = LocalBrowserViewModel.current
    val settings = viewModel.browserSettings.collectAsState()
    val uiState = viewModel.uiState.collectAsState()
    val isLandscapeLayout = uiState.value.useFullscreenTextInput
    val currentIsLandscapeLayout by rememberUpdatedState(isLandscapeLayout)
    var prevIsLandscapeLayout by remember { mutableStateOf(isLandscapeLayout) }
    val currentPrevIsLandscapeLayout by rememberUpdatedState(prevIsLandscapeLayout)
    var isTextSettingFocused by remember { mutableStateOf(false) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var textValue by remember { mutableStateOf(currentSettingOriginalValue) }

    val applySubmittedValue: (String) -> Unit = { rawText ->
        val finalValue = if (field == BrowserSettingField.DEFAULT_URL) {
            val input = rawText.trim()
            if (input.isEmpty()) {
                "about:blank"
            } else {
                val isUrl = try {
                    android.util.Patterns.WEB_URL.matcher(input).matches() ||
                            (input.contains(".") && !input.contains(" ")) &&
                            !input.endsWith(".") &&
                            !input.startsWith(".")
                } catch (_: Exception) {
                    false
                }
                if (isUrl) {
                    if (input.startsWith("http://") || input.startsWith("https://")) {
                        input
                    } else {
                        "https://$input"
                    }
                } else {
                    val encodedQuery = java.net.URLEncoder.encode(
                        input,
                        java.nio.charset.StandardCharsets.UTF_8.toString()
                    )
                    SearchEngine.entries[settings.value.searchEngine].getSearchUrl(encodedQuery)
                }
            }
        } else {
            rawText
        }
        textValue = finalValue
        viewModel.updateField(field, finalValue)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.3f),
                shape = RoundedCornerShape(
                    settings.value.cornerRadiusForLayer(2).dp
                )
            )
            .padding(settings.value.padding.dp * 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // --- TOP ROW ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    settings.value.heightForLayer(3).dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back button (same as before)
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurface)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = "Back to Settings",
                    tint = MaterialTheme.colorScheme.surfaceContainer
                )
            }

            // --- SPACER ---
            Spacer(modifier = Modifier.weight(1f))

            // Right Icon (same as before)
            IconButton(
                onClick = { /* No action */ },
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )
            ) {
                Icon(
                    painter = painterResource(id = iconID),
                    contentDescription = "Setting Icon",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        val openTextOverlay: () -> Unit = {
            viewModel.landscapeInputSession.value = LandscapeInputSession(
                initialText = textValue,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
                onCommit = { typedText, submitAction ->
                    if (submitAction) {
                        applySubmittedValue(typedText)
                    } else {
                        textValue = typedText
                    }
                }
            )
        }

        LaunchedEffect(isLandscapeLayout) {
            val turnedOn = isLandscapeLayout && !prevIsLandscapeLayout
            prevIsLandscapeLayout = isLandscapeLayout
            if (turnedOn && isTextSettingFocused && viewModel.landscapeInputSession.value == null) {
                isTextSettingFocused = false
                openTextOverlay()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = settings.value.padding.dp)
        ) {
            TextField(
                value = textValue,
                onValueChange = { textValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusProperties { canFocus = !isLandscapeLayout }
                    .heightIn(min = settings.value.heightForLayer(3).dp)
                    .onFocusChanged { focusState ->
                        val wasFocused = isTextSettingFocused
                        isTextSettingFocused = focusState.hasFocus
                        viewModel.updateUI { it.copy(isFocusOnSettingTextField = focusState.hasFocus) }
                        if (wasFocused &&
                            !focusState.hasFocus &&
                            currentIsLandscapeLayout &&
                            !currentPrevIsLandscapeLayout &&
                            viewModel.landscapeInputSession.value == null
                        ) {
                            openTextOverlay()
                        }
                    },
                shape = RoundedCornerShape(settings.value.cornerRadiusForLayer(3).dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    cursorColor = MaterialTheme.colorScheme.onSurface,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    errorIndicatorColor = Color.Transparent,
                    selectionColors = TextSelectionColors(
                        handleColor = MaterialTheme.colorScheme.onSurface,
                        backgroundColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                    ),
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        applySubmittedValue(textValue)
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                ),
                singleLine = true
            )
            if (isLandscapeLayout) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            openTextOverlay()
                        }
                )
            }
        }
    }

}

data class MultipleOptionItem(
    val id: String,
    val iconRes: Int,
    val contentDescription: Int
)

@Composable
fun MultipleOptionSetting(
    onBackClick: () -> Unit,
    iconID: Int,
    options: List<MultipleOptionItem>,
    selectedIds: List<String>,
    maxSelection: Int = 3,
    onSelectionChanged: (List<String>) -> Unit,
) {
    val viewModel = LocalBrowserViewModel.current
    val settings = viewModel.browserSettings.collectAsState()
    val uiState = viewModel.uiState.collectAsState()
    val maxOptionsText = stringResource(R.string.toast_max_options_selected)

    // keep live references across pointerInput(buttonDescription) captures
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentOptions by rememberUpdatedState(options)
    val currentOnSelectionChanged by rememberUpdatedState(onSelectionChanged)

    val rowCount = ((options.size + 3) / 4).coerceAtLeast(1)
    val contentHeight = (settings.value.heightForLayer(3) * rowCount) +
            (settings.value.padding * (rowCount - 1))
    val maxAllowedHeight = settings.value.maxContainerSizeForLayer(
        3,
        uiState.value.windowMode,
        isDoubleLayout = uiState.value.layoutMode == LayoutMode.DOUBLE && !uiState.value.isOnFullscreenVideo,
        ignoreSplitClamp = (uiState.value.layoutMode == LayoutMode.FLOATING && !uiState.value.isOnFullscreenVideo) ||
            uiState.value.isExternalDisplay
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.3f),
                shape = RoundedCornerShape(
                    settings.value.cornerRadiusForLayer(2).dp
                )
            )
            .padding(settings.value.padding.dp*2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // top row with back button and setting icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(
                    settings.value.heightForLayer(3).dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.onSurface)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_back),
                    contentDescription = "Back to Settings",
                    tint = MaterialTheme.colorScheme.surfaceContainer
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = { },
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            settings.value.cornerRadiusForLayer(3).dp
                        )
                    )
                    .fillMaxHeight()
                    .defaultMinSize(
                        minWidth = settings.value.heightForLayer(3).dp
                    )
            ) {
                Icon(
                    painter = painterResource(id = iconID),
                    contentDescription = "Setting Icon",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = settings.value.padding.dp)
                .height(contentHeight.coerceAtMost(maxAllowedHeight).dp)
                .clip(
                    RoundedCornerShape(
                        settings.value.cornerRadiusForLayer(3).dp
                    )
                ),
            horizontalArrangement = Arrangement.spacedBy(settings.value.padding.dp),
            verticalArrangement = Arrangement.spacedBy(settings.value.padding.dp),
            userScrollEnabled = contentHeight > maxAllowedHeight
        ) {
            items(options, key = { it.id }) { option ->
                val isSelected = option.id in currentSelectedIds
                CustomIconButton(
                    layer = 3,
                    modifier = Modifier.fillMaxWidth(),
                    onTap = {
                        val activeIds = currentSelectedIds
                        if (option.id in activeIds) {
                            currentOnSelectionChanged(activeIds.filter { it != option.id })
                        } else if (activeIds.size >= maxSelection) {
                            viewModel.showCustomNotification(maxOptionsText)
                        } else {
                            // keep selected options in the display list order
                            val updated = currentOptions.map { it.id }.filter { it == option.id || it in activeIds }
                            currentOnSelectionChanged(updated)
                        }
                    },
                    buttonDescription = stringResource(option.contentDescription),
                    painterId = option.iconRes,
                    isWhite = isSelected
                )
            }
        }
    }
}