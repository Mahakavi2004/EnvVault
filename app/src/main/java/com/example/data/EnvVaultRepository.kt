package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class EnvVaultRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  private fun currentUserEmail(): String {
    return (auth.currentUser?.email ?: "developer@envvault.local").trim().lowercase()
  }

  private fun currentUserName(): String {
    val name = auth.currentUser?.displayName?.trim()
    return if (!name.isNullOrBlank()) name.take(80) else currentUserEmail().substringBefore("@").take(80)
  }

  // --- User Profile ---

  suspend fun ensureUserProfile(): Result<Unit> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
    val path = "users/$uid"
    return try {
      val docRef = db.collection("users").document(uid)
      val snap = docRef.get().await()
      val email = currentUserEmail()
      val displayName = currentUserName()
      val photoUrl = auth.currentUser?.photoUrl?.toString()?.take(500)
      if (!snap.exists()) {
        val payload = mapOf(
          "userId" to uid,
          "email" to email,
          "displayName" to displayName,
          "photoUrl" to photoUrl,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        docRef.set(payload).await()
      } else {
        val updates = mapOf(
          "email" to email,
          "displayName" to displayName,
          "photoUrl" to photoUrl,
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        docRef.update(updates).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- Workspaces ---

  fun observeWorkspaces(userId: String): Flow<List<Workspace>> = flow {
    require(userId.isNotBlank()) { "User ID must not be blank" }
    val path = "workspaces"
    emitAll(
      db.collection(path)
        .whereArrayContains("memberUids", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(Workspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun createWorkspace(
    name: String,
    description: String?,
    keyFingerprint: String,
    wrappedKeyBundle: String? = null,
  ): Result<String> {
    val cleanName = name.trim().take(60)
    if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Workspace name is required"))
    val slug = cleanName.lowercase()
      .replace(Regex("[^a-z0-9]+"), "-")
      .trim('-')
      .ifBlank { "workspace" }
      .take(60)
    val cleanDesc = description?.trim()?.take(200)?.takeIf { it.isNotEmpty() }

    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }

    val wsRef = db.collection("workspaces").document()
    return try {
      val payload = mapOf(
        "ownerId" to uid,
        "name" to cleanName,
        "slug" to slug,
        "description" to cleanDesc,
        "keyFingerprint" to keyFingerprint.take(80),
        "wrappedKeyBundle" to wrappedKeyBundle?.take(500),
        "memberUids" to listOf(uid),
        "pendingMemberEmails" to emptyList<String>(),
        "memberCount" to 1L,
        "secretCount" to 0L,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }
      wsRef.set(payload).await()

      // Seed owner in members subcollection
      val memberRef = wsRef.collection("members").document(uid)
      val memberPayload = mapOf(
        "workspaceId" to wsRef.id,
        "ownerId" to uid,
        "memberUids" to listOf(uid),
        "email" to currentUserEmail(),
        "displayName" to currentUserName(),
        "role" to MemberRole.OWNER.name,
        "status" to "ACTIVE",
        "memberUid" to uid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      memberRef.set(memberPayload).await()

      logAuditInternal(
        workspaceId = wsRef.id,
        memberUids = listOf(uid),
        action = "WORKSPACE_CREATED",
        targetLabel = cleanName,
        detail = "Initialized AES-256 vault ($keyFingerprint)",
      )
      Result.success(wsRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, wsRef.path)
      Result.failure(e)
    }
  }

  suspend fun updateWorkspaceKeyBundle(
    workspaceId: String,
    keyFingerprint: String,
    wrappedKeyBundle: String?,
  ): Result<Unit> {
    val path = "workspaces/$workspaceId"
    return try {
      requireUserId()
      val updates = mutableMapOf<String, Any>(
        "keyFingerprint" to keyFingerprint.take(80),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (wrappedKeyBundle != null) {
        updates["wrappedKeyBundle"] = wrappedKeyBundle.take(500)
      }
      db.document(path).update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Secrets ---

  fun observeSecrets(workspaceId: String, userId: String): Flow<List<SecretItem>> = flow {
    require(workspaceId.isNotBlank() && userId.isNotBlank())
    val path = "workspaces/$workspaceId/secrets"
    emitAll(
      db.collection("workspaces").document(workspaceId).collection("secrets")
        .whereArrayContains("memberUids", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(SecretItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.keyName }
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun createSecret(
    workspace: Workspace,
    keyName: String,
    encryptedValue: String,
    environment: EnvEnvironment,
    category: SecretCategory,
    note: String?,
  ): Result<Unit> {
    val cleanKey = keyName.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(120)
    if (cleanKey.isBlank()) return Result.failure(IllegalArgumentException("Key name is required"))
    if (encryptedValue.isBlank() || encryptedValue.length > 8000) {
      return Result.failure(IllegalArgumentException("Encrypted payload exceeds limits"))
    }

    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }
    val docRef = db.collection("workspaces").document(workspace.id).collection("secrets").document()
    return try {
      val cleanNote = note?.trim()?.take(240)?.takeIf { it.isNotEmpty() }
      val memberUids = if (uid in workspace.memberUids) workspace.memberUids else workspace.memberUids + uid
      val payload = mapOf(
        "workspaceId" to workspace.id,
        "ownerId" to uid,
        "memberUids" to memberUids,
        "keyName" to cleanKey,
        "encryptedValue" to encryptedValue,
        "environment" to environment.name,
        "category" to category.name,
        "note" to cleanNote,
        "version" to 1L,
        "updatedByEmail" to currentUserEmail(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

      docRef.set(payload).await()
      db.collection("workspaces").document(workspace.id).update(
        mapOf(
          "secretCount" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = memberUids,
        action = "SECRET_CREATED",
        targetLabel = "$cleanKey (${environment.label})",
        detail = "Encrypted at rest with AES-256-GCM",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun updateSecret(
    workspace: Workspace,
    secret: SecretItem,
    keyName: String,
    encryptedValue: String,
    environment: EnvEnvironment,
    category: SecretCategory,
    note: String?,
  ): Result<Unit> {
    val cleanKey = keyName.trim().uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(120)
    if (cleanKey.isBlank()) return Result.failure(IllegalArgumentException("Key name is required"))
    val docRef = db.collection("workspaces").document(workspace.id).collection("secrets").document(secret.id)
    return try {
      requireUserId()
      val updates = mutableMapOf<String, Any>(
        "keyName" to cleanKey,
        "encryptedValue" to encryptedValue.take(8000),
        "environment" to environment.name,
        "category" to category.name,
        "version" to (secret.version + 1L),
        "updatedByEmail" to currentUserEmail(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      val cleanNote = note?.trim()?.take(240)
      if (!cleanNote.isNullOrEmpty()) {
        updates["note"] = cleanNote
      }
      docRef.update(updates).await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "SECRET_UPDATED",
        targetLabel = "$cleanKey (${environment.label})",
        detail = "Rotated to v${secret.version + 1L}",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteSecret(workspace: Workspace, secret: SecretItem): Result<Unit> {
    val docRef = db.collection("workspaces").document(workspace.id).collection("secrets").document(secret.id)
    return try {
      requireUserId()
      docRef.delete().await()
      val nextCount = (workspace.secretCount - 1L).coerceAtLeast(0L)
      db.collection("workspaces").document(workspace.id).update(
        mapOf(
          "secretCount" to nextCount,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "SECRET_DELETED",
        targetLabel = "${secret.keyName} (${secret.envEnum.label})",
        detail = "Removed encrypted variable from vault",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun reEncryptAllSecrets(
    workspace: Workspace,
    reEncryptedPairs: List<Pair<SecretItem, String>>,
    newFingerprint: String,
    wrappedKeyBundle: String?,
  ): Result<Unit> {
    val wsRef = db.collection("workspaces").document(workspace.id)
    return try {
      requireUserId()
      val batch = db.batch()
      reEncryptedPairs.forEach { (secret, newCiphertext) ->
        val ref = wsRef.collection("secrets").document(secret.id)
        batch.update(
          ref,
          mapOf(
            "encryptedValue" to newCiphertext,
            "version" to (secret.version + 1L),
            "updatedByEmail" to currentUserEmail(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      }
      val wsUpdates = mutableMapOf<String, Any>(
        "keyFingerprint" to newFingerprint,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (wrappedKeyBundle != null) {
        wsUpdates["wrappedKeyBundle"] = wrappedKeyBundle
      }
      batch.update(wsRef, wsUpdates)
      batch.commit().await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "KEY_ROTATED",
        targetLabel = workspace.name,
        detail = "Rotated AES-256 DEK (${reEncryptedPairs.size} secrets re-encrypted)",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, wsRef.path)
      Result.failure(e)
    }
  }

  // --- Team Members & Invites ---

  fun observeMembers(workspaceId: String, userId: String): Flow<List<WorkspaceMember>> = flow {
    val path = "workspaces/$workspaceId/members"
    emitAll(
      db.collection("workspaces").document(workspaceId).collection("members")
        .whereArrayContains("memberUids", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(WorkspaceMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.role }
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeIncomingInvites(email: String, isEmailVerified: Boolean): Flow<List<WorkspaceInvite>> = flow {
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isBlank() || !isEmailVerified) {
      emit(emptyList())
      return@flow
    }
    val path = "workspaceInvites"
    emitAll(
      db.collection(path)
        .whereEqualTo("inviteeEmail", cleanEmail)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(WorkspaceInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .filter { it.status == "PENDING" }
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun inviteMember(
    workspace: Workspace,
    inviteeEmail: String,
    role: MemberRole,
  ): Result<Unit> {
    val cleanEmail = inviteeEmail.trim().lowercase().take(160)
    if (cleanEmail.length < 5 || !cleanEmail.contains("@")) {
      return Result.failure(IllegalArgumentException("Enter a valid developer email"))
    }
    if (role == MemberRole.OWNER) {
      return Result.failure(IllegalArgumentException("Cannot assign additional owners"))
    }
    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }
    val wsRef = db.collection("workspaces").document(workspace.id)
    return try {
      val updatedPending = (workspace.pendingMemberEmails + cleanEmail).distinct().take(25)
      wsRef.update(
        mapOf(
          "pendingMemberEmails" to updatedPending,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      val memberRef = wsRef.collection("members").document()
      memberRef.set(
        mapOf(
          "workspaceId" to workspace.id,
          "ownerId" to workspace.ownerId,
          "memberUids" to workspace.memberUids,
          "email" to cleanEmail,
          "displayName" to cleanEmail.substringBefore("@").take(80),
          "role" to role.name,
          "status" to "INVITED",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      val inviteRef = db.collection("workspaceInvites").document()
      inviteRef.set(
        mapOf(
          "workspaceId" to workspace.id,
          "workspaceName" to workspace.name,
          "ownerId" to uid,
          "inviterEmail" to currentUserEmail(),
          "inviteeEmail" to cleanEmail,
          "role" to role.name,
          "status" to "PENDING",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "MEMBER_INVITED",
        targetLabel = cleanEmail,
        detail = "Invited as ${role.label}",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, wsRef.path)
      Result.failure(e)
    }
  }

  suspend fun acceptInvite(invite: WorkspaceInvite): Result<Unit> {
    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }
    val wsRef = db.collection("workspaces").document(invite.workspaceId)
    val inviteRef = db.collection("workspaceInvites").document(invite.id)
    return try {
      val snap = wsRef.get().await()
      val ws = snap.toObject(Workspace::class.java)
        ?: return Result.failure(IllegalStateException("Workspace no longer exists"))
      val email = currentUserEmail()
      val updatedUids = (ws.memberUids + uid).distinct()
      val updatedPending = ws.pendingMemberEmails.filterNot { it == email }

      wsRef.update(
        mapOf(
          "memberUids" to updatedUids,
          "memberCount" to updatedUids.size.toLong(),
          "pendingMemberEmails" to updatedPending,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      inviteRef.update(
        mapOf(
          "status" to "ACCEPTED",
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, wsRef.path)
      Result.failure(e)
    }
  }

  // --- Sync Targets (CI/CD & Cloud Providers) ---

  fun observeSyncTargets(workspaceId: String, userId: String): Flow<List<SyncTarget>> = flow {
    val path = "workspaces/$workspaceId/syncTargets"
    emitAll(
      db.collection("workspaces").document(workspaceId).collection("syncTargets")
        .whereArrayContains("memberUids", userId)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(SyncTarget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.targetName }
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun createSyncTarget(
    workspace: Workspace,
    provider: SyncProvider,
    targetName: String,
    environment: EnvEnvironment,
    secretCountInEnv: Int,
  ): Result<Unit> {
    val cleanTarget = targetName.trim().take(80)
    if (cleanTarget.isBlank()) return Result.failure(IllegalArgumentException("Target name is required"))
    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }
    val docRef = db.collection("workspaces").document(workspace.id).collection("syncTargets").document()
    return try {
      docRef.set(
        mapOf(
          "workspaceId" to workspace.id,
          "ownerId" to uid,
          "memberUids" to workspace.memberUids,
          "provider" to provider.name,
          "targetName" to cleanTarget,
          "environment" to environment.name,
          "syncStatus" to SyncStatus.SYNCED.name,
          "syncedSecretCount" to secretCountInEnv.toLong(),
          "lastSyncedAt" to FieldValue.serverTimestamp(),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "PIPELINE_SYNCED",
        targetLabel = "${provider.label}: $cleanTarget",
        detail = "Linked & synced $secretCountInEnv ${environment.label} secrets",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun triggerSyncTarget(
    workspace: Workspace,
    target: SyncTarget,
    secretCountInEnv: Int,
  ): Result<Unit> {
    val docRef = db.collection("workspaces").document(workspace.id).collection("syncTargets").document(target.id)
    return try {
      requireUserId()
      docRef.update(
        mapOf(
          "syncStatus" to SyncStatus.SYNCED.name,
          "syncedSecretCount" to secretCountInEnv.toLong(),
          "lastSyncedAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      logAuditInternal(
        workspaceId = workspace.id,
        memberUids = workspace.memberUids,
        action = "PIPELINE_SYNCED",
        targetLabel = "${target.providerEnum.label}: ${target.targetName}",
        detail = "Synchronized $secretCountInEnv encrypted ${target.envEnum.label} variables",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteSyncTarget(workspace: Workspace, target: SyncTarget): Result<Unit> {
    val docRef = db.collection("workspaces").document(workspace.id).collection("syncTargets").document(target.id)
    return try {
      requireUserId()
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docRef.path)
      Result.failure(e)
    }
  }

  // --- Audit Logs ---

  fun observeAuditLogs(workspaceId: String, userId: String): Flow<List<AuditLog>> = flow {
    val path = "workspaces/$workspaceId/auditLogs"
    emitAll(
      db.collection("workspaces").document(workspaceId).collection("auditLogs")
        .whereArrayContains("memberUids", userId)
        .limit(100)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            .take(50)
        }
        .catch { error ->
          val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsError == null && error is CancellationException) throw error
          val exceptionToLog = fsError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun recordAuditEvent(
    workspace: Workspace,
    action: String,
    targetLabel: String,
    detail: String,
  ): Result<Unit> {
    return try {
      requireUserId()
      logAuditInternal(workspace.id, workspace.memberUids, action, targetLabel, detail)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "workspaces/${workspace.id}/auditLogs")
      Result.failure(e)
    }
  }

  private suspend fun logAuditInternal(
    workspaceId: String,
    memberUids: List<String>,
    action: String,
    targetLabel: String,
    detail: String,
  ) {
    val uid = auth.currentUser?.uid ?: return
    val logRef = db.collection("workspaces").document(workspaceId).collection("auditLogs").document()
    logRef.set(
      mapOf(
        "workspaceId" to workspaceId,
        "actorUid" to uid,
        "actorEmail" to currentUserEmail(),
        "memberUids" to memberUids,
        "action" to action.take(40),
        "targetLabel" to targetLabel.take(160),
        "detail" to detail.take(240),
        "createdAt" to FieldValue.serverTimestamp(),
      )
    ).await()
  }
}
