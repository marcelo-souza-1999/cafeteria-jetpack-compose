package com.targaryen.cafeteria.core_designsystem.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.targaryen.cafeteria.core_designsystem.theme.BloodRed
import com.targaryen.cafeteria.core_designsystem.theme.DimmedGold
import com.targaryen.cafeteria.core_designsystem.theme.DragonScale
import com.targaryen.cafeteria.core_designsystem.theme.SilverHair
import com.targaryen.cafeteria.core_designsystem.theme.TargaryenTheme
import com.targaryen.cafeteria.core_designsystem.theme.TargaryenWhite
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun TargaryenPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val textFieldState = rememberTextFieldState(initialText = value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (textFieldState.text.toString() != value) {
            textFieldState.edit {
                replace(0, length, value)
            }
        }
    }

    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { currentText ->
                if (currentText != latestValue) {
                    latestOnValueChange(currentText)
                }
            }
    }

    OutlinedSecureTextField(
        state = textFieldState,
        label = { Text(text = label) },
        modifier = modifier.fillMaxWidth(),
        textObfuscationMode =
            if (passwordVisible) {
                TextObfuscationMode.Visible
            } else {
                TextObfuscationMode.Hidden
            },
        leadingIcon = leadingIcon,
        isError = isError,
        supportingText = supportingText,
        keyboardOptions = keyboardOptions,
        trailingIcon = {
            val icon =
                if (passwordVisible) {
                    Icons.Outlined.Visibility
                } else {
                    Icons.Outlined.VisibilityOff
                }
            IconButton(
                onClick = { passwordVisible = !passwordVisible },
                modifier = Modifier.testTag("password_visibility_toggle"),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = DimmedGold,
                )
            }
        },
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = DragonScale,
                unfocusedContainerColor = DragonScale,
                errorContainerColor = DragonScale,
                focusedTextColor = TargaryenWhite,
                unfocusedTextColor = TargaryenWhite,
                errorTextColor = TargaryenWhite,
                focusedBorderColor = BloodRed,
                unfocusedBorderColor = SilverHair,
                errorBorderColor = BloodRed,
                focusedLabelColor = BloodRed,
                unfocusedLabelColor = SilverHair,
                errorLabelColor = BloodRed,
                cursorColor = BloodRed,
            ),
        shape = RoundedCornerShape(TargaryenTheme.dimens.radiusMedium),
    )
}

@Preview(showBackground = true)
@Composable
private fun TargaryenPasswordFieldPreviewLight() {
    TargaryenTheme {
        TargaryenPasswordField(
            value = "senha123",
            onValueChange = {},
            label = "Senha",
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TargaryenPasswordFieldPreviewDark() {
    TargaryenTheme {
        TargaryenPasswordField(
            value = "senha123",
            onValueChange = {},
            label = "Senha",
        )
    }
}
