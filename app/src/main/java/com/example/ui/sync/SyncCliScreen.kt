package com.example.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EnvEnvironment
import com.example.data.SecretItem
import com.example.data.SyncStatus
import com.example.data.SyncTarget
import com.example.data.Workspace
import com.example.ui.UiState
import com.example.ui.theme.JetBrainsMonoFontFamily

private enum class CliAction(val label: String) {
  PULL("pull"),
  PUSH("push"),
  RUN("run"),
  LOGIN("login"),
  CI_TOKEN("ci-export"),
}

@Composable
fun SyncCliScreen(
  workspace: Workspace?,
  environment: EnvEnvironment,
  secretsState: UiState<List<SecretItem>>,
  syncTargetsState: UiState<List<SyncTarget>>,
  isUnlocked: Boolean,
  onSelectEnvironment: (EnvEnvironment) -> Unit,
  onOpenAddSyncTarget: () -> Unit,
  onSyncTargetNow: (SyncTarget, Int) -> Unit,
  onDeleteSyncTarget: (SyncTarget) -> Unit,
  onCopyDotEnv: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboard = LocalClipboardManager.current
  val allSecrets = (secretsState as? UiState.Success)?.data.orEmpty()
  val secretsInEnv = remember(allSecrets, environment) {
    allSecrets.filter { it.envEnum == environment }
  }
  val syncTargets = (syncTargetsState as? UiState.Success)?.data.orEmpty()
  var selectedCli by remember { mutableStateOf(CliAction.PULL) }

  val slug = workspace?.slug ?: "my-workspace"
  val fingerprint = workspace?.keyFingerprint ?: "AES256"
  val cliCommand = remember(selectedCli, slug, environment) {
    when (selectedCli) {
      CliAction.PULL -> "envvault pull --workspace $slug --env ${environment.cliFlag} --out .env.local"
      CliAction.PUSH -> "envvault push --workspace $slug --env ${environment.cliFlag} --file .env"
      CliAction.RUN -> "envvault run --workspace $slug --env ${environment.cliFlag} -- npm run dev"
      CliAction.LOGIN -> "envvault login --google && envvault link $slug"
      CliAction.CI_TOKEN -> "envvault export --workspace $slug --env ${environment.cliFlag} --format json"
    }
  }

  val terminalOutput = remember(selectedCli, slug, environment, secretsInEnv.size, fingerprint) {
    when (selectedCli) {
      CliAction.PULL -> "✓ Verified Google session\n✓ Unwrapped $fingerprint via AES-256-GCM\n✓ Wrote ${secretsInEnv.size} variables to .env.local (gitignored)"
      CliAction.PUSH -> "✓ Parsed .env (${secretsInEnv.size} variables)\n✓ Encrypted locally with $fingerprint\n✓ Synced ciphertext to workspace/$slug"
      CliAction.RUN -> "✓ Injecting ${secretsInEnv.size} decrypted env vars into process memory\n▶ Running child process with zero disk .env footprint"
      CliAction.LOGIN -> "✓ Authenticated Google Developer Account\n✓ Linked directory to workspace '$slug'"
      CliAction.CI_TOKEN -> "✓ Exported ${secretsInEnv.size} encrypted CI/CD bindings for ${environment.label}"
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "cli_header") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("CLI & Cloud Pipeline Sync", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "Sync AES-256 encrypted secrets to local terminals and CI/CD targets without committing .env files.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            EnvEnvironment.entries.forEach { env ->
              FilterChip(
                selected = env == environment,
                onClick = { onSelectEnvironment(env) },
                label = { Text(env.label) },
              )
            }
          }
        }
      }

      item(key = "cli_terminal_card") {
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
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("EnvVault CLI Companion", style = MaterialTheme.typography.titleMedium)
              }
              OutlinedButton(
                onClick = onCopyDotEnv,
                enabled = isUnlocked && secretsInEnv.isNotEmpty(),
              ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy .env")
              }
            }

            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              CliAction.entries.forEach { action ->
                FilterChip(
                  selected = selectedCli == action,
                  onClick = { selectedCli = action },
                  label = { Text(action.label, fontFamily = JetBrainsMonoFontFamily) },
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = Color(0xFF0B1220),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "$ $cliCommand",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF34D399),
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(cliCommand))
                      onShowMessage("Copied CLI command")
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_cli_command_button"),
                  ) {
                    Icon(
                      Icons.Outlined.ContentCopy,
                      contentDescription = "Copy CLI command",
                      tint = Color(0xFF93C5FD),
                    )
                  }
                }
                Text(
                  text = terminalOutput,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = Color(0xFFCBD5E1),
                )
              }
            }
          }
        }
      }

      item(key = "pipelines_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text("CI/CD & Cloud Targets", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "${syncTargets.size} connected providers",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = onOpenAddSyncTarget,
            modifier = Modifier.testTag("add_sync_target_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Connect")
          }
        }
      }

      if (syncTargets.isEmpty()) {
        item(key = "empty_targets") {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.CloudDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(32.dp),
              )
              Text("No pipelines linked yet", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Connect GitHub Actions, Vercel, AWS Secrets Manager, or Docker Compose to track environment sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(syncTargets, key = { it.id }) { target ->
          val envCount = allSecrets.count { it.envEnum == target.envEnum }
          SyncTargetCard(
            target = target,
            currentEnvCount = envCount,
            onSyncNow = { onSyncTargetNow(target, envCount) },
            onCopySnippet = {
              val snippet = "${target.providerEnum.cliHint} ${target.targetName} --env ${target.envEnum.cliFlag}"
              clipboard.setText(AnnotatedString(snippet))
              onShowMessage("Copied ${target.providerEnum.label} sync command")
            },
            onDelete = { onDeleteSyncTarget(target) },
          )
        }
      }
    }
  }
}

@Composable
private fun SyncTargetCard(
  target: SyncTarget,
  currentEnvCount: Int,
  onSyncNow: () -> Unit,
  onCopySnippet: () -> Unit,
  onDelete: () -> Unit,
) {
  val inSync = target.statusEnum == SyncStatus.SYNCED && target.syncedSecretCount.toInt() == currentEnvCount
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = target.providerEnum.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
          )
          Text(
            text = target.targetName,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(
          shape = CircleShape,
          color = if (inSync) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (inSync) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
            )
            Text(
              text = if (inSync) "Synced ($currentEnvCount)" else "Out of Sync ($currentEnvCount vs ${target.syncedSecretCount})",
              style = MaterialTheme.typography.labelSmall,
              color = if (inSync) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }

      Text(
        text = "Environment: ${target.envEnum.label} • ${target.providerEnum.cliHint} ${target.targetName}",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = onSyncNow) {
            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sync Now")
          }
          OutlinedButton(onClick = onCopySnippet) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("CLI")
          }
        }
        IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = "Remove sync target",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}
