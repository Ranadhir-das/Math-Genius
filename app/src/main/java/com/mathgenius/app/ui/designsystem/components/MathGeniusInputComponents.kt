package com.mathgenius.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mathgenius.app.ui.designsystem.icons.MathGeniusIcons
import com.mathgenius.app.ui.designsystem.theme.MathExpressionDisplayStyle
import com.mathgenius.app.ui.designsystem.theme.MathGeniusSpacing
import com.mathgenius.app.ui.designsystem.theme.MathGeniusThemeTokens
import com.mathgenius.app.ui.designsystem.theme.MathKeypadDigitStyle
import com.mathgenius.math.model.MathExpressionInput
import kotlinx.coroutines.awaitCancellation

/**
 * Reusable cursor-aware mathematical expression input field.
 *
 * In Math Keypad mode (`useSystemKeyboard = false`), uses [InterceptPlatformTextInput] to
 * suppress the OS soft keyboard while keeping native tap-to-place cursor and text selection
 * active. Users can also toggle Text Keyboard mode to type natural expressions such as
 * `20% of 150` or `factor x^2 - 5x + 6`.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MathExpressionInputField(
    input: MathExpressionInput,
    onValueChange: (text: String, selectionStart: Int, selectionEnd: Int) -> Unit,
    onMoveCursorLeft: () -> Unit,
    onMoveCursorRight: () -> Unit,
    modifier: Modifier = Modifier,
    useSystemKeyboard: Boolean = false,
    onToggleKeyboardMode: (() -> Unit)? = null,
    onImeDone: (() -> Unit)? = null,
    placeholder: String = "Enter math, e.g. 3x+7=22, x²-5x+6=0, 20% of 150"
) {
    val extended = MathGeniusThemeTokens.colors
    val textFieldValue = TextFieldValue(
        text = input.rawText,
        selection = TextRange(input.selectionStart, input.selectionEnd)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = extended.cardSurface,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MathGeniusSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MathGeniusSpacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MATHEMATICAL EXPRESSION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onToggleKeyboardMode != null) {
                        Surface(
                            onClick = onToggleKeyboardMode,
                            shape = RoundedCornerShape(999.dp),
                            color = if (useSystemKeyboard) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = if (useSystemKeyboard) "Math Keys" else "Text Input",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (useSystemKeyboard) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onMoveCursorLeft,
                        enabled = input.selectionStart > 0 || input.hasSelection,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = MathGeniusIcons.ChevronLeft,
                            contentDescription = "Move cursor left",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveCursorRight,
                        enabled = input.selectionEnd < input.rawText.length || input.hasSelection,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = MathGeniusIcons.ChevronRight,
                            contentDescription = "Move cursor right",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val fieldContent: @Composable () -> Unit = {
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { updated ->
                        onValueChange(
                            updated.text,
                            updated.selection.start,
                            updated.selection.end
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .semantics { contentDescription = "Mathematical expression input field" },
                    textStyle = MathExpressionDisplayStyle.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onImeDone?.invoke() }),
                    singleLine = false,
                    maxLines = 3,
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = MathGeniusSpacing.xxs),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (input.isEmpty) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }

            if (useSystemKeyboard) {
                fieldContent()
            } else {
                InterceptPlatformTextInput(
                    interceptor = { _, _ -> awaitCancellation() }
                ) {
                    fieldContent()
                }
            }

            if (!input.isEmpty) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Parser input: ${input.canonicalExpression}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Cursor ${input.selectionStart}/${input.rawText.length}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

enum class MathKeyStyle {
    DIGIT,
    OPERATOR,
    FUNCTION,
    DESTRUCTIVE,
    SOLVE
}

/**
 * Reusable high-contrast keypad key tailored for mathematical entry on compact screens.
 */
@Composable
fun MathKeypadKey(
    label: String,
    accessibilityLabel: String,
    style: MathKeyStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
    hapticEnabled: Boolean = true
) {
    val extended = MathGeniusThemeTokens.colors
    val haptic = LocalHapticFeedback.current

    val containerColor = when (style) {
        MathKeyStyle.DIGIT -> extended.keypadSurface
        MathKeyStyle.OPERATOR -> extended.keypadOperatorContainer
        MathKeyStyle.FUNCTION -> extended.keypadFunctionContainer
        MathKeyStyle.DESTRUCTIVE -> MaterialTheme.colorScheme.errorContainer
        MathKeyStyle.SOLVE -> MaterialTheme.colorScheme.primary
    }

    val contentColor = when (style) {
        MathKeyStyle.DIGIT -> MaterialTheme.colorScheme.onSurface
        MathKeyStyle.OPERATOR -> extended.keypadOperatorContent
        MathKeyStyle.FUNCTION -> extended.keypadFunctionContent
        MathKeyStyle.DESTRUCTIVE -> MaterialTheme.colorScheme.onErrorContainer
        MathKeyStyle.SOLVE -> MaterialTheme.colorScheme.onPrimary
    }

    val border = if (style == MathKeyStyle.DIGIT) {
        BorderStroke(1.dp, extended.cardBorder)
    } else {
        null
    }

    Surface(
        onClick = {
            if (hapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        modifier = modifier
            .height(height)
            .semantics { contentDescription = accessibilityLabel },
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        shadowElevation = if (style == MathKeyStyle.SOLVE) 2.dp else 0.5.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(PaddingValues(horizontal = 4.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text(
                    text = label,
                    style = if (style == MathKeyStyle.SOLVE || style == MathKeyStyle.DESTRUCTIVE) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MathKeypadDigitStyle
                    },
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}
