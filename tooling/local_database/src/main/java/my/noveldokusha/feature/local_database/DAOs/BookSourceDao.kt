package my.noveldokusha.feature.local_database.DAOs

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import my.noveldokusha.feature.local_database.tables.BookSource

@Dao
interface BookSourceDao {
    @Query("SELECT * FROM BookSource WHERE bookUrl = :bookUrl ORDER BY priority ASC")
    suspend fun getForBook(bookUrl: String): List<BookSource>

    @Query("SELECT * FROM BookSource WHERE bookUrl = :bookUrl ORDER BY priority ASC")
    fun getForBookFlow(bookUrl: String): Flow<List<BookSource>>

    @Query("SELECT * FROM BookSource WHERE bookUrl = :bookUrl AND sourceId = :sourceId LIMIT 1")
    suspend fun get(bookUrl: String, sourceId: String): BookSource?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(source: BookSource)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(sources: List<BookSource>)

    @Query("DELETE FROM BookSource WHERE bookUrl = :bookUrl")
    suspend fun removeForBook(bookUrl: String)

    @Query("DELETE FROM BookSource WHERE bookUrl NOT IN (SELECT url FROM Book)")
    suspend fun removeOrphans()
}
