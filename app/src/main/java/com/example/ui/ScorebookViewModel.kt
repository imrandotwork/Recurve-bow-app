package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Archer
import com.example.data.ArrowPoint
import com.example.data.Competition
import com.example.data.CompetitionRepository
import com.example.data.arrowRank
import com.example.data.dropLastPointMatching
import com.example.data.exportCompetitionsJson
import com.example.data.formatCompetitionCsv
import com.example.data.generateCompetitionId
import com.example.data.parseCompetitionsBackup
import com.example.data.todayIsoDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    HOME,
    SCORE,
    RESULTS
}

sealed interface DataUiState {
    data object Loading : DataUiState
    data class Success(val competitions: List<Competition>) : DataUiState
    data class Error(val message: String) : DataUiState
}

data class SetupDraft(
    val name: String = "",
    val date: String = todayIsoDate(),
    val dist: Int = 70,
    val endsText: String = "6",
    val apE: Int = 6,
    val archers: List<Archer> = listOf(Archer(name = "", cat = "M"))
)

data class ConfirmDialogState(
    val message: String,
    val confirmLabel: String = "Confirm",
    val onConfirm: () -> Unit
)

data class TextPanelState(
    val title: String,
    val text: String,
    val isImport: Boolean,
    val message: String? = null,
    val isError: Boolean = false
)

data class ScorebookUiState(
    val screen: AppScreen = AppScreen.HOME,
    val setup: SetupDraft = SetupDraft(),
    val setupError: String? = null,
    val localActiveOverride: Competition? = null,
    val viewingCompetitionId: String? = null,
    val viewingSnapshot: Competition? = null,
    val selectedArrowIndex: Int? = null,
    val confirmDialog: ConfirmDialogState? = null,
    val textPanel: TextPanelState? = null,
    val bannerMessage: String? = null,
    val isBusy: Boolean = false
)

class ScorebookViewModel(
    private val repository: CompetitionRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScorebookUiState())
    val uiState: StateFlow<ScorebookUiState> = _uiState.asStateFlow()

    val competitionsState: StateFlow<DataUiState> = repository.observeCompetitions(currentUserId)
        .map<List<Competition>, DataUiState> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing competitions", rootError)
            emit(DataUiState.Error(rootError.message ?: "Unable to sync competitions."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DataUiState.Loading
        )

    private var autoAdvanceJob: Job? = null
    private var syncJob: Job? = null

    fun currentCompetitions(): List<Competition> =
        (competitionsState.value as? DataUiState.Success)?.competitions.orEmpty()

    fun activeCompetition(list: List<Competition>): Competition? {
        val override = _uiState.value.localActiveOverride
        if (override != null) return override
        return list.firstOrNull { !it.finished() }
    }

    fun historyCompetitions(list: List<Competition>): List<Competition> =
        list.filter { it.finished() }

    fun viewingCompetition(list: List<Competition>): Competition? {
        val id = _uiState.value.viewingCompetitionId
        return list.firstOrNull { it.id == id } ?: _uiState.value.viewingSnapshot
    }

    // ---------- Setup Form ----------

    fun updateSetupName(name: String) {
        _uiState.update { it.copy(setup = it.setup.copy(name = name.take(100)), setupError = null) }
    }

    fun updateSetupDate(date: String) {
        _uiState.update { it.copy(setup = it.setup.copy(date = date.take(20)), setupError = null) }
    }

    fun updateSetupDistance(dist: Int) {
        _uiState.update { it.copy(setup = it.setup.copy(dist = dist)) }
    }

    fun updateSetupEnds(endsText: String) {
        val digitsOnly = endsText.filter { it.isDigit() }.take(2)
        _uiState.update { it.copy(setup = it.setup.copy(endsText = digitsOnly), setupError = null) }
    }

    fun updateSetupArrowsPerEnd(apE: Int) {
        _uiState.update { it.copy(setup = it.setup.copy(apE = if (apE == 3) 3 else 6)) }
    }

    fun updateArcherName(index: Int, name: String) {
        _uiState.update { state ->
            val updated = state.setup.archers.toMutableList()
            if (index in updated.indices) {
                updated[index] = updated[index].copy(name = name.take(30))
            }
            state.copy(setup = state.setup.copy(archers = updated), setupError = null)
        }
    }

    fun toggleArcherCategory(index: Int) {
        _uiState.update { state ->
            val updated = state.setup.archers.toMutableList()
            if (index in updated.indices) {
                val nextCat = if (updated[index].cat == "M") "F" else "M"
                updated[index] = updated[index].copy(cat = nextCat)
            }
            state.copy(setup = state.setup.copy(archers = updated))
        }
    }

    fun addArcher() {
        _uiState.update { state ->
            if (state.setup.archers.size >= 10) return@update state
            state.copy(
                setup = state.setup.copy(
                    archers = state.setup.archers + Archer(name = "", cat = "M")
                ),
                setupError = null
            )
        }
    }

    fun removeArcher(index: Int) {
        _uiState.update { state ->
            if (state.setup.archers.size <= 1 || index !in state.setup.archers.indices) return@update state
            val updated = state.setup.archers.toMutableList().apply { removeAt(index) }
            state.copy(setup = state.setup.copy(archers = updated), setupError = null)
        }
    }

    // ---------- Navigation & Lifecycle ----------

    fun requestStartCompetition() {
        val current = activeCompetition(currentCompetitions())
        if (!validateSetup()) return
        if (current != null) {
            _uiState.update {
                it.copy(
                    confirmDialog = ConfirmDialogState(
                        message = "Starting a new competition discards your unfinished one. Continue?",
                        confirmLabel = "Discard & start",
                        onConfirm = { startCompetition(discardExistingId = current.id) }
                    )
                )
            }
        } else {
            startCompetition(discardExistingId = null)
        }
    }

    private fun validateSetup(): Boolean {
        val archers = _uiState.value.setup.archers
        val names = archers.map { it.name.trim() }
        val error = when {
            names.isEmpty() || names.any { it.isEmpty() } -> "Enter a name for every archer."
            names.map { it.lowercase() }.toSet().size != names.size -> "Archer names must be different."
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(setupError = error) }
            return false
        }
        return true
    }

    private fun startCompetition(discardExistingId: String?) {
        val setup = _uiState.value.setup
        val ends = (setup.endsText.toIntOrNull() ?: 6).coerceIn(1, 36)
        val archers = setup.archers.map { Archer(name = it.name.trim(), cat = if (it.cat == "F") "F" else "M") }
        val newId = generateCompetitionId()
        val initialScores = archers.indices.associate { a ->
            a.toString() to (0 until ends).associate { e -> e.toString() to emptyList<String>() }
        }
        val comp = Competition(
            id = newId,
            userId = currentUserId,
            name = setup.name.trim().ifEmpty { "Recurve competition" },
            date = setup.date.trim().ifEmpty { todayIsoDate() },
            dist = setup.dist,
            ends = ends,
            apE = if (setup.apE == 3) 3 else 6,
            archers = archers,
            scoresMap = initialScores,
            ptsMap = archers.indices.associate { it.toString() to emptyMap() },
            activeEnd = 0,
            activeArcher = 0,
            status = Competition.STATUS_ACTIVE
        )

        autoAdvanceJob?.cancel()
        _uiState.update {
            it.copy(
                localActiveOverride = comp,
                selectedArrowIndex = null,
                setupError = null,
                confirmDialog = null,
                screen = AppScreen.SCORE,
                isBusy = true
            )
        }

        viewModelScope.launch {
            if (discardExistingId != null) {
                repository.deleteCompetition(discardExistingId)
            }
            val result = repository.createCompetition(comp)
            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(isBusy = false)
                } else {
                    state.copy(
                        isBusy = false,
                        bannerMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to save competition to cloud."
                    )
                }
            }
        }
    }

    fun resumeActiveCompetition() {
        val active = activeCompetition(currentCompetitions()) ?: return
        _uiState.update {
            it.copy(
                localActiveOverride = active,
                selectedArrowIndex = null,
                screen = AppScreen.SCORE
            )
        }
    }

    fun goHome() {
        autoAdvanceJob?.cancel()
        _uiState.update {
            it.copy(
                screen = AppScreen.HOME,
                setupError = null,
                selectedArrowIndex = null
            )
        }
    }

    fun openHistoryCompetition(comp: Competition) {
        autoAdvanceJob?.cancel()
        _uiState.update {
            it.copy(
                viewingCompetitionId = comp.id,
                viewingSnapshot = comp,
                screen = AppScreen.RESULTS
            )
        }
    }

    // ---------- Scoring Actions ----------

    fun selectArrowSlot(index: Int) {
        val c = activeCompetition(currentCompetitions()) ?: return
        if (index !in 0 until c.apE) return
        _uiState.update { state ->
            state.copy(selectedArrowIndex = if (state.selectedArrowIndex == index) null else index)
        }
    }

    fun selectArcher(archerIndex: Int) {
        val c = activeCompetition(currentCompetitions()) ?: return
        if (archerIndex !in c.archers.indices) return
        autoAdvanceJob?.cancel()
        val updated = c.copy(activeArcher = archerIndex)
        applyActiveUpdate(updated, selectedArrow = null)
    }

    fun jumpToCell(archerIndex: Int, endIndex: Int) {
        val c = activeCompetition(currentCompetitions()) ?: return
        if (archerIndex !in c.archers.indices || endIndex !in 0 until c.ends) return
        autoAdvanceJob?.cancel()
        val updated = c.copy(activeArcher = archerIndex, activeEnd = endIndex)
        applyActiveUpdate(updated, selectedArrow = null)
    }

    fun previousEnd() {
        val c = activeCompetition(currentCompetitions()) ?: return
        if (c.activeEnd <= 0) return
        autoAdvanceJob?.cancel()
        applyActiveUpdate(c.copy(activeEnd = c.activeEnd - 1), selectedArrow = null)
    }

    fun nextEnd() {
        val c = activeCompetition(currentCompetitions()) ?: return
        if (c.activeEnd >= c.ends - 1) return
        autoAdvanceJob?.cancel()
        applyActiveUpdate(c.copy(activeEnd = c.activeEnd + 1), selectedArrow = null)
    }

    fun pressScore(scoreKey: String, point: ArrowPoint? = null) {
        val c = activeCompetition(currentCompetitions()) ?: return
        val a = c.activeArcher
        val e = c.activeEnd
        val scores = c.endScores(a, e).toMutableList()
        val points = c.endPoints(a, e).toMutableList()
        val sel = _uiState.value.selectedArrowIndex
        val editing = sel != null && sel < scores.size

        if (editing) {
            val oldKey = scores[sel]
            dropLastPointMatching(points, oldKey)
            scores[sel] = scoreKey
            if (point != null) points.add(point.copy(k = scoreKey))
        } else if (scores.size < c.apE) {
            scores.add(scoreKey)
            if (point != null) points.add(point.copy(k = scoreKey))
        } else {
            return
        }

        scores.sortByDescending { arrowRank(it) }
        val updated = c.withEndUpdated(a, e, scores, points)
        applyActiveUpdate(updated, selectedArrow = null)

        if (!editing && scores.size == c.apE && !updated.allEndsScored()) {
            autoAdvanceJob?.cancel()
            val markerA = a
            val markerE = e
            val markerCompId = updated.id
            autoAdvanceJob = viewModelScope.launch {
                delay(500L)
                val latest = activeCompetition(currentCompetitions()) ?: return@launch
                if (latest.id == markerCompId && latest.activeArcher == markerA && latest.activeEnd == markerE && !latest.allEndsScored()) {
                    val (nextA, nextE) = when {
                        latest.activeArcher < latest.archers.size - 1 -> latest.activeArcher + 1 to latest.activeEnd
                        latest.activeEnd < latest.ends - 1 -> 0 to latest.activeEnd + 1
                        else -> latest.activeArcher to latest.activeEnd
                    }
                    applyActiveUpdate(latest.copy(activeArcher = nextA, activeEnd = nextE), selectedArrow = null)
                }
            }
        }
    }

    fun undoLastArrow() {
        val c = activeCompetition(currentCompetitions()) ?: return
        autoAdvanceJob?.cancel()
        var a = c.activeArcher
        var e = c.activeEnd
        var scores = c.endScores(a, e).toMutableList()
        if (scores.isEmpty()) {
            if (a > 0) {
                a -= 1
            } else if (e > 0) {
                e -= 1
                a = c.archers.size - 1
            } else {
                return
            }
            scores = c.endScores(a, e).toMutableList()
        }
        val points = c.endPoints(a, e).toMutableList()
        val removed = scores.removeLastOrNull()
        if (removed != null) {
            dropLastPointMatching(points, removed)
        }
        val updated = c.withEndUpdated(a, e, scores, points, nextArcher = a, nextEnd = e)
        applyActiveUpdate(updated, selectedArrow = null)
    }

    private fun applyActiveUpdate(updated: Competition, selectedArrow: Int?) {
        _uiState.update { it.copy(localActiveOverride = updated, selectedArrowIndex = selectedArrow) }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val result = repository.updateCompetitionProgress(updated)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        bannerMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to sync score."
                    )
                }
            }
        }
    }

    // ---------- Finish & Delete ----------

    fun requestFinishCompetition() {
        val c = activeCompetition(currentCompetitions()) ?: return
        val message = if (c.allEndsScored()) {
            "Finish and save this competition?"
        } else {
            "Some ends have no scores yet. Finish anyway?"
        }
        _uiState.update {
            it.copy(
                confirmDialog = ConfirmDialogState(
                    message = message,
                    confirmLabel = "Finish",
                    onConfirm = { finishActiveCompetition() }
                )
            )
        }
    }

    fun finishActiveCompetition() {
        val c = activeCompetition(currentCompetitions()) ?: return
        autoAdvanceJob?.cancel()
        syncJob?.cancel()
        val finished = c.copy(status = Competition.STATUS_FINISHED)
        _uiState.update {
            it.copy(
                confirmDialog = null,
                localActiveOverride = null,
                viewingCompetitionId = finished.id,
                viewingSnapshot = finished,
                selectedArrowIndex = null,
                screen = AppScreen.RESULTS,
                isBusy = true
            )
        }
        viewModelScope.launch {
            val result = repository.finishCompetition(finished)
            _uiState.update { state ->
                if (result.isSuccess) {
                    state.copy(isBusy = false)
                } else {
                    state.copy(
                        isBusy = false,
                        bannerMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to finish competition."
                    )
                }
            }
        }
    }

    fun requestDeleteHistory(comp: Competition) {
        _uiState.update {
            it.copy(
                confirmDialog = ConfirmDialogState(
                    message = "Delete \u201C${comp.name}\u201D from history? This can\u2019t be undone.",
                    confirmLabel = "Delete",
                    onConfirm = { deleteCompetition(comp.id) }
                )
            )
        }
    }

    private fun deleteCompetition(id: String) {
        _uiState.update { it.copy(confirmDialog = null) }
        viewModelScope.launch {
            val result = repository.deleteCompetition(id)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        bannerMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete competition."
                    )
                }
            }
        }
    }

    fun dismissConfirmDialog() {
        _uiState.update { it.copy(confirmDialog = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    // ---------- Export / Import ----------

    fun openCsvPanel(comp: Competition) {
        _uiState.update {
            it.copy(
                textPanel = TextPanelState(
                    title = "CSV results",
                    text = formatCompetitionCsv(comp),
                    isImport = false
                )
            )
        }
    }

    fun openExportOnePanel(comp: Competition) {
        _uiState.update {
            it.copy(
                textPanel = TextPanelState(
                    title = "JSON backup",
                    text = exportCompetitionsJson(listOf(comp)),
                    isImport = false
                )
            )
        }
    }

    fun openExportAllPanel() {
        val history = historyCompetitions(currentCompetitions())
        _uiState.update {
            it.copy(
                textPanel = TextPanelState(
                    title = "JSON backup",
                    text = exportCompetitionsJson(history),
                    isImport = false
                )
            )
        }
    }

    fun openImportPanel() {
        _uiState.update {
            it.copy(
                textPanel = TextPanelState(
                    title = "Import backup",
                    text = "",
                    isImport = true
                )
            )
        }
    }

    fun updatePanelText(text: String) {
        _uiState.update { state ->
            state.textPanel?.let { panel ->
                state.copy(textPanel = panel.copy(text = text, message = null, isError = false))
            } ?: state
        }
    }

    fun setPanelMessage(message: String, isError: Boolean = false) {
        _uiState.update { state ->
            state.textPanel?.let { panel ->
                state.copy(textPanel = panel.copy(message = message, isError = isError))
            } ?: state
        }
    }

    fun closeTextPanel() {
        _uiState.update { it.copy(textPanel = null) }
    }

    fun performImport() {
        val panel = _uiState.value.textPanel ?: return
        val parsed = parseCompetitionsBackup(panel.text, currentUserId)
        parsed.onFailure { err ->
            setPanelMessage(err.message ?: "That isn\u2019t a valid backup.", isError = true)
            return
        }
        val items = parsed.getOrThrow()
        val existingIds = currentCompetitions().map { it.id }.toSet()
        viewModelScope.launch {
            val result = repository.importCompetitions(items, existingIds)
            result.onSuccess { count ->
                _uiState.update {
                    it.copy(
                        textPanel = null,
                        bannerMessage = if (count == 0) "No new competitions found to import." else "Imported $count competition${if (count == 1) "" else "s"}."
                    )
                }
            }.onFailure { err ->
                setPanelMessage(err.localizedMessage ?: "Import failed.", isError = true)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoAdvanceJob?.cancel()
        syncJob?.cancel()
    }

    private companion object {
        const val TAG = "ScorebookVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
