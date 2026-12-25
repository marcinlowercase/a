package marcinlowercase.a.ui.panel

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import marcinlowercase.a.R
import marcinlowercase.a.core.data_class.activeOnHighlight
import marcinlowercase.a.core.enum_class.AppState
import marcinlowercase.a.ui.component.CustomIconButton
import marcinlowercase.a.ui.viewmodel.LocalBrowserViewModel

@Composable
fun ConfirmationPanel(
    isVisibleOverride: Boolean? = null,
) {
    val viewModel = LocalBrowserViewModel.current
    val uiState = viewModel.uiState.collectAsState()
    val settings = viewModel.browserSettings.collectAsState()
    val isStandalone = uiState.value.appState == AppState.REGULAR &&
        (!uiState.value.isBottomPanelVisible || (
            !uiState.value.isUrlBarVisible &&
                !uiState.value.isPermissionPanelVisible &&
                !uiState.value.isPromptPanelVisible &&
                viewModel.contextMenuData.value == null &&
                viewModel.choiceState.value == null
            ))

    AnimatedVisibility(
        visible = isVisibleOverride ?: (viewModel.confirmationState.value != null),
        enter = expandVertically(tween(settings.value.animationSpeedForLayer(1))),
        // skip vertical shrink when closing with the bottom panel morph
        exit = if (isStandalone) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(settings.value.animationSpeedForLayer(1))) +
                fadeOut(tween(settings.value.animationSpeedForLayer(1)))
        }
    ) {

        val state = viewModel.confirmationDisplayState.value ?: return@AnimatedVisibility
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = settings.value.padding.dp)
                .padding(
                    vertical = settings.value.padding.dp,
//                    bottom = if (uiState.value.isUrlBarVisible) 0.dp else settings.value.padding.dp
                )
                .clip(
                    RoundedCornerShape(
                        settings.value.cornerRadiusForLayer(2).dp
                    )
                )
                .background(Color(settings.value.activeOnHighlight()))
        ) {

            Column(
                modifier = Modifier
                    .padding(top = settings.value.padding.dp)
                    .padding(horizontal = settings.value.padding.dp)
                    .heightIn(min = settings.value.heightForLayer(3).dp)
                    .clip(RoundedCornerShape(settings.value.cornerRadiusForLayer(3).dp))
                    .background(Color(settings.value.activeOnHighlight()))
                    .padding(horizontal = settings.value.padding.dp)
                    .padding(horizontal = settings.value.cornerRadiusForLayer(3).dp),
                verticalArrangement = Arrangement.Center

            ) {
                Text(
                    text = stringResource(state.message),
                    color = Color(settings.value.highlightColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally),
                    textAlign = TextAlign.Start
                )

                if (state.url.isNotBlank()) Text(
                    text = state.url,
//                    color = Color.Yellow,
                    color = Color(settings.value.highlightColor),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Visible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally)
                        .horizontalScroll(rememberScrollState())
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(settings.value.padding.dp),
                horizontalArrangement = Arrangement.spacedBy(settings.value.padding.dp)
            ) {
                // Cancel Button
                CustomIconButton(
                    modifier = Modifier.weight(2f),
                    layer = 3,
                    painterId = R.drawable.ic_close,
                    onTap = state.onCancel,
                    buttonDescription = "cancel",
                    isWhite = !isColorDark(settings.value.highlightColor),
                    otherColor = Color(settings.value.highlightColor)
                )

                // Confirm Button
                CustomIconButton(
                    modifier = Modifier.weight(1f),
                    layer = 3,
                    painterId = R.drawable.ic_check,
                    onTap = state.onConfirm,
                    buttonDescription = "confirm",
                )
            }
        }
    }
}