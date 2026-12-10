package app.frostlauncher.feature.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.pt

/**
 * One line of Settings: a title, an optional summary under it, and an optional value at the end.
 * Focused, it fills white with dark text.
 *
 * @param onClick what Select does; null if Select does nothing (an information row).
 * @param onAdjust for a choice: Left and Right step through the choices (-1 / +1), and the value
 *   shows arrows while focused. Select steps forward when there is no [onClick].
 * @param isSelected keeps a light fill without focus, for the open category.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    onAdjust: ((step: Int) -> Unit)? = null,
    isSelected: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focus by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = GlassMotion.reducedFocusSpring,
        label = "settingsRowFocus",
    )
    val amount = { focus.coerceIn(0f, 1f) }
    val content = { lerp(GlassColors.primaryLabel, FocusedContent, amount()) }
    val secondary = { lerp(GlassColors.secondaryLabel, FocusedSecondary, amount()) }
    val select = onClick ?: onAdjust?.let { adjust -> { adjust(1) } } ?: {}
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .clip(RowShape)
            .drawBehind {
                if (isSelected) drawRect(Color.White.copy(alpha = SELECTED_FILL))
                drawRect(Color.White, alpha = amount())
            }
            .then(
                if (onAdjust != null) {
                    Modifier.onPreviewKeyEvent { event ->
                        val step = when (event.key) {
                            Key.DirectionLeft -> -1
                            Key.DirectionRight -> 1
                            else -> return@onPreviewKeyEvent false
                        }
                        if (event.type == KeyEventType.KeyDown) onAdjust(step)
                        true
                    }
                } else {
                    Modifier
                },
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = select)
            .padding(horizontal = 32.pt, vertical = 14.pt),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = GlassTypography.callout,
                color = content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                BasicText(
                    text = summary,
                    style = GlassTypography.caption2,
                    color = secondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(24.pt))
            val shown = if (onAdjust != null && isFocused) "‹  $value  ›" else value
            BasicText(
                text = shown,
                style = GlassTypography.callout,
                color = secondary,
                maxLines = 1,
            )
        }
    }
}

/** A heading above a group of rows. */
@Composable
fun SettingsHeading(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
        modifier = modifier.padding(start = 32.pt, top = 28.pt, bottom = 8.pt),
    )
}

/** Cycles [step] places through [values] from [current], wrapping at either end. */
internal fun <T> List<T>.cycle(current: T, step: Int): T {
    val index = indexOf(current).coerceAtLeast(0)
    return this[Math.floorMod(index + step, size)]
}

private val RowHeight = 84.pt
private val RowShape = RoundedCornerShape(42.pt)
private const val SELECTED_FILL = 0.16f
private val FocusedContent = Color(0xFF1C1C1E)
private val FocusedSecondary = Color(0xFF4A4A50)
