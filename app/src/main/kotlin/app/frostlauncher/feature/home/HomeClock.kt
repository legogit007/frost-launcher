package app.frostlauncher.feature.home

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassIcons
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.GlassVariant
import app.frostlauncher.core.designsystem.clockFormat
import app.frostlauncher.data.settings.AvatarStyle
import app.frostlauncher.data.settings.ClockFormat
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.kyant.backdrop.Backdrop
import java.io.File
import java.util.Date
import kotlinx.coroutines.delay

/**
 * The time and the profile picture in a small glass capsule at the top right. Google TV gives
 * other apps no access to the account's profile photo, so the picture is one the user chose in
 * Settings: a glyph, their own photo, or a white silhouette on grey. The capsule can't be
 * focused.
 */
@Composable
fun HomeClock(backdrop: Backdrop, look: HomeLook, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val format = look.clockFormat
    val time by produceState(initialValue = formatTime(context, format), format) {
        value = formatTime(context, format)
        while (true) {
            val now = System.currentTimeMillis()
            delay(MILLIS_PER_MINUTE - now % MILLIS_PER_MINUTE)
            value = formatTime(context, format)
        }
    }
    GlassPanel(
        backdrop = backdrop,
        shape = CircleShape,
        variant = GlassVariant.Clear,
        dimmed = true,
        modifier = modifier
            .padding(top = GlassLayout.clockTop, end = GlassLayout.clockEnd)
            .height(GlassLayout.clockHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    start = GlassLayout.clockTimeStartPadding,
                    end = GlassLayout.clockAvatarInset,
                ),
        ) {
            BasicText(text = time, style = GlassTypography.caption1)
            Spacer(Modifier.width(GlassLayout.clockTimeAvatarSpacing))
            ProfilePicture(
                style = look.avatar,
                photo = look.avatarPhoto,
                photoVersion = look.photoVersion,
                modifier = Modifier.size(GlassLayout.clockAvatarSize),
            )
        }
    }
}

/**
 * The chosen profile picture in a circle. A photo that is missing or can't be decoded falls back
 * to the silhouette.
 */
@Composable
fun ProfilePicture(
    style: AvatarStyle,
    modifier: Modifier = Modifier,
    photo: File? = null,
    photoVersion: Long = 0,
) {
    val description = stringResource(R.string.home_profile)
    var photoFailed by remember(photo, photoVersion) { mutableStateOf(false) }
    val circle = modifier
        .clip(CircleShape)
        .semantics { contentDescription = description }
    if (style == AvatarStyle.Photo && photo != null && !photoFailed) {
        val context = LocalPlatformContext.current
        Box(modifier = circle.background(GlassColors.avatarPlaceholder)) {
            AsyncImage(
                model = remember(photo, photoVersion) {
                    ImageRequest.Builder(context)
                        .data(photo)
                        .memoryCacheKey("avatar-$photoVersion")
                        .diskCacheKey("avatar-$photoVersion")
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { photoFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    val glyph = style.glyph
    val painter = rememberVectorPainter(glyph?.icon ?: GlassIcons.person)
    Spacer(
        modifier = circle
            .background(glyph?.background ?: GlassColors.avatarPlaceholder)
            .drawBehind {
                if (glyph == null) {
                    // The silhouette is drawn to the circle's edge, cut off at the shoulders.
                    with(painter) { draw(size) }
                } else {
                    val inset = size.width * GLYPH_INSET
                    val glyphSize = size.copy(
                        width = size.width - inset * 2,
                        height = size.height - inset * 2,
                    )
                    drawContext.transform.translate(inset, inset)
                    with(painter) { draw(glyphSize) }
                    drawContext.transform.translate(-inset, -inset)
                }
            },
    )
}

private class AvatarGlyph(val icon: ImageVector, val background: Color)

/** The glyph and colour for a glyph avatar; null for the silhouette or a photo. */
private val AvatarStyle.glyph: AvatarGlyph?
    get() = when (this) {
        AvatarStyle.Silhouette, AvatarStyle.Photo -> null
        AvatarStyle.Snowflake -> AvatarGlyph(GlassIcons.snowflake, Color(0xFF3A8DDE))
        AvatarStyle.Star -> AvatarGlyph(GlassIcons.star, Color(0xFFE0A21B))
        AvatarStyle.Heart -> AvatarGlyph(GlassIcons.heart, Color(0xFFE0457B))
        AvatarStyle.Moon -> AvatarGlyph(GlassIcons.moon, Color(0xFF5B4BC4))
    }

/** Share of the circle's width left around a glyph on each side. */
private const val GLYPH_INSET = 0.2f

private fun formatTime(context: Context, format: ClockFormat): String {
    val is24Hour = when (format) {
        ClockFormat.System -> return DateFormat.getTimeFormat(context).format(Date())
        ClockFormat.TwelveHour -> false
        ClockFormat.TwentyFourHour -> true
    }
    val locale = context.resources.configuration.locales[0]
    return clockFormat(locale, is24Hour).format(Date())
}

private const val MILLIS_PER_MINUTE = 60_000L
