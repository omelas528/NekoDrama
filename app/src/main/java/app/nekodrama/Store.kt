package app.nekodrama

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Dao
interface Library {
    @Query("SELECT * FROM Repository") fun repositories(): Flow<List<Repository>>
    @Query("SELECT * FROM Installed") fun installed(): Flow<List<Installed>>
    @Query("SELECT * FROM Watch") fun watches(): Flow<List<Watch>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun approve(repo: Repository)
    @Delete suspend fun forget(repo: Repository)
    @Upsert suspend fun install(record: Installed)
    @Delete suspend fun uninstall(record: Installed)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun importWatch(item: Watch)
    @Upsert suspend fun watch(watch: Watch)
    @Delete suspend fun unwatch(watch: Watch)
    @Query("SELECT * FROM Title ORDER BY updated DESC")
    fun observe(): Flow<List<Title>>
    @Query("SELECT * FROM Title") suspend fun snapshotRows(): List<Title>
    @Upsert suspend fun put(item: Title)
    @Delete suspend fun delete(item: Title)
    @Query("UPDATE Title SET position=0, duration=0, watched=0, hidden=0")
    suspend fun clearProgress()
}

val upgradeSql = listOf(
    "CREATE TABLE Repository (url TEXT NOT NULL PRIMARY KEY, fingerprint TEXT NOT NULL)",
    "CREATE TABLE Installed (id TEXT NOT NULL PRIMARY KEY, origin TEXT NOT NULL, document TEXT NOT NULL, enabled INTEGER NOT NULL)",
    "CREATE TABLE Watch (id INTEGER NOT NULL PRIMARY KEY, json TEXT NOT NULL)"
)
val upgrade = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) { upgradeSql.forEach { db.execSQL(it) } }
}

val cinemaSql = listOf("watched", "hidden").map { "ALTER TABLE Title ADD COLUMN $it INTEGER NOT NULL DEFAULT 0" }
val cinemaUpgrade = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) { cinemaSql.forEach { db.execSQL(it) } }
}

@Database(entities = [Title::class, Repository::class, Installed::class, Watch::class], version = 3, exportSchema = false)
abstract class DatabaseStore : RoomDatabase() {
    abstract fun library(): Library
}

private val Context.preferences by preferencesDataStore("settings")
val showSamples = booleanPreferencesKey("samples")
val autoResume = booleanPreferencesKey("resume")
val captions = booleanPreferencesKey("captions")
val seekSeconds = intPreferencesKey("seek_seconds")
val textScale = intPreferencesKey("subtitle_scale")
val captionBox = booleanPreferencesKey("subtitle_box")
val autoLandscape = booleanPreferencesKey("auto_landscape")

class Store(app: Application) : AndroidViewModel(app) {
    private val db = Room.databaseBuilder(app, DatabaseStore::class.java, "library.db").addMigrations(upgrade, cinemaUpgrade).build()
    private val dao = db.library()
    private val writes = kotlinx.coroutines.channels.Channel<suspend () -> Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    init {
        viewModelScope.launch { for (write in writes) write() }
    }
    private val settings = app.preferences
    val options = settings.data
    val rows = dao.observe()
    val repositories = dao.repositories()
    val installed = dao.installed()
    val watches = dao.watches()
    val verified = combine(repositories, installed) { repos, records ->
        records.mapNotNull { record ->
            val repo = repos.find { it.url == record.origin } ?: return@mapNotNull null
            runCatching {
                verifyIndex(record.document, repo.fingerprint).packs.single { it.id == record.id }
            }.getOrNull()
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun approve(repo: Repository) { viewModelScope.launch { dao.approve(repo) } }
    fun forget(repo: Repository) { viewModelScope.launch { dao.forget(repo) } }
    fun install(record: Installed) { viewModelScope.launch { dao.install(record) } }
    fun uninstall(record: Installed) { viewModelScope.launch { dao.uninstall(record) } }
    suspend fun importWatch(item: Watch) = dao.importWatch(item)
    fun watch(item: Watch, add: Boolean) { viewModelScope.launch { if (add) dao.watch(item) else dao.unwatch(item) } }
    val downloads = Downloads(app, viewModelScope)
    fun photo(uri: String?) {
        viewModelScope.launch {
            var old: String? = null
            settings.edit {
                old = it[picture]
                if (uri == null) it.remove(picture) else it[picture] = uri
            }
            old?.takeIf { it != uri }?.let {
                val app = getApplication<Application>()
                val previous = android.net.Uri.parse(it)
                if (previous.scheme == "file") {
                    val name = previous.lastPathSegment.orEmpty()
                    if (name.matches(Regex("avatar-[0-9a-f-]+[.]jpg"))) java.io.File(app.filesDir,name).delete()
                } else runCatching { app.contentResolver.releasePersistableUriPermission(
                    previous, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
        }
    }
    suspend fun exportData(): org.json.JSONObject {
        val p = options.first()
        val doc = snapshot(p, rows.first(), watches.first())
        val uri = p[picture]?.let { android.net.Uri.parse(it) }
        val filename = uri?.lastPathSegment.orEmpty()
        if (uri?.scheme == "file" && filename.matches(Regex("avatar-[0-9a-f-]+[.]jpg"))) {
            val file = java.io.File(getApplication<Application>().filesDir,filename)
            if (file.length() in 1..1048576)
                doc.put("avatar",android.util.Base64.encodeToString(file.readBytes(),android.util.Base64.NO_WRAP))
        }
        return doc
    }
    suspend fun mergeData(data: org.json.JSONObject, includeSettings: Boolean) {
        val values = data.getJSONObject("preferences")
        if (includeSettings) applyPortable(mutablePreferencesOf(), values)
        val photo = if (includeSettings && data.has("avatar")) {
            val encoded = data.getString("avatar")
            require(encoded.length <= 1400000)
            val bytes = android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            require(bounds.outMimeType == "image/jpeg" && bounds.outWidth in 1..512 && bounds.outHeight in 1..512)
            val bitmap = requireNotNull(android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size))
            val file = java.io.File(getApplication<Application>().filesDir,"avatar-${java.util.UUID.randomUUID()}.jpg")
            file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,88,it)) }
            android.net.Uri.fromFile(file).toString()
        } else null
        val progress = data.getJSONObject("progress")
        val shows = data.getJSONArray("watchlist").objects().map {
            val drama = Drama(it)
            require(drama.id > 0)
            Watch(drama.id, it.toString())
        }
        db.withTransaction {
            shows.forEach { dao.importWatch(it) }
            dao.snapshotRows().forEach { local ->
                progress.optJSONObject(progressId(local))?.let { remote ->
                    val merged = mergeProgress(local, remote)
                    if (local != merged) dao.put(merged)
                }
            }
        }
        settings.edit {
            if (includeSettings) applyPortable(it, values)
            if (photo != null) it[picture] = photo
            it[lastMerge] = System.currentTimeMillis()
        }
    }
    fun saveSection(section: String, snapshot: Preferences) {
        viewModelScope.launch { settings.edit { mergeSection(it, snapshot, section) } }
    }
    fun name(value: String) {
        viewModelScope.launch { settings.edit { it[profileName] = value.trim().take(40) } }
    }
    fun filter(value: Filters) {
        viewModelScope.launch { settings.edit { it[filterKey] = value.encode() } }
    }
    fun apply(choices:List<Advice>) { viewModelScope.launch { settings.edit { applyAdvice(it,choices) } } }
    fun restore() { viewModelScope.launch { settings.edit { restoreAdvice(it) } } }
    fun number(key: Preferences.Key<Int>, value: Int) {
        viewModelScope.launch { settings.edit { it[key] = value } }
    }
    fun toggle(key: Preferences.Key<Boolean>, value: Boolean) {
        viewModelScope.launch { settings.edit { it[key] = value } }
    }
    fun save(item: Title) {
        writes.trySend { dao.put(item.copy(updated = System.currentTimeMillis())) }
    }
    fun remove(item: Title) { writes.trySend { dao.delete(item) } }
    fun clear() { writes.trySend { dao.clearProgress() } }
    override fun onCleared() { db.close() }
}

val bufferMode = intPreferencesKey("buffer")
val captionColor = intPreferencesKey("caption_color")
val captionPosition = intPreferencesKey("caption_position")
val captionOutline = booleanPreferencesKey("caption_outline")
