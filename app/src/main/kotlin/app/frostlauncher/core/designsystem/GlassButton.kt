package app.frostlauncher.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

/**
 * A capsule button with a translucent fill. Focus fills it white with dark text and grows it a
 * little, like every focusable control in the launcher.
 */
@Composable
fun GlassButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focus by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "buttonFocus",
    )
    val amount = { focus.coerceIn(0f, 1f) }
    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = 1f + (FOCUSED_SCALE - 1f) * focus
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .drawBehind {
                drawRect(Color.White.copy(alpha = RESTING_FILL))
                drawRect(Color.White, alpha = amount())
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 44.pt, vertical = 18.pt),
    ) {
        BasicText(
            text = label,
            style = GlassTypography.headline,
            color = { lerp(Color.White, FocusedContent, amount()) },
            maxLines = 1,
        )
    }
}

private const val FOCUSED_SCALE = 1.06f
private const val RESTING_FILL = 0.16f
private val FocusedContent = Color(0xFF1C1C1E)
