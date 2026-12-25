package marcinlowercase.a.ui.panel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import marcinlowercase.a.ui.viewmodel.LocalBrowserViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.res.stringResource
import marcinlowercase.a.R
import marcinlowercase.a.core.enum_class.AppState
import marcinlowercase.a.ui.component.CustomIconButton
import kotlin.math.roundToInt

@Composable
fun PermissionPanel(
    isUrlBarVisible: Boolean,
    onAllow: () -> Unit,
    hasContentBelow: Boolean = isUrlBarVisible,
    isVisibleOverride: Boolean? = null,
) {
    val viewModel = LocalBrowserViewModel.current
    val uiState = viewModel.uiState.collectAsState()
    val request = viewModel.pendingPermissionRequest.value
    val settings = viewModel.browserSettings.collectAsState()
    var requestToShow by remember { mutableStateOf(request) }

    LaunchedEffect(request) {
        if (request != null) {
            // If there's a new request, update immediately.
            requestToShow = request
        }
    }

    val isStandalone = uiState.value.appState == AppState.REGULAR &&
        (!uiState.value.isBottomPanelVisible || (
            !uiState.value.isUrlBarVisible &&
                !uiState.value.isPromptPanelVisible &&
                viewModel.confirmationState.value == null &&
                viewModel.contextMenuData.value == null &&
                viewModel.choiceState.value == null
            ))

    AnimatedVisibility(
        visible = isVisibleOverride ?: uiState.value.isPermissionPanelVisible,
        enter = expandVertically(animationSpec = tween(settings.value.animationSpeed.roundToInt())) + fadeIn(
            tween(settings.value.animationSpeed.roundToInt())
        ),
        // skip vertical shrink when closing with the bottom panel morph
        exit = if (isStandalone) {
            ExitTransition.None
        } else {
            shrinkVertically(animationSpec = tween(settings.value.animationSpeed.roundToInt())) + fadeOut(
                tween(settings.value.animationSpeed.roundToInt())
            )
        }
    ) {

        val currentRequest = requestToShow ?: return@AnimatedVisibility

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = settings.value.padding.dp)
                .padding(
                    bottom = if (!hasContentBelow) settings.value.padding.dp else 0.dp,
                    top = settings.value.padding.dp,
                )


                .background(
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(0.3f),
                    shape = RoundedCornerShape(
                        settings.value.cornerRadiusForLayer(2).dp
                    )
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {



            val allowString = stringResource(R.string.word_allow)
            val denyString = stringResource(R.string.word_deny)

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(settings.value.padding.dp)
            ) {
                // --- Deny Button ---

                CustomIconButton(
                    layer = 2,
                    onTap = {
                        viewModel.denyCurrentPermissionRequest()
                    },
                    buttonDescription = "$denyString ${currentRequest.title}",
                    painterId = currentRequest.iconResDeny,
                    isWhite = false,
                    modifier = Modifier.weight(1f)
                )
                CustomIconButton(
                    layer = 2,
                    onTap = onAllow,
                    buttonDescription = "$allowString ${currentRequest.title}",
                    painterId = currentRequest.iconResAllow,
                    modifier = Modifier.weight(1f)

                )
            }
        }
    }
}