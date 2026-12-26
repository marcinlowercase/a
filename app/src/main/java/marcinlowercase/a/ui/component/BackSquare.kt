package marcinlowercase.a.ui.component

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import marcinlowercase.a.R
import marcinlowercase.a.core.enum_class.AppState
import marcinlowercase.a.core.function.isBubbleMode
import marcinlowercase.a.core.function.registerPointerIconOverlay
import marcinlowercase.a.ui.viewmodel.LocalBrowserViewModel
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun BackSquare(
    modifier: Modifier = Modifier,
    activeSession: GeckoSession,
    geckoViewRef: MutableState<GeckoView?>,
//    backSquareOffsetX: Animatable<Float, AnimationVector1D>,
//    backSquareOffsetY: Animatable<Float, AnimationVector1D>,
    squareAlpha: Animatable<Float, AnimationVector1D>,
    cutoutTop: Dp,
    webViewPaddingValue: PaddingValues,
    backSquarePaddingValue: PaddingValues = webViewPaddingValue,
    hideBackSquare: suspend (Boolean) -> Unit
) {
    val viewModel = LocalBrowserViewModel.current
    val uiState = viewModel.uiState.collectAsState()
    val settings = viewModel.browserSettings.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var backSquareContainerOriginWin by remember { mutableStateOf(Offset.Zero) }
    var hasSizedBackSquare by remember { mutableStateOf(false) }

    val screenWidth = if (containerSize.width > 0) containerSize.width.toFloat() else viewModel.screenSize.value.width.toFloat()
    val screenHeight = if (containerSize.height > 0) containerSize.height.toFloat() else viewModel.screenSize.value.height.toFloat()

    val backsquareSizePx = with(density) { settings.value.heightForLayer(1).dp.toPx() }
    val paddingPx = with(density) { settings.value.padding.dp.toPx() }

    val bsVisibleWidth = (screenWidth - backsquareSizePx - (paddingPx * 2)).coerceAtLeast(0f)
    val bsVisibleHeight = (screenHeight - backsquareSizePx - (paddingPx * 2)).coerceAtLeast(0f)

    val x = bsVisibleWidth * settings.value.backSquareX + paddingPx
    val y = bsVisibleHeight * settings.value.backSquareY + paddingPx

    val backSquareOffsetX = remember { Animatable(x) }
    val backSquareOffsetY = remember { Animatable(y) }

    // keep live window rect updated even while back square is hidden so morph always targets it
    LaunchedEffect(backSquareContainerOriginWin, backsquareSizePx, containerSize) {
        androidx.compose.runtime.snapshotFlow {
            Offset(backSquareOffsetX.value, backSquareOffsetY.value)
        }.collect { pos ->
            if (containerSize.width > 0 && containerSize.height > 0 && backsquareSizePx > 0f) {
                viewModel.backSquareRectWin = androidx.compose.ui.geometry.Rect(
                    left = backSquareContainerOriginWin.x + pos.x,
                    top = backSquareContainerOriginWin.y + pos.y,
                    right = backSquareContainerOriginWin.x + pos.x + backsquareSizePx,
                    bottom = backSquareContainerOriginWin.y + pos.y + backsquareSizePx
                )
            }
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val imeInsets = WindowInsets.ime.asPaddingValues()
    val keyboardHeight = imeInsets.calculateBottomPadding()
    val isKeyboardVisible = keyboardHeight > 0.dp
    val keyboardBottomLine = remember { mutableFloatStateOf(0f) }

    var isDragging by remember { mutableStateOf(false) }
    var hasTempKeyboardPosition by remember { mutableStateOf(false) }

    val layoutDirection = LocalLayoutDirection.current
    val currentWebViewStartPadPx by rememberUpdatedState(
        with(density) { webViewPaddingValue.calculateLeftPadding(layoutDirection).toPx() }
    )
    val currentWebViewTopPadPx by rememberUpdatedState(
        with(density) { webViewPaddingValue.calculateTopPadding().toPx() }
    )
    val currentBackSquareStartPadPx by rememberUpdatedState(
        with(density) { backSquarePaddingValue.calculateLeftPadding(layoutDirection).toPx() }
    )
    val currentBackSquareTopPadPx by rememberUpdatedState(
        with(density) { backSquarePaddingValue.calculateTopPadding().toPx() }
    )

    var activePrimaryPointerId by remember { mutableStateOf<PointerId?>(null) }
    var isCursorMouseDown by remember { mutableStateOf(false) }
    var hasUsedSecondaryMouse by remember { mutableStateOf(false) }
    var cursorMouseDownTime by remember { mutableLongStateOf(0L) }

    val context = LocalContext.current
    val currentContainerSize by rememberUpdatedState(containerSize)
    val currentIsKeyboardVisible by rememberUpdatedState(isKeyboardVisible)
    val currentKeyboardHeight by rememberUpdatedState(keyboardHeight)
    val currentBackSquarePaddingValue by rememberUpdatedState(backSquarePaddingValue)
    val currentSizePx by rememberUpdatedState(backsquareSizePx)
    val currentPadPx by rememberUpdatedState(paddingPx)
    val currentSettings by rememberUpdatedState(settings.value)

    LaunchedEffect(
        containerSize,
        isKeyboardVisible,
        keyboardHeight.value,
        settings.value.backSquareX,
        settings.value.backSquareY,
        settings.value.heightForLayer(1),
        settings.value.padding,
        uiState.value.isBottomPanelVisible,
        isDragging
    ) {
        if (!isKeyboardVisible) {
            hasTempKeyboardPosition = false
        }
        if (isDragging) return@LaunchedEffect
        val containerWidth = containerSize.width.toFloat()
        val containerHeight = containerSize.height.toFloat()
        if (containerWidth <= 0f || containerHeight <= 0f) return@LaunchedEffect

        val curSizePx = with(density) { settings.value.heightForLayer(1).dp.toPx() }
        val curPadPx = with(density) { settings.value.padding.dp.toPx() }
        val curVisibleWidth = (containerWidth - curSizePx - (curPadPx * 2)).coerceAtLeast(0f)
        val curVisibleHeight = (containerHeight - curSizePx - (curPadPx * 2)).coerceAtLeast(0f)
        val maxX = (containerWidth - curSizePx - curPadPx).coerceAtLeast(curPadPx)
        val maxY = (containerHeight - curSizePx - curPadPx).coerceAtLeast(curPadPx)

        val settingX = (curVisibleWidth * settings.value.backSquareX + curPadPx).coerceIn(curPadPx, maxX)
        val settingY = (curVisibleHeight * settings.value.backSquareY + curPadPx).coerceIn(curPadPx, maxY)

        val keyboardHeightPx = with(density) { keyboardHeight.toPx() }
        val containerBottomPadPx = with(density) { backSquarePaddingValue.calculateBottomPadding().toPx() }
        val imeOverlapPx = (keyboardHeightPx - containerBottomPadPx).coerceAtLeast(0f)
        val bottomLimit = (containerHeight - imeOverlapPx - curSizePx - curPadPx).coerceIn(curPadPx, maxY)
        keyboardBottomLine.floatValue = bottomLimit

        if (!hasSizedBackSquare) {
            hasSizedBackSquare = true
            val initialY = if (isKeyboardVisible) minOf(settingY, bottomLimit) else settingY
            backSquareOffsetX.snapTo(settingX)
            backSquareOffsetY.snapTo(initialY)
            return@LaunchedEffect
        }

        if (isKeyboardVisible && hasTempKeyboardPosition) {
            if (backSquareOffsetY.value > bottomLimit + 1f) {
                backSquareOffsetY.animateTo(bottomLimit, spring())
            }
            return@LaunchedEffect
        }

        val targetX = settingX
        val targetY = if (isKeyboardVisible) minOf(settingY, bottomLimit) else settingY

        coroutineScope {
            launch {
                if (kotlin.math.abs(backSquareOffsetX.value - targetX) > 1f) {
                    backSquareOffsetX.animateTo(targetX, spring())
                }
            }
            launch {
                if (kotlin.math.abs(backSquareOffsetY.value - targetY) > 1f) {
                    backSquareOffsetY.animateTo(targetY, spring())
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(backSquarePaddingValue)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerSize = coords.size
                    backSquareContainerOriginWin = coords.positionInWindow()
                }
            }
    ) {
    val isBackSquareInteractive = !uiState.value.isBottomPanelVisible &&
        !uiState.value.isOnFullscreenVideo &&
        !uiState.value.isOtherPanelVisible &&
        !viewModel.isStandaloneMode.value
    val isPanelActiveOrMorphing = uiState.value.isBottomPanelVisible ||
        viewModel.isBottomPanelMorphMounted.value
    var hadBackSquareOnScreen by remember { mutableStateOf(false) }
    // keep a plain iconless back square for the handoff frame before the morph mounts
    val isOpeningHandoff = hadBackSquareOnScreen &&
        uiState.value.appState == AppState.REGULAR &&
        uiState.value.isBottomPanelVisible &&
        !viewModel.isBottomPanelMorphMounted.value
    val isBackSquareBoxVisible = (!isPanelActiveOrMorphing || isOpeningHandoff) &&
        !uiState.value.isOnFullscreenVideo &&
        !uiState.value.isOtherPanelVisible &&
        !viewModel.isStandaloneMode.value
    val isClosingTailIconVisible = !uiState.value.isBottomPanelVisible &&
        viewModel.isBottomPanelMorphMounted.value &&
        !uiState.value.isOnFullscreenVideo &&
        !uiState.value.isOtherPanelVisible &&
        !viewModel.isStandaloneMode.value

    SideEffect {
        hadBackSquareOnScreen = isBackSquareBoxVisible
    }

    // keep frame animation hoisted so closing-tail icon and idle back square share the same frame
    val frames = remember {
        listOf(
            R.drawable.lob2_a00,
            R.drawable.lob2_a01,
            R.drawable.lob2_a02,
            R.drawable.lob2_a03,
            R.drawable.lob2_a04,
            R.drawable.lob2_a05,
            R.drawable.lob2_a06,
            R.drawable.lob2_a07,
        )
    }
    var currentFrameIndex by remember { mutableIntStateOf(0) }
    val currentFps = remember { Animatable(10f) }

    LaunchedEffect(uiState.value.isLoading) {
        if (uiState.value.isLoading) {
            // jump straight to loading speed so fast page loads show clear feedback
            currentFps.snapTo(50f)
        } else {
            // decelerate quickly so back-to-back link clicks still show clear contrast
            currentFps.animateTo(
                targetValue = 10f,
                animationSpec = tween(durationMillis = 600)
            )
        }
    }

    val isLogoIconVisible = isBackSquareBoxVisible || isClosingTailIconVisible
    LaunchedEffect(isLogoIconVisible) {
        if (!isLogoIconVisible) return@LaunchedEffect
        var lastFrameNanos = 0L
        var frameAccumulator = 0f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val deltaSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f)
                        .coerceIn(0f, 0.05f)
                    frameAccumulator += deltaSeconds * currentFps.value
                    val step = frameAccumulator.toInt()
                    if (step > 0) {
                        frameAccumulator -= step
                        currentFrameIndex = (currentFrameIndex + step) % frames.size
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    AnimatedVisibility(
        visible = isBackSquareBoxVisible,
        modifier = Modifier.fillMaxSize(),
        enter = EnterTransition.None,
        exit = ExitTransition.None
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            backSquareOffsetX.value.roundToInt(),
                            backSquareOffsetY.value.roundToInt()
                        )
                    }
                    .animateContentSize(tween(settings.value.animationSpeedForLayer(1)))
                    .size(settings.value.heightForLayer(1).dp)
                    .graphicsLayer {
                        alpha = if (isOpeningHandoff) 1f else squareAlpha.value
                    }
                    .registerPointerIconOverlay(
                        viewModel,
                        "back_square",
                        enabled = isBackSquareInteractive
                    )
                    // detach pointer handlers immediately so taps pass through while fading out
                    .then(
                        if (isBackSquareInteractive) {
                            Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .pointerInput(activeSession, uiState.value.isCursorMode) {
                        if (!uiState.value.isCursorMode) awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val curUi = viewModel.uiState.value
                            if (curUi.isBottomPanelVisible || curUi.isOnFullscreenVideo || curUi.isOtherPanelVisible || viewModel.isStandaloneMode.value) {
                                return@awaitEachGesture
                            }
                            if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) {
                                return@awaitEachGesture
                            }
                            activePrimaryPointerId = down.id
                            isCursorMouseDown = false
                            hasUsedSecondaryMouse = false
                            coroutineScope.launch {
                                squareAlpha.animateTo(1f)
                            }

                            var snapLaunched = false
                            val longPressJob = coroutineScope.launch {
                                delay(viewConfiguration.longPressTimeoutMillis.milliseconds)
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.updateUI { it.copy(isCursorPadVisible = true) }
                                squareAlpha.snapTo(0f)

                                val minCursorX = currentWebViewStartPadPx
                                val maxCursorX = currentWebViewStartPadPx + viewModel.screenSize.value.width.toFloat()
                                val minCursorY = currentWebViewTopPadPx
                                val maxCursorY = currentWebViewTopPadPx + viewModel.screenSize.value.height.toFloat()
                                val initialCursorX =
                                    (currentBackSquareStartPadPx + backSquareOffsetX.value + currentSettings.padding + down.position.x)
                                        .coerceIn(minCursorX, maxCursorX)
                                val initialCursorY =
                                    (((viewModel.screenSize.value.height - cutoutTop.toPx()) / 2) -
                                        (viewModel.screenSize.value.height - (currentBackSquareTopPadPx + backSquareOffsetY.value - currentWebViewTopPadPx)) +
                                        down.position.y + cutoutTop.toPx())
                                        .coerceIn(minCursorY, maxCursorY)

                                viewModel.cursorPointerPosition.value =
                                    Offset(initialCursorX, initialCursorY)
                            }

                            try {
                            val drag = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                if (longPressJob.isActive) {
                                    longPressJob.cancel()
                                }
                                change.consume()
                            }

                            if (longPressJob.isCompleted && !longPressJob.isCancelled) {
                                // long-press path
                                if (drag != null) {
                                    drag(drag.id) { change ->
                                        change.consume()
                                        val changeSpaceX =
                                            (change.position.x - change.previousPosition.x) * currentSettings.cursorTrackingSpeed
                                        val changeSpaceY =
                                            (change.position.y - change.previousPosition.y) * currentSettings.cursorTrackingSpeed

                                        val minCursorX = currentWebViewStartPadPx
                                        val maxCursorX = currentWebViewStartPadPx + viewModel.screenSize.value.width.toFloat()
                                        val minCursorY = currentWebViewTopPadPx
                                        val maxCursorY = currentWebViewTopPadPx + viewModel.screenSize.value.height.toFloat()
                                        val newX = (viewModel.cursorPointerPosition.value.x + changeSpaceX)
                                            .coerceIn(minCursorX, maxCursorX)
                                        val newY = (viewModel.cursorPointerPosition.value.y + changeSpaceY)
                                            .coerceIn(minCursorY, maxCursorY)

                                        viewModel.cursorPointerPosition.value = Offset(newX, newY)

                                        if (isCursorMouseDown) {
                                            val touchX = (newX - currentWebViewStartPadPx)
                                                .coerceIn(0f, (viewModel.screenSize.value.width.toFloat() - 1f).coerceAtLeast(0f))
                                            val touchY = (newY - currentWebViewTopPadPx)
                                                .coerceIn(0f, (viewModel.screenSize.value.height.toFloat() - 1f).coerceAtLeast(0f))
                                            val moveEvent = MotionEvent.obtain(
                                                cursorMouseDownTime,
                                                SystemClock.uptimeMillis(),
                                                MotionEvent.ACTION_MOVE,
                                                touchX,
                                                touchY,
                                                0
                                            )
                                            activeSession.panZoomController.onTouchEvent(moveEvent)
                                            moveEvent.recycle()
                                        }
                                    }
                                }

                                // release mouse drag if secondary finger tapped down, otherwise emit click
                                viewModel.updateUI { it.copy(isCursorPadVisible = false, isLongPressDrag = false) }

                                val touchX = (viewModel.cursorPointerPosition.value.x - currentWebViewStartPadPx)
                                    .coerceIn(0f, (viewModel.screenSize.value.width.toFloat() - 1f).coerceAtLeast(0f))
                                val touchY = (viewModel.cursorPointerPosition.value.y - currentWebViewTopPadPx)
                                    .coerceIn(0f, (viewModel.screenSize.value.height.toFloat() - 1f).coerceAtLeast(0f))

                                if (isCursorMouseDown) {
                                    val upEvent = MotionEvent.obtain(
                                        cursorMouseDownTime,
                                        SystemClock.uptimeMillis(),
                                        MotionEvent.ACTION_UP,
                                        touchX,
                                        touchY,
                                        0
                                    )
                                    activeSession.panZoomController.onTouchEvent(upEvent)
                                    upEvent.recycle()
                                    isCursorMouseDown = false
                                } else if (!hasUsedSecondaryMouse) {
                                    val downTime = SystemClock.uptimeMillis()
                                    val downEvent = MotionEvent.obtain(
                                        downTime,
                                        downTime,
                                        MotionEvent.ACTION_DOWN,
                                        touchX,
                                        touchY,
                                        0
                                    )
                                    val upEvent = MotionEvent.obtain(
                                        downTime,
                                        downTime + 10,
                                        MotionEvent.ACTION_UP,
                                        touchX,
                                        touchY,
                                        0
                                    )

                                    activeSession.panZoomController.onTouchEvent(downEvent)
                                    activeSession.panZoomController.onTouchEvent(upEvent)
                                    downEvent.recycle()
                                    upEvent.recycle()
                                }

                                coroutineScope.launch {
                                    squareAlpha.animateTo(
                                        targetValue = currentSettings.backSquareIdleOpacity,
                                        animationSpec = tween(400)
                                    )
                                }
                            } else {
                                // tap or short-drag path
                                if (drag != null) {
                                    var latestX = backSquareOffsetX.value
                                    var latestY = backSquareOffsetY.value
                                    isDragging = true
                                    drag(drag.id) { change ->
                                        change.consume()
                                        latestX += change.position.x - change.previousPosition.x
                                        latestY += change.position.y - change.previousPosition.y
                                        val snapX = latestX
                                        val snapY = latestY
                                        coroutineScope.launch {
                                            backSquareOffsetX.snapTo(snapX)
                                            backSquareOffsetY.snapTo(snapY)
                                        }
                                    }

                                    // snap logic across all four edges using live size and keyboard state
                                    val curWidth = currentContainerSize.width.toFloat()
                                    val curHeight = currentContainerSize.height.toFloat()
                                    if (curWidth > 0f && curHeight > 0f) {
                                        val sizePx = currentSizePx
                                        val padPx = currentPadPx
                                        val maxX = (curWidth - sizePx - padPx).coerceAtLeast(padPx)
                                        val maxY = (curHeight - sizePx - padPx).coerceAtLeast(padPx)
                                        val keyboardVisibleNow = currentIsKeyboardVisible
                                        val keyboardHeightPx = with(density) { currentKeyboardHeight.toPx() }
                                        val containerBottomPadPx = with(density) {
                                            currentBackSquarePaddingValue.calculateBottomPadding().toPx()
                                        }
                                        val imeOverlapPx = (keyboardHeightPx - containerBottomPadPx).coerceAtLeast(0f)
                                        val bottomLimit = if (keyboardVisibleNow) {
                                            (curHeight - imeOverlapPx - sizePx - padPx).coerceIn(padPx, maxY)
                                        } else {
                                            maxY
                                        }

                                        val distLeft = kotlin.math.abs(latestX - padPx)
                                        val distRight = kotlin.math.abs(maxX - latestX)
                                        val minHorizontalDist = minOf(distLeft, distRight)

                                        val distTop = kotlin.math.abs(latestY - padPx)
                                        val distBottom = kotlin.math.abs(bottomLimit - latestY)
                                        val minVerticalDist = minOf(distTop, distBottom)

                                        val isSnapLeftRight = minHorizontalDist < minVerticalDist

                                        val targetX = if (isSnapLeftRight) {
                                            if (distLeft <= distRight) padPx else maxX
                                        } else {
                                            latestX.coerceIn(padPx, maxX)
                                        }

                                        val targetY = if (isSnapLeftRight) {
                                            latestY.coerceIn(padPx, bottomLimit)
                                        } else {
                                            if (distTop <= distBottom) padPx else bottomLimit
                                        }

                                        val curVisibleWidth = (curWidth - sizePx - (padPx * 2)).coerceAtLeast(1f)
                                        val curVisibleHeight = (curHeight - sizePx - (padPx * 2)).coerceAtLeast(1f)
                                        val xPercentage = ((targetX - padPx) / curVisibleWidth).coerceIn(0f, 1f)
                                        val yPercentage = ((targetY - padPx) / curVisibleHeight).coerceIn(0f, 1f)

                                        snapLaunched = true
                                        coroutineScope.launch {
                                            try {
                                                if (keyboardVisibleNow) {
                                                    // temporary move while keyboard is visible; do not save
                                                    hasTempKeyboardPosition = true
                                                } else {
                                                    hasTempKeyboardPosition = false
                                                    viewModel.updateSettings {
                                                        it.copy(
                                                            backSquareX = xPercentage,
                                                            backSquareY = yPercentage
                                                        )
                                                    }
                                                }
                                                coroutineScope {
                                                    launch { backSquareOffsetX.animateTo(targetX, spring()) }
                                                    launch { backSquareOffsetY.animateTo(targetY, spring()) }
                                                }
                                            } finally {
                                                isDragging = false
                                            }
                                            hideBackSquare(false)
                                        }
                                    } else {
                                        isDragging = false
                                    }
                                } else {
                                    // tap
                                    if (longPressJob.isActive) {
                                        longPressJob.cancel()
                                        geckoViewRef.value?.let { gv ->
                                            gv.clearFocus()
                                            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                                            imm?.hideSoftInputFromWindow(gv.windowToken, 0)
                                        }
                                        if (!viewModel.uiState.value.isBottomPanelVisible) {
                                            viewModel.floatingDragAnchor.value = null
                                            viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                                            viewModel.lastOpenHadUrlBar = true
                                            viewModel.bottomPanelOpenRequestSeq.intValue++
                                        }
                                        viewModel.updateUI {
                                            it.copy(
                                                isUrlBarVisible = true,
                                                isBottomPanelVisible = true,
                                                isTabsPanelVisible = if (settings.value.isTabsPanelLock && !it.isFindInPageVisible) true else it.isTabsPanelVisible
                                            )
                                        }
                                    }
                                }
                            }
                            } finally {
                                if (!snapLaunched) {
                                    isDragging = false
                                }
                                if (longPressJob.isActive) {
                                    longPressJob.cancel()
                                }
                                if (isCursorMouseDown) {
                                    val touchX = (viewModel.cursorPointerPosition.value.x - currentWebViewStartPadPx)
                                        .coerceIn(0f, (viewModel.screenSize.value.width.toFloat() - 1f).coerceAtLeast(0f))
                                    val touchY = (viewModel.cursorPointerPosition.value.y - currentWebViewTopPadPx)
                                        .coerceIn(0f, (viewModel.screenSize.value.height.toFloat() - 1f).coerceAtLeast(0f))
                                    val cancelEvent = MotionEvent.obtain(
                                        cursorMouseDownTime,
                                        SystemClock.uptimeMillis(),
                                        MotionEvent.ACTION_CANCEL,
                                        touchX,
                                        touchY,
                                        0
                                    )
                                    activeSession.panZoomController.onTouchEvent(cancelEvent)
                                    cancelEvent.recycle()
                                }
                                isCursorMouseDown = false
                                hasUsedSecondaryMouse = false
                                activePrimaryPointerId = null
                                if (viewModel.uiState.value.isCursorPadVisible || viewModel.uiState.value.isLongPressDrag) {
                                    viewModel.updateUI { it.copy(isCursorPadVisible = false, isLongPressDrag = false) }
                                }
                            }
                        }
                        // cursor mode
                        else awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val curUi = viewModel.uiState.value
                            if (curUi.isBottomPanelVisible || curUi.isOnFullscreenVideo || curUi.isOtherPanelVisible || viewModel.isStandaloneMode.value) {
                                return@awaitEachGesture
                            }
                            if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) {
                                return@awaitEachGesture
                            }
                            coroutineScope.launch {
                                squareAlpha.animateTo(1f)
                            }

                            val drag = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                            }

                            if (drag != null) {
                                // SHORT-DRAG
                                drag(drag.id) { change ->
                                    change.consume()
                                }
                            } else {
                                // tap
                                if (!viewModel.uiState.value.isBottomPanelVisible) {
                                    viewModel.floatingDragAnchor.value = null
                                    viewModel.bottomPanelCursorAnchor.value = viewModel.lastMousePosition.value
                                    viewModel.lastOpenHadUrlBar = true
                                    viewModel.bottomPanelOpenRequestSeq.intValue++
                                }
                                viewModel.updateUI {
                                    it.copy(
                                        isUrlBarVisible = true,
                                        isBottomPanelVisible = true,
                                        isTabsPanelVisible = if (settings.value.isTabsPanelLock && !it.isFindInPageVisible) true else it.isTabsPanelVisible
                                    )
                                }
                            }
                        }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .clip(RoundedCornerShape(settings.value.cornerRadiusForLayer(1).dp))
//                    .border(
//                        width = 0.5.dp,
//                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
//                        shape = RoundedCornerShape(settings.value.cornerRadiusForLayer(1).dp)
//                    )
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = frames[currentFrameIndex]),
                    contentDescription = "Open Menu",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(settings.value.heightForLayer(3).dp)
                        .graphicsLayer {
                            alpha = if (isBackSquareInteractive && !isOpeningHandoff) 1f else 0f
                        }
                )
            }
        }
    }

    // reveal icon dead-center inside the final plain-color stretch of the shrink morph
    if (isClosingTailIconVisible) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        backSquareOffsetX.value.roundToInt(),
                        backSquareOffsetY.value.roundToInt()
                    )
                }
                .size(settings.value.heightForLayer(1).dp)
                .graphicsLayer {
                    val t = viewModel.bottomPanelMorphProgress.floatValue
                    val panelCenter = viewModel.closingMorphPanelCenterWin
                    val iconRect = viewModel.backSquareRectWin
                    if (t <= 0.12f && panelCenter != null && iconRect != null) {
                        translationX = (panelCenter.x - iconRect.center.x) * t
                        translationY = (panelCenter.y - iconRect.center.y) * t
                        alpha = ((0.12f - t) / 0.08f).coerceIn(0f, 1f)
                    } else {
                        alpha = 0f
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = frames[currentFrameIndex]),
                contentDescription = "Open Menu",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(settings.value.heightForLayer(3).dp)
            )
        }
    }
    }

    // listen anywhere on screen for a secondary finger tap to latch mouse down while primary finger drags cursor
    if (uiState.value.isCursorPadVisible) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(activeSession) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            for (change in event.changes) {
                                if (change.id == activePrimaryPointerId) continue
                                if (change.pressed && !change.previousPressed) {
                                    change.consume()
                                    hasUsedSecondaryMouse = true
                                    val touchX = (viewModel.cursorPointerPosition.value.x - currentWebViewStartPadPx)
                                        .coerceIn(0f, (viewModel.screenSize.value.width.toFloat() - 1f).coerceAtLeast(0f))
                                    val touchY = (viewModel.cursorPointerPosition.value.y - currentWebViewTopPadPx)
                                        .coerceIn(0f, (viewModel.screenSize.value.height.toFloat() - 1f).coerceAtLeast(0f))

                                    if (!isCursorMouseDown) {
                                        isCursorMouseDown = true
                                        cursorMouseDownTime = SystemClock.uptimeMillis()
                                        viewModel.updateUI { it.copy(isLongPressDrag = true) }
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                        val downEvent = MotionEvent.obtain(
                                            cursorMouseDownTime,
                                            cursorMouseDownTime,
                                            MotionEvent.ACTION_DOWN,
                                            touchX,
                                            touchY,
                                            0
                                        )
                                        activeSession.panZoomController.onTouchEvent(downEvent)
                                        downEvent.recycle()
                                    } else {
                                        isCursorMouseDown = false
                                        viewModel.updateUI { it.copy(isLongPressDrag = false) }
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                        val upEvent = MotionEvent.obtain(
                                            cursorMouseDownTime,
                                            SystemClock.uptimeMillis(),
                                            MotionEvent.ACTION_UP,
                                            touchX,
                                            touchY,
                                            0
                                        )
                                        activeSession.panZoomController.onTouchEvent(upEvent)
                                        upEvent.recycle()
                                    }
                                } else {
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        )
    }
    }
}