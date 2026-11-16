package se.lixo.app.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * Schema version 8 (`doc/plans/062-version-0-2-0-and-room-migration.md`): supersedes both the
 * pre-022 schema history (`1..7`) and the 022/024/030 `version = 1` schemas, with explicit
 * non-destructive migrations (`1..7 -> 8`) in [LIXO_MIGRATIONS]. Every future `version` bump MUST
 * add a matching `Migration` in [LIXO_MIGRATIONS] -- there is no destructive fallback.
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
    version = 8,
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
