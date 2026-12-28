package com.lucklistener.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction

@Entity(tableName = "library_tracks")
data class LibraryTrackEntity(
    @PrimaryKey val mediaId: Long,
    val title: String,
    val artist: String,
    val contentUri: String,
    val durationMs: Long = 0L,
    val isFavourite: Boolean = false,
    val lastScannedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val playlistId: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "mediaId"],
    indices = [Index("mediaId")]
)
data class PlaylistTrackEntity(val playlistId: Long, val mediaId: Long, val position: Int)

@Entity(tableName = "listening_history", indices = [Index("playedAt")])
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val historyId: Long = 0,
    val mediaId: Long,
    val title: String,
    val artist: String,
    val playedAt: Long = System.currentTimeMillis()
)

@Dao
interface LibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<LibraryTrackEntity>)

    @Query("SELECT * FROM library_tracks ORDER BY title COLLATE NOCASE")
    suspend fun getTracks(): List<LibraryTrackEntity>

    @Query("UPDATE library_tracks SET isFavourite = :favourite WHERE mediaId = :mediaId")
    suspend fun setFavourite(mediaId: Long, favourite: Boolean)

    @Insert
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getPlaylists(): List<PlaylistEntity>

    @Query("UPDATE playlists SET name = :name WHERE playlistId = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deletePlaylistTracks(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTrackToPlaylist(track: PlaylistTrackEntity)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position")
    suspend fun getPlaylistTracks(playlistId: Long): List<PlaylistTrackEntity>

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getNextPlaylistPosition(playlistId: Long): Int

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, mediaId: Long)

    @Insert
    suspend fun addHistory(entry: ListeningHistoryEntity)

    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int = 100): List<ListeningHistoryEntity>

    @Query("DELETE FROM listening_history")
    suspend fun clearHistory()
}

@Database(
    entities = [
        LibraryTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        ListeningHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        @Volatile private var INSTANCE: LibraryDatabase? = null

        fun getInstance(context: Context): LibraryDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LibraryDatabase::class.java,
                    "lucky_listener.db"
                ).build().also { INSTANCE = it }
            }
    }
}
