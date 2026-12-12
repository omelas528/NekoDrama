package app.nekodrama

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Dao
interface Library {
    @Query("SELECT * FROM Title ORDER BY updated DESC")
    fun observe(): Flow<List<Title>>
    @Upsert suspend fun put(item: Title)
    @Delete suspend fun delete(item: Title)
    @Query("UPDATE Title SET position=0, duration=0")
    suspend fun clearProgress()
}

@Database(entities = [Title::class], version = 1, exportSchema = false)
abstract class DatabaseStore : RoomDatabase() {
    abstract fun library(): Library
}

private val Context.preferences by preferencesDataStore("settings")
val showSamples = booleanPreferencesKey("samples")
val autoResume = booleanPreferencesKey("resume")
val captions = booleanPreferencesKey("captions")
val tvMode = booleanPreferencesKey("tv")
val seekSeconds = intPreferencesKey("seek_seconds")
val textScale = intPreferencesKey("subtitle_scale")
val captionBox = booleanPreferencesKey("subtitle_box")
val autoLandscape = booleanPreferencesKey("auto_landscape")

class Store(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, DatabaseStore::class.java, "library.db").build()
    private val dao = db.library()
    private val settings = app.preferences
    val options = settings.data
    val rows = dao.observe()
    fun number(key: Preferences.Key<Int>, value: Int) {
        viewModelScope.launch { settings.edit { it[key] = value } }
    }
    fun toggle(key: Preferences.Key<Boolean>, value: Boolean) {
        viewModelScope.launch { settings.edit { it[key] = value } }
    }
    fun save(item: Title) {
        viewModelScope.launch { dao.put(item.copy(updated = System.currentTimeMillis())) }
    }
    fun remove(item: Title) { viewModelScope.launch { dao.delete(item) } }
    fun clear() { viewModelScope.launch { dao.clearProgress() } }
    override fun onCleared() { db.close() }
}

val bufferMode = intPreferencesKey("buffer")
val captionColor = intPreferencesKey("caption_color")
val captionPosition = intPreferencesKey("caption_position")
val captionOutline = booleanPreferencesKey("caption_outline")
