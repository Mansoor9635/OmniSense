package com.omnisense.data.database

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Database(
    entities = [
        SourceEntity::class,
        ItemEntity::class,
        ContentChunkEntity::class,
        ContentFtsEntity::class,
        RecentSearchEntity::class,
        SavedSnippetEntity::class,
        SkippedItemEntity::class,
        IndexStateEntity::class,
        EntityHitEntity::class,
        ItemEmbeddingEntity::class,
        InstalledModelEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class OmniSenseDatabase : RoomDatabase() {
    abstract fun dao(): OmniSenseDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE items ADD COLUMN fpPerceptualHashHex TEXT")
                connection.execSQL("ALTER TABLE items ADD COLUMN fpPerceptualHashAlgo TEXT")
                connection.execSQL("ALTER TABLE items ADD COLUMN blurScore REAL")
                connection.execSQL("ALTER TABLE items ADD COLUMN isBlurry INTEGER NOT NULL DEFAULT 0")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `entity_hits` (
                        `entityId` TEXT NOT NULL,
                        `itemId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `maskedPreview` TEXT NOT NULL,
                        `isSensitive` INTEGER NOT NULL,
                        `locationLabel` TEXT NOT NULL,
                        `detectorRuleId` TEXT NOT NULL,
                        `confidenceNote` TEXT NOT NULL,
                        `isDismissedFalsePositive` INTEGER NOT NULL,
                        PRIMARY KEY(`entityId`)
                    )
                    """.trimIndent()
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_entity_hits_itemId` ON `entity_hits` (`itemId`)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_entity_hits_category` ON `entity_hits` (`category`)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `item_embeddings` (
                        `itemId` TEXT NOT NULL,
                        `packId` TEXT NOT NULL,
                        `dim` INTEGER NOT NULL,
                        `vectorInt8` BLOB NOT NULL,
                        `scale` REAL NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`itemId`)
                    )
                    """.trimIndent()
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_item_embeddings_packId` ON `item_embeddings` (`packId`)")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installed_models` (
                        `packId` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `sha256Hex` TEXT NOT NULL,
                        `installedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`packId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `item_embeddings_new` (
                        `itemId` TEXT NOT NULL,
                        `packId` TEXT NOT NULL,
                        `dim` INTEGER NOT NULL,
                        `vectorInt8` BLOB NOT NULL,
                        `scale` REAL NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`itemId`, `packId`)
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    """
                    INSERT OR REPLACE INTO `item_embeddings_new` (`itemId`, `packId`, `dim`, `vectorInt8`, `scale`, `createdEpochMs`)
                    SELECT `itemId`, `packId`, `dim`, `vectorInt8`, `scale`, `createdEpochMs` FROM `item_embeddings`
                    """.trimIndent()
                )
                connection.execSQL("DROP TABLE `item_embeddings`")
                connection.execSQL("ALTER TABLE `item_embeddings_new` RENAME TO `item_embeddings`")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_item_embeddings_packId` ON `item_embeddings` (`packId`)")
            }
        }
    }
}

/**
 * Safely converts raw user tokens and exact phrases into a valid SQLite FTS5 MATCH expression.
 * Prevents syntax errors on punctuation such as '-', ':', '+', '/', or unmatched quotes.
 */
object FtsQuerySanitizer {
    fun buildQuery(terms: List<String>, exactPhrases: List<String>): String? {
        val parts = mutableListOf<String>()
        for (phrase in exactPhrases) {
            val cleaned = phrase.replace("\"", " ").trim()
            if (cleaned.isNotEmpty()) parts += "\"$cleaned\""
        }
        for (term in terms) {
            val cleaned = term.replace(STRIP_CHARS, " ").trim()
            if (cleaned.isEmpty()) continue
            val subTokens = cleaned.split(WHITESPACE).filter { it.isNotEmpty() }
            for (tok in subTokens) {
                val safe = tok.replace("\"", "")
                if (safe.length >= 2) {
                    parts += "\"$safe\"*"
                } else {
                    parts += "\"$safe\""
                }
            }
        }
        return if (parts.isEmpty()) null else parts.joinToString(" ")
    }

    private val STRIP_CHARS = Regex("[\"'():*^~{}\\[\\]<>\\\\]")
    private val WHITESPACE = Regex("\\s+")
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OmniSenseDatabase =
        Room.databaseBuilder<OmniSenseDatabase>(
            context = context,
            name = "omnisense_index.db",
        )
            .addMigrations(
                OmniSenseDatabase.MIGRATION_1_2,
                OmniSenseDatabase.MIGRATION_2_3,
                OmniSenseDatabase.MIGRATION_3_4,
            )
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    @Provides
    fun provideDao(db: OmniSenseDatabase): OmniSenseDao = db.dao()
}
