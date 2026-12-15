package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private const val DUPLICATE_ECHO_WINDOW_MS = 90L

/**
 * Prevents duplicate character insertion and double-backspace deletion caused by buggy OEM IMEs,
 * predictive text feedback loops, or hardware/emulator key-event echoes, while preserving normal
 * human double-taps (e.g., "99"), pasting, and selection replacement.
 */
class AntiDoubleInputTransformation(
  private val allowedChar: ((Char) -> Boolean)? = null,
  private val maxLength: Int? = null,
  private val collapseBatchedEcho: Boolean = true,
) : InputTransformation {
  private var lastInsertChar: Char = '\u0000'
  private var lastInsertPos: Int = -1
  private var lastInsertTimeMs: Long = 0L
  private var lastDeletePos: Int = -1
  private var lastDeleteTimeMs: Long = 0L

  override fun TextFieldBuffer.transformInput() {
    val now = SystemClock.uptimeMillis()
    val oldStr = originalText.toString()
    val rawNew = asCharSequence().toString()
    if (oldStr == rawNew) return

    val filtered = if (allowedChar != null) rawNew.filter(allowedChar) else rawNew
    val candidate =
      if (maxLength != null && filtered.length > maxLength) {
        if (filtered.length - oldStr.length <= 2) {
          revertAllChanges()
          return
        }
        filtered.take(maxLength)
      } else {
        filtered
      }

    val oldLen = oldStr.length
    val newLen = candidate.length

    var prefix = 0
    while (prefix < oldLen && prefix < newLen && oldStr[prefix] == candidate[prefix]) {
      prefix++
    }
    var suffix = 0
    while (
      suffix < (oldLen - prefix) &&
        suffix < (newLen - prefix) &&
        oldStr[oldLen - 1 - suffix] == candidate[newLen - 1 - suffix]
    ) {
      suffix++
    }

    val removedCount = oldLen - prefix - suffix
    val insertedCount = newLen - prefix - suffix

    // Case 1: Single-character insertion — block sub-90ms duplicate echo of the same char
    if (removedCount == 0 && insertedCount == 1) {
      val ch = candidate[prefix]
      val elapsed = now - lastInsertTimeMs
      if (
        elapsed in 0L..DUPLICATE_ECHO_WINDOW_MS &&
          ch == lastInsertChar &&
          (prefix == lastInsertPos + 1 || prefix == lastInsertPos)
      ) {
        lastInsertTimeMs = 0L
        revertAllChanges()
        return
      }
      lastInsertChar = ch
      lastInsertPos = prefix
      lastInsertTimeMs = now
      lastDeleteTimeMs = 0L
      if (candidate != rawNew) {
        replace(0, length, candidate)
        selection = TextRange((prefix + 1).coerceIn(0, candidate.length))
      }
      return
    }

    // Case 2: Batched 2-identical-character echo in a single edit
    if (
      collapseBatchedEcho &&
        removedCount == 0 &&
        insertedCount == 2 &&
        candidate[prefix] == candidate[prefix + 1]
    ) {
      val fixed = candidate.removeRange(prefix + 1, prefix + 2)
      replace(0, length, fixed)
      selection = TextRange((prefix + 1).coerceIn(0, fixed.length))
      lastInsertChar = candidate[prefix]
      lastInsertPos = prefix
      lastInsertTimeMs = now
      lastDeleteTimeMs = 0L
      return
    }

    // Case 3: Single-character deletion — block sub-90ms duplicate backspace echo
    if (removedCount == 1 && insertedCount == 0) {
      val elapsed = now - lastDeleteTimeMs
      if (
        elapsed in 0L..DUPLICATE_ECHO_WINDOW_MS &&
          (prefix == lastDeletePos - 1 || prefix == lastDeletePos)
      ) {
        lastDeleteTimeMs = 0L
        revertAllChanges()
        return
      }
      lastDeletePos = prefix
      lastDeleteTimeMs = now
      lastInsertTimeMs = 0L
      if (candidate != rawNew) {
        replace(0, length, candidate)
        selection = TextRange(prefix.coerceIn(0, candidate.length))
      }
      return
    }

    // Case 4: Batched 2-character backspace echo when no text range was selected
    if (
      collapseBatchedEcho &&
        removedCount == 2 &&
        insertedCount == 0 &&
        originalSelection.collapsed
    ) {
      val fixed = oldStr.removeRange(prefix + 1, prefix + 2)
      replace(0, length, fixed)
      selection = TextRange((prefix + 1).coerceIn(0, fixed.length))
      lastDeletePos = prefix + 1
      lastDeleteTimeMs = now
      lastInsertTimeMs = 0L
      return
    }

    // Case 5: Paste or range replacement
    lastInsertTimeMs = 0L
    lastDeleteTimeMs = 0L
    if (candidate != rawNew) {
      replace(0, length, candidate)
      selection = TextRange((prefix + insertedCount).coerceIn(0, candidate.length))
    }
  }
}

@Composable
private fun rememberHardwareKeyDeduplicator(): Modifier {
  val tracker = remember {
    object {
      var lastKeyCode: Int = -1
      var lastDownTimeMs: Long = 0L
    }
  }
  return Modifier.onPreviewKeyEvent { event ->
    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
      val now = SystemClock.uptimeMillis()
      val code = event.nativeKeyEvent.keyCode
      if (code == tracker.lastKeyCode && (now - tracker.lastDownTimeMs) in 0L..DUPLICATE_ECHO_WINDOW_MS) {
        tracker.lastDownTimeMs = 0L
        return@onPreviewKeyEvent true
      }
      tracker.lastKeyCode = code
      tracker.lastDownTimeMs = now
    }
    false
  }
}

fun isPhoneInputChar(c: Char): Boolean = c.isDigit() || c == '+' || c == ' ' || c == '-'

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReliableOutlinedTextField(
  state: TextFieldState,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isError: Boolean = false,
  label: (@Composable () -> Unit)? = null,
  placeholder: (@Composable () -> Unit)? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
  supportingText: (@Composable () -> Unit)? = null,
  keyboardType: KeyboardType = KeyboardType.Text,
  capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
  allowedChar: ((Char) -> Boolean)? = null,
  maxLength: Int? = null,
  shape: Shape = RoundedCornerShape(14.dp),
) {
  val interactionSource = remember { MutableInteractionSource() }
  val colors = OutlinedTextFieldDefaults.colors()
  val textStyle =
    LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface)
  val inputTransformation =
    remember(allowedChar, maxLength) {
      AntiDoubleInputTransformation(
        allowedChar = allowedChar,
        maxLength = maxLength,
        collapseBatchedEcho = true,
      )
    }
  val keyGuardModifier = rememberHardwareKeyDeduplicator()

  BasicTextField(
    state = state,
    modifier =
      modifier
        .defaultMinSize(
          minWidth = OutlinedTextFieldDefaults.MinWidth,
          minHeight = OutlinedTextFieldDefaults.MinHeight,
        )
        .then(keyGuardModifier),
    enabled = enabled,
    inputTransformation = inputTransformation,
    textStyle = textStyle,
    keyboardOptions =
      KeyboardOptions(
        capitalization = capitalization,
        autoCorrectEnabled = false,
        keyboardType = keyboardType,
      ),
    lineLimits = TextFieldLineLimits.SingleLine,
    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    interactionSource = interactionSource,
    decorator =
      TextFieldDecorator { innerTextField ->
        OutlinedTextFieldDefaults.DecorationBox(
          value = state.text.toString(),
          innerTextField = innerTextField,
          enabled = enabled,
          singleLine = true,
          visualTransformation = VisualTransformation.None,
          interactionSource = interactionSource,
          isError = isError,
          label = label,
          placeholder = placeholder,
          leadingIcon = leadingIcon,
          trailingIcon = trailingIcon,
          supportingText = supportingText,
          colors = colors,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
          container = {
            OutlinedTextFieldDefaults.Container(
              enabled = enabled,
              isError = isError,
              interactionSource = interactionSource,
              colors = colors,
              shape = shape,
            )
          },
        )
      },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReliablePasswordField(
  state: TextFieldState,
  visible: Boolean,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isError: Boolean = false,
  label: (@Composable () -> Unit)? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
  supportingText: (@Composable () -> Unit)? = null,
  keyboardType: KeyboardType = KeyboardType.Password,
  allowedChar: ((Char) -> Boolean)? = null,
  maxLength: Int? = null,
  shape: Shape = RoundedCornerShape(14.dp),
) {
  val interactionSource = remember { MutableInteractionSource() }
  val colors = OutlinedTextFieldDefaults.colors()
  val textStyle =
    LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface)
  val inputTransformation =
    remember(allowedChar, maxLength) {
      AntiDoubleInputTransformation(
        allowedChar = allowedChar,
        maxLength = maxLength,
        collapseBatchedEcho = true,
      )
    }
  val keyGuardModifier = rememberHardwareKeyDeduplicator()

  BasicSecureTextField(
    state = state,
    modifier =
      modifier
        .defaultMinSize(
          minWidth = OutlinedTextFieldDefaults.MinWidth,
          minHeight = OutlinedTextFieldDefaults.MinHeight,
        )
        .then(keyGuardModifier),
    enabled = enabled,
    inputTransformation = inputTransformation,
    textStyle = textStyle,
    keyboardOptions =
      KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = keyboardType,
      ),
    textObfuscationMode =
      if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    interactionSource = interactionSource,
    decorator =
      TextFieldDecorator { innerTextField ->
        OutlinedTextFieldDefaults.DecorationBox(
          value = state.text.toString(),
          innerTextField = innerTextField,
          enabled = enabled,
          singleLine = true,
          visualTransformation = VisualTransformation.None,
          interactionSource = interactionSource,
          isError = isError,
          label = label,
          leadingIcon = leadingIcon,
          trailingIcon = trailingIcon,
          supportingText = supportingText,
          colors = colors,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
          container = {
            OutlinedTextFieldDefaults.Container(
              enabled = enabled,
              isError = isError,
              interactionSource = interactionSource,
              colors = colors,
              shape = shape,
            )
          },
        )
      },
  )
}
