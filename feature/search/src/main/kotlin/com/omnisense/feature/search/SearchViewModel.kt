package com.omnisense.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.FilterOperator
import com.omnisense.core.domain.FilterSource
import com.omnisense.core.domain.FilterType
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.IndexStatus
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.PhotoEmbeddingProgress
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.RecentSearch
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.SearchResult
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.domain.UserPreferences
import com.omnisense.core.parser.NaturalLanguageQueryParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ResultGroup(
    val title: String,
    val items: List<SearchResult>,
)

data class SearchUiState(
    val rawQuery: String = "",
    val scope: SearchScope = SearchScope.ALL,
    val userFilters: List<SearchFilter> = emptyList(),
    val parsedFilters: List<SearchFilter> = emptyList(),
    val dismissedParsedIds: Set<String> = emptySet(),
    val results: List<SearchResult> = emptyList(),
    val groups: List<ResultGroup> = emptyList(),
    val isQuerying: Boolean = false,
    val isSemanticComplete: Boolean = true,
    val semanticUnavailableReason: String? = null,
    val elapsedMs: Long = 0L,
    val selectedItemId: String? = null,
    val showFiltersSheet: Boolean = false,
    val showShortcutsSheet: Boolean = false,
    val announcementText: String = "",
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val searchRepository: SearchRepository,
    private val indexRepository: IndexRepository,
    private val savedRepository: SavedRepository,
    private val settingsRepository: SettingsRepository,
    private val modelManagerRepository: ModelManagerRepository,
) : ViewModel() {

    private val parser = NaturalLanguageQueryParser()

    private val _state = MutableStateFlow(
        SearchUiState(
            rawQuery = savedStateHandle.get<String>(KEY_QUERY).orEmpty(),
            scope = savedStateHandle.get<String>(KEY_SCOPE)
                ?.let { runCatching { SearchScope.valueOf(it) }.getOrNull() }
                ?: SearchScope.ALL,
        )
    )
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    val indexStatus: StateFlow<IndexStatus> = indexRepository.observeStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IndexStatus())

    val recentSearches: StateFlow<List<RecentSearch>> = searchRepository.observeRecentSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<UserPreferences> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val isPhotoSearchReady: StateFlow<Boolean> = modelManagerRepository.observeEntries()
        .map { entries ->
            entries.firstOrNull { it.descriptor.id == CentralModelRegistry.CLIP_VIT_B32.id }?.state == ModelLifecycleState.Ready
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val photoEmbedProgress: StateFlow<PhotoEmbeddingProgress> = modelManagerRepository.observePhotoEmbeddingProgress()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoEmbeddingProgress())

    private var activeSearchJob: Job? = null
    private var announceJob: Job? = null

    init {
        viewModelScope.launch {
            indexRepository.ensureTier0Indexed()
            indexRepository.triggerTier1Indexing()
            if (_state.value.rawQuery.isNotBlank() || _state.value.scope != SearchScope.ALL) {
                executeSearch(immediate = true)
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        savedStateHandle[KEY_QUERY] = newQuery
        _state.update {
            it.copy(
                rawQuery = newQuery,
                dismissedParsedIds = if (newQuery.isEmpty()) emptySet() else it.dismissedParsedIds,
            )
        }
        executeSearch(immediate = newQuery.isEmpty())
    }

    fun onScopeChange(scope: SearchScope) {
        savedStateHandle[KEY_SCOPE] = scope.name
        _state.update { it.copy(scope = scope) }
        executeSearch(immediate = true)
    }

    fun clearQuery() {
        savedStateHandle[KEY_QUERY] = ""
        _state.update {
            it.copy(
                rawQuery = "",
                parsedFilters = emptyList(),
                dismissedParsedIds = emptySet(),
                results = emptyList(),
                groups = emptyList(),
                isQuerying = false,
            )
        }
        if (_state.value.scope != SearchScope.ALL || _state.value.userFilters.isNotEmpty()) {
            executeSearch(immediate = true)
        }
    }

    fun submitCurrentSearch() {
        val q = _state.value.rawQuery.trim()
        if (q.length >= 2 && preferences.value.searchHistoryEnabled) {
            viewModelScope.launch { searchRepository.recordRecentSearch(q) }
        }
        executeSearch(immediate = true)
    }

    fun applyRecentSearch(query: String) {
        onQueryChange(query)
        viewModelScope.launch {
            if (preferences.value.searchHistoryEnabled) searchRepository.recordRecentSearch(query)
        }
    }

    fun applySmartFilter(scope: SearchScope, extraFilter: SearchFilter? = null, seedQuery: String = "") {
        savedStateHandle[KEY_SCOPE] = scope.name
        savedStateHandle[KEY_QUERY] = seedQuery
        _state.update {
            it.copy(
                rawQuery = seedQuery,
                scope = scope,
                userFilters = listOfNotNull(extraFilter),
                dismissedParsedIds = emptySet(),
            )
        }
        executeSearch(immediate = true)
    }

    fun dismissFilter(filter: SearchFilter) {
        if (filter.source == FilterSource.PARSED) {
            _state.update { it.copy(dismissedParsedIds = it.dismissedParsedIds + filter.id) }
        } else {
            _state.update { it.copy(userFilters = it.userFilters.filterNot { f -> f.id == filter.id }) }
        }
        executeSearch(immediate = true)
    }

    fun toggleUserFilter(filter: SearchFilter) {
        _state.update { st ->
            val exists = st.userFilters.any { it.id == filter.id }
            val updated = if (exists) st.userFilters.filterNot { it.id == filter.id } else st.userFilters + filter
            st.copy(userFilters = updated)
        }
        executeSearch(immediate = true)
    }

    fun resetFilters() {
        _state.update {
            it.copy(
                scope = SearchScope.ALL,
                userFilters = emptyList(),
                dismissedParsedIds = it.parsedFilters.map { f -> f.id }.toSet(),
            )
        }
        savedStateHandle[KEY_SCOPE] = SearchScope.ALL.name
        executeSearch(immediate = true)
    }

    fun setFiltersSheetVisible(visible: Boolean) {
        _state.update { it.copy(showFiltersSheet = visible) }
    }

    fun setShortcutsSheetVisible(visible: Boolean) {
        _state.update { it.copy(showShortcutsSheet = visible) }
    }

    fun selectResult(itemId: String) {
        _state.update { it.copy(selectedItemId = itemId) }
        val q = _state.value.rawQuery.trim()
        if (q.length >= 2 && preferences.value.searchHistoryEnabled) {
            viewModelScope.launch { searchRepository.recordRecentSearch(q) }
        }
    }

    fun moveSelection(delta: Int) {
        val list = _state.value.results
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.item.itemId == _state.value.selectedItemId }
        val nextIdx = if (curIdx < 0) 0 else (curIdx + delta).coerceIn(0, list.lastIndex)
        _state.update { it.copy(selectedItemId = list[nextIdx].item.itemId) }
    }

    fun togglePin(itemId: String) {
        viewModelScope.launch {
            savedRepository.togglePin(itemId)
            executeSearch(immediate = true)
        }
    }

    fun toggleMediaGridMode() {
        viewModelScope.launch {
            settingsRepository.setMediaGridMode(!preferences.value.mediaGridMode)
        }
    }

    fun setRankingProfile(profile: RankingProfile) {
        viewModelScope.launch {
            settingsRepository.setRankingProfile(profile)
            executeSearch(immediate = true)
        }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { searchRepository.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { searchRepository.clearRecentSearches() }
    }

    fun refreshIndex() {
        viewModelScope.launch {
            indexRepository.refreshSourcePermissions()
            indexRepository.ensureTier0Indexed()
            indexRepository.triggerTier1Indexing()
            modelManagerRepository.triggerPhotoEmbeddingIndex()
            if (_state.value.rawQuery.isNotBlank() || _state.value.scope != SearchScope.ALL || _state.value.userFilters.isNotEmpty()) {
                executeSearch(immediate = true)
            }
        }
    }

    private fun executeSearch(immediate: Boolean) {
        activeSearchJob?.cancel()
        val snap = _state.value
        val isEmptyMode = snap.rawQuery.isBlank() && snap.scope == SearchScope.ALL && snap.userFilters.isEmpty()
        if (isEmptyMode) {
            _state.update {
                it.copy(
                    parsedFilters = emptyList(),
                    results = emptyList(),
                    groups = emptyList(),
                    isQuerying = false,
                )
            }
            return
        }

        activeSearchJob = viewModelScope.launch {
            if (!immediate) delay(70L)
            _state.update { it.copy(isQuerying = true) }

            val rawParsed = parser.parse(
                rawQuery = snap.rawQuery,
                activeScope = snap.scope,
                userFilters = snap.userFilters,
                rankingProfile = preferences.value.rankingProfile,
                includeSemantic = true,
            )
            val keptFilters = rawParsed.filters.filterNot { it.id in snap.dismissedParsedIds }
            val query = rawParsed.copy(filters = keptFilters)

            // Update parsed chips right away without clearing prior results (no flash!)
            _state.update {
                it.copy(parsedFilters = keptFilters.filter { f -> f.source == FilterSource.PARSED })
            }

            searchRepository.searchProgressive(query).collect { emission ->
                // Guard against stale async emission
                if (emission.queryId != query.queryId) return@collect
                val grouped = groupResults(emission.results, snap.scope)
                _state.update {
                    it.copy(
                        results = emission.results,
                        groups = grouped,
                        isQuerying = !emission.isSemanticComplete,
                        isSemanticComplete = emission.isSemanticComplete,
                        semanticUnavailableReason = emission.semanticUnavailableReason,
                        elapsedMs = emission.elapsedMs,
                    )
                }
                scheduleAccessibilityAnnouncement(emission.results.size, grouped.size)
            }
        }
    }

    private fun scheduleAccessibilityAnnouncement(count: Int, groupCount: Int) {
        announceJob?.cancel()
        announceJob = viewModelScope.launch {
            delay(650L)
            val msg = if (count == 0) {
                "No matches found"
            } else {
                "$count results across $groupCount ${if (groupCount == 1) "section" else "sections"}"
            }
            _state.update { it.copy(announcementText = msg) }
        }
    }

    private fun groupResults(results: List<SearchResult>, scope: SearchScope): List<ResultGroup> {
        if (results.isEmpty()) return emptyList()
        if (scope != SearchScope.ALL || results.size <= 5) {
            return listOf(ResultGroup("Best matches", results))
        }
        val best = results.take(3)
        val rest = results.drop(3)
        val photos = rest.filter { it.item.kind == ItemKind.IMAGE || it.item.kind == ItemKind.SCREENSHOT }
        val docs = rest.filter { it.item.kind == ItemKind.PDF || it.item.kind == ItemKind.OFFICE_DOC || it.item.kind == ItemKind.TEXT || it.item.kind == ItemKind.CODE }
        val media = rest.filter { it.item.kind == ItemKind.VIDEO || it.item.kind == ItemKind.AUDIO }
        val appsSettings = rest.filter { it.item.kind == ItemKind.APP || it.item.kind == ItemKind.SETTING }
        val other = rest.filter {
            it !in photos && it !in docs && it !in media && it !in appsSettings
        }
        return buildList {
            add(ResultGroup("Best matches", best))
            if (photos.isNotEmpty()) add(ResultGroup("Photos & screenshots", photos))
            if (docs.isNotEmpty()) add(ResultGroup("Documents & PDFs", docs))
            if (media.isNotEmpty()) add(ResultGroup("Videos & audio", media))
            if (appsSettings.isNotEmpty()) add(ResultGroup("Apps & settings", appsSettings))
            if (other.isNotEmpty()) add(ResultGroup("More results", other))
        }
    }

    companion object {
        private const val KEY_QUERY = "omni_query"
        private const val KEY_SCOPE = "omni_scope"

        val QUICK_SIZE_1MB = SearchFilter("u_size_1mb", FilterType.SIZE_BYTES, FilterOperator.GTE, listOf((1024L * 1024L).toString()), "Over 1 MB", FilterSource.SHEET)
        val QUICK_SIZE_10MB = SearchFilter("u_size_10mb", FilterType.SIZE_BYTES, FilterOperator.GTE, listOf((10L * 1024L * 1024L).toString()), "Over 10 MB", FilterSource.SHEET)
        val QUICK_HAS_TEXT = SearchFilter("u_has_text", FilterType.HAS_TEXT, FilterOperator.EQ, listOf("true"), "Has text", FilterSource.SHEET)
        val QUICK_HAS_QR = SearchFilter("u_has_qr", FilterType.HAS_BARCODE, FilterOperator.EQ, listOf("true"), "Has QR / barcode", FilterSource.SHEET)
        val QUICK_SENSITIVE = SearchFilter("u_sensitive", FilterType.HAS_SENSITIVE_FLAG, FilterOperator.EQ, listOf("true"), "Sensitive flag", FilterSource.SHEET)
    }
}
