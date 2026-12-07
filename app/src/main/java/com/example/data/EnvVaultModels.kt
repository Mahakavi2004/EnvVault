package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EnvEnvironment(val label: String, val cliFlag: String) {
  DEVELOPMENT("Development", "dev"),
  STAGING("Staging", "staging"),
  PRODUCTION("Production", "prod");

  companion object {
    fun fromRaw(raw: String): EnvEnvironment =
      entries.firstOrNull { it.name == raw } ?: DEVELOPMENT
  }
}

enum class SecretCategory(val label: String) {
  API_KEY("API Key"),
  DATABASE("Database"),
  AUTH("Auth & OAuth"),
  CLOUD("Cloud & Infra"),
  WEBHOOK("Webhook"),
  OTHER("Other");

  companion object {
    fun fromRaw(raw: String): SecretCategory =
      entries.firstOrNull { it.name == raw } ?: OTHER
  }
}

enum class MemberRole(val label: String) {
  OWNER("Owner"),
  ADMIN("Admin"),
  DEVELOPER("Developer"),
  VIEWER("Viewer");

  companion object {
    fun fromRaw(raw: String): MemberRole =
      entries.firstOrNull { it.name == raw } ?: DEVELOPER
  }
}

enum class SyncProvider(val label: String, val cliHint: String) {
  GITHUB_ACTIONS("GitHub Actions", "envvault sync github --repo"),
  VERCEL("Vercel", "envvault sync vercel --project"),
  AWS_SECRETS("AWS Secrets Manager", "envvault sync aws --secret"),
  DOCKER_ENV("Docker Compose", "envvault export --format docker > .env.docker"),
  RAILWAY("Railway", "envvault sync railway --service"),
  CLOUDFLARE("Cloudflare Workers", "envvault sync cloudflare --worker");

  companion object {
    fun fromRaw(raw: String): SyncProvider =
      entries.firstOrNull { it.name == raw } ?: GITHUB_ACTIONS
  }
}

enum class SyncStatus(val label: String) {
  SYNCED("Synced"),
  PENDING("Pending"),
  NEEDS_SYNC("Needs Sync");

  companion object {
    fun fromRaw(raw: String): SyncStatus =
      entries.firstOrNull { it.name == raw } ?: NEEDS_SYNC
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val email: String = "",
  val displayName: String = "",
  val photoUrl: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Workspace(
  @DocumentId val id: String = "",
  val ownerId: String = "",
  val name: String = "",
  val slug: String = "",
  val description: String? = null,
  val keyFingerprint: String = "",
  val wrappedKeyBundle: String? = null,
  val memberUids: List<String> = emptyList(),
  val pendingMemberEmails: List<String> = emptyList(),
  val memberCount: Long = 1L,
  val secretCount: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SecretItem(
  @DocumentId val id: String = "",
  val workspaceId: String = "",
  val ownerId: String = "",
  val memberUids: List<String> = emptyList(),
  val keyName: String = "",
  val encryptedValue: String = "",
  val environment: String = EnvEnvironment.DEVELOPMENT.name,
  val category: String = SecretCategory.API_KEY.name,
  val note: String? = null,
  val version: Long = 1L,
  val updatedByEmail: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val envEnum: EnvEnvironment
    get() = EnvEnvironment.fromRaw(environment)

  val categoryEnum: SecretCategory
    get() = SecretCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class WorkspaceMember(
  @DocumentId val id: String = "",
  val workspaceId: String = "",
  val ownerId: String = "",
  val memberUids: List<String> = emptyList(),
  val email: String = "",
  val displayName: String = "",
  val role: String = MemberRole.DEVELOPER.name,
  val status: String = "ACTIVE",
  val memberUid: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val roleEnum: MemberRole
    get() = MemberRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class SyncTarget(
  @DocumentId val id: String = "",
  val workspaceId: String = "",
  val ownerId: String = "",
  val memberUids: List<String> = emptyList(),
  val provider: String = SyncProvider.GITHUB_ACTIONS.name,
  val targetName: String = "",
  val environment: String = EnvEnvironment.PRODUCTION.name,
  val syncStatus: String = SyncStatus.NEEDS_SYNC.name,
  val syncedSecretCount: Long = 0L,
  @ServerTimestamp val lastSyncedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val providerEnum: SyncProvider
    get() = SyncProvider.fromRaw(provider)

  val envEnum: EnvEnvironment
    get() = EnvEnvironment.fromRaw(environment)

  val statusEnum: SyncStatus
    get() = SyncStatus.fromRaw(syncStatus)
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
  @DocumentId val id: String = "",
  val workspaceId: String = "",
  val actorUid: String = "",
  val actorEmail: String = "",
  val memberUids: List<String> = emptyList(),
  val action: String = "",
  val targetLabel: String = "",
  val detail: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WorkspaceInvite(
  @DocumentId val id: String = "",
  val workspaceId: String = "",
  val workspaceName: String = "",
  val ownerId: String = "",
  val inviterEmail: String = "",
  val inviteeEmail: String = "",
  val role: String = MemberRole.DEVELOPER.name,
  val status: String = "PENDING",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)
