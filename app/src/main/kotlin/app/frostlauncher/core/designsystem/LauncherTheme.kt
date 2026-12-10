package app.frostlauncher.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/** How frosted the launcher's glass looks, from nearly clear to solid. */
enum class GlassFrost {
    /** Less blur: more of what's behind shows through. */
    Light,

    /** The default look. */
    Standard,

    /** More blur and a deeper tint. */
    Frosty,

    /** No transparency: an opaque dark material, like Android's reduce transparency setting. */
    Solid,
}

/** Whether motion is reduced: following the system, or always. */
enum class MotionPreference { System, Reduced }

/** The glass frosting for surfaces below. */
val LocalGlassFrost = staticCompositionLocalOf { GlassFrost.Standard }

/** The user's motion preference for surfaces below; see [rememberReduceMotion]. */
val LocalMotionPreference = staticCompositionLocalOf { MotionPreference.System }

/** Provides the user's look settings to the design system. */
@Composable
fun LauncherTheme(
    glassFrost: GlassFrost,
    motionPreference: MotionPreference,
    gridMetrics: HomeGridMetrics,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalGlassFrost provides glassFrost,
        LocalMotionPreference provides motionPreference,
        LocalHomeGridMetrics provides gridMetrics,
        content = content,
    )
}
