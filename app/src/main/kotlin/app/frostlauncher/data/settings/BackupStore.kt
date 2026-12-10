package app.frostlauncher.data.settings

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.IOException
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A backup file the launcher can restore. */
data class BackupFile(val uri: Uri, val name: String, val modifiedMillis: Long)

/** Saves and finds backup files. */
interface BackupStore {

    /** Saves [content] as a new backup; returns where it went (for display), or null on failure. */
    suspend fun save(content: String): String?

    /** Backups this app can see, newest first. */
    suspend fun list(): List<BackupFile>

    /** The text of the backup at [uri], or null if it can't be read. */
    suspend fun read(uri: Uri): String?
}

/**
 * Keeps backups in the shared Downloads folder (`Download/Frost Launcher`), where they survive an
 * uninstall and a file manager or a computer can copy them. Many TVs have no document picker, so
 * the launcher lists its own backups itself. Writing through MediaStore needs no permission.
 *
 * Android only shows an app the Downloads files it created, so after a reinstall older backups
 * must be opened with a document picker, where the device has one.
 */
class DownloadsBackupStore(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackupStore {

    private val resolver get() = context.contentResolver

    /** Android 10 added the Downloads collection; before that, backups aren't available. */
    private val collection: Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        } else {
            null
        }

    override suspend fun save(content: String): String? = withContext(ioDispatcher) {
        if (collection == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext null
        }
        // Reads the zone each time, so a time zone change shows in the next file name.
        val time = LocalDateTime.now(clock.withZone(ZoneId.systemDefault()))
        val name = "$FILE_PREFIX${time.format(FILE_TIME)}.json"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(collection, values)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Downloads unavailable", e)
            null
        } ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                ?: throw IOException("No output stream")
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            "$RELATIVE_PATH$name"
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't write backup", e)
            resolver.delete(uri, null, null)
            null
        }
    }

    override suspend fun list(): List<BackupFile> = withContext(ioDispatcher) {
        if (collection == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext emptyList()
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val args = arrayOf(RELATIVE_PATH, "$FILE_PREFIX%")
        val order = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        try {
            resolver.query(collection, projection, selection, args, order)?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val modified = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            BackupFile(
                                uri = Uri.withAppendedPath(
                                    collection,
                                    cursor.getLong(id).toString(),
                                ),
                                name = cursor.getString(name),
                                modifiedMillis = cursor.getLong(modified) * MILLIS_PER_SECOND,
                            ),
                        )
                    }
                }
            }.orEmpty()
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't list backups", e)
            emptyList()
        }
    }

    override suspend fun read(uri: Uri): String? = withContext(ioDispatcher) {
        try {
            resolver.openInputStream(uri)?.use { stream ->
                // Reads one character past the limit, never the whole of a huge file.
                val buffer = CharArray(MAX_BACKUP_CHARS + 1)
                val reader = stream.bufferedReader()
                var length = 0
                while (length < buffer.size) {
                    val read = reader.read(buffer, length, buffer.size - length)
                    if (read < 0) break
                    length += read
                }
                String(buffer, 0, length).takeIf { length <= MAX_BACKUP_CHARS }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't read backup", e)
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to backup", e)
            null
        }
    }

    private companion object {
        const val TAG = "BackupStore"
        const val FILE_PREFIX = "frost-backup-"
        const val MIME_TYPE = "application/json"
        val RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/Frost Launcher/"
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        const val MILLIS_PER_SECOND = 1_000L

        /** Far more than any real backup; guards against opening an unrelated huge file. */
        const val MAX_BACKUP_CHARS = 1_000_000
    }
}
