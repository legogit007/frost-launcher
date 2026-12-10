package app.frostlauncher

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.frostlauncher.core.designsystem.HomeGridMetrics
import app.frostlauncher.core.designsystem.LauncherTheme
import app.frostlauncher.data.settings.SettingsRepository

/** Applies the user's look settings (glass, motion, grid) to [content]. */
@Composable
fun FrostTheme(settingsRepository: SettingsRepository, content: @Composable () -> Unit) {
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val gridMetrics = remember(settings.gridColumns) { HomeGridMetrics(settings.gridColumns) }
    LauncherTheme(
        glassFrost = settings.glassFrost,
        motionPreference = settings.motion,
        gridMetrics = gridMetrics,
        content = content,
    )
}
