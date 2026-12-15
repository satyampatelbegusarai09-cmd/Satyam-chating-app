package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun UnlockChatPinDialog(
  chatTitle: String,
  onVerifyPin: (pin: String, onResult: (Boolean) -> Unit) -> Unit,
  onUnlocked: () -> Unit,
  onDismiss: () -> Unit,
) {
  val pinState = rememberTextFieldState()
  var pinVisible by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var verifying by remember { mutableStateOf(false) }
  val pin = pinState.text.toString()

  LaunchedEffect(pin) { if (errorText != null) errorText = null }

  AlertDialog(
    onDismissRequest = { if (!verifying) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Default.Lock,
        contentDescription = "Locked chat",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Unlock $chatTitle",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter your 4–6 digit Chat Lock PIN to open this conversation.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ReliablePasswordField(
          state = pinState,
          visible = pinVisible,
          label = { Text("Chat Lock PIN") },
          keyboardType = KeyboardType.NumberPassword,
          allowedChar = Char::isDigit,
          maxLength = 6,
          trailingIcon = {
            IconButton(
              onClick = { pinVisible = !pinVisible },
              modifier = Modifier.testTag("toggle_unlock_pin_visibility"),
            ) {
              Icon(
                imageVector =
                  if (pinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (pinVisible) "Hide PIN" else "Show PIN",
              )
            }
          },
          isError = errorText != null,
          supportingText = errorText?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("unlock_chat_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (pin.length < 4) {
            errorText = "Enter at least 4 digits."
            return@Button
          }
          verifying = true
          errorText = null
          onVerifyPin(pin) { ok ->
            verifying = false
            if (ok) {
              onUnlocked()
            } else {
              errorText = "Incorrect PIN. Please try again."
            }
          }
        },
        enabled = !verifying && pin.length >= 4,
        modifier = Modifier.testTag("unlock_chat_confirm_button"),
      ) {
        if (verifying) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text("Unlock")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !verifying,
        modifier = Modifier.testTag("unlock_chat_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun SetChatLockPinDialog(
  chatTitle: String,
  onSavePin: (pin: String, confirmPin: String, onDone: (Result<Unit>) -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  val pinState = rememberTextFieldState()
  val confirmPinState = rememberTextFieldState()
  var pinVisible by remember { mutableStateOf(false) }
  var confirmVisible by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var saving by remember { mutableStateOf(false) }
  val pin = pinState.text.toString()
  val confirmPin = confirmPinState.text.toString()

  LaunchedEffect(pin, confirmPin) { if (errorText != null) errorText = null }

  AlertDialog(
    onDismissRequest = { if (!saving) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Default.Lock,
        contentDescription = "Set chat lock",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Lock Chat with $chatTitle",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            "Protect this chat with a 4–6 digit PIN. Message previews will stay hidden until unlocked.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ReliablePasswordField(
          state = pinState,
          visible = pinVisible,
          label = { Text("Create PIN (4–6 digits)") },
          keyboardType = KeyboardType.NumberPassword,
          allowedChar = Char::isDigit,
          maxLength = 6,
          trailingIcon = {
            IconButton(
              onClick = { pinVisible = !pinVisible },
              modifier = Modifier.testTag("toggle_set_pin_visibility"),
            ) {
              Icon(
                imageVector =
                  if (pinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (pinVisible) "Hide PIN" else "Show PIN",
              )
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("set_chat_pin_input"),
        )
        ReliablePasswordField(
          state = confirmPinState,
          visible = confirmVisible,
          label = { Text("Confirm PIN") },
          keyboardType = KeyboardType.NumberPassword,
          allowedChar = Char::isDigit,
          maxLength = 6,
          trailingIcon = {
            IconButton(
              onClick = { confirmVisible = !confirmVisible },
              modifier = Modifier.testTag("toggle_confirm_pin_visibility"),
            ) {
              Icon(
                imageVector =
                  if (confirmVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (confirmVisible) "Hide confirm PIN" else "Show confirm PIN",
              )
            }
          },
          isError = errorText != null,
          supportingText = errorText?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("confirm_chat_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (pin.length !in 4..6) {
            errorText = "PIN must be 4 to 6 digits."
            return@Button
          }
          if (pin != confirmPin) {
            errorText = "PINs do not match."
            return@Button
          }
          saving = true
          errorText = null
          onSavePin(pin, confirmPin) { res ->
            saving = false
            res.onSuccess { onDismiss() }.onFailure { err ->
              errorText = err.message ?: "Could not lock chat."
            }
          }
        },
        enabled = !saving && pin.length >= 4 && confirmPin.length >= 4,
        modifier = Modifier.testTag("save_chat_lock_button"),
      ) {
        if (saving) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text("Lock Chat")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !saving,
        modifier = Modifier.testTag("cancel_chat_lock_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun RemoveChatLockDialog(
  chatTitle: String,
  onRemoveLock: (currentPin: String, onDone: (Result<Unit>) -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  val currentPinState = rememberTextFieldState()
  var pinVisible by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var working by remember { mutableStateOf(false) }
  val currentPin = currentPinState.text.toString()

  LaunchedEffect(currentPin) { if (errorText != null) errorText = null }

  AlertDialog(
    onDismissRequest = { if (!working) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Default.LockOpen,
        contentDescription = "Remove chat lock",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "Remove Chat Lock",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter your current PIN to turn off Chat Lock for $chatTitle.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ReliablePasswordField(
          state = currentPinState,
          visible = pinVisible,
          label = { Text("Current PIN") },
          keyboardType = KeyboardType.NumberPassword,
          allowedChar = Char::isDigit,
          maxLength = 6,
          trailingIcon = {
            IconButton(
              onClick = { pinVisible = !pinVisible },
              modifier = Modifier.testTag("toggle_remove_pin_visibility"),
            ) {
              Icon(
                imageVector =
                  if (pinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (pinVisible) "Hide PIN" else "Show PIN",
              )
            }
          },
          isError = errorText != null,
          supportingText = errorText?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("remove_chat_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (currentPin.length < 4) {
            errorText = "Enter your current PIN."
            return@Button
          }
          working = true
          errorText = null
          onRemoveLock(currentPin) { res ->
            working = false
            res.onSuccess { onDismiss() }.onFailure { err ->
              errorText = err.message ?: "Incorrect PIN."
            }
          }
        },
        enabled = !working && currentPin.length >= 4,
        modifier = Modifier.testTag("confirm_remove_lock_button"),
      ) {
        if (working) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text("Turn Off Lock")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !working,
        modifier = Modifier.testTag("cancel_remove_lock_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun AddContactChatDialog(
  onSaveAndChat: (fullName: String, phone: String, onError: (String) -> Unit) -> Unit,
  onDismiss: () -> Unit,
) {
  val fullNameState = rememberTextFieldState()
  val phoneState = rememberTextFieldState(initialText = "+91")
  var errorText by remember { mutableStateOf<String?>(null) }
  var saving by remember { mutableStateOf(false) }
  val fullName = fullNameState.text.toString()
  val phone = phoneState.text.toString()

  LaunchedEffect(fullName, phone) { if (errorText != null) errorText = null }

  AlertDialog(
    onDismissRequest = { if (!saving) onDismiss() },
    icon = {
      Icon(
        imageVector = Icons.Default.PersonAdd,
        contentDescription = "New contact",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "New Contact & Chat",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Save a contact by mobile number and open a WhatsApp-style chat right away.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ReliableOutlinedTextField(
          state = fullNameState,
          label = { Text("Contact Name") },
          leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
          capitalization = KeyboardCapitalization.Words,
          modifier = Modifier.fillMaxWidth().testTag("new_contact_name_input"),
        )
        ReliableOutlinedTextField(
          state = phoneState,
          label = { Text("Mobile Number") },
          placeholder = { Text("+91 9876543210") },
          leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
          keyboardType = KeyboardType.Phone,
          allowedChar = ::isPhoneInputChar,
          maxLength = 18,
          isError = errorText != null,
          supportingText = errorText?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("new_contact_phone_input"),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "You can enable Chat Lock anytime inside the chat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val trimmedName = fullName.trim()
          val trimmedPhone = phone.trim()
          if (trimmedName.length < 2) {
            errorText = "Please enter the contact's name."
            return@Button
          }
          if (trimmedPhone.filter { it.isDigit() }.length < 7) {
            errorText = "Please enter a valid mobile number."
            return@Button
          }
          saving = true
          errorText = null
          onSaveAndChat(trimmedName, trimmedPhone) { err ->
            saving = false
            errorText = err
          }
        },
        enabled = !saving && fullName.isNotBlank() && phone.isNotBlank(),
        modifier = Modifier.testTag("save_and_start_chat_button"),
      ) {
        if (saving) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text("Save & Chat")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !saving,
        modifier = Modifier.testTag("cancel_new_contact_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}
