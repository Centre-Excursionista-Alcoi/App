package org.centrexcursionistalcoi.app.ui.reusable.form

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.password_hide
import cea_app.composeapp.generated.resources.password_show
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Visibility
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.VisibilityOff
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation

/*
 * The app's text field. Calf has no adaptive text field, so this is where one would go: every field in the app is drawn
 * through here, so its look (e.g. an iOS style) can change in one place. Today it is Material's OutlinedTextField on
 * every platform.
 *
 * It takes OutlinedTextField's parameters, minus `shape` and `colors`: like the buttons (AppButtons.kt), a field that needs
 * another look should change here (or get a parameter), not be restyled at the call site.
 */

/** A text field holding a [String], like [OutlinedTextField]. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = interactionSource,
    )
}

/** A text field holding a [TextFieldState], like [OutlinedTextField]'s state-based overload. */
@Composable
fun AppTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    inputTransformation: InputTransformation? = null,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (TextFieldLabelScope.() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    interactionSource: MutableInteractionSource? = null,
) {
    OutlinedTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        inputTransformation = inputTransformation,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        interactionSource = interactionSource,
    )
}

/**
 * A password field, like [OutlinedSecureTextField]: the text is obfuscated (the last typed character shows for a moment), it
 * can't be copied, and a button shows or hides it. The icon is the Cupertino eye on iOS ([AppIcon]).
 *
 * @param semanticsIsNewPassword Tells password managers it is a new password (choosing one) and not the existing one.
 * @param showNextButton Whether the keyboard's action is "next" (another field follows) instead of "done".
 */
@Composable
fun AppSecureTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    semanticsIsNewPassword: Boolean = false,
    showNextButton: Boolean = false,
) {
    var displayingPassword by remember { mutableStateOf(false) }

    OutlinedSecureTextField(
        state = state,
        enabled = enabled,
        label = { Text(label) },
        modifier = modifier.semantics {
            contentType = if (semanticsIsNewPassword) ContentType.NewPassword else ContentType.Password
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = if (showNextButton) ImeAction.Next else ImeAction.Done,
        ),
        trailingIcon = {
            AdaptiveIconButton(onClick = { displayingPassword = !displayingPassword }) {
                AppIcon(
                    if (displayingPassword) MaterialSymbols.VisibilityOff else MaterialSymbols.Visibility,
                    stringResource(if (displayingPassword) Res.string.password_hide else Res.string.password_show),
                )
            }
        },
        textObfuscationMode = if (displayingPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
    )
}
