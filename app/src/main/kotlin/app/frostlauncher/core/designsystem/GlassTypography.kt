package app.frostlauncher.core.designsystem

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.frostlauncher.R

/** Inter, under the SIL Open Font License (see assets/licenses). */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Text styles: size / leading in design points. */
object GlassTypography {
    val title1: TextStyle = style(size = 76, leading = 96)
    val title2: TextStyle = style(size = 57, leading = 66)
    val title3: TextStyle = style(size = 48, leading = 56)
    val headline: TextStyle = style(size = 38, leading = 46)
    val subtitle1: TextStyle = style(size = 38, leading = 46, weight = FontWeight.Normal)
    val callout: TextStyle = style(size = 31, leading = 38)
    val body: TextStyle = style(size = 29, leading = 36)
    val caption1: TextStyle = style(size = 25, leading = 32)
    val caption2: TextStyle = style(size = 23, leading = 30)

    private fun style(size: Int, leading: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = weight,
        fontSize = size.ptSp,
        lineHeight = leading.ptSp,
        color = GlassColors.primaryLabel,
    )
}
