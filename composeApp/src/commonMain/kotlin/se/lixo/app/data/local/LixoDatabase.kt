package se.lixo.app.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * Schema version 9 (`doc/plans/072-profile-export-import-all-data.md`): adds
 * `DailyActivityEntity.geographyTasksCompleted` (`8 -> 9`) on top of the v8 migration baseline
 * (`1..7 -> 8`, `doc/plans/062-version-0-2-0-and-room-migration.md`) in [LIXO_MIGRATIONS]. Every
 * future `version` bump MUST add a matching `Migration` in [LIXO_MIGRATIONS] -- there is no
 * destructive fallback.
 */
@Database(
    entities = [
        ProfileEntity::class,
        CourseEntity::class,
        LevelEntity::class,
        TaskEntity::class,
        UnlockedInventoryEntity::class,
        LevelProgressEntity::class,
        DailyActivityEntity::class,
        StruggledWordEntity::class,
        MathErrorEntity::class,
        DictionaryEntryEntity::class,
        FriendEntity::class,
        FriendRemovalTombstoneEntity::class,
        AppSettingsEntity::class,
        LexiconMetaEntity::class,
        ContentPackMetaEntity::class,
        ContentPackChunkEntity::class
    ],
    version = 9,
    exportSchema = true
)
@ConstructedBy(LixoDatabaseConstructor::class)
abstract class LixoDatabase : RoomDatabase() {
    abstract fun lixoDao(): LixoDao
    abstract fun contentPackDao(): ContentPackDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object LixoDatabaseConstructor : RoomDatabaseConstructor<LixoDatabase> {
    override fun initialize(): LixoDatabase
}
