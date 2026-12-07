package com.example.ui.team

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.FolderShared
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Workspace
import com.example.data.WorkspaceInvite
import com.example.data.WorkspaceMember
import com.example.ui.UiState
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun TeamScreen(
  workspacesState: UiState<List<Workspace>>,
  activeWorkspace: Workspace?,
  membersState: UiState<List<WorkspaceMember>>,
  incomingInvites: List<WorkspaceInvite>,
  onSelectWorkspace: (String) -> Unit,
  onOpenNewWorkspace: () -> Unit,
  onOpenInviteMember: () -> Unit,
  onAcceptInvite: (WorkspaceInvite) -> Unit,
  modifier: Modifier = Modifier,
) {
  val workspaces = (workspacesState as? UiState.Success)?.data.orEmpty()
  val members = (membersState as? UiState.Success)?.data.orEmpty()

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "team_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Team & Workspaces", style = MaterialTheme.typography.headlineSmall)
            Text(
              text = "Manage shared secret vaults and developer access roles.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = onOpenNewWorkspace,
            modifier = Modifier.testTag("team_new_workspace_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Workspace")
          }
        }
      }

      if (incomingInvites.isNotEmpty()) {
        item(key = "pending_invites_header") {
          Text("Pending Invitations", style = MaterialTheme.typography.titleMedium)
        }
        items(incomingInvites, key = { it.id }) { invite ->
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(invite.workspaceName, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "From ${invite.inviterEmail} • Role: ${invite.role}",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
              Button(onClick = { onAcceptInvite(invite) }) {
                Text("Accept")
              }
            }
          }
        }
      }

      item(key = "workspaces_list_header") {
        Text("Your Workspaces (${workspaces.size})", style = MaterialTheme.typography.titleMedium)
      }

      items(workspaces, key = { it.id }) { ws ->
        val isActive = ws.id == activeWorkspace?.id
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = if (isActive) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(
              width = if (isActive) 1.5.dp else 1.dp,
              color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
              shape = RoundedCornerShape(16.dp),
            )
            .clickable { onSelectWorkspace(ws.id) },
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Outlined.FolderShared,
                contentDescription = null,
                tint = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Column {
                Text(ws.name, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "${ws.keyFingerprint} • ${ws.secretCount} secrets • ${ws.memberCount} members",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            if (isActive) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Active workspace",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      item(key = "members_header") {
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "Members in ${activeWorkspace?.name ?: "Workspace"}",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "${members.size} collaborators",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = onOpenInviteMember,
            enabled = activeWorkspace != null,
            modifier = Modifier.testTag("invite_member_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Invite")
          }
        }
      }

      items(members, key = { it.id }) { member ->
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(member.displayName, style = MaterialTheme.typography.titleSmall)
              Text(
                text = member.email,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
              ) {
                Text(
                  text = member.roleEnum.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Surface(
                shape = CircleShape,
                color = if (member.status == "ACTIVE") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
              ) {
                Text(
                  text = if (member.status == "ACTIVE") "Active" else "Invited",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (member.status == "ACTIVE") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
