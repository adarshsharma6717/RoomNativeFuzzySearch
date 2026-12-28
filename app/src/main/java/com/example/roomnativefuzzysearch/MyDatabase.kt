package com.example.roomnativefuzzysearch

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomRawQuery
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlinx.coroutines.Dispatchers

/** File name of the pre-populated 111,199-word English SQLite dictionary stored in `assets/`. */
const val DATABASE_NAME = "dictionary.sqlite"

/**
 * Maps a row in the bundled `entries` table.
 * Indexed on [word] (`index_entries_word`) for fast alphabetical paging and prefix lookups.
 */
@Entity(
    tableName = "entries",
    indices = [Index(value = ["word"], name = "index_entries_word")]
)
data class WordEntry(
    @PrimaryKey val id: Long,
    val word: String,
    val wordtype: String,
    val definition: String
)

/**
 * Room DAO returning Paging 3 [PagingSource]s so large result sets stream incrementally.
 */
@Dao
interface WordDao {
    @Query("SELECT * FROM entries ORDER BY word ASC, id ASC")
    fun getAllWords(): PagingSource<Int, WordEntry>

    /** Executes parameterized SQL queries that invoke the native C `levenshtein(word, ?)` UDF. */
    @RawQuery(observedEntities = [WordEntry::class])
    fun searchWords(query: RoomRawQuery): PagingSource<Int, WordEntry>
}

@Database(entities = [WordEntry::class], version = 1, exportSchema = false)
abstract class MyDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao

    companion object {
        @Volatile
        private var instance: MyDatabase? = null

        fun getInstance(context: Context): MyDatabase =
            instance ?: synchronized(this) {
                instance ?: provideMyDatabase(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * Builds [MyDatabase] backed by AndroidX's [BundledSQLiteDriver] instead of the platform SQLite,
 * allowing us to load `libLavenshtein.so` (`sqlite3_extension_init`) on every connection.
 *
 * Also atomically copies `assets/dictionary.sqlite` to internal database storage on first open.
 */
fun provideMyDatabase(context: Context): MyDatabase {
    val appContext = context.applicationContext
    System.loadLibrary("Lavenshtein")
    val extPath = File(appContext.applicationInfo.nativeLibraryDir, "libLavenshtein.so")
        .takeIf { it.exists() }?.absolutePath ?: "libLavenshtein.so"

    val bundledDriver = BundledSQLiteDriver().apply {
        addExtension(extPath, "sqlite3_extension_init")
    }

    // Room's `createFromAsset` does not support custom SQLiteDriver instances directly,
    // so we materialize the asset atomically via a `.tmp` file before delegating to BundledSQLiteDriver.
    val driver = object : SQLiteDriver by bundledDriver {
        override fun open(fileName: String): SQLiteConnection {
            synchronized(MyDatabase::class.java) {
                val dbFile = File(fileName)
                if (!dbFile.exists() || dbFile.length() == 0L) {
                    dbFile.parentFile?.mkdirs()
                    val tmpFile = File("$fileName.tmp")
                    appContext.assets.open(DATABASE_NAME).use { input ->
                        tmpFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!tmpFile.renameTo(dbFile)) {
                        tmpFile.copyTo(dbFile, overwrite = true)
                        tmpFile.delete()
                    }
                }
            }
            return bundledDriver.open(fileName)
        }
    }

    val dbPath = appContext.getDatabasePath(DATABASE_NAME).absolutePath
    return Room.databaseBuilder<MyDatabase>(appContext, dbPath)
        .setDriver(driver)
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}

/**
 * Builds a parameterized [RoomRawQuery] combining prefix matching with native C `levenshtein`:
 * - **1–2 chars**: fast indexed `LIKE 'q%'` prefix lookup (edit distance on 1–2 chars is noisy).
 * - **3+ chars**: matches prefix OR words within length `[len - maxDist, len + maxDist]` whose
 *   `levenshtein(word, query) <= maxDist` (distance 1 for 3-letter queries, 2 for 4+ letters),
 *   ranked Exact (0) -> Prefix (1) -> Fuzzy edit distance (2).
 */
fun buildFuzzySearchQuery(rawInput: String): RoomRawQuery {
    val query = rawInput.trim().lowercase()
    val prefixPattern = buildString {
        for (ch in query) {
            if (ch == '\\' || ch == '%' || ch == '_') append('\\')
            append(ch)
        }
        append('%')
    }

    if (query.length < 3) {
        return RoomRawQuery(
            sql = """
                SELECT * FROM entries
                WHERE word LIKE ? ESCAPE '\'
                ORDER BY CASE WHEN word = ? THEN 0 ELSE 1 END, word ASC, id ASC
            """.trimIndent(),
            onBindStatement = { stmt ->
                stmt.bindText(1, prefixPattern)
                stmt.bindText(2, query)
            }
        )
    }

    val maxDistance = if (query.length == 3) 1L else 2L
    val minLength = (query.length - maxDistance).coerceAtLeast(1L)
    val maxLength = query.length + maxDistance

    return RoomRawQuery(
        sql = """
            SELECT * FROM entries
            WHERE word LIKE ? ESCAPE '\'
               OR (LENGTH(word) BETWEEN ? AND ? AND levenshtein(word, ?) <= ?)
            ORDER BY
                CASE
                    WHEN word = ? THEN 0
                    WHEN word LIKE ? ESCAPE '\' THEN 1
                    ELSE 2
                END,
                levenshtein(word, ?) ASC,
                word ASC,
                id ASC
        """.trimIndent(),
        onBindStatement = { stmt ->
            stmt.bindText(1, prefixPattern)
            stmt.bindLong(2, minLength)
            stmt.bindLong(3, maxLength)
            stmt.bindText(4, query)
            stmt.bindLong(5, maxDistance)
            stmt.bindText(6, query)
            stmt.bindText(7, prefixPattern)
            stmt.bindText(8, query)
        }
    )
}
