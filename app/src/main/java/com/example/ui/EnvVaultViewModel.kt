package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.Aes256CryptoEngine
import com.example.data.AuditLog
import com.example.data.EnvEnvironment
import com.example.data.EnvVaultRepository
import com.example.data.MemberRole
import com.example.data.SecretCategory
import com.example.data.SecretItem
import com.example.data.SyncProvider
import com.example.data.SyncTarget
import com.example.data.Workspace
import com.example.data.WorkspaceInvite
import com.example.data.WorkspaceMember
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class EnvVaultViewModel(
  private val repository: EnvVaultRepository,
  private val cryptoEngine: Aes256CryptoEngine,
  private val currentUserId: String,
  private val currentUserEmail: String,
  private val isEmailVerified: Boolean,
) : ViewModel() {

  private var autoProvisionedStarter = false

  private val _selectedWorkspaceId = MutableStateFlow<String?>(null)
  private val _selectedEnvironment = MutableStateFlow(EnvEnvironment.DEVELOPMENT)
  val selectedEnvironment: StateFlow<EnvEnvironment> = _selectedEnvironment.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategory = MutableStateFlow<SecretCategory?>(null)
  val selectedCategory: StateFlow<SecretCategory?> = _selectedCategory.asStateFlow()

  private val _revealedValues = MutableStateFlow<Map<String, String>>(emptyMap())
  val revealedValues: StateFlow<Map<String, String>> = _revealedValues.asStateFlow()

  private val _keyVersionTick = MutableStateFlow(0)
  private val _statusBanner = MutableStateFlow<String?>(null)
  val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

  private val _isMutating = MutableStateFlow(false)
  val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

  val workspacesState: StateFlow<UiState<List<Workspace>>> =
    repository.observeWorkspaces(currentUserId)
      .asUiState("Failed to load workspaces")
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val activeWorkspace: StateFlow<Workspace?> =
    combine(workspacesState, _selectedWorkspaceId) { state, selectedId ->
      val list = (state as? UiState.Success)?.data.orEmpty()
      list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = null,
    )

  val activeWorkspaceUnlocked: StateFlow<Boolean> =
    combine(activeWorkspace, _keyVersionTick) { ws, _ ->
      ws != null && cryptoEngine.hasWorkspaceKey(ws.id)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = false,
    )

  val secretsState: StateFlow<UiState<List<SecretItem>>> =
    activeWorkspace
      .flatMapLatest { ws ->
        if (ws == null) flowOf(UiState.Success(emptyList()))
        else repository.observeSecrets(ws.id, currentUserId).asUiState("Failed to load secrets")
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val membersState: StateFlow<UiState<List<WorkspaceMember>>> =
    activeWorkspace
      .flatMapLatest { ws ->
        if (ws == null) flowOf(UiState.Success(emptyList()))
        else repository.observeMembers(ws.id, currentUserId).asUiState("Failed to load members")
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val syncTargetsState: StateFlow<UiState<List<SyncTarget>>> =
    activeWorkspace
      .flatMapLatest { ws ->
        if (ws == null) flowOf(UiState.Success(emptyList()))
        else repository.observeSyncTargets(ws.id, currentUserId).asUiState("Failed to load sync targets")
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
    activeWorkspace
      .flatMapLatest { ws ->
        if (ws == null) flowOf(UiState.Success(emptyList()))
        else repository.observeAuditLogs(ws.id, currentUserId).asUiState("Failed to load audit logs")
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val incomingInvites: StateFlow<List<WorkspaceInvite>> =
    repository.observeIncomingInvites(currentUserEmail, isEmailVerified)
      .catch { error ->
        val fsError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        emit(emptyList())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList(),
      )

  init {
    viewModelScope.launch {
      repository.ensureUserProfile()
    }
    viewModelScope.launch {
      workspacesState.collect { state ->
        if (state is UiState.Success && state.data.isEmpty() && !autoProvisionedStarter) {
          autoProvisionedStarter = true
          createWorkspaceInternal(
            name = "Personal Vault",
            description = "Default encrypted environment workspace",
            passphrase = null,
          )
        } else if (state is UiState.Success && state.data.isNotEmpty() && _selectedWorkspaceId.value == null) {
          _selectedWorkspaceId.value = state.data.first().id
        }
      }
    }
  }

  private fun <T> Flow<T>.asUiState(fallbackMsg: String): Flow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val fsError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val rootError = fsError ?: error
        emit(UiState.Error(rootError.message ?: fallbackMsg))
      }

  fun clearStatusBanner() {
    _statusBanner.value = null
  }

  fun selectWorkspace(workspaceId: String) {
    _selectedWorkspaceId.value = workspaceId
    _revealedValues.value = emptyMap()
  }

  fun selectEnvironment(env: EnvEnvironment) {
    _selectedEnvironment.value = env
  }

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun selectCategory(category: SecretCategory?) {
    _selectedCategory.value = category
  }

  fun createWorkspace(name: String, description: String?, passphrase: String?) {
    viewModelScope.launch {
      createWorkspaceInternal(name, description, passphrase)
    }
  }

  private suspend fun createWorkspaceInternal(name: String, description: String?, passphrase: String?) {
    _isMutating.value = true
    try {
      val keyBytes = cryptoEngine.generateWorkspaceKeyBytes()
      val fingerprint = cryptoEngine.computeKeyFingerprint(keyBytes)
      val wrappedBundle = passphrase?.trim()?.takeIf { it.length >= 6 }?.let {
        cryptoEngine.wrapWorkspaceKeyWithPassphrase(keyBytes, it)
      }
      val result = repository.createWorkspace(name, description, fingerprint, wrappedBundle)
      result.onSuccess { newId ->
        cryptoEngine.saveWorkspaceKeyLocally(newId, keyBytes)
        _keyVersionTick.update { it + 1 }
        _selectedWorkspaceId.value = newId
        _statusBanner.value = "Workspace created with AES-256 key ($fingerprint)"
      }.onFailure { err ->
        _statusBanner.value = err.localizedMessage ?: "Failed to create workspace"
      }
    } finally {
      _isMutating.value = false
    }
  }

  fun unlockWithPassphrase(workspace: Workspace, passphrase: String) {
    val bundle = workspace.wrappedKeyBundle
    if (bundle.isNullOrBlank()) {
      _statusBanner.value = "No team passphrase bundle configured for this workspace. Use the 256-bit recovery key instead."
      return
    }
    cryptoEngine.unwrapWorkspaceKeyWithPassphrase(bundle, passphrase.trim())
      .onSuccess { keyBytes ->
        cryptoEngine.saveWorkspaceKeyLocally(workspace.id, keyBytes)
        _keyVersionTick.update { it + 1 }
        _statusBanner.value = "Workspace unlocked (${workspace.keyFingerprint})"
      }
      .onFailure {
        _statusBanner.value = "Incorrect passphrase for this workspace"
      }
  }

  fun unlockWithRecoveryKey(workspace: Workspace, base64Key: String) {
    val keyBytes = cryptoEngine.decodeRecoveryKey(base64Key)
    if (keyBytes == null) {
      _statusBanner.value = "Invalid 256-bit recovery key format"
      return
    }
    val fp = cryptoEngine.computeKeyFingerprint(keyBytes)
    if (fp != workspace.keyFingerprint) {
      _statusBanner.value = "Key fingerprint ($fp) does not match workspace (${workspace.keyFingerprint})"
      return
    }
    cryptoEngine.saveWorkspaceKeyLocally(workspace.id, keyBytes)
    _keyVersionTick.update { it + 1 }
    _statusBanner.value = "Workspace key restored to Android Keystore"
  }

  fun getRecoveryKeyBase64(workspaceId: String): String? {
    val key = cryptoEngine.loadWorkspaceKeyLocally(workspaceId) ?: return null
    return cryptoEngine.encodeRecoveryKey(key)
  }

  fun saveTeamPassphrase(workspace: Workspace, passphrase: String) {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (keyBytes == null) {
      _statusBanner.value = "Unlock this workspace first before setting a team passphrase"
      return
    }
    if (passphrase.trim().length < 6) {
      _statusBanner.value = "Passphrase must be at least 6 characters"
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      try {
        val bundle = cryptoEngine.wrapWorkspaceKeyWithPassphrase(keyBytes, passphrase.trim())
        repository.updateWorkspaceKeyBundle(workspace.id, workspace.keyFingerprint, bundle)
          .onSuccess {
            _statusBanner.value = "Team sync passphrase updated (PBKDF2 + AES-256-GCM)"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to update passphrase"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun rotateWorkspaceKey(workspace: Workspace, currentSecrets: List<SecretItem>, passphrase: String?) {
    val oldKey = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (oldKey == null) {
      _statusBanner.value = "Unlock workspace before rotating its encryption key"
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      try {
        val newKey = cryptoEngine.generateWorkspaceKeyBytes()
        val reEncrypted = mutableListOf<Pair<SecretItem, String>>()
        for (secret in currentSecrets) {
          val plain = cryptoEngine.decryptSecret(secret.encryptedValue, oldKey).getOrElse {
            _statusBanner.value = "Aborted rotation: failed to decrypt ${secret.keyName}"
            return@launch
          }
          val newCipher = cryptoEngine.encryptSecret(plain, newKey)
          reEncrypted.add(secret to newCipher)
        }
        val newFp = cryptoEngine.computeKeyFingerprint(newKey)
        val wrappedBundle = passphrase?.trim()?.takeIf { it.length >= 6 }?.let {
          cryptoEngine.wrapWorkspaceKeyWithPassphrase(newKey, it)
        }
        repository.reEncryptAllSecrets(workspace, reEncrypted, newFp, wrappedBundle)
          .onSuccess {
            cryptoEngine.saveWorkspaceKeyLocally(workspace.id, newKey)
            _keyVersionTick.update { it + 1 }
            _revealedValues.value = emptyMap()
            _statusBanner.value = "Rotated AES-256 key ($newFp) across ${reEncrypted.size} secrets"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Key rotation failed"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun addSecret(
    workspace: Workspace,
    keyName: String,
    plaintextValue: String,
    environment: EnvEnvironment,
    category: SecretCategory,
    note: String?,
  ) {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (keyBytes == null) {
      _statusBanner.value = "Unlock workspace key first to encrypt secrets"
      return
    }
    if (keyName.isBlank() || plaintextValue.isEmpty()) {
      _statusBanner.value = "Both variable key and value are required"
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      try {
        val encrypted = cryptoEngine.encryptSecret(plaintextValue, keyBytes)
        repository.createSecret(workspace, keyName, encrypted, environment, category, note)
          .onSuccess {
            _statusBanner.value = "Encrypted & saved ${keyName.trim().uppercase()}"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to save secret"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun updateSecret(
    workspace: Workspace,
    secret: SecretItem,
    keyName: String,
    plaintextValue: String,
    environment: EnvEnvironment,
    category: SecretCategory,
    note: String?,
  ) {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (keyBytes == null) {
      _statusBanner.value = "Unlock workspace key first to update secrets"
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      try {
        val encrypted = cryptoEngine.encryptSecret(plaintextValue, keyBytes)
        repository.updateSecret(workspace, secret, keyName, encrypted, environment, category, note)
          .onSuccess {
            _revealedValues.update { it - secret.id }
            _statusBanner.value = "Updated ${keyName.trim().uppercase()} (v${secret.version + 1})"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to update secret"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun deleteSecret(workspace: Workspace, secret: SecretItem) {
    viewModelScope.launch {
      _isMutating.value = true
      try {
        repository.deleteSecret(workspace, secret)
          .onSuccess {
            _revealedValues.update { it - secret.id }
            _statusBanner.value = "Deleted ${secret.keyName}"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to delete secret"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun toggleRevealSecret(workspace: Workspace, secret: SecretItem) {
    val currentMap = _revealedValues.value
    if (currentMap.containsKey(secret.id)) {
      _revealedValues.value = currentMap - secret.id
      return
    }
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (keyBytes == null) {
      _statusBanner.value = "Unlock workspace key to decrypt secret"
      return
    }
    cryptoEngine.decryptSecret(secret.encryptedValue, keyBytes)
      .onSuccess { plain ->
        _revealedValues.value = currentMap + (secret.id to plain)
        viewModelScope.launch {
          repository.recordAuditEvent(
            workspace = workspace,
            action = "SECRET_REVEALED",
            targetLabel = "${secret.keyName} (${secret.envEnum.label})",
            detail = "Decrypted in memory for inspection",
          )
        }
      }
      .onFailure {
        _statusBanner.value = "Decryption failed — verify workspace key"
      }
  }

  fun decryptSecretPlaintext(workspace: Workspace, secret: SecretItem): String? {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id) ?: return null
    return cryptoEngine.decryptSecret(secret.encryptedValue, keyBytes).getOrNull()
  }

  fun importDotEnv(workspace: Workspace, environment: EnvEnvironment, rawDotEnv: String) {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id)
    if (keyBytes == null) {
      _statusBanner.value = "Unlock workspace key before importing .env"
      return
    }
    val entries = Aes256CryptoEngine.parseDotEnv(rawDotEnv)
    if (entries.isEmpty()) {
      _statusBanner.value = "No valid KEY=VALUE pairs found in .env text"
      return
    }
    viewModelScope.launch {
      _isMutating.value = true
      try {
        var imported = 0
        for ((k, v) in entries) {
          val category = inferCategory(k)
          val encrypted = cryptoEngine.encryptSecret(v, keyBytes)
          val res = repository.createSecret(workspace, k, encrypted, environment, category, "Imported from .env")
          if (res.isSuccess) imported++
        }
        repository.recordAuditEvent(
          workspace = workspace,
          action = "ENV_IMPORTED",
          targetLabel = "${environment.label} ($imported vars)",
          detail = "Bulk-encrypted $imported variables from .env",
        )
        _statusBanner.value = "Encrypted & imported $imported variables into ${environment.label}"
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun buildDotEnvExport(
    workspace: Workspace,
    environment: EnvEnvironment,
    secrets: List<SecretItem>,
    recordAudit: Boolean = false,
  ): String? {
    val keyBytes = cryptoEngine.loadWorkspaceKeyLocally(workspace.id) ?: return null
    val envSecrets = secrets.filter { it.envEnum == environment }
    val pairs = envSecrets.mapNotNull { item ->
      cryptoEngine.decryptSecret(item.encryptedValue, keyBytes).getOrNull()?.let { plain ->
        item.keyName to plain
      }
    }
    if (recordAudit) {
      viewModelScope.launch {
        repository.recordAuditEvent(
          workspace = workspace,
          action = "ENV_EXPORTED",
          targetLabel = "${workspace.slug} (${environment.label})",
          detail = "Exported ${pairs.size} decrypted variables as .env",
        )
      }
    }
    return Aes256CryptoEngine.formatDotEnv(
      entries = pairs,
      headerComment = "EnvVault (${workspace.name} • ${environment.label}) • AES-256 Sync",
    )
  }

  fun inviteMember(workspace: Workspace, email: String, role: MemberRole) {
    viewModelScope.launch {
      _isMutating.value = true
      try {
        repository.inviteMember(workspace, email, role)
          .onSuccess {
            _statusBanner.value = "Invitation sent to ${email.trim().lowercase()}"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to send invite"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun acceptInvite(invite: WorkspaceInvite) {
    viewModelScope.launch {
      _isMutating.value = true
      try {
        repository.acceptInvite(invite)
          .onSuccess {
            _selectedWorkspaceId.value = invite.workspaceId
            _statusBanner.value = "Joined ${invite.workspaceName}. Enter team passphrase or recovery key to unlock secrets."
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to accept invite"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun addSyncTarget(
    workspace: Workspace,
    provider: SyncProvider,
    targetName: String,
    environment: EnvEnvironment,
    secretCountInEnv: Int,
  ) {
    viewModelScope.launch {
      _isMutating.value = true
      try {
        repository.createSyncTarget(workspace, provider, targetName, environment, secretCountInEnv)
          .onSuccess {
            _statusBanner.value = "Connected ${provider.label} target ($targetName)"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Failed to add sync target"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun syncTargetNow(workspace: Workspace, target: SyncTarget, secretCountInEnv: Int) {
    viewModelScope.launch {
      _isMutating.value = true
      try {
        repository.triggerSyncTarget(workspace, target, secretCountInEnv)
          .onSuccess {
            _statusBanner.value = "Synced $secretCountInEnv secrets to ${target.targetName}"
          }
          .onFailure { err ->
            _statusBanner.value = err.localizedMessage ?: "Sync failed"
          }
      } finally {
        _isMutating.value = false
      }
    }
  }

  fun deleteSyncTarget(workspace: Workspace, target: SyncTarget) {
    viewModelScope.launch {
      repository.deleteSyncTarget(workspace, target)
        .onSuccess { _statusBanner.value = "Disconnected ${target.targetName}" }
    }
  }

  private fun inferCategory(keyName: String): SecretCategory {
    return when {
      keyName.contains("DB") || keyName.contains("DATABASE") || keyName.contains("POSTGRES") || keyName.contains("MONGO") || keyName.contains("REDIS") -> SecretCategory.DATABASE
      keyName.contains("AUTH") || keyName.contains("JWT") || keyName.contains("OAUTH") || keyName.contains("CLIENT_SECRET") -> SecretCategory.AUTH
      keyName.contains("AWS") || keyName.contains("GCP") || keyName.contains("AZURE") || keyName.contains("S3") -> SecretCategory.CLOUD
      keyName.contains("WEBHOOK") -> SecretCategory.WEBHOOK
      keyName.contains("KEY") || keyName.contains("TOKEN") || keyName.contains("API") -> SecretCategory.API_KEY
      else -> SecretCategory.OTHER
    }
  }
}
