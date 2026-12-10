package app.frostlauncher.core.designsystem

import androidx.compose.ui.graphics.Color

/** Colors for the dark home screen. */
object GlassColors {
    val primaryLabel: Color = Color.White
    val secondaryLabel: Color = Color.White.copy(alpha = 0.6f)

    /** Fallback tile color when an icon yields no usable palette. */
    val neutralTile: Color = Color(0xFF2C2C2E)

    /** Specular light on glass and focused surfaces. */
    val specular: Color = Color.White

    /** Accent blue, for the connected Wi-Fi glyph. */
    val accentBlue: Color = Color(0xFF0091FF)

    /** Destructive red, for Delete App. */
    val destructiveRed: Color = Color(0xFFFF4245)

    /** The grey behind the white silhouette of the default profile picture. */
    val avatarPlaceholder: Color = Color(0xFF92969F)
}
