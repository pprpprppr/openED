package org.opened.app.ui.designsystem

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.VisualTransformation
import org.opened.app.ui.theme.AppTheme

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    helperText: String? = null,
    errorText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    showClearButton: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    enabled: Boolean = true,
    isError: Boolean = errorText != null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    shape: Shape = MaterialTheme.shapes.medium
) {
    val colors = AppTheme.colors
    val sizes = AppTheme.sizes

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = isError,
        shape = shape,
        textStyle = MaterialTheme.typography.bodyMedium,
        label = label?.let { { Text(it, style = MaterialTheme.typography.labelMedium) } },
        placeholder = placeholder?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }
        },
        supportingText = when {
            !errorText.isNullOrBlank() -> {
                { Text(errorText, style = MaterialTheme.typography.labelSmall, color = colors.danger) }
            }
            !helperText.isNullOrBlank() -> {
                { Text(helperText, style = MaterialTheme.typography.labelSmall, color = colors.textMuted) }
            }
            else -> null
        },
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = colors.textMuted
                )
            }
        },
        trailingIcon = trailingContent ?: if (showClearButton && value.isNotEmpty() && enabled) {
            {
                AppIconButton(
                    icon = Icons.Default.Clear,
                    contentDescription = "Clear",
                    onClick = { onValueChange("") },
                    tint = colors.textMuted,
                    iconSize = sizes.iconSm
                )
            }
        } else null,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = if (colors.isBorderless) colors.surfaceSubtle else colors.surface,
            disabledContainerColor = colors.surfaceSubtle,
            focusedBorderColor = colors.primary,
            unfocusedBorderColor = if (colors.isBorderless) androidx.compose.ui.graphics.Color.Transparent else colors.borderStrong,
            errorBorderColor = colors.danger,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
        )
    )
}
