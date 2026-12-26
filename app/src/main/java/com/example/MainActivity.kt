package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.CompetitionRepository
import com.example.ui.AppScreen
import com.example.ui.DataUiState
import com.example.ui.ScorebookViewModel
import com.example.ui.components.ScorebookConfirmDialog
import com.example.ui.components.TextExportImportDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.ScoringScreen
import com.example.ui.theme.RecurveScorebookTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecurveScorebookTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedScorebook(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedScorebook(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ScorebookViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ScorebookViewModel(
                    repository = CompetitionRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dataState by viewModel.competitionsState.collectAsStateWithLifecycle()
    val competitions = (dataState as? DataUiState.Success)?.competitions.orEmpty()
    val activeCompetition = viewModel.activeCompetition(competitions)
    val history = viewModel.historyCompetitions(competitions)
    val viewingCompetition = viewModel.viewingCompetition(competitions)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.bannerMessage) {
        uiState.bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(snackbarData = data)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Crossfade(
                targetState = uiState.screen,
                label = "screen_transition"
            ) { screen ->
                when (screen) {
                    AppScreen.HOME -> HomeScreen(
                        userEmail = userEmail,
                        activeCompetition = activeCompetition,
                        history = history,
                        dataState = dataState,
                        setup = uiState.setup,
                        setupError = uiState.setupError,
                        onResume = viewModel::resumeActiveCompetition,
                        onNameChange = viewModel::updateSetupName,
                        onDateChange = viewModel::updateSetupDate,
                        onDistanceChange = viewModel::updateSetupDistance,
                        onEndsChange = viewModel::updateSetupEnds,
                        onArrowsPerEndChange = viewModel::updateSetupArrowsPerEnd,
                        onArcherNameChange = viewModel::updateArcherName,
                        onToggleArcherCat = viewModel::toggleArcherCategory,
                        onAddArcher = viewModel::addArcher,
                        onRemoveArcher = viewModel::removeArcher,
                        onStartScoring = viewModel::requestStartCompetition,
                        onOpenHistory = viewModel::openHistoryCompetition,
                        onDeleteHistory = viewModel::requestDeleteHistory,
                        onExportAll = viewModel::openExportAllPanel,
                        onImportOpen = viewModel::openImportPanel,
                        onSignOut = {
                            signOutUser(credentialManager, scope)
                        }
                    )

                    AppScreen.SCORE -> {
                        if (activeCompetition != null) {
                            ScoringScreen(
                                competition = activeCompetition,
                                selectedArrowIndex = uiState.selectedArrowIndex,
                                onHome = viewModel::goHome,
                                onSelectArcher = viewModel::selectArcher,
                                onSelectArrowSlot = viewModel::selectArrowSlot,
                                onPressScore = viewModel::pressScore,
                                onUndo = viewModel::undoLastArrow,
                                onPrevEnd = viewModel::previousEnd,
                                onNextEnd = viewModel::nextEnd,
                                onJumpToCell = viewModel::jumpToCell,
                                onFinishNow = viewModel::finishActiveCompetition,
                                onFinishAsk = viewModel::requestFinishCompetition
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    AppScreen.RESULTS -> {
                        if (viewingCompetition != null) {
                            ResultsScreen(
                                competition = viewingCompetition,
                                onHome = viewModel::goHome,
                                onCsvClick = { viewModel.openCsvPanel(viewingCompetition) },
                                onJsonClick = { viewModel.openExportOnePanel(viewingCompetition) }
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.confirmDialog?.let { dialog ->
        ScorebookConfirmDialog(
            state = dialog,
            onDismiss = viewModel::dismissConfirmDialog
        )
    }

    uiState.textPanel?.let { panel ->
        TextExportImportDialog(
            panel = panel,
            onTextChange = viewModel::updatePanelText,
            onImport = viewModel::performImport,
            onPanelMessage = viewModel::setPanelMessage,
            onDismiss = viewModel::closeTextPanel
        )
    }
}
