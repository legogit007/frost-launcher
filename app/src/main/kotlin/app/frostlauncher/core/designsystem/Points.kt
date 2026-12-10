package app.frostlauncher.core.designsystem

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The launcher is designed on a 1920×1080 point canvas. Android TV lays out on a 960×540 dp
 * canvas (a 1080p TV reports 1920×1080 px at density 2.0), so one design point is half a dp.
 * Writing every measurement in points keeps the design values readable.
 */
private const val DP_PER_POINT = 0.5f

/** This many design points, as dp. */
val Int.pt: Dp get() = (this * DP_PER_POINT).dp

/** This many design points, as dp. */
val Float.pt: Dp get() = (this * DP_PER_POINT).dp

/** This many design points, as a font size. */
val Int.ptSp: TextUnit get() = (this * DP_PER_POINT).sp
