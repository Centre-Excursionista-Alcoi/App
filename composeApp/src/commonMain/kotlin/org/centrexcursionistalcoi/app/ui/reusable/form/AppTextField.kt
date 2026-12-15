package org.centrexcursionistalcoi.app.ui.reusable.form

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cea_app.composeapp.generated.resources.Res
import cea_app.composeapp.generated.resources.clear
import cea_app.composeapp.generated.resources.password_hide
import cea_app.composeapp.generated.resources.password_show
import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcon
import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcons
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import com.mohamedrejeb.calf.ui.gesture.adaptiveClickable
import org.centrexcursionistalcoi.app.ui.icons.AppIcon
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Visibility
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.VisibilityOff
import org.centrexcursionistalcoi.app.ui.platform.usesCupertinoIcons
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.tooling.preview.Preview
import org.centrexcursionistalcoi.app.ui.theme.AppTheme

/*
 * The app's text fields. Calf has no adaptive text field, so this is where the platform's look is decided: every field in
 * the app is drawn through here.
 *
 * - Android and desktop: Material's outlined field.
 * - iOS (usesCupertinoIcons): a filled rounded field with no outline, a clear button while it is focused and has text, and
 *   a red-tinted fill when it is in error (iOS has no floating-label/outline fields: the label still floats, so forms keep their
 *   layout). It is still Compose text input, not a UITextField: the keyboard, focus and selection are Compose's, which
 *   behave better than UIKit text views embedded in Compose.
 *
 * They take the parameters of Material's fields minus `shape` and `colors`: like the buttons (AppButtons.kt), a field that
 * needs another look should change here (or get a parameter), not be restyled at the call site.
 */

private val IosFieldShape = RoundedCornerShape(10.dp)

/**
 * iOS's fields are a faint gray fill with no indicator line, in either theme. An error tints the fill red (a border would wrap
 * the supporting text under the field too), on top of the red label and supporting text.
 */
@Composable
private fun iosFieldColors(): TextFieldColors {
    val fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    return TextFieldDefaults.colors(
        focusedContainerColor = fill,
        unfocusedContainerColor = fill,
        errorContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
        disabledContainerColor = fill.copy(alpha = 0.04f),
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
}

/** iOS's "clear text" button: the ✕ in a circle, shown at the end of a focused field with text. */
@Composable
private fun IosClearButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).adaptiveClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CupertinoIcon(
            iconCode = CupertinoIcons.xmarkCircleFill,
            size = 18.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            contentDescription = stringResource(Res.string.clear),
        )
    }
}

/**
 * A text field holding a [String], like [OutlinedTextField]. It has no `visualTransformation`: Compose deprecated the text
 * fields that take one, in favor of the [TextFieldState] overload and its `OutputTransformation`.
 */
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
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
) {
    if (!usesCupertinoIcons) {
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
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            interactionSource = interactionSource,
        )
        return
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    CupertinoTextField(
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
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = source,
        showClearButton = focused && value.isNotEmpty() && enabled && !readOnly,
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
    if (!usesCupertinoIcons) {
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
        return
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    CupertinoTextField(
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
        interactionSource = source,
        showClearButton = focused && state.text.isNotEmpty() && enabled && !readOnly,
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

    val fieldModifier = modifier.semantics {
        contentType = if (semanticsIsNewPassword) ContentType.NewPassword else ContentType.Password
    }
    val keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Password,
        imeAction = if (showNextButton) ImeAction.Next else ImeAction.Done,
    )
    val toggle: @Composable () -> Unit = {
        AdaptiveIconButton(onClick = { displayingPassword = !displayingPassword }) {
            AppIcon(
                if (displayingPassword) MaterialSymbols.VisibilityOff else MaterialSymbols.Visibility,
                stringResource(if (displayingPassword) Res.string.password_hide else Res.string.password_show),
            )
        }
    }
    val obfuscation = if (displayingPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped

    if (usesCupertinoIcons) {
        CupertinoSecureTextField(
            state = state,
            label = label,
            modifier = fieldModifier,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            trailingIcon = toggle,
            textObfuscationMode = obfuscation,
        )
    } else {
        OutlinedSecureTextField(
            state = state,
            enabled = enabled,
            label = { Text(label) },
            modifier = fieldModifier,
            keyboardOptions = keyboardOptions,
            trailingIcon = toggle,
            textObfuscationMode = obfuscation,
        )
    }
}

/*
 * The iOS look, as plain composables: they don't check the platform, so the previews below can show it on any target. The
 * public fields above choose them on iOS, and work out whether the clear button shows (the field is focused and has text).
 */

/** The iOS look of [AppTextField] for a [String]. */
@Composable
private fun CupertinoTextField(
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
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    showClearButton: Boolean = false,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon ?: if (showClearButton) ({ IosClearButton { onValueChange("") } }) else null,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        interactionSource = interactionSource,
        shape = IosFieldShape,
        colors = iosFieldColors(),
    )
}

/** The iOS look of [AppTextField] for a [TextFieldState]. */
@Composable
private fun CupertinoTextField(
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
    showClearButton: Boolean = false,
) {
    TextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        inputTransformation = inputTransformation,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon ?: if (showClearButton) ({ IosClearButton { state.clearText() } }) else null,
        prefix = prefix,
        suffix = suffix,
        supportingText = supportingText,
        isError = isError,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = lineLimits,
        interactionSource = interactionSource,
        shape = IosFieldShape,
        colors = iosFieldColors(),
    )
}

/** The iOS look of [AppSecureTextField]. */
@Composable
private fun CupertinoSecureTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.RevealLastTyped,
) {
    SecureTextField(
        state = state,
        enabled = enabled,
        label = { Text(label) },
        modifier = modifier,
        keyboardOptions = keyboardOptions,
        trailingIcon = trailingIcon,
        textObfuscationMode = textObfuscationMode,
        shape = IosFieldShape,
        colors = iosFieldColors(),
    )
}

@Composable
private fun CupertinoFieldsPreviewContent() {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CupertinoTextField(value = "", onValueChange = {}, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        CupertinoTextField(
            value = "member@example.com",
            onValueChange = {},
            label = { Text("Email") },
            showClearButton = true, // As while the field is focused
            modifier = Modifier.fillMaxWidth(),
        )
        CupertinoTextField(
            value = "not an email",
            onValueChange = {},
            label = { Text("Email") },
            supportingText = { Text("This is not a valid email") },
            isError = true,
            modifier = Modifier.fillMaxWidth(),
        )
        CupertinoTextField(
            value = "Disabled",
            onValueChange = {},
            label = { Text("Name") },
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
        )
        CupertinoTextField(
            value = "Alcoi",
            onValueChange = {},
            label = { Text("Department") },
            readOnly = true,
            trailingIcon = { AppIcon(MaterialSymbols.Visibility, null) },
            modifier = Modifier.fillMaxWidth(),
        )
        CupertinoSecureTextField(
            state = rememberTextFieldState("secret"),
            label = "Password",
            trailingIcon = { AppIcon(MaterialSymbols.Visibility, null) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** How the fields look on iOS (Material's look is what the previews of the screens show). */
@Preview
@Composable
fun AppTextField_Cupertino_Preview() {
    AppTheme(darkTheme = false) { Surface { CupertinoFieldsPreviewContent() } }
}

@Preview
@Composable
fun AppTextField_Cupertino_Dark_Preview() {
    AppTheme(darkTheme = true) { Surface { CupertinoFieldsPreviewContent() } }
}
