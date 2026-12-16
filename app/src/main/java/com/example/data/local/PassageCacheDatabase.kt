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

@Database(entities = [CachedPassageEntity::class], version = 2, exportSchema = false)
abstract class LexiHuntDatabase : RoomDatabase() {
    abstract fun passageCacheDao(): PassageCacheDao

    companion object {
        @Volatile
        private var INSTANCE: LexiHuntDatabase? = null

        fun getInstance(context: Context): LexiHuntDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LexiHuntDatabase::class.java,
                    "wordhunt_cache.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
