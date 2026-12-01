package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.AuthManager
import com.example.data.firebase.PreferencesManager
import com.example.data.firebase.TotoRepository
import com.example.data.location.LocationTracker
import com.example.data.model.ThemeMode
import com.example.data.model.UserRole
import com.example.localization.AppLanguage
import com.example.localization.stringsFor
import com.example.ui.components.TotoTopHeader
import com.example.ui.screens.AdminPanel
import com.example.ui.screens.AuthLandingScreen
import com.example.ui.screens.DriverPanel
import com.example.ui.screens.PassengerPanel
import com.example.ui.theme.TotoFinderTheme
import com.example.ui.viewmodel.TotoViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TotoFinderAppRoot()
        }
    }
}

@Composable
fun TotoFinderAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesManager(context.applicationContext) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val language by prefs.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.BENGALI)
    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val strings = remember(language) { stringsFor(language) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            AuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    TotoFinderTheme(themeMode = themeMode) {
        val user = currentUser
        if (user == null) {
            AuthLandingScreen(
                strings = strings,
                language = language,
                themeMode = themeMode,
                onLanguageChange = { lang -> scope.launch { prefs.setLanguage(lang) } },
                onToggleTheme = {
                    val next = if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                    scope.launch { prefs.setThemeMode(next) }
                },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            key(user.uid) {
                AuthenticatedTotoShell(
                    user = user,
                    language = language,
                    themeMode = themeMode,
                    onLanguageChange = { lang -> scope.launch { prefs.setLanguage(lang) } },
                    onToggleTheme = {
                        val next = if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                        scope.launch { prefs.setThemeMode(next) }
                    },
                    onSignedOut = { currentUser = null }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedTotoShell(
    user: FirebaseUser,
    language: AppLanguage,
    themeMode: ThemeMode,
    onLanguageChange: (AppLanguage) -> Unit,
    onToggleTheme: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val strings = remember(language) { stringsFor(language) }

    val viewModel: TotoViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TotoViewModel(
                    repository = TotoRepository(db),
                    locationTracker = LocationTracker(app),
                    currentUser = user
                )
            }
        }
    )

    val selectedPanel by viewModel.selectedPanel.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = notifications.count { !it.read }

    var showNotificationsDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.locationTracker.refreshPermissionState()
        if (granted) {
            viewModel.locationTracker.requestSingleFix()
            viewModel.showMessage(strings.gpsActive)
        } else {
            viewModel.showMessage(strings.gpsPermissionNeeded)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = selectedPanel != UserRole.PASSENGER) {
        viewModel.switchPanel(UserRole.PASSENGER)
    }

    val handleSignOut: () -> Unit = {
        AuthManager.signOut(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { viewModel.goOfflineBeforeSignOut() },
            onSignOutComplete = onSignedOut
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TotoTopHeader(
                    title = strings.appName,
                    subtitle = when (selectedPanel) {
                        UserRole.PASSENGER -> strings.passengerMode
                        UserRole.DRIVER -> strings.driverMode
                        UserRole.ADMIN -> strings.adminPanel
                    },
                    language = language,
                    themeMode = themeMode,
                    unreadNotifications = unreadCount,
                    onLanguageChange = onLanguageChange,
                    onToggleTheme = onToggleTheme,
                    onNotificationsClick = { showNotificationsDialog = true }
                )
                // Clean Role Switcher Strip (Admin chip visible ONLY to verified admins)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedPanel == UserRole.PASSENGER,
                            onClick = { viewModel.switchPanel(UserRole.PASSENGER) },
                            label = { Text(strings.passengerMode) },
                            modifier = Modifier.testTag("role_switch_passenger")
                        )
                        FilterChip(
                            selected = selectedPanel == UserRole.DRIVER,
                            onClick = { viewModel.switchPanel(UserRole.DRIVER) },
                            label = { Text(strings.driverMode) },
                            modifier = Modifier.testTag("role_switch_driver")
                        )
                        if (isAdmin) {
                            FilterChip(
                                selected = selectedPanel == UserRole.ADMIN,
                                onClick = { viewModel.switchPanel(UserRole.ADMIN) },
                                label = { Text(strings.adminPanel) },
                                modifier = Modifier.testTag("role_switch_admin")
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedPanel) {
                UserRole.PASSENGER -> PassengerPanel(
                    viewModel = viewModel,
                    strings = strings,
                    language = language,
                    isAdmin = isAdmin,
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onSignOut = handleSignOut
                )
                UserRole.DRIVER -> DriverPanel(
                    viewModel = viewModel,
                    strings = strings,
                    isAdmin = isAdmin,
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onSignOut = handleSignOut
                )
                UserRole.ADMIN -> AdminPanel(
                    viewModel = viewModel,
                    strings = strings,
                    onSignOut = handleSignOut
                )
            }
        }
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(strings.notifications) },
            text = {
                if (notifications.isEmpty()) {
                    Text(strings.noNotifications, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notifications, key = { it.id }) { notif ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (notif.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(notif.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(notif.body, style = MaterialTheme.typography.bodySmall)
                                    if (!notif.read) {
                                        TextButton(onClick = { viewModel.markNotificationRead(notif.id) }) {
                                            Text("Mark read")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
            }
        )
    }
}
