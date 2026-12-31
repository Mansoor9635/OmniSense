package com.omnisense.data.repository

import com.omnisense.core.domain.DuplicatesRepository
import com.omnisense.core.domain.ImageGenerationRepository
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.ModelPackRepository
import com.omnisense.core.domain.PrivacyAuditRepository
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.domain.VisualSearchRepository
import com.omnisense.core.index.IndexPersistence
import com.omnisense.core.ml.OnnxEmbeddingEngine
import com.omnisense.core.ml.SemanticEmbeddingEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun bindSearchRepo(impl: SearchRepositoryImpl): SearchRepository
    @Binds @Singleton abstract fun bindIndexRepo(impl: IndexRepositoryImpl): IndexRepository
    @Binds @Singleton abstract fun bindSavedRepo(impl: SavedRepositoryImpl): SavedRepository
    @Binds @Singleton abstract fun bindSettingsRepo(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds @Singleton abstract fun bindPersistence(impl: RoomIndexPersistence): IndexPersistence
    @Binds @Singleton abstract fun bindSemanticEngine(impl: OnnxEmbeddingEngine): SemanticEmbeddingEngine
    @Binds @Singleton abstract fun bindPrivacyAuditRepo(impl: PrivacyAuditRepositoryImpl): PrivacyAuditRepository
    @Binds @Singleton abstract fun bindDuplicatesRepo(impl: DuplicatesRepositoryImpl): DuplicatesRepository
    @Binds @Singleton abstract fun bindModelPackRepo(impl: ModelPackRepositoryImpl): ModelPackRepository
    @Binds @Singleton abstract fun bindVisualSearchRepo(impl: VisualSearchRepositoryImpl): VisualSearchRepository
    @Binds @Singleton abstract fun bindModelManagerRepo(impl: ModelManagerRepositoryImpl): ModelManagerRepository
    @Binds @Singleton abstract fun bindImageGenRepo(impl: ImageGenerationRepositoryImpl): ImageGenerationRepository
}
