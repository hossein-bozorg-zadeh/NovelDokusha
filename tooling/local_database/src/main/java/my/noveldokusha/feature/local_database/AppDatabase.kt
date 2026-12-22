package my.noveldokusha.feature.local_database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.noveldokusha.feature.local_database.DAOs.BookSourceDao
import my.noveldokusha.feature.local_database.DAOs.ChapterBodyDao
import my.noveldokusha.feature.local_database.DAOs.ChapterDao
import my.noveldokusha.feature.local_database.DAOs.ChapterSourceDao
import my.noveldokusha.feature.local_database.DAOs.LibraryDao
import my.noveldokusha.feature.local_database.tables.Book
import my.noveldokusha.feature.local_database.tables.BookSource
import my.noveldokusha.feature.local_database.tables.Chapter
import my.noveldokusha.feature.local_database.tables.ChapterBody
import my.noveldokusha.feature.local_database.tables.ChapterSource
import java.io.InputStream


interface AppDatabase {
    fun libraryDao(): LibraryDao
    fun chapterDao(): ChapterDao
    fun chapterBodyDao(): ChapterBodyDao
    fun bookSourceDao(): BookSourceDao
    fun chapterSourceDao(): ChapterSourceDao
    val name: String

    fun closeDatabase()
    fun clearDatabase()
    suspend fun vacuum()

    /**
     * Flushes pending write-ahead-log frames into the main database file so
     * copying the file produces a complete, consistent snapshot.
     */
    suspend fun checkpoint()

    /**
     * Execute the whole database calls as an atomic operation
     */
    suspend fun <T> transaction(block: suspend () -> T): T

    companion object {
        fun createRoom(ctx: Context, name: String): AppDatabase = Room
            .databaseBuilder(ctx, AppRoomDatabase::class.java, name)
            .addMigrations(*databaseMigrations())
            .build()
            .also { it.name = name }

        fun createRoomFromStream(
            ctx: Context,
            name: String,
            inputStream: InputStream
        ): AppDatabase = Room
            .databaseBuilder(ctx, AppRoomDatabase::class.java, name)
            .addMigrations(*databaseMigrations())
            .createFromInputStream { inputStream }
            .build()
            .also { it.name = name }
    }
}


@Database(
    entities = [
        Book::class,
        Chapter::class,
        ChapterBody::class,
        BookSource::class,
        ChapterSource::class,
    ],
    version = 6,
    exportSchema = false
)
internal abstract class AppRoomDatabase : RoomDatabase(), AppDatabase {
    abstract override fun libraryDao(): LibraryDao
    abstract override fun chapterDao(): ChapterDao
    abstract override fun chapterBodyDao(): ChapterBodyDao
    abstract override fun bookSourceDao(): BookSourceDao
    abstract override fun chapterSourceDao(): ChapterSourceDao

    override lateinit var name: String

    override suspend fun <T> transaction(block: suspend () -> T): T = withTransaction(block)

    override fun closeDatabase() {
        close()
    }

    override fun clearDatabase() {
        clearAllTables()
    }

    override suspend fun vacuum() {
        withContext(Dispatchers.IO) { openHelper.writableDatabase.execSQL("VACUUM") }
    }

    override suspend fun checkpoint() = withContext(Dispatchers.IO) {
        // A read-only reader or concurrent writer can make FULL checkpoint
        // report busy; retry briefly before giving up so backups stay complete.
        var attempts = 0
        while (true) {
            val busy = openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(FULL)")
                .use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            if (busy == 0) break
            attempts++
            if (attempts >= 10) {
                error("Database is busy, could not checkpoint before backup")
            }
            kotlinx.coroutines.delay(100)
        }
    }
}
