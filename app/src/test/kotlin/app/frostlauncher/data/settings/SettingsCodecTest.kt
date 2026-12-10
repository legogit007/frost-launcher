package app.frostlauncher.data.settings

import app.frostlauncher.core.designsystem.GlassFrost
import app.frostlauncher.core.designsystem.MotionPreference
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsCodecTest {

    private val custom = LauncherSettings(
        gridColumns = 5,
        appSort = AppSort.Alphabetical,
        showAppNames = false,
        hiddenApps = setOf("b/B", "a/A"),
        wallpaper = WallpaperStyle.Aurora,
        glassFrost = GlassFrost.Frosty,
        motion = MotionPreference.Reduced,
        showClock = false,
        clockFormat = ClockFormat.TwentyFourHour,
        avatar = AvatarStyle.Star,
        showContinueWatching = false,
        autoAdvanceFeatured = false,
        showRecommendations = false,
        openPicksInNuvio = true,
        lookUpShowDetails = true,
        openOverStockHome = false,
        homeButtonPromptDismissed = true,
        photoVersion = 3,
    )

    @Test
    fun encodeThenDecode_keepsEverySetting() {
        assertThat(SettingsCodec.decode(SettingsCodec.encode(custom))).isEqualTo(custom)
    }

    @Test
    fun decode_unknownOrInvalidValuesFallBackToDefaults() {
        val json = JSONObject()
            .put("gridColumns", 9)
            .put("appSort", "Shuffled")
            .put("glassFrost", 3)
        assertThat(SettingsCodec.decode(json)).isEqualTo(LauncherSettings())
    }

    @Test
    fun decode_settingsFromBeforeOpenOverStockHome_turnItOn() {
        val older = SettingsCodec.encode(custom).apply { remove("openOverStockHome") }
        assertThat(SettingsCodec.decode(older).openOverStockHome).isTrue()
    }

    @Test
    fun decode_settingsFromBeforeAutoAdvance_turnItOn() {
        val older = SettingsCodec.encode(custom).apply { remove("autoAdvanceFeatured") }
        assertThat(SettingsCodec.decode(older).autoAdvanceFeatured).isTrue()
    }

    @Test
    fun decode_settingsFromBeforeRecommendations_turnThemOn() {
        val older = SettingsCodec.encode(custom).apply { remove("showRecommendations") }
        assertThat(SettingsCodec.decode(older).showRecommendations).isTrue()
    }

    @Test
    fun decode_settingsFromBeforeOpenPicksInNuvio_leaveItOff() {
        val older = SettingsCodec.encode(custom).apply { remove("openPicksInNuvio") }
        assertThat(SettingsCodec.decode(older).openPicksInNuvio).isFalse()
    }

    @Test
    fun backup_roundTripsSettingsAndOrder() {
        val text = SettingsCodec.encodeBackup(custom, appOrder = listOf("a/A", "b/B"))
        val backup = SettingsCodec.decodeBackup(text)
        assertThat(backup.settings).isEqualTo(custom)
        assertThat(backup.appOrder).containsExactly("a/A", "b/B").inOrder()
    }

    @Test
    fun backup_withoutOrderRestoresNoOrder() {
        val backup = SettingsCodec.decodeBackup(SettingsCodec.encodeBackup(custom, null))
        assertThat(backup.appOrder).isNull()
    }

    @Test
    fun backup_photosComeBackAsDefaults() {
        val withPhotos = custom.copy(wallpaper = WallpaperStyle.Photo, avatar = AvatarStyle.Photo)
        val backup = SettingsCodec.decodeBackup(SettingsCodec.encodeBackup(withPhotos, null))
        assertThat(backup.settings.wallpaper).isEqualTo(WallpaperStyle.DeepBlue)
        assertThat(backup.settings.avatar).isEqualTo(AvatarStyle.Silhouette)
    }

    @Test
    fun decodeBackup_rejectsOtherFiles() {
        listOf(
            "not json",
            "{}",
            """{"format": 99, "settings": {}}""",
            """{"format": 1, "settings": 5}""",
            """{"format": 1, "settings": []}""",
        ).forEach { text ->
            assertThrows(IllegalArgumentException::class.java) {
                SettingsCodec.decodeBackup(text)
            }
        }
    }
}
