package com.example.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EnvEnvironment
import com.example.data.MemberRole
import com.example.data.SecretCategory
import com.example.data.SecretItem
import com.example.data.SyncProvider
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretEditorDialog(
  existingSecret: SecretItem?,
  initialPlaintext: String,
  defaultEnvironment: EnvEnvironment,
  onDismiss: () -> Unit,
  onSave: (keyName: String, value: String, env: EnvEnvironment, category: SecretCategory, note: String?) -> Unit,
) {
  var keyName by remember { mutableStateOf(existingSecret?.keyName ?: "") }
  var plainValue by remember { mutableStateOf(initialPlaintext) }
  var selectedEnv by remember { mutableStateOf(existingSecret?.envEnum ?: defaultEnvironment) }
  var selectedCategory by remember { mutableStateOf(existingSecret?.categoryEnum ?: SecretCategory.API_KEY) }
  var note by remember { mutableStateOf(existingSecret?.note ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (existingSecret == null) "Add Encrypted Secret" else "Edit ${existingSecret.keyName}",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = keyName,
          onValueChange = { keyName = it.uppercase().replace(" ", "_") },
          label = { Text("Variable Key (e.g. STRIPE_SECRET_KEY)") },
          singleLine = true,
          textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
          modifier = Modifier.fillMaxWidth().testTag("secret_key_input"),
        )
        OutlinedTextField(
          value = plainValue,
          onValueChange = { plainValue = it },
          label = { Text("Secret Value (AES-256 Encrypted)") },
          minLines = 2,
          maxLines = 4,
          textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
          modifier = Modifier.fillMaxWidth().testTag("secret_value_input"),
        )

        Text("Environment", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          EnvEnvironment.entries.forEach { env ->
            FilterChip(
              selected = selectedEnv == env,
              onClick = { selectedEnv = env },
              label = { Text(env.label) },
            )
          }
        }

        Text("Category", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SecretCategory.entries.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text(cat.label) },
            )
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it.take(240) },
          label = { Text("Optional Note (e.g. Stripe prod checkout)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(keyName, plainValue, selectedEnv, selectedCategory, note.takeIf { it.isNotBlank() })
        },
        enabled = keyName.isNotBlank() && plainValue.isNotEmpty(),
        modifier = Modifier.testTag("save_secret_button"),
      ) {
        Text("Encrypt & Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun ImportDotEnvDialog(
  environment: EnvEnvironment,
  onDismiss: () -> Unit,
  onImport: (EnvEnvironment, String) -> Unit,
) {
  var selectedEnv by remember { mutableStateOf(environment) }
  var rawDotEnv by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Import .env File", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Paste KEY=VALUE lines from your local .env. Every value is encrypted locally with AES-256-GCM before upload.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          EnvEnvironment.entries.forEach { env ->
            FilterChip(
              selected = selectedEnv == env,
              onClick = { selectedEnv = env },
              label = { Text(env.label) },
            )
          }
        }
        OutlinedTextField(
          value = rawDotEnv,
          onValueChange = { rawDotEnv = it },
          label = { Text("Paste .env contents") },
          placeholder = {
            Text(
              "DATABASE_URL=postgres://...\nJWT_SECRET=super_secret",
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 12.sp,
            )
          },
          minLines = 5,
          maxLines = 9,
          textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp).testTag("import_dotenv_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onImport(selectedEnv, rawDotEnv) },
        enabled = rawDotEnv.isNotBlank(),
        modifier = Modifier.testTag("confirm_import_button"),
      ) {
        Text("Encrypt & Import")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun CreateWorkspaceDialog(
  onDismiss: () -> Unit,
  onCreate: (name: String, description: String?, passphrase: String?) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var passphrase by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Team Workspace", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(60) },
          label = { Text("Workspace Name (e.g. Core Payments API)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("workspace_name_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it.take(200) },
          label = { Text("Description (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = passphrase,
          onValueChange = { passphrase = it },
          label = { Text("Team Sync Passphrase (optional, >= 6 chars)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onCreate(
            name,
            description.takeIf { it.isNotBlank() },
            passphrase.takeIf { it.trim().length >= 6 },
          )
        },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("confirm_create_workspace_button"),
      ) {
        Text("Create Vault")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddSyncTargetDialog(
  defaultEnvironment: EnvEnvironment,
  onDismiss: () -> Unit,
  onAdd: (SyncProvider, String, EnvEnvironment) -> Unit,
) {
  var provider by remember { mutableStateOf(SyncProvider.GITHUB_ACTIONS) }
  var targetName by remember { mutableStateOf("") }
  var env by remember { mutableStateOf(defaultEnvironment) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Connect CI/CD or Cloud Target", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("Provider", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SyncProvider.entries.forEach { p ->
            FilterChip(
              selected = provider == p,
              onClick = { provider = p },
              label = { Text(p.label) },
            )
          }
        }
        OutlinedTextField(
          value = targetName,
          onValueChange = { targetName = it.take(80) },
          label = { Text("Target Repo / Project (e.g. org/api-service)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("sync_target_name_input"),
        )
        Text("Environment", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          EnvEnvironment.entries.forEach { item ->
            FilterChip(
              selected = env == item,
              onClick = { env = item },
              label = { Text(item.label) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onAdd(provider, targetName, env) },
        enabled = targetName.isNotBlank(),
        modifier = Modifier.testTag("confirm_sync_target_button"),
      ) {
        Text("Connect & Sync")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InviteMemberDialog(
  onDismiss: () -> Unit,
  onInvite: (email: String, role: MemberRole) -> Unit,
) {
  var email by remember { mutableStateOf("") }
  var role by remember { mutableStateOf(MemberRole.DEVELOPER) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Invite Team Member", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Teammate Google Email") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("invite_email_input"),
        )
        Text("Role", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(MemberRole.ADMIN, MemberRole.DEVELOPER, MemberRole.VIEWER).forEach { r ->
            FilterChip(
              selected = role == r,
              onClick = { role = r },
              label = { Text(r.label) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onInvite(email, role) },
        enabled = email.contains("@") && email.length >= 5,
        modifier = Modifier.testTag("confirm_invite_button"),
      ) {
        Text("Send Invite")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
