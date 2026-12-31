package com.omnisense.core.domain

import kotlinx.coroutines.flow.Flow

interface SearchRepository {
    fun searchProgressive(query: SearchQuery): Flow<SearchEmission>
    fun observeRecentSearches(): Flow<List<RecentSearch>>
    suspend fun recordRecentSearch(rawQuery: String)
    suspend fun removeRecentSearch(rawQuery: String)
    suspend fun clearRecentSearches()
    suspend fun getPeekPayload(itemId: String): PeekPayload?
    suspend fun getItemById(itemId: String): IndexedItem?
    fun observeStorageBreakdown(): Flow<List<StorageCategorySummary>>
    fun observeSmartCollections(): Flow<List<CollectionSummary>>
}

data class SearchEmission(
    val queryId: String,
    val results: List<SearchResult>,
    val isSemanticComplete: Boolean,
    val semanticUnavailableReason: String? = null,
    val elapsedMs: Long,
)

interface IndexRepository {
    fun observeStatus(): Flow<IndexStatus>
    fun observeSources(): Flow<List<ContentSource>>
    fun observeSkippedItems(): Flow<List<SkippedItem>>
    suspend fun ensureTier0Indexed()
    suspend fun triggerTier1Indexing()
    suspend fun toggleSourceEnabled(sourceId: String, enabled: Boolean)
    suspend fun addSafFolder(treeUri: String, displayName: String): ContentSource
    suspend fun forgetSource(sourceId: String)
    suspend fun pauseIndexing(reason: String = "Paused by user")
    suspend fun resumeIndexing()
    suspend fun retrySkippedItems()
    suspend fun removeStaleItem(itemId: String)
    suspend fun wipeAllIndexData()
    suspend fun refreshSourcePermissions()
}

interface SavedRepository {
    fun observePinnedItems(): Flow<List<IndexedItem>>
    fun observeSavedSnippets(): Flow<List<SavedSnippet>>
    suspend fun togglePin(itemId: String): Boolean
    suspend fun saveSnippet(itemId: String?, sourceTitle: String, excerpt: String, evidenceLabel: String)
    suspend fun removeSnippet(savedId: String)
}

interface SettingsRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAccentPreset(preset: AccentPreset)
    suspend fun setCustomAccentArgb(argb: Long?)
    suspend fun setUseDynamicColor(enabled: Boolean)
    suspend fun setDensity(density: ResultDensity)
    suspend fun setMediaGridMode(enabled: Boolean)
    suspend fun setReduceMotion(enabled: Boolean)
    suspend fun setRankingProfile(profile: RankingProfile)
    suspend fun setSearchHistoryEnabled(enabled: Boolean)
    suspend fun setDefaultScope(scope: SearchScope)
    suspend fun setChargingOnlyDeepIndex(enabled: Boolean)
    suspend fun setBiometricLockAudit(enabled: Boolean)
    suspend fun resetPreferences()
}
