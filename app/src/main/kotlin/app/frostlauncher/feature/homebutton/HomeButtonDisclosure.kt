package app.frostlauncher.feature.homebutton

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassButton
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.pt
import com.kyant.backdrop.Backdrop

/**
 * Explains, before the user is sent to Android's accessibility settings, what the Home button
 * service does and that it collects nothing. Google Play requires this disclosure to be shown in
 * the app and answered with an explicit choice; "Not now" leaves the service off, and Settings ›
 * Home Screen shows this again.
 *
 * Focus stays inside until the user chooses. Back means "Not now".
 */
@Composable
fun HomeButtonDisclosure(
    backdrop: Backdrop?,
    onAgree: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val agree = remember { FocusRequester() }
    LaunchedEffect(Unit) { agree.requestFocus() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = SCRIM_ALPHA))
            .onPreviewKeyEvent { event ->
                if (event.key != Key.Back) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) onNotNow()
                true
            },
    ) {
        GlassPanel(
            backdrop = backdrop,
            shape = RoundedCornerShape(48.pt),
            modifier = Modifier.width(1160.pt),
        ) {
            Column(modifier = Modifier.padding(horizontal = 72.pt, vertical = 60.pt)) {
                BasicText(
                    text = stringResource(R.string.disclosure_title),
                    style = GlassTypography.title3,
                )
                Spacer(Modifier.height(28.pt))
                BasicText(
                    text = stringResource(R.string.disclosure_body),
                    style = GlassTypography.callout,
                )
                Spacer(Modifier.height(16.pt))
                listOf(
                    R.string.disclosure_point_home,
                    R.string.disclosure_point_recent_apps,
                    R.string.disclosure_point_hold,
                    R.string.disclosure_point_restart,
                    R.string.disclosure_point_sleep,
                ).forEach { point ->
                    BasicText(
                        text = "•  " + stringResource(point),
                        style = GlassTypography.callout,
                        modifier = Modifier.padding(start = 16.pt, top = 8.pt),
                    )
                }
                Spacer(Modifier.height(28.pt))
                BasicText(
                    text = stringResource(R.string.disclosure_privacy),
                    style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
                )
                Spacer(Modifier.height(44.pt))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.pt),
                    modifier = Modifier
                        .focusProperties { onExit = { cancelFocusChange() } }
                        .focusGroup(),
                ) {
                    GlassButton(
                        label = stringResource(R.string.disclosure_agree),
                        onClick = onAgree,
                        modifier = Modifier.focusRequester(agree),
                    )
                    GlassButton(
                        label = stringResource(R.string.disclosure_not_now),
                        onClick = onNotNow,
                    )
                }
            }
        }
    }
}

private const val SCRIM_ALPHA = 0.55f
