package com.lunatide.app.data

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

/** Data lagu online yang pernah diputar atau disimpan, supaya playlist dan suka tetap terbaca. */
@Entity(tableName = "saved_tracks")
data class SavedTrack(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artwork: String?,
    val durationMs: Long,
) {
    fun toTrack() = Track(
        id = id, title = title, mood = Mood.TENANG, artist = artist,
        seed = id.hashCode() and 0x7fffffff, uri = if (id.startsWith("yt:")) id else "audius:${id.removePrefix("au:")}",
        localDurationMs = durationMs, artwork = artwork,
    )

    companion object {
        fun from(t: Track) = SavedTrack(t.id, t.title, t.artist, t.artwork, t.localDurationMs)
    }
}

@Dao
interface SavedTrackDao {
    @Query("SELECT * FROM saved_tracks")
    suspend fun all(): List<SavedTrack>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: SavedTrack)
}

@Database(entities = [SavedTrack::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun savedTracks(): SavedTrackDao

    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "lunatide.db").build().also { instance = it }
        }
    }
}
