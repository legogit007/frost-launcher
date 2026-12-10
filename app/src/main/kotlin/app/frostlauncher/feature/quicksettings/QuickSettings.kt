package app.frostlauncher.feature.quicksettings

import android.icu.util.TimeZone
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassContainer
import app.frostlauncher.core.designsystem.GlassContainerScope
import app.frostlauncher.core.designsystem.GlassIcons
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.clockFormat
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.data.settings.ClockFormat
import app.frostlauncher.data.system.NetworkStatus
import app.frostlauncher.feature.settings.SettingsCategoryList
import app.frostlauncher.feature.settings.SettingsDisclosure
import app.frostlauncher.feature.settings.SettingsNavigation
import app.frostlauncher.feature.settings.SettingsPage
import app.frostlauncher.feature.settings.SettingsViewModel
import app.frostlauncher.feature.settings.rememberQuickSettingsHost
import app.frostlauncher.feature.settings.rememberSettingsNavigation
import com.kyant.backdrop.Backdrop
import java.time.ZonedDateTime
import java.util.Date

/**
 * Quick Settings wired to its [QuickSettingsViewModel], with the launcher's Settings on its gear
 * tab. Choosing a control that opens something dismisses Quick Settings first, so whatever it
 * opens appears unobstructed.
 *
 * @param backdrop what the glass samples, or null where nothing beneath can be sampled.
 * @param holdsFocus see [QuickSettings].
 */
@Composable
fun QuickSettingsRoute(
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    holdsFocus: () -> Boolean = { true },
    viewModel: QuickSettingsViewModel = viewModel(factory = QuickSettingsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    fun dismissThen(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }
    QuickSettings(
        uiState = uiState,
        backdrop = backdrop,
        actions = QuickSettingsActions(
            onGoogleHomeClick = dismissThen(viewModel::onGoogleHomeClick),
            onHomeButtonAgree = dismissThen(viewModel::onHomeButtonAgree),
            onPowerOffClick = dismissThen(viewModel::onPowerOffClick),
            onNetworkClick = dismissThen(viewModel::onNetworkClick),
            onAudioClick = dismissThen(viewModel::onAudioClick),
            onSleepTimerOptionClick = viewModel::onSleepTimerOptionClick,
            onCancelSleepTimerClick = viewModel::onCancelSleepTimerClick,
            onBluetoothClick = dismissThen(viewModel::onBluetoothClick),
            onAccessibilityClick = dismissThen(viewModel::onAccessibilityClick),
            onSettingsClick = dismissThen(viewModel::onSettingsClick),
            onSearchClick = dismissThen(viewModel::onSearchClick),
        ),
        onDismiss = onDismiss,
        modifier = modifier,
        holdsFocus = holdsFocus,
        settings = { navigation ->
            QuickSettingsSettings(
                backdrop = backdrop,
                navigation = navigation,
                onDismiss = onDismiss,
            )
        },
    )
}

/** The launcher's Settings in its Quick Settings panel, with its own [SettingsViewModel]. */
@Composable
private fun QuickSettingsSettings(
    backdrop: Backdrop?,
    navigation: SettingsNavigation,
    onDismiss: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val host = rememberQuickSettingsHost(onDismiss = onDismiss)
    // Access may have changed in Android's settings since Settings was last shown.
    LaunchedEffect(viewModel) { viewModel.refreshAccess() }
    SettingsPanel(
        backdrop = backdrop,
        content = {
            SettingsCategoryList(
                navigation = navigation,
                modifier = Modifier
                    .width(QuickSettingsMetrics.settingsCategoryWidth)
                    .fillMaxHeight()
                    .padding(top = QuickSettingsMetrics.settingsCategoryTop),
            )
            Spacer(Modifier.width(QuickSettingsMetrics.settingsPaneSpacing))
            SettingsPage(
                uiState = uiState,
                viewModel = viewModel,
                host = host,
                navigation = navigation,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        },
    )
}

/** The glass panel that holds Settings in Quick Settings. */
@Composable
private fun SettingsPanel(backdrop: Backdrop?, content: @Composable RowScope.() -> Unit) {
    GlassPanel(
        backdrop = backdrop,
        shape = QuickSettingsMetrics.settingsPanelShape,
        modifier = Modifier.size(
            width = QuickSettingsMetrics.settingsPanelWidth,
            height = QuickSettingsMetrics.settingsPanelHeight,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(QuickSettingsMetrics.settingsPanelPadding),
            content = content,
        )
    }
}

/** Quick Settings' tabs that show their content in place. */
enum class QuickSettingsTab { Controls, Settings }

/** What each Quick Settings control does. */
class QuickSettingsActions(
    val onGoogleHomeClick: () -> Unit,
    /** Agreeing to the Home button disclosure in Settings: opens accessibility settings. */
    val onHomeButtonAgree: () -> Unit,
    val onPowerOffClick: () -> Unit,
    val onNetworkClick: () -> Unit,
    val onAudioClick: () -> Unit,
    val onSleepTimerOptionClick: (SleepTimerOption) -> Unit,
    val onCancelSleepTimerClick: () -> Unit,
    val onBluetoothClick: () -> Unit,
    val onAccessibilityClick: () -> Unit,
    val onSettingsClick: () -> Unit,
    val onSearchClick: () -> Unit,
)

/**
 * Quick Settings: no panel, but a row of tabs at the top right and separate glass controls
 * below it on a 4-column grid.
 *
 * It opens on the controls tab. The Home tab opens Google TV's Google Home panel (only on TVs
 * that have it); the gear tab shows the launcher's Settings in a wider glass panel in the grid's
 * place. Back leaves the Sleep Timer menu, or steps back through Settings, before it closes
 * Quick Settings.
 *
 * @param holdsFocus whether focus stays inside Quick Settings, read as focus moves. Once it is
 * dismissed but still sliding away, focus must be free to return to what is beneath, and not come
 * back in.
 * @param settings the Settings tab's content, given its navigation state.
 */
@Composable
fun QuickSettings(
    uiState: QuickSettingsUiState,
    backdrop: Backdrop?,
    actions: QuickSettingsActions,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    holdsFocus: () -> Boolean = { true },
    settings: @Composable (SettingsNavigation) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(QuickSettingsTab.Controls) }
    var isSleepTimerMenuOpen by remember { mutableStateOf(false) }
    var hasOpenedSleepTimerMenu by remember { mutableStateOf(false) }
    val settingsNavigation = rememberSettingsNavigation()
    val controlsTab = remember { FocusRequester() }
    val sleepTimerControl = remember { FocusRequester() }
    val shortestSleepTimer = remember { FocusRequester() }

    LaunchedEffect(Unit) { controlsTab.requestFocus() }

    Box(
        contentAlignment = Alignment.TopEnd,
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.key != Key.Back) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyUp) {
                    when {
                        isSleepTimerMenuOpen -> isSleepTimerMenuOpen = false
                        tab == QuickSettingsTab.Settings && settingsNavigation.back() -> Unit
                        else -> onDismiss()
                    }
                }
                true
            }
            // Focus stays inside Quick Settings until it is dismissed. While it slides away,
            // focus goes back beneath it: kept here, it would be lost once the panel is gone and
            // Android would hand it to the first focusable thing on the home screen.
            .focusProperties {
                onExit = { if (holdsFocus()) cancelFocusChange() }
                onEnter = { if (!holdsFocus()) cancelFocusChange() }
            }
            .focusGroup(),
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .padding(top = QuickSettingsMetrics.headerTop, end = QuickSettingsMetrics.edgeEnd),
        ) {
            Header(
                now = uiState.now,
                isSleepTimerRunning = uiState.isSleepTimerRunning,
                clockFormat = uiState.clockFormat,
                selectedTab = tab,
                onGoogleHomeClick = actions.onGoogleHomeClick.takeIf { uiState.hasGoogleHome },
                onTabClick = { selected ->
                    if (selected == QuickSettingsTab.Settings) {
                        // Leave the Sleep Timer menu without returning focus to its control.
                        isSleepTimerMenuOpen = false
                        hasOpenedSleepTimerMenu = false
                    }
                    tab = selected
                },
                controlsTabFocusRequester = controlsTab,
                modifier = Modifier.width(QuickSettingsMetrics.gridWidth),
            )
            Spacer(Modifier.height(QuickSettingsMetrics.headerToGrid))
            if (tab == QuickSettingsTab.Settings) {
                settings(settingsNavigation)
            } else {
                GlassContainer(backdrop = backdrop) {
                    if (isSleepTimerMenuOpen) {
                        SleepTimerMenu(
                            isTimerRunning = uiState.isSleepTimerRunning,
                            onOptionClick = { option ->
                                actions.onSleepTimerOptionClick(option)
                                isSleepTimerMenuOpen = false
                            },
                            onCancelClick = {
                                actions.onCancelSleepTimerClick()
                                isSleepTimerMenuOpen = false
                            },
                            shortestOptionFocusRequester = shortestSleepTimer,
                        )
                    } else {
                        ControlGrid(
                            networkStatus = uiState.networkStatus,
                            actions = actions,
                            onSleepTimerClick = {
                                hasOpenedSleepTimerMenu = true
                                isSleepTimerMenuOpen = true
                            },
                            sleepTimerFocusRequester = sleepTimerControl,
                        )
                    }
                }
            }
        }
        if (tab == QuickSettingsTab.Settings) {
            SettingsDisclosure(
                navigation = settingsNavigation,
                onAgree = actions.onHomeButtonAgree,
                backdrop = backdrop,
            )
        }
    }

    // Opening Settings moves focus into its categories.
    LaunchedEffect(tab) {
        if (tab == QuickSettingsTab.Settings) settingsNavigation.focusCategories()
    }
    // Opening the menu focuses its shortest time; closing it returns to the Sleep Timer control.
    LaunchedEffect(isSleepTimerMenuOpen) {
        when {
            isSleepTimerMenuOpen -> shortestSleepTimer.requestFocus()
            hasOpenedSleepTimerMenu -> sleepTimerControl.requestFocus()
        }
    }
}

/**
 * The time (with a Sleep Timer status glyph while one runs) on the left; the Home (where the TV
 * has Google Home), Settings and controls tabs on the right, far enough apart that a focused tab never touches its neighbour.
 * The open tab sits on a faint frosted circle; only the focused tab is white.
 */
@Composable
private fun Header(
    now: ZonedDateTime,
    isSleepTimerRunning: Boolean,
    clockFormat: ClockFormat,
    selectedTab: QuickSettingsTab,
    /** Null where the TV has no Google Home panel: the tab is left out. */
    onGoogleHomeClick: (() -> Unit)?,
    onTabClick: (QuickSettingsTab) -> Unit,
    controlsTabFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(QuickSettingsMetrics.tabSize),
    ) {
        BasicText(text = rememberTimeText(now, clockFormat), style = GlassTypography.caption1)
        if (isSleepTimerRunning) {
            Spacer(Modifier.width(QuickSettingsMetrics.statusSpacing))
            val description = stringResource(R.string.quick_settings_sleep_timer_on)
            Glyph(
                icon = GlassIcons.timer,
                color = { GlassColors.primaryLabel },
                modifier = Modifier
                    .size(QuickSettingsMetrics.statusGlyphSize)
                    .semantics { contentDescription = description },
            )
        }
        Spacer(Modifier.weight(1f))
        if (onGoogleHomeClick != null) {
            HeaderTab(
                icon = GlassIcons.home,
                label = stringResource(R.string.quick_settings_google_home),
                isSelected = false,
                onClick = onGoogleHomeClick,
            )
            Spacer(Modifier.width(QuickSettingsMetrics.tabSpacing))
        }
        HeaderTab(
            icon = GlassIcons.launcherSettings,
            label = stringResource(R.string.quick_settings_launcher_settings),
            isSelected = selectedTab == QuickSettingsTab.Settings,
            onClick = { onTabClick(QuickSettingsTab.Settings) },
        )
        Spacer(Modifier.width(QuickSettingsMetrics.tabSpacing))
        HeaderTab(
            icon = GlassIcons.controls,
            label = stringResource(R.string.quick_settings_controls),
            isSelected = selectedTab == QuickSettingsTab.Controls,
            onClick = { onTabClick(QuickSettingsTab.Controls) },
            modifier = Modifier.focusRequester(controlsTabFocusRequester),
        )
    }
}

@Composable
private fun rememberTimeText(now: ZonedDateTime, format: ClockFormat): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = when (format) {
        ClockFormat.System -> DateFormat.is24HourFormat(context)
        ClockFormat.TwelveHour -> false
        ClockFormat.TwentyFourHour -> true
    }
    val formatter = remember(locale, is24Hour) { clockFormat(locale, is24Hour) }
    formatter.timeZone = TimeZone.getTimeZone(now.zone.id)
    return formatter.format(Date(now.toInstant().toEpochMilli()))
}

/**
 * A tab glyph in a 60 pt slot. Unselected tabs show the bare glyph and the selected tab a faint
 * frosted circle behind it; the focused tab, selected or not, is a white circle with a dark glyph.
 */
@Composable
private fun HeaderTab(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ControlSurface(
        shape = CircleShape,
        onClick = onClick,
        label = label,
        isSelected = isSelected,
        modifier = modifier.size(QuickSettingsMetrics.tabSize),
    ) { contentColor ->
        Glyph(
            icon = icon,
            color = contentColor,
            modifier = Modifier
                .align(Alignment.Center)
                .size(QuickSettingsMetrics.tabGlyphSize),
        )
    }
}

/**
 * The controls: Power Off (2×2) with Wi-Fi and
 * Audio stacked beside it, Sleep Timer below, then a row of four round buttons.
 */
@Composable
private fun GlassContainerScope.ControlGrid(
    networkStatus: NetworkStatus,
    actions: QuickSettingsActions,
    onSleepTimerClick: () -> Unit,
    sleepTimerFocusRequester: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(QuickSettingsMetrics.gridSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(QuickSettingsMetrics.gridSpacing)) {
            PowerOffTile(onClick = actions.onPowerOffClick)
            Column(verticalArrangement = Arrangement.spacedBy(QuickSettingsMetrics.gridSpacing)) {
                PillControl(
                    icon = networkStatus.icon,
                    iconColor = networkStatus.iconColor,
                    label = stringResource(networkStatus.label),
                    onClick = actions.onNetworkClick,
                )
                PillControl(
                    icon = GlassIcons.audio,
                    label = stringResource(R.string.quick_settings_audio),
                    onClick = actions.onAudioClick,
                )
            }
        }
        PillControl(
            icon = GlassIcons.timer,
            label = stringResource(R.string.quick_settings_sleep_timer),
            onClick = onSleepTimerClick,
            modifier = Modifier.focusRequester(sleepTimerFocusRequester),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(QuickSettingsMetrics.gridSpacing)) {
            RoundControl(
                icon = GlassIcons.bluetooth,
                label = stringResource(R.string.quick_settings_bluetooth),
                onClick = actions.onBluetoothClick,
            )
            RoundControl(
                icon = GlassIcons.accessibility,
                label = stringResource(R.string.quick_settings_accessibility),
                onClick = actions.onAccessibilityClick,
            )
            RoundControl(
                icon = GlassIcons.settings,
                label = stringResource(R.string.quick_settings_settings),
                onClick = actions.onSettingsClick,
            )
            RoundControl(
                icon = GlassIcons.search,
                label = stringResource(R.string.quick_settings_search),
                onClick = actions.onSearchClick,
            )
        }
    }
}

/** The 2×2 Power Off tile: a large glyph over its label. */
@Composable
private fun GlassContainerScope.PowerOffTile(onClick: () -> Unit) {
    val label = stringResource(R.string.quick_settings_power_off)
    ControlSurface(
        shape = QuickSettingsMetrics.tileShape,
        onClick = onClick,
        label = label,
        modifier = Modifier
            .size(QuickSettingsMetrics.doubleCell)
            .glassShape(QuickSettingsMetrics.tileShape),
    ) { contentColor ->
        Glyph(
            icon = GlassIcons.power,
            color = contentColor,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = QuickSettingsMetrics.powerGlyphTop)
                .size(QuickSettingsMetrics.powerGlyphSize),
        )
        BasicText(
            text = label,
            style = GlassTypography.caption1,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = QuickSettingsMetrics.powerLabelBottom),
        )
    }
}

/** A glass capsule: a glyph centred in its first square, the label after it. */
@Composable
private fun GlassContainerScope.PillControl(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconColor: Color? = null,
    width: Dp = QuickSettingsMetrics.doubleCell,
    height: Dp = QuickSettingsMetrics.cell,
) {
    ControlSurface(
        shape = CircleShape,
        onClick = onClick,
        label = label,
        modifier = modifier
            .width(width)
            .height(height)
            .glassShape(CircleShape),
    ) { contentColor ->
        val glyphColor: () -> Color = if (iconColor != null) {
            { iconColor }
        } else {
            contentColor
        }
        Glyph(
            icon = icon,
            color = glyphColor,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = (height - QuickSettingsMetrics.smallGlyphSize) / 2)
                .size(QuickSettingsMetrics.smallGlyphSize),
        )
        BasicText(
            text = label,
            style = GlassTypography.caption1,
            color = contentColor,
            maxLines = 2,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(
                    start = QuickSettingsMetrics.pillTextStart,
                    end = QuickSettingsMetrics.pillTextEnd,
                ),
        )
    }
}

/** A one-cell round glass button with a glyph. */
@Composable
private fun GlassContainerScope.RoundControl(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    ControlSurface(
        shape = CircleShape,
        onClick = onClick,
        label = label,
        modifier = Modifier
            .size(QuickSettingsMetrics.cell)
            .glassShape(CircleShape),
    ) { contentColor ->
        Glyph(
            icon = icon,
            color = contentColor,
            modifier = Modifier
                .align(Alignment.Center)
                .size(QuickSettingsMetrics.smallGlyphSize),
        )
    }
}

/**
 * The Sleep Timer list, which takes the grid's place: full-width capsules, longest time at the
 * top, with Cancel Timer above them while a timer runs.
 */
@Composable
private fun GlassContainerScope.SleepTimerMenu(
    isTimerRunning: Boolean,
    onOptionClick: (SleepTimerOption) -> Unit,
    onCancelClick: () -> Unit,
    shortestOptionFocusRequester: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(QuickSettingsMetrics.menuSpacing)) {
        if (isTimerRunning) {
            PillControl(
                icon = GlassIcons.timer,
                label = stringResource(R.string.quick_settings_cancel_timer),
                onClick = onCancelClick,
                width = QuickSettingsMetrics.gridWidth,
                height = QuickSettingsMetrics.menuItemHeight,
            )
        }
        SleepTimerOption.entries.forEach { option ->
            PillControl(
                icon = GlassIcons.timer,
                label = stringResource(option.label),
                onClick = { onOptionClick(option) },
                width = QuickSettingsMetrics.gridWidth,
                height = QuickSettingsMetrics.menuItemHeight,
                modifier = if (option == SleepTimerOption.entries.last()) {
                    Modifier.focusRequester(shortestOptionFocusRequester)
                } else {
                    Modifier
                },
            )
        }
    }
}

/**
 * A focusable Quick Settings control with white content. Focused it fills white, turns its
 * content dark and scales up; pressed it returns to its resting size. Glass, where a control has
 * it, comes from the surrounding [GlassContainer].
 *
 * There is no drop shadow under the focused control: on an entry-level TV an animated elevation
 * shadow made about one frame in twenty late while focus moved, against one in a hundred without.
 *
 * @param isSelected shows a faint frosted fill while not focused, for the open tab, so that only
 * the focused control is ever white.
 * @param content receives the content color, read at draw time.
 */
@Composable
private fun ControlSurface(
    shape: Shape,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    content: @Composable BoxScope.(contentColor: () -> Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val fillAmount by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "controlFill",
    )
    val selectedAmount by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "controlSelected",
    )
    val scale by animateFloatAsState(
        targetValue = if (isFocused && !isPressed) QuickSettingsMetrics.FOCUSED_SCALE else 1f,
        animationSpec = GlassMotion.focusSpring,
        label = "controlScale",
    )
    val fill = { fillAmount.coerceIn(0f, 1f) }
    val contentColor = { lerp(Color.White, QuickSettingsMetrics.focusedContent, fill()) }
    Box(
        modifier = modifier
            // Only the layer's scale changes as focus moves. Re-recording its drawing (as a layer
            // set up while drawing would) re-records the glass beneath too, which then re-blurs
            // every frame: about 3 ms more GPU time per frame on an entry-level TV.
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .drawBehind {
                val frost = QuickSettingsMetrics.SELECTED_FILL_ALPHA *
                    selectedAmount.coerceIn(0f, 1f)
                drawRect(Color.White, alpha = fill() + (1f - fill()) * frost)
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        content(contentColor)
    }
}

/** An [ImageVector] tinted at draw time, so color animations skip recomposition. */
@Composable
private fun Glyph(icon: ImageVector, color: () -> Color, modifier: Modifier = Modifier) {
    val painter = rememberVectorPainter(icon)
    Spacer(
        modifier = modifier.drawBehind {
            with(painter) { draw(size, colorFilter = ColorFilter.tint(color())) }
        },
    )
}

private val NetworkStatus.icon: ImageVector
    get() = when (this) {
        NetworkStatus.WIFI -> GlassIcons.wifi
        NetworkStatus.ETHERNET -> GlassIcons.ethernet
        NetworkStatus.OFFLINE -> GlassIcons.offline
    }

/** The connected Wi-Fi glyph is drawn in the accent blue. */
private val NetworkStatus.iconColor: Color?
    get() = if (this == NetworkStatus.WIFI) GlassColors.accentBlue else null

@get:StringRes
private val NetworkStatus.label: Int
    get() = when (this) {
        NetworkStatus.WIFI -> R.string.quick_settings_wifi
        NetworkStatus.ETHERNET -> R.string.quick_settings_ethernet
        NetworkStatus.OFFLINE -> R.string.quick_settings_offline
    }

@get:StringRes
private val SleepTimerOption.label: Int
    get() = when (this) {
        SleepTimerOption.TWO_HOURS -> R.string.sleep_timer_two_hours
        SleepTimerOption.ONE_HOUR -> R.string.sleep_timer_one_hour
        SleepTimerOption.THIRTY_MINUTES -> R.string.sleep_timer_thirty_minutes
        SleepTimerOption.FIFTEEN_MINUTES -> R.string.sleep_timer_fifteen_minutes
    }

/** Quick Settings measurements on the 1920×1080 pt canvas. */
private object QuickSettingsMetrics {
    /** The grid's and the tabs' right edge is at x 1853. */
    val edgeEnd = 67.pt

    /** The selected tab's 60 pt circle spans y 51–110. */
    val headerTop = 50.pt
    val tabSize = 60.pt

    /** The grid's first row starts at y 133. */
    val headerToGrid = 23.pt

    /** 96 pt cells, 15 pt apart, four columns. */
    val cell = 96.pt
    val gridSpacing = 15.pt
    val doubleCell = cell * 2 + gridSpacing
    val gridWidth = cell * 4 + gridSpacing * 3

    /** The Power Off tile's corners; pills and buttons are full capsules and circles. */
    val tileShape = RoundedCornerShape(48.pt)

    /** The Sleep Timer list's capsules are 78 pt tall and 20 pt apart. */
    val menuItemHeight = 78.pt
    val menuSpacing = 20.pt

    /** Pill labels start 84 pt from the pill's left edge. */
    val pillTextStart = 84.pt

    /** Keeps long labels off the pill's right edge. */
    val pillTextEnd = 16.pt

    /** Glyph boxes; glyphs leave a margin on their 24-unit grid. */
    val powerGlyphSize = 116.pt
    val powerGlyphTop = 26.pt
    val powerLabelBottom = 26.pt
    val smallGlyphSize = 52.pt
    val tabGlyphSize = 34.pt

    /** The Sleep Timer status glyph beside the time. */
    val statusGlyphSize = 30.pt
    val statusSpacing = 16.pt

    /** Tabs sit apart, so a focused tab's growth never reaches the next one. */
    val tabSpacing = 16.pt

    /** A focused control grows by about 9%. */
    const val FOCUSED_SCALE = 1.086f

    /** White over the open tab while focus is elsewhere: a faint frosted circle. */
    const val SELECTED_FILL_ALPHA = 0.3f

    /** Focused content is near-black. */
    val focusedContent = Color(0xFF1C1C1E)

    /**
     * Settings takes the grid's place in a wider panel: from y 133 down to the 60 pt safe area
     * at the bottom, with the categories on its left and the open category on its right.
     */
    val settingsPanelWidth = 1120.pt
    val settingsPanelHeight = 887.pt
    val settingsPanelShape = RoundedCornerShape(48.pt)
    val settingsPanelPadding = 24.pt
    val settingsCategoryWidth = 360.pt
    val settingsCategoryTop = 16.pt
    val settingsPaneSpacing = 16.pt
}

@Preview(widthDp = 960, heightDp = 540, backgroundColor = 0xFF20304A, showBackground = true)
@Composable
private fun QuickSettingsPreview() {
    QuickSettings(
        uiState = QuickSettingsUiState(
            now = ZonedDateTime.now(),
            networkStatus = NetworkStatus.WIFI,
            isSleepTimerRunning = true,
        ),
        backdrop = null,
        actions = QuickSettingsActions(
            onGoogleHomeClick = {},
            onHomeButtonAgree = {},
            onPowerOffClick = {},
            onNetworkClick = {},
            onAudioClick = {},
            onSleepTimerOptionClick = {},
            onCancelSleepTimerClick = {},
            onBluetoothClick = {},
            onAccessibilityClick = {},
            onSettingsClick = {},
            onSearchClick = {},
        ),
        onDismiss = {},
    )
}
