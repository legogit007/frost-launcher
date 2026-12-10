package app.frostlauncher.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.pt

/**
 * Entering the TMDB key: a field for the TV's keyboard, then a row that checks the key with TMDB
 * and saves it. The field shows what was typed, so a mistyped character can be seen.
 */
internal fun LazyListScope.tmdbKeyPage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onSaved: () -> Unit,
) {
    item(key = "tmdbKeyEntry") {
        val key = rememberTextFieldState()
        val save = { viewModel.saveTmdbKey(key.text.toString(), onSaved) }
        KeyField(state = key, onDone = save)
        SettingsRow(
            title = stringResource(R.string.settings_tmdb_key_save),
            value = if (uiState.isCheckingTmdbKey) {
                stringResource(R.string.settings_tmdb_key_checking)
            } else {
                null
            },
            onClick = save,
            modifier = Modifier.padding(top = 6.pt),
        )
    }
    item(key = "tmdbKeyNote") {
        SettingsHeading(stringResource(R.string.settings_tmdb_key_stays_here))
    }
}

@Composable
private fun KeyField(state: TextFieldState, onDone: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(42.pt)
    BasicTextField(
        state = state,
        inputTransformation = DropWhitespace,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = GlassTypography.callout.copy(color = GlassColors.primaryLabel),
        cursorBrush = SolidColor(GlassColors.primaryLabel),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        onKeyboardAction = { onDone() },
        interactionSource = interactionSource,
        modifier = Modifier.fillMaxWidth(),
        decorator = { field ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.pt)
                    .background(Color.White.copy(alpha = FIELD_FILL), shape)
                    .border(
                        width = if (isFocused) 3.pt else 1.pt,
                        color = Color.White.copy(alpha = if (isFocused) 1f else FIELD_EDGE),
                        shape = shape,
                    )
                    .padding(horizontal = 32.pt, vertical = 14.pt),
            ) {
                if (state.text.isEmpty()) {
                    BasicText(
                        text = stringResource(R.string.settings_tmdb_key_hint),
                        style = GlassTypography.callout.copy(color = GlassColors.secondaryLabel),
                    )
                }
                field()
            }
        },
    )
}

/**
 * TMDB's required attribution: TMDB's terms ask apps using its API to show one of its approved
 * logos, unmodified, and to say that TMDB doesn't endorse them.
 */
@Composable
internal fun TmdbCredit(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.pt)) {
        Image(
            painter = painterResource(R.drawable.tmdb_logo),
            contentDescription = stringResource(R.string.settings_credits_tmdb_logo),
            modifier = Modifier.height(TMDB_LOGO_HEIGHT.pt),
        )
        BasicText(
            text = stringResource(R.string.settings_credits_tmdb),
            style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
        )
    }
}

/** As tall as a caption line; the width follows the logo's own proportions. */
private const val TMDB_LOGO_HEIGHT = 32

/** A key never contains spaces; ones that come with a paste or a stray key press are dropped. */
private val DropWhitespace = InputTransformation {
    for (index in length - 1 downTo 0) {
        if (charAt(index).isWhitespace()) replace(index, index + 1, "")
    }
}

private const val FIELD_FILL = 0.12f
private const val FIELD_EDGE = 0.3f
