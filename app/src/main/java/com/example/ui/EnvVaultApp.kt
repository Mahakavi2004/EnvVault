package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.crypto.Aes256CryptoEngine
import com.example.data.EnvVaultRepository
import com.example.data.SecretItem
import com.example.data.ThemeMode
import com.example.data.ThemePreferencesRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOut
import com.example.ui.dialogs.AddSyncTargetDialog
import com.example.ui.dialogs.CreateWorkspaceDialog
import com.example.ui.dialogs.ImportDotEnvDialog
import com.example.ui.dialogs.InviteMemberDialog
import com.example.ui.dialogs.SecretEditorDialog
import com.example.ui.security.SecurityAuditScreen
import com.example.ui.sync.SyncCliScreen
import com.example.ui.team.TeamScreen
import com.example.ui.theme.EnvVaultTheme
import com.example.ui.vault.VaultScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class EnvVaultTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  VAULT("Vault", Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
  SYNC("Sync & CLI", Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_sync"),
  TEAM("Team", Icons.Filled.Group, Icons.Outlined.Group, "nav_team"),
  SECURITY("Security", Icons.Filled.Security, Icons.Outlined.Security, "nav_security"),
}

@Composable
fun EnvVaultApp() {
  val context = LocalContext.current
  val themeRepo = remember(context) { ThemePreferencesRepository(context) }
  val themeMode by themeRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
  val scope = rememberCoroutineScope()

  val isDark = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }

  EnvVaultTheme(darkTheme = isDark) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(Unit) {
      val listener = FirebaseAuth.AuthStateListener { auth ->
        currentUser = auth.currentUser
      }
      Firebase.auth.addAuthStateListener(listener)
      onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
      if (Firebase.auth.currentUser == null) {
        attemptAutoSignIn(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = { currentUser = Firebase.auth.currentUser },
          onUnauthenticated = {},
          scope = scope,
        )
      }
    }

    val user = currentUser
    if (user == null) {
      AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
      val uid = user.uid
      val email = user.email ?: "developer@envvault.local"
      val displayName = user.displayName ?: email.substringBefore("@")
      val isEmailVerified = user.isEmailVerified

      key(uid) {
        val viewModel: EnvVaultViewModel = viewModel(
          key = uid,
          factory = viewModelFactory {
            initializer {
              val app = checkNotNull(this[APPLICATION_KEY])
              val databaseId = app.getString(R.string.firestore_database_id)
              val db = FirebaseFirestore.getInstance(databaseId)
              EnvVaultViewModel(
                repository = EnvVaultRepository(db),
                cryptoEngine = Aes256CryptoEngine(app),
                currentUserId = uid,
                currentUserEmail = email,
                isEmailVerified = isEmailVerified,
              )
            }
          },
        )

        EnvVaultMainShell(
          viewModel = viewModel,
          userEmail = email,
          userName = displayName,
          themeMode = themeMode,
          onSetThemeMode = { mode -> scope.launch { themeRepo.setThemeMode(mode) } },
          onSignOut = {
            signOut(credentialManager = credentialManager, scope = scope)
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnvVaultMainShell(
  viewModel: EnvVaultViewModel,
  userEmail: String,
  userName: String,
  themeMode: ThemeMode,
  onSetThemeMode: (ThemeMode) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var currentTab by remember { mutableStateOf(EnvVaultTab.VAULT) }

  if (currentTab != EnvVaultTab.VAULT) {
    BackHandler { currentTab = EnvVaultTab.VAULT }
  }

  val workspacesState by viewModel.workspacesState.collectAsStateWithLifecycle()
  val activeWorkspace by viewModel.activeWorkspace.collectAsStateWithLifecycle()
  val isUnlocked by viewModel.activeWorkspaceUnlocked.collectAsStateWithLifecycle()
  val secretsState by viewModel.secretsState.collectAsStateWithLifecycle()
  val membersState by viewModel.membersState.collectAsStateWithLifecycle()
  val syncTargetsState by viewModel.syncTargetsState.collectAsStateWithLifecycle()
  val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
  val incomingInvites by viewModel.incomingInvites.collectAsStateWithLifecycle()
  val selectedEnv by viewModel.selectedEnvironment.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
  val revealedValues by viewModel.revealedValues.collectAsStateWithLifecycle()
  val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

  LaunchedEffect(statusBanner) {
    val msg = statusBanner
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusBanner()
    }
  }

  var showSecretDialog by remember { mutableStateOf(false) }
  var editingSecret by remember { mutableStateOf<SecretItem?>(null) }
  var editingInitialPlaintext by remember { mutableStateOf("") }
  var showImportDialog by remember { mutableStateOf(false) }
  var showNewWorkspaceDialog by remember { mutableStateOf(false) }
  var showAddSyncDialog by remember { mutableStateOf(false) }
  var showInviteDialog by remember { mutableStateOf(false) }

  val ws = activeWorkspace
  if (showSecretDialog && ws != null) {
    SecretEditorDialog(
      existingSecret = editingSecret,
      initialPlaintext = editingInitialPlaintext,
      defaultEnvironment = selectedEnv,
      onDismiss = {
        showSecretDialog = false
        editingSecret = null
        editingInitialPlaintext = ""
      },
      onSave = { key, value, env, cat, note ->
        val existing = editingSecret
        if (existing == null) {
          viewModel.addSecret(ws, key, value, env, cat, note)
        } else {
          viewModel.updateSecret(ws, existing, key, value, env, cat, note)
        }
        showSecretDialog = false
        editingSecret = null
        editingInitialPlaintext = ""
      },
    )
  }

  if (showImportDialog && ws != null) {
    ImportDotEnvDialog(
      environment = selectedEnv,
      onDismiss = { showImportDialog = false },
      onImport = { env, raw ->
        viewModel.importDotEnv(ws, env, raw)
        showImportDialog = false
      },
    )
  }

  if (showNewWorkspaceDialog) {
    CreateWorkspaceDialog(
      onDismiss = { showNewWorkspaceDialog = false },
      onCreate = { name, desc, passphrase ->
        viewModel.createWorkspace(name, desc, passphrase)
        showNewWorkspaceDialog = false
      },
    )
  }

  if (showAddSyncDialog && ws != null) {
    AddSyncTargetDialog(
      defaultEnvironment = selectedEnv,
      onDismiss = { showAddSyncDialog = false },
      onAdd = { provider, targetName, env ->
        val allSecrets = (secretsState as? UiState.Success)?.data.orEmpty()
        val count = allSecrets.count { it.envEnum == env }
        viewModel.addSyncTarget(ws, provider, targetName, env, count)
        showAddSyncDialog = false
      },
    )
  }

  if (showInviteDialog && ws != null) {
    InviteMemberDialog(
      onDismiss = { showInviteDialog = false },
      onInvite = { email, role ->
        viewModel.inviteMember(ws, email, role)
        showInviteDialog = false
      },
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 640.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = "EnvVault",
              style = MaterialTheme.typography.titleLarge,
            )
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
        )
      },
      floatingActionButton = {
        if (currentTab == EnvVaultTab.VAULT && ws != null && isUnlocked) {
          FloatingActionButton(
            onClick = {
              editingSecret = null
              editingInitialPlaintext = ""
              showSecretDialog = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.testTag("add_secret_fab"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Secret")
          }
        }
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar {
            EnvVaultTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail {
            EnvVaultTab.entries.forEach { tab ->
              val selected = currentTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.testTag),
              )
            }
          }
        }

        when (currentTab) {
          EnvVaultTab.VAULT -> {
            VaultScreen(
              workspacesState = workspacesState,
              activeWorkspace = ws,
              isUnlocked = isUnlocked,
              secretsState = secretsState,
              selectedEnvironment = selectedEnv,
              searchQuery = searchQuery,
              selectedCategory = selectedCategory,
              revealedValues = revealedValues,
              incomingInvites = incomingInvites,
              onSelectWorkspace = { viewModel.selectWorkspace(it) },
              onSelectEnvironment = { viewModel.selectEnvironment(it) },
              onSearchChange = { viewModel.updateSearchQuery(it) },
              onSelectCategory = { viewModel.selectCategory(it) },
              onOpenNewWorkspace = { showNewWorkspaceDialog = true },
              onOpenAddSecret = {
                editingSecret = null
                editingInitialPlaintext = ""
                showSecretDialog = true
              },
              onOpenEditSecret = { secret ->
                if (ws != null) {
                  val plain = viewModel.decryptSecretPlaintext(ws, secret) ?: ""
                  editingSecret = secret
                  editingInitialPlaintext = plain
                  showSecretDialog = true
                }
              },
              onDeleteSecret = { secret ->
                if (ws != null) viewModel.deleteSecret(ws, secret)
              },
              onToggleReveal = { secret ->
                if (ws != null) viewModel.toggleRevealSecret(ws, secret)
              },
              onCopySecret = { secret ->
                if (ws != null) {
                  val plain = viewModel.decryptSecretPlaintext(ws, secret)
                  if (plain != null) {
                    clipboard.setText(AnnotatedString(plain))
                    scope.launch { snackbarHostState.showSnackbar("Copied ${secret.keyName}") }
                  }
                }
              },
              onOpenImportEnv = { showImportDialog = true },
              onExportEnv = {
                if (ws != null) {
                  val secrets = (secretsState as? UiState.Success)?.data.orEmpty()
                  val exported = viewModel.buildDotEnvExport(ws, selectedEnv, secrets, recordAudit = true)
                  if (exported != null) {
                    clipboard.setText(AnnotatedString(exported))
                    scope.launch { snackbarHostState.showSnackbar("Copied ${selectedEnv.label} .env to clipboard") }
                  }
                }
              },
              onUnlockPassphrase = { pass ->
                if (ws != null) viewModel.unlockWithPassphrase(ws, pass)
              },
              onUnlockRecoveryKey = { key ->
                if (ws != null) viewModel.unlockWithRecoveryKey(ws, key)
              },
              onAcceptInvite = { invite -> viewModel.acceptInvite(invite) },
            )
          }

          EnvVaultTab.SYNC -> {
            SyncCliScreen(
              workspace = ws,
              environment = selectedEnv,
              secretsState = secretsState,
              syncTargetsState = syncTargetsState,
              isUnlocked = isUnlocked,
              onSelectEnvironment = { viewModel.selectEnvironment(it) },
              onOpenAddSyncTarget = { showAddSyncDialog = true },
              onSyncTargetNow = { target, count ->
                if (ws != null) viewModel.syncTargetNow(ws, target, count)
              },
              onDeleteSyncTarget = { target ->
                if (ws != null) viewModel.deleteSyncTarget(ws, target)
              },
              onCopyDotEnv = {
                if (ws != null) {
                  val secrets = (secretsState as? UiState.Success)?.data.orEmpty()
                  val exported = viewModel.buildDotEnvExport(ws, selectedEnv, secrets, recordAudit = true)
                  if (exported != null) {
                    clipboard.setText(AnnotatedString(exported))
                    scope.launch { snackbarHostState.showSnackbar("Copied ${selectedEnv.label} .env") }
                  }
                }
              },
              onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
          }

          EnvVaultTab.TEAM -> {
            TeamScreen(
              workspacesState = workspacesState,
              activeWorkspace = ws,
              membersState = membersState,
              incomingInvites = incomingInvites,
              onSelectWorkspace = { viewModel.selectWorkspace(it) },
              onOpenNewWorkspace = { showNewWorkspaceDialog = true },
              onOpenInviteMember = { showInviteDialog = true },
              onAcceptInvite = { invite -> viewModel.acceptInvite(invite) },
            )
          }

          EnvVaultTab.SECURITY -> {
            SecurityAuditScreen(
              userEmail = userEmail,
              userName = userName,
              workspace = ws,
              isUnlocked = isUnlocked,
              auditLogsState = auditLogsState,
              themeMode = themeMode,
              onSetThemeMode = onSetThemeMode,
              onCopyRecoveryKey = { ws?.let { viewModel.getRecoveryKeyBase64(it.id) } },
              onSaveTeamPassphrase = { pass ->
                if (ws != null) viewModel.saveTeamPassphrase(ws, pass)
              },
              onRotateWorkspaceKey = { pass ->
                if (ws != null) {
                  val secrets = (secretsState as? UiState.Success)?.data.orEmpty()
                  viewModel.rotateWorkspaceKey(ws, secrets, pass)
                }
              },
              onSignOut = onSignOut,
              onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
          }
        }
      }
    }
  }
}
