package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.PassageDocument
import com.example.domain.model.PassageSource
import com.example.domain.model.PassageTheme
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_passages")
data class CachedPassageEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val sourceName: String,
    val themeName: String = PassageTheme.MIXED.name,
    val cleanedBody: String,
    val wordCount: Int,
    val sourceUrl: String?,
    val cachedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): PassageDocument {
        val source = runCatching { PassageSource.valueOf(sourceName) }.getOrDefault(PassageSource.CURATED)
        val theme = runCatching { PassageTheme.valueOf(themeName) }.getOrDefault(PassageTheme.MIXED)
        return PassageDocument(
            id = id,
            title = title,
            subtitle = subtitle,
            source = source,
            theme = theme,
            cleanedBody = cleanedBody,
            wordCount = wordCount,
            sourceUrl = sourceUrl
        )
    }

    companion object {
        fun fromDomain(doc: PassageDocument): CachedPassageEntity {
            return CachedPassageEntity(
                id = doc.id,
                title = doc.title,
                subtitle = doc.subtitle,
                sourceName = doc.source.name,
                themeName = doc.theme.name,
                cleanedBody = doc.cleanedBody,
                wordCount = doc.wordCount,
                sourceUrl = doc.sourceUrl
            )
        }
    }
}

@Dao
interface PassageCacheDao {
    @Query("SELECT * FROM cached_passages ORDER BY cachedAtMillis DESC LIMIT 20")
    fun observeRecentPassages(): Flow<List<CachedPassageEntity>>

    @Query("SELECT * FROM cached_passages WHERE themeName = :themeName ORDER BY cachedAtMillis DESC LIMIT 1")
    suspend fun getLatestByTheme(themeName: String): CachedPassageEntity?

    @Query("SELECT * FROM cached_passages WHERE themeName = :themeName ORDER BY cachedAtMillis DESC LIMIT 12")
    suspend fun getRecentByTheme(themeName: String): List<CachedPassageEntity>

    @Query("SELECT * FROM cached_passages ORDER BY RANDOM() LIMIT 1")
    suspend fun getAnyRandomCached(): CachedPassageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPassage(entity: CachedPassageEntity)
}

@Entity(tableName = "cached_word_meanings")
data class CachedWordMeaningEntity(
    @PrimaryKey val normalizedWord: String,
    val displayWord: String,
    val phonetic: String? = null,
    val primaryPartOfSpeech: String? = null,
    val primaryDefinition: String,
    val meaningsJson: String,
    val synonymsCsv: String = "",
    val antonymsCsv: String = "",
    val sourceLabel: String = "DICTIONARY",
    val cachedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface WordMeaningCacheDao {
    @Query("SELECT * FROM cached_word_meanings WHERE normalizedWord = :normalizedWord LIMIT 1")
    suspend fun getByWord(normalizedWord: String): CachedWordMeaningEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeaning(entity: CachedWordMeaningEntity)

    @Query(
        """
        DELETE FROM cached_word_meanings
        WHERE normalizedWord NOT IN (
            SELECT normalizedWord FROM cached_word_meanings ORDER BY cachedAtMillis DESC LIMIT 600
        )
        """
    )
    suspend fun pruneOldEntries()
}

@Database(
    entities = [CachedPassageEntity::class, CachedWordMeaningEntity::class],
    version = 3,
    exportSchema = false
)
abstract class LexiHuntDatabase : RoomDatabase() {
    abstract fun passageCacheDao(): PassageCacheDao
    abstract fun wordMeaningCacheDao(): WordMeaningCacheDao

    companion object {
        @Volatile
        private var INSTANCE: LexiHuntDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_word_meanings` (
                        `normalizedWord` TEXT NOT NULL,
                        `displayWord` TEXT NOT NULL,
                        `phonetic` TEXT,
                        `primaryPartOfSpeech` TEXT,
                        `primaryDefinition` TEXT NOT NULL,
                        `meaningsJson` TEXT NOT NULL,
                        `synonymsCsv` TEXT NOT NULL DEFAULT '',
                        `antonymsCsv` TEXT NOT NULL DEFAULT '',
                        `sourceLabel` TEXT NOT NULL DEFAULT 'DICTIONARY',
                        `cachedAtMillis` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`normalizedWord`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): LexiHuntDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LexiHuntDatabase::class.java,
                    "wordhunt_cache.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
