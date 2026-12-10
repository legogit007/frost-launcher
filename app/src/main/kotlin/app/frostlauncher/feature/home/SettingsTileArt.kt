package app.frostlauncher.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.InterFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Frost Settings tile's face, drawn at the tile's own size and shape rather than fitted from
 * the 16:9 banner the device's app list uses, so it fills the tile and stays sharp at every
 * column count: a frosted badge with a snowflake beside "Frost" over "Settings".
 *
 * Every size is a fraction of the tile's height; text ignores the system font scale, like the
 * text in other apps' banners.
 */
@Composable
internal fun SettingsTileArt(modifier: Modifier = Modifier) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(SettingsTileBrush),
    ) {
        val height = maxHeight
        val badge = height * BADGE
        val density = LocalDensity.current
        val titleSize = with(density) { (height * TITLE).toSp() }
        val subtitleSize = with(density) { (height * SUBTITLE).toSp() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(height * GAP),
        ) {
            val badgeShape = RoundedCornerShape(badge * BADGE_CORNER)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(badge)
                    .background(Color.White.copy(alpha = BADGE_FILL), badgeShape)
                    .border(
                        width = height * BADGE_RIM,
                        color = Color.White.copy(alpha = BADGE_RIM_ALPHA),
                        shape = badgeShape,
                    ),
            ) {
                Spacer(
                    modifier = Modifier
                        .size(badge * GLYPH)
                        .drawBehind { drawSnowflake() },
                )
            }
            Column {
                BasicText(
                    text = stringResource(R.string.settings_tile_title),
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = titleSize,
                        lineHeight = titleSize * LINE_HEIGHT,
                        color = Color.White,
                    ),
                    maxLines = 1,
                )
                BasicText(
                    text = stringResource(R.string.settings_tile_subtitle),
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = subtitleSize,
                        lineHeight = subtitleSize * LINE_HEIGHT,
                        color = Color.White.copy(alpha = SUBTITLE_ALPHA),
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * A six-armed snowflake with a pair of branches on each arm, finer than the small-size glyph in
 * GlassIcons so it stays crisp at tile size.
 */
private fun DrawScope.drawSnowflake() {
    val center = Offset(size.width / 2, size.height / 2)
    val arm = size.minDimension / 2
    val stroke = arm * SNOWFLAKE_STROKE
    for (index in 0..<SNOWFLAKE_ARMS) {
        val angle = index * 2 * PI / SNOWFLAKE_ARMS - PI / 2
        drawLine(Color.White, center, center + polar(arm, angle), stroke, StrokeCap.Round)
        val fork = center + polar(arm * SNOWFLAKE_FORK, angle)
        for (side in listOf(-1, 1)) {
            val branch = polar(arm * SNOWFLAKE_BRANCH, angle + side * PI / 4)
            drawLine(Color.White, fork, fork + branch, stroke, StrokeCap.Round)
        }
    }
}

private fun polar(radius: Float, angle: Double) =
    Offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())

/** The banners' blue: light at the top left, deep navy at the bottom right. */
private val SettingsTileBrush = Brush.linearGradient(
    0f to Color(0xFF5E8BC0),
    0.55f to Color(0xFF34507F),
    1f to Color(0xFF1C2246),
)

/** Fractions of the tile's height, by eye on a 1080p TV with 6 columns. */
private const val BADGE = 0.46f
private const val BADGE_CORNER = 0.24f
private const val BADGE_RIM = 0.014f
private const val GLYPH = 0.70f
private const val GAP = 0.10f
private const val TITLE = 0.27f
private const val SUBTITLE = 0.165f
private const val LINE_HEIGHT = 1.12f

private const val SNOWFLAKE_ARMS = 6

/** Fractions of the snowflake's radius. */
private const val SNOWFLAKE_STROKE = 0.12f
private const val SNOWFLAKE_FORK = 0.58f
private const val SNOWFLAKE_BRANCH = 0.32f

private const val BADGE_FILL = 0.18f
private const val BADGE_RIM_ALPHA = 0.75f
private const val SUBTITLE_ALPHA = 0.85f

@Preview(widthDp = 200, heightDp = 120)
@Composable
private fun SettingsTileArtPreview() {
    SettingsTileArt(modifier = Modifier.size(width = 200.dp, height = 120.dp))
}
