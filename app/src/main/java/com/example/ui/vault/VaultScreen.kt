package com.example.ui.vault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EnvEnvironment
import com.example.data.SecretCategory
import com.example.data.SecretItem
import com.example.data.Workspace
import com.example.data.WorkspaceInvite
import com.example.ui.UiState
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun VaultScreen(
  workspacesState: UiState<List<Workspace>>,
  activeWorkspace: Workspace?,
  isUnlocked: Boolean,
  secretsState: UiState<List<SecretItem>>,
  selectedEnvironment: EnvEnvironment,
  searchQuery: String,
  selectedCategory: SecretCategory?,
  revealedValues: Map<String, String>,
  incomingInvites: List<WorkspaceInvite>,
  onSelectWorkspace: (String) -> Unit,
  onSelectEnvironment: (EnvEnvironment) -> Unit,
  onSearchChange: (String) -> Unit,
  onSelectCategory: (SecretCategory?) -> Unit,
  onOpenNewWorkspace: () -> Unit,
  onOpenAddSecret: () -> Unit,
  onOpenEditSecret: (SecretItem) -> Unit,
  onDeleteSecret: (SecretItem) -> Unit,
  onToggleReveal: (SecretItem) -> Unit,
  onCopySecret: (SecretItem) -> Unit,
  onOpenImportEnv: () -> Unit,
  onExportEnv: () -> Unit,
  onUnlockPassphrase: (String) -> Unit,
  onUnlockRecoveryKey: (String) -> Unit,
  onAcceptInvite: (WorkspaceInvite) -> Unit,
  modifier: Modifier = Modifier,
) {
  val workspaces = (workspacesState as? UiState.Success)?.data.orEmpty()
  val allSecrets = (secretsState as? UiState.Success)?.data.orEmpty()

  val filteredSecrets = remember(allSecrets, selectedEnvironment, searchQuery, selectedCategory) {
    allSecrets.filter { secret ->
      secret.envEnum == selectedEnvironment &&
        (selectedCategory == null || secret.categoryEnum == selectedCategory) &&
        (searchQuery.isBlank() ||
          secret.keyName.contains(searchQuery.trim(), ignoreCase = true) ||
          (secret.note?.contains(searchQuery.trim(), ignoreCase = true) == true))
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isDesktopSplit = maxWidth >= 880.dp

    if (isDesktopSplit) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        VaultListColumn(
          workspaces = workspaces,
          activeWorkspace = activeWorkspace,
          isUnlocked = isUnlocked,
          secretsState = secretsState,
          filteredSecrets = filteredSecrets,
          allSecretsCountInEnv = allSecrets.count { it.envEnum == selectedEnvironment },
          selectedEnvironment = selectedEnvironment,
          searchQuery = searchQuery,
          selectedCategory = selectedCategory,
          revealedValues = revealedValues,
          incomingInvites = incomingInvites,
          onSelectWorkspace = onSelectWorkspace,
          onSelectEnvironment = onSelectEnvironment,
          onSearchChange = onSearchChange,
          onSelectCategory = onSelectCategory,
          onOpenNewWorkspace = onOpenNewWorkspace,
          onOpenAddSecret = onOpenAddSecret,
          onOpenEditSecret = onOpenEditSecret,
          onDeleteSecret = onDeleteSecret,
          onToggleReveal = onToggleReveal,
          onCopySecret = onCopySecret,
          onOpenImportEnv = onOpenImportEnv,
          onExportEnv = onExportEnv,
          onUnlockPassphrase = onUnlockPassphrase,
          onUnlockRecoveryKey = onUnlockRecoveryKey,
          onAcceptInvite = onAcceptInvite,
          modifier = Modifier.weight(1.35f),
        )

        DesktopInspectorPane(
          workspace = activeWorkspace,
          environment = selectedEnvironment,
          secretsInEnv = allSecrets.filter { it.envEnum == selectedEnvironment },
          revealedValues = revealedValues,
          isUnlocked = isUnlocked,
          onOpenImportEnv = onOpenImportEnv,
          onExportEnv = onExportEnv,
          modifier = Modifier.weight(0.95f),
        )
      }
    } else {
      VaultListColumn(
        workspaces = workspaces,
        activeWorkspace = activeWorkspace,
        isUnlocked = isUnlocked,
        secretsState = secretsState,
        filteredSecrets = filteredSecrets,
        allSecretsCountInEnv = allSecrets.count { it.envEnum == selectedEnvironment },
        selectedEnvironment = selectedEnvironment,
        searchQuery = searchQuery,
        selectedCategory = selectedCategory,
        revealedValues = revealedValues,
        incomingInvites = incomingInvites,
        onSelectWorkspace = onSelectWorkspace,
        onSelectEnvironment = onSelectEnvironment,
        onSearchChange = onSearchChange,
        onSelectCategory = onSelectCategory,
        onOpenNewWorkspace = onOpenNewWorkspace,
        onOpenAddSecret = onOpenAddSecret,
        onOpenEditSecret = onOpenEditSecret,
        onDeleteSecret = onDeleteSecret,
        onToggleReveal = onToggleReveal,
        onCopySecret = onCopySecret,
        onOpenImportEnv = onOpenImportEnv,
        onExportEnv = onExportEnv,
        onUnlockPassphrase = onUnlockPassphrase,
        onUnlockRecoveryKey = onUnlockRecoveryKey,
        onAcceptInvite = onAcceptInvite,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp),
      )
    }
  }
}

@Composable
private fun VaultListColumn(
  workspaces: List<Workspace>,
  activeWorkspace: Workspace?,
  isUnlocked: Boolean,
  secretsState: UiState<List<SecretItem>>,
  filteredSecrets: List<SecretItem>,
  allSecretsCountInEnv: Int,
  selectedEnvironment: EnvEnvironment,
  searchQuery: String,
  selectedCategory: SecretCategory?,
  revealedValues: Map<String, String>,
  incomingInvites: List<WorkspaceInvite>,
  onSelectWorkspace: (String) -> Unit,
  onSelectEnvironment: (EnvEnvironment) -> Unit,
  onSearchChange: (String) -> Unit,
  onSelectCategory: (SecretCategory?) -> Unit,
  onOpenNewWorkspace: () -> Unit,
  onOpenAddSecret: () -> Unit,
  onOpenEditSecret: (SecretItem) -> Unit,
  onDeleteSecret: (SecretItem) -> Unit,
  onToggleReveal: (SecretItem) -> Unit,
  onCopySecret: (SecretItem) -> Unit,
  onOpenImportEnv: () -> Unit,
  onExportEnv: () -> Unit,
  onUnlockPassphrase: (String) -> Unit,
  onUnlockRecoveryKey: (String) -> Unit,
  onAcceptInvite: (WorkspaceInvite) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier,
    contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (incomingInvites.isNotEmpty()) {
      item(key = "invites_banner") {
        InviteBannerCard(
          invite = incomingInvites.first(),
          onAccept = { onAcceptInvite(incomingInvites.first()) },
        )
      }
    }

    item(key = "workspace_header") {
      WorkspaceSelectorHeader(
        workspaces = workspaces,
        activeWorkspace = activeWorkspace,
        isUnlocked = isUnlocked,
        secretCountInEnv = allSecretsCountInEnv,
        onSelectWorkspace = onSelectWorkspace,
        onOpenNewWorkspace = onOpenNewWorkspace,
      )
    }

    item(key = "env_switcher") {
      EnvironmentTabRow(
        selectedEnvironment = selectedEnvironment,
        onSelectEnvironment = onSelectEnvironment,
      )
    }

    if (activeWorkspace != null && !isUnlocked) {
      item(key = "unlock_card") {
        UnlockWorkspaceCard(
          workspace = activeWorkspace,
          onUnlockPassphrase = onUnlockPassphrase,
          onUnlockRecoveryKey = onUnlockRecoveryKey,
        )
      }
    }

    item(key = "actions_and_search") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onOpenImportEnv,
            enabled = isUnlocked,
            modifier = Modifier.weight(1f).testTag("import_dotenv_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import .env")
          }
          OutlinedButton(
            onClick = onExportEnv,
            enabled = isUnlocked && allSecretsCountInEnv > 0,
            modifier = Modifier.weight(1f).testTag("export_dotenv_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Copy .env")
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text("Filter keys (e.g. STRIPE, DATABASE_URL)") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("search_secrets_input"),
        )

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { onSelectCategory(null) },
            label = { Text("All") },
          )
          SecretCategory.entries.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
              label = { Text(cat.label) },
            )
          }
        }
      }
    }

    when (secretsState) {
      is UiState.Loading -> {
        item(key = "loading") {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }
      }

      is UiState.Error -> {
        item(key = "error") {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = secretsState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }

      is UiState.Success -> {
        if (filteredSecrets.isEmpty()) {
          item(key = "empty_secrets") {
            EmptySecretsCard(
              environment = selectedEnvironment,
              isUnlocked = isUnlocked,
              hasFilter = searchQuery.isNotBlank() || selectedCategory != null,
              onAddSecret = onOpenAddSecret,
              onImportEnv = onOpenImportEnv,
            )
          }
        } else {
          items(filteredSecrets, key = { it.id }) { secret ->
            SecretCard(
              secret = secret,
              revealedPlaintext = revealedValues[secret.id],
              isUnlocked = isUnlocked,
              onToggleReveal = { onToggleReveal(secret) },
              onCopy = { onCopySecret(secret) },
              onEdit = { onOpenEditSecret(secret) },
              onDelete = { onDeleteSecret(secret) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun WorkspaceSelectorHeader(
  workspaces: List<Workspace>,
  activeWorkspace: Workspace?,
  isUnlocked: Boolean,
  secretCountInEnv: Int,
  onSelectWorkspace: (String) -> Unit,
  onOpenNewWorkspace: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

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
        Text(
          text = "ACTIVE WORKSPACE",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(2.dp))
        Box {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(enabled = workspaces.isNotEmpty()) { menuExpanded = true }
              .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = activeWorkspace?.name ?: "Loading vault...",
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = "▾",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
          ) {
            workspaces.forEach { ws ->
              DropdownMenuItem(
                text = { Text("${ws.name} (${ws.keyFingerprint})") },
                onClick = {
                  menuExpanded = false
                  onSelectWorkspace(ws.id)
                },
              )
            }
            DropdownMenuItem(
              text = { Text("+ New Team Workspace", color = MaterialTheme.colorScheme.primary) },
              onClick = {
                menuExpanded = false
                onOpenNewWorkspace()
              },
            )
          }
        }
        Spacer(Modifier.height(4.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = if (isUnlocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (isUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (isUnlocked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
              )
              Text(
                text = if (isUnlocked) activeWorkspace?.keyFingerprint ?: "AES-256" else "Locked",
                style = MaterialTheme.typography.labelSmall,
                color = if (isUnlocked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
          Text(
            text = "$secretCountInEnv vars in env",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      IconButton(
        onClick = onOpenNewWorkspace,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("new_workspace_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = "Create workspace",
          tint = MaterialTheme.colorScheme.secondary,
        )
      }
    }
  }
}

@Composable
private fun EnvironmentTabRow(
  selectedEnvironment: EnvEnvironment,
  onSelectEnvironment: (EnvEnvironment) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EnvEnvironment.entries.forEach { env ->
      val selected = env == selectedEnvironment
      val dotColor = when (env) {
        EnvEnvironment.DEVELOPMENT -> MaterialTheme.colorScheme.primary
        EnvEnvironment.STAGING -> MaterialTheme.colorScheme.secondary
        EnvEnvironment.PRODUCTION -> Color(0xFFD97706)
      }
      FilterChip(
        selected = selected,
        onClick = { onSelectEnvironment(env) },
        modifier = Modifier.weight(1f).testTag("env_tab_${env.name.lowercase()}"),
        leadingIcon = {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(dotColor)
          )
        },
        label = {
          Text(
            text = env.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
      )
    }
  }
}

@Composable
private fun UnlockWorkspaceCard(
  workspace: Workspace,
  onUnlockPassphrase: (String) -> Unit,
  onUnlockRecoveryKey: (String) -> Unit,
) {
  var secretInput by remember { mutableStateOf("") }
  var useRecoveryKey by remember { mutableStateOf(workspace.wrappedKeyBundle.isNullOrBlank()) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text(
          text = "Unlock ${workspace.name} (${workspace.keyFingerprint})",
          style = MaterialTheme.typography.titleSmall,
        )
      }
      Text(
        text = if (useRecoveryKey) {
          "Paste the Base64 256-bit recovery key from the workspace creator to decrypt secrets on this device."
        } else {
          "Enter the team sync passphrase to unwrap the workspace AES-256 key."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = secretInput,
        onValueChange = { secretInput = it },
        label = { Text(if (useRecoveryKey) "256-bit Recovery Key" else "Team Passphrase") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = { useRecoveryKey = !useRecoveryKey }) {
          Text(if (useRecoveryKey) "Use Team Passphrase" else "Use Recovery Key")
        }
        Button(
          onClick = {
            if (useRecoveryKey) onUnlockRecoveryKey(secretInput) else onUnlockPassphrase(secretInput)
          },
          enabled = secretInput.isNotBlank(),
        ) {
          Text("Unlock Vault")
        }
      }
    }
  }
}

@Composable
private fun SecretCard(
  secret: SecretItem,
  revealedPlaintext: String?,
  isUnlocked: Boolean,
  onToggleReveal: () -> Unit,
  onCopy: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
      .testTag("secret_card_${secret.keyName}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = secret.keyName,
            style = MaterialTheme.typography.titleMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = secret.categoryEnum.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
            Text(
              text = "v${secret.version} • AES-256-GCM",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onToggleReveal,
            enabled = isUnlocked,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = if (revealedPlaintext != null) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
              contentDescription = if (revealedPlaintext != null) "Hide secret value" else "Reveal secret value",
              tint = MaterialTheme.colorScheme.secondary,
            )
          }
          IconButton(
            onClick = onCopy,
            enabled = isUnlocked,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = "Copy secret value",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = revealedPlaintext ?: "••••••••••••••••••••••••••••",
          style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
          color = if (revealedPlaintext != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }

      AnimatedVisibility(visible = !secret.note.isNullOrBlank()) {
        Text(
          text = secret.note.orEmpty(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Updated by ${secret.updatedByEmail}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row {
          IconButton(onClick = onEdit, enabled = isUnlocked) {
            Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = "Edit secret",
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = onDelete) {
            Icon(
              imageVector = Icons.Outlined.DeleteOutline,
              contentDescription = "Delete secret",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EmptySecretsCard(
  environment: EnvEnvironment,
  isUnlocked: Boolean,
  hasFilter: Boolean,
  onAddSecret: () -> Unit,
  onImportEnv: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(34.dp),
      )
      Text(
        text = if (hasFilter) "No matching secrets" else "No ${environment.label} secrets yet",
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        text = if (hasFilter) {
          "Try clearing your search query or category filter."
        } else {
          "Add your first API key or paste an existing .env file. Values are encrypted at rest with AES-256-GCM."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!hasFilter && isUnlocked) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = onAddSecret,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            Text("Add Secret")
          }
          OutlinedButton(onClick = onImportEnv) {
            Text("Import .env")
          }
        }
      }
    }
  }
}

@Composable
private fun InviteBannerCard(
  invite: WorkspaceInvite,
  onAccept: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.primaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Team Invite: ${invite.workspaceName}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = "Invited by ${invite.inviterEmail} as ${invite.role}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        )
      }
      Button(onClick = onAccept) { Text("Join") }
    }
  }
}

@Composable
private fun DesktopInspectorPane(
  workspace: Workspace?,
  environment: EnvEnvironment,
  secretsInEnv: List<SecretItem>,
  revealedValues: Map<String, String>,
  isUnlocked: Boolean,
  onOpenImportEnv: () -> Unit,
  onExportEnv: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val slug = workspace?.slug ?: "workspace"
  val cliCmd = "envvault pull --workspace $slug --env ${environment.cliFlag} --out .env.local"

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier
      .fillMaxSize()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = ".env Live Snapshot (${environment.label})",
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        text = "AES-256 synchronized environment bundle for local dev & CI/CD.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0F172A),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "# ${workspace?.name ?: "EnvVault"} (${environment.label})",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = Color(0xFF10B981),
          )
          if (secretsInEnv.isEmpty()) {
            Text(
              text = "# Add secrets or import .env to populate",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = Color(0xFF94A3B8),
            )
          } else {
            secretsInEnv.take(10).forEach { item ->
              val v = revealedValues[item.id] ?: "********"
              Text(
                text = "${item.keyName}=$v",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = Color(0xFFE2E8F0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onExportEnv,
          enabled = isUnlocked && secretsInEnv.isNotEmpty(),
          modifier = Modifier.weight(1f),
        ) {
          Text("Copy .env")
        }
        OutlinedButton(
          onClick = onOpenImportEnv,
          enabled = isUnlocked,
          modifier = Modifier.weight(1f),
        ) {
          Text("Import .env")
        }
      }

      Spacer(Modifier.height(4.dp))
      Text("Quick CLI Pull", style = MaterialTheme.typography.titleSmall)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "$ $cliCmd",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = { clipboard.setText(AnnotatedString(cliCmd)) }) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy CLI command", modifier = Modifier.size(18.dp))
          }
        }
      }
    }
  }
}
