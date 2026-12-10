package app.frostlauncher.data.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Photos the user picked for the wallpaper and the profile picture. */
interface PhotoStore {

    /** Where the photo for [kind] is kept; the file may not exist. */
    fun file(kind: PhotoKind): File

    /**
     * Copies the photo at [source] (a content URI from a picker) into the app's own files, so it
     * stays available after the picker's permission ends.
     *
     * @return false if it couldn't be read.
     */
    suspend fun save(kind: PhotoKind, source: Uri): Boolean

    suspend fun delete(kind: PhotoKind)
}

enum class PhotoKind(val fileName: String) {
    Wallpaper("wallpaper"),
    Avatar("avatar"),
}

/** Keeps photos in a private folder. Nothing leaves the device. */
class FilePhotoStore(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PhotoStore {

    private val folder: File get() = File(context.filesDir, FOLDER).apply { mkdirs() }

    override fun file(kind: PhotoKind): File = File(folder, kind.fileName)

    override suspend fun save(kind: PhotoKind, source: Uri): Boolean = withContext(ioDispatcher) {
        val target = file(kind)
        val partial = File(folder, "${kind.fileName}.partial")
        try {
            val input = context.contentResolver.openInputStream(source) ?: return@withContext false
            input.use { stream -> partial.outputStream().use { stream.copyTo(it) } }
            partial.renameTo(target)
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't copy picked photo", e)
            partial.delete()
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to picked photo", e)
            partial.delete()
            false
        }
    }

    override suspend fun delete(kind: PhotoKind) {
        withContext(ioDispatcher) { file(kind).delete() }
    }

    private companion object {
        const val TAG = "PhotoStore"
        const val FOLDER = "photos"
    }
}
