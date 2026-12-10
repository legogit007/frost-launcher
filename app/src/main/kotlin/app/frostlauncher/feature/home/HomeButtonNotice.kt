package app.frostlauncher.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.GlassVariant
import app.frostlauncher.core.designsystem.pt
import com.kyant.backdrop.Backdrop

/**
 * Says the Home button service is off, under the clock. Without it, Home opens Google TV and
 * holding Home can't open Quick Settings. The look matches the clock
 * capsule and the spacing is our own. It isn't focusable: it only explains.
 */
@Composable
fun HomeButtonNotice(backdrop: Backdrop, modifier: Modifier = Modifier) {
    GlassPanel(
        backdrop = backdrop,
        shape = RoundedCornerShape(NoticeMetrics.cornerRadius),
        variant = GlassVariant.Clear,
        dimmed = true,
        modifier = modifier.padding(
            top = GlassLayout.clockTop + GlassLayout.clockHeight + NoticeMetrics.spacingBelowClock,
            end = GlassLayout.clockEnd,
        ),
    ) {
        BasicText(
            text = stringResource(R.string.home_button_off_notice),
            style = GlassTypography.caption2,
            modifier = Modifier.padding(
                horizontal = NoticeMetrics.horizontalPadding,
                vertical = NoticeMetrics.verticalPadding,
            ),
        )
    }
}

/** Spacing for the notice. */
private object NoticeMetrics {
    val spacingBelowClock = 16.pt
    val cornerRadius = 30.pt
    val horizontalPadding = 24.pt
    val verticalPadding = 14.pt
}
