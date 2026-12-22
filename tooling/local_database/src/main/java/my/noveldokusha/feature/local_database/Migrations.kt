package my.noveldokusha.feature.local_database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import my.noveldokusha.feature.local_database.migrations.MigrationsList
import my.noveldokusha.feature.local_database.migrations._1stKissNovelDomainChange_1_org
import my.noveldokusha.feature.local_database.migrations.readLightNovelDomainChange_1_today
import my.noveldokusha.feature.local_database.migrations.readLightNovelDomainChange_2_meme

internal fun databaseMigrations() = arrayOf(
    migration(1) {
        it.execSQL("ALTER TABLE Chapter ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
    },
    migration(2) {
        it.execSQL("ALTER TABLE Book ADD COLUMN inLibrary INTEGER NOT NULL DEFAULT 0")
        it.execSQL("UPDATE Book SET inLibrary = 1")
    },
    migration(3) {
        it.execSQL("ALTER TABLE Book ADD COLUMN coverImageUrl TEXT NOT NULL DEFAULT ''")
        it.execSQL("ALTER TABLE Book ADD COLUMN description TEXT NOT NULL DEFAULT ''")
    },
    migration(4) {
        it.execSQL("ALTER TABLE Book ADD COLUMN lastReadEpochTimeMilli INTEGER NOT NULL DEFAULT 0")
    },
    migration(5) {
        MigrationsList.readLightNovelDomainChange_1_today(it)
        it.createSourceBindingTables()
    },
    migration(6, MigrationsList::readLightNovelDomainChange_2_meme),
    migration(7, MigrationsList::_1stKissNovelDomainChange_1_org),
)

private fun SupportSQLiteDatabase.createSourceBindingTables() {
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `BookSource` (
            `bookUrl` TEXT NOT NULL,
            `sourceId` TEXT NOT NULL,
            `sourceBookUrl` TEXT NOT NULL,
            `priority` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            PRIMARY KEY(`bookUrl`, `sourceId`)
        )
        """.trimIndent()
    )
    execSQL(
        """
        CREATE TABLE IF NOT EXISTS `ChapterSource` (
            `chapterUrl` TEXT NOT NULL,
            `sourceId` TEXT NOT NULL,
            `sourceChapterUrl` TEXT NOT NULL,
            `priority` INTEGER NOT NULL,
            PRIMARY KEY(`chapterUrl`, `sourceId`)
        )
        """.trimIndent()
    )
}

internal fun migration(vi: Int, migrate: (SupportSQLiteDatabase) -> Unit) =
    object : Migration(vi, vi + 1) {
        override fun migrate(db: SupportSQLiteDatabase) = migrate(db)
    }