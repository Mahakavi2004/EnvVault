package com.example.ui.security

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AuditLog
import com.example.data.ThemeMode
import com.example.data.Workspace
import com.example.ui.UiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecurityAuditScreen(
  userEmail: String,
  userName: String,
  workspace: Workspace?,
  isUnlocked: Boolean,
  auditLogsState: UiState<List<AuditLog>>,
  themeMode: ThemeMode,
  onSetThemeMode: (ThemeMode) -> Unit,
  onCopyRecoveryKey: () -> String?,
  onSaveTeamPassphrase: (String) -> Unit,
  onRotateWorkspaceKey: (String?) -> Unit,
  onSignOut: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val logs = (auditLogsState as? UiState.Success)?.data.orEmpty()
  var passphraseInput by remember { mutableStateOf("") }
  var showRotateDialog by remember { mutableStateOf(false) }

  if (showRotateDialog) {
    var rotatePassphrase by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showRotateDialog = false },
      title = { Text("Rotate AES-256 Workspace Key?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "This generates a new 256-bit DEK and atomically re-encrypts all secrets in ${workspace?.name ?: "this workspace"}.",
            style = MaterialTheme.typography.bodySmall,
          )
          OutlinedTextField(
            value = rotatePassphrase,
            onValueChange = { rotatePassphrase = it },
            label = { Text("Optional Team Sync Passphrase") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showRotateDialog = false
            onRotateWorkspaceKey(rotatePassphrase.takeIf { it.trim().length >= 6 })
          }
        ) {
          Text("Rotate Key")
        }
      },
      dismissButton = {
        TextButton(onClick = { showRotateDialog = false }) { Text("Cancel") }
      },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "account_card") {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(userName, style = MaterialTheme.typography.titleMedium)
              Text(
                text = userEmail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.size(4.dp))
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = "Google Account Verified",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
            OutlinedButton(
              onClick = onSignOut,
              modifier = Modifier.testTag("sign_out_button"),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
              Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Sign Out")
            }
          }
        }
      }

      item(key = "crypto_vault_card") {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text("AES-256-GCM Key Vault", style = MaterialTheme.typography.titleMedium)
            }
            Text(
              text = "Active Workspace Key: ${workspace?.keyFingerprint ?: "None"} • Protected by Android Keystore",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  val key = onCopyRecoveryKey()
                  if (key != null) {
                    clipboard.setText(AnnotatedString(key))
                    onShowMessage("Copied 256-bit Base64 recovery key")
                  } else {
                    onShowMessage("Unlock workspace key first")
                  }
                },
                enabled = isUnlocked,
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Recovery Key")
              }
              Button(
                onClick = { showRotateDialog = true },
                enabled = isUnlocked,
                modifier = Modifier.weight(1f).testTag("rotate_key_button"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Rotate DEK")
              }
            }

            OutlinedTextField(
              value = passphraseInput,
              onValueChange = { passphraseInput = it },
              label = { Text("Set Team Sync Passphrase (PBKDF2-HMAC-SHA256)") },
              leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                onSaveTeamPassphrase(passphraseInput)
                passphraseInput = ""
              },
              enabled = isUnlocked && passphraseInput.trim().length >= 6,
              modifier = Modifier.align(Alignment.End),
            ) {
              Text("Wrap Key for Team")
            }
          }
        }
      }

      item(key = "theme_card") {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ThemeMode.entries.forEach { mode ->
                FilterChip(
                  selected = themeMode == mode,
                  onClick = { onSetThemeMode(mode) },
                  label = { Text(mode.label) },
                )
              }
            }
          }
        }
      }

      item(key = "audit_header") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Text("Immutable Security Audit Log (${logs.size})", style = MaterialTheme.typography.titleLarge)
        }
      }

      if (logs.isEmpty()) {
        item(key = "empty_logs") {
          Text(
            text = "Audit events appear here when secrets are created, revealed, rotated, or synced.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        items(logs, key = { it.id }) { log ->
          val timeText = remember(log.createdAt) {
            val date = log.createdAt?.toDate() ?: Date()
            SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(date)
          }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = log.action,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = timeText,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(log.targetLabel, style = MaterialTheme.typography.titleSmall)
              Text(
                text = "${log.detail} • by ${log.actorEmail}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
