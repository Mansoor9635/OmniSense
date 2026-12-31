package com.omnisense.app

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {
    @Provides
    @Singleton
    @Named("model_downloads_enabled")
    fun provideModelDownloadsEnabled(): Boolean = BuildConfig.MODEL_DOWNLOADS_ENABLED
}
