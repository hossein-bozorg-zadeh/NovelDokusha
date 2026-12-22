package my.noveldokusha.feature.local_database.DAOs

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import my.noveldokusha.feature.local_database.tables.ChapterSource

@Dao
interface ChapterSourceDao {
    @Query("SELECT * FROM ChapterSource WHERE chapterUrl = :chapterUrl ORDER BY priority ASC")
    suspend fun getForChapter(chapterUrl: String): List<ChapterSource>

    @Query("SELECT * FROM ChapterSource WHERE chapterUrl = :chapterUrl AND sourceId = :sourceId LIMIT 1")
    suspend fun get(chapterUrl: String, sourceId: String): ChapterSource?

    @Query("SELECT * FROM ChapterSource WHERE chapterUrl IN (:chapterUrls)")
    suspend fun getForChapters(chapterUrls: List<String>): List<ChapterSource>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(sources: List<ChapterSource>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(source: ChapterSource)

    @Query("DELETE FROM ChapterSource WHERE chapterUrl IN (SELECT url FROM Chapter WHERE bookUrl = :bookUrl)")
    suspend fun removeForBook(bookUrl: String)

    @Query(
        "DELETE FROM ChapterSource WHERE sourceId = :sourceId " +
            "AND chapterUrl IN (SELECT url FROM Chapter WHERE bookUrl = :bookUrl)"
    )
    suspend fun removeForBookAndSource(bookUrl: String, sourceId: String)

    @Query("DELETE FROM ChapterSource WHERE chapterUrl NOT IN (SELECT url FROM Chapter)")
    suspend fun removeOrphans()
}
