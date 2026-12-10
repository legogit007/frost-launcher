package app.frostlauncher.data.watchnext

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.media.tv.TvContract
import android.media.tv.TvContract.WatchNextPrograms
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import java.net.URISyntaxException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update

/** Something the user started watching in another app, as that app published it. */
data class WatchNextItem(
    val id: Long,
    val packageName: String,
    val title: String,
    val episodeTitle: String?,
    val seasonNumber: String?,
    val episodeNumber: String?,
    val posterUri: Uri?,
    val thumbnailUri: Uri?,
    /**
     * The show's title art (a transparent logo), when the app passes one in its resume intent.
     * Watch Next has no column for it; some apps send a logo URL as the `logo` extra.
     */
    val logoUri: Uri?,
    /** How to resume, as published by the app; null if it didn't supply one. */
    val intentUri: String?,
    /** Fraction watched, 0–1, or null if the app didn't report position and duration. */
    val progress: Float?,
    val lastEngagementMillis: Long,
    /** What it's about, as the app wrote it; up to about 256 characters. */
    val shortDescription: String? = null,
    /** A fuller description, when the app has more to say than [shortDescription]. */
    val longDescription: String? = null,
    /** Running time and how far in the user is, in milliseconds, as the app reported them. */
    val durationMillis: Long? = null,
    val positionMillis: Long? = null,
    /** "yyyy", "yyyy-MM-dd" or an ISO 8601 time, as the app published it. */
    val releaseDate: String? = null,
    /** Flattened [android.media.tv.TvContentRating]s, comma-separated. */
    val contentRating: String? = null,
    /** [android.media.tv.TvContract.Programs.Genres] values, encoded. */
    val canonicalGenres: String? = null,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    /** A [WatchNextPrograms] `TYPE_` value (movie, episode, …), or null if not given. */
    val programType: Int? = null,
    /** Identifiers found in the resume intent, for looking the show up. */
    val externalIds: ExternalIds = ExternalIds(),
)

/** Source of truth for Continue watching. */
interface WatchNextRepository {

    /**
     * Emits items most recently watched first, and again whenever any app updates them. Emits
     * an empty list while the launcher has no access.
     */
    fun getWatchNextStream(): Flow<List<WatchNextItem>>

    /**
     * Whether this TV keeps a Watch Next list at all: Android 8 and later with the system's TV
     * provider. Where it doesn't, there is nothing to ask permission for.
     */
    val isAvailable: Boolean get() = true

    /** Whether the user allowed the launcher to read Continue watching. */
    fun hasAccess(): Boolean

    /** Tells open streams to check access again, after the user answered the permission prompt. */
    fun onAccessChanged()

    /** The permission to ask the user for. */
    val accessPermission: String
}

/**
 * Reads the system Watch Next table through TvProvider.
 *
 * A sideloaded app can't hold `ACCESS_ALL_EPG_DATA`, but TvProvider also serves every row an app
 * marked searchable to callers holding the runtime permission `READ_TV_LISTINGS`, provided the
 * query carries no selection or sort order (TvProvider rejects both).
 *
 * The Watch Next table exists from Android 8 (API 26), and only where the TV ships TvProvider;
 * elsewhere (Android 7, some TVs without it) Continue watching stays empty.
 */
// Watch Next's column names are compile-time constants copied into the app, so naming them is
// safe on Android 7; the table itself is only touched from Android 8 (isAvailable).
@SuppressLint("InlinedApi")
@OptIn(ExperimentalCoroutinesApi::class)
class TvProviderWatchNextRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : WatchNextRepository {

    private val contentResolver: ContentResolver = context.contentResolver
    private val accessChecks = MutableStateFlow(0)

    override val accessPermission: String = READ_TV_LISTINGS

    override val isAvailable: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasTvProvider()
    }

    private fun hasTvProvider(): Boolean {
        val packageManager = context.packageManager
        val provider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveContentProvider(
                TvContract.AUTHORITY,
                PackageManager.ComponentInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveContentProvider(TvContract.AUTHORITY, 0)
        }
        return provider != null
    }

    override fun getWatchNextStream(): Flow<List<WatchNextItem>> = accessChecks
        .map { hasAccess() }
        .distinctUntilChanged()
        .flatMapLatest { allowed ->
            // The version check repeats hasAccess's, where lint can see it.
            if (!allowed || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                flowOf(emptyList())
            } else {
                tableChanges()
                    .onStart { emit(Unit) }
                    .conflate()
                    .map { queryItems() }
                    .flowOn(ioDispatcher)
            }
        }

    override fun hasAccess(): Boolean = isAvailable &&
        ContextCompat.checkSelfPermission(context, READ_TV_LISTINGS) ==
        PackageManager.PERMISSION_GRANTED

    override fun onAccessChanged() {
        accessChecks.update { it + 1 }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun queryItems(): List<WatchNextItem> = try {
        contentResolver.query(WatchNextPrograms.CONTENT_URI, projection, null, null, null)
            ?.use { cursor -> cursor.readItems() }
            .orEmpty()
            .sortedByDescending { it.lastEngagementMillis }
    } catch (e: SecurityException) {
        Log.w(TAG, "Watch Next not readable", e)
        emptyList()
    } catch (e: IllegalArgumentException) {
        // A TV provider without the Watch Next table rejects the URI as unknown.
        Log.w(TAG, "No Watch Next table", e)
        emptyList()
    }

    private fun Cursor.readItems(): List<WatchNextItem> = buildList {
        while (moveToNext()) {
            val title = string(WatchNextPrograms.COLUMN_TITLE) ?: continue
            val position = long(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS)
            val duration = long(WatchNextPrograms.COLUMN_DURATION_MILLIS)
            val intentUri = string(WatchNextPrograms.COLUMN_INTENT_URI)
            add(
                WatchNextItem(
                    id = long(WatchNextPrograms._ID) ?: continue,
                    packageName = string(WatchNextPrograms.COLUMN_PACKAGE_NAME) ?: continue,
                    title = title,
                    episodeTitle = string(WatchNextPrograms.COLUMN_EPISODE_TITLE),
                    seasonNumber = string(WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER),
                    episodeNumber = string(WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER),
                    posterUri = string(WatchNextPrograms.COLUMN_POSTER_ART_URI)?.toUri(),
                    thumbnailUri = string(WatchNextPrograms.COLUMN_THUMBNAIL_URI)?.toUri(),
                    logoUri = intentUri?.let(::logoFromIntent),
                    intentUri = intentUri,
                    progress = progress(position, duration),
                    lastEngagementMillis =
                        long(WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS) ?: 0L,
                    shortDescription = text(WatchNextPrograms.COLUMN_SHORT_DESCRIPTION),
                    longDescription = text(WatchNextPrograms.COLUMN_LONG_DESCRIPTION),
                    durationMillis = duration,
                    positionMillis = position,
                    releaseDate = text(WatchNextPrograms.COLUMN_RELEASE_DATE),
                    contentRating = text(WatchNextPrograms.COLUMN_CONTENT_RATING),
                    canonicalGenres = text(WatchNextPrograms.COLUMN_CANONICAL_GENRE),
                    videoWidth = long(WatchNextPrograms.COLUMN_VIDEO_WIDTH)?.toInt(),
                    videoHeight = long(WatchNextPrograms.COLUMN_VIDEO_HEIGHT)?.toInt(),
                    programType = long(WatchNextPrograms.COLUMN_TYPE)?.toInt(),
                    externalIds = intentUri?.let(::externalIdsFromIntent) ?: ExternalIds(),
                ),
            )
        }
    }

    /** Every string extra of an `intent:` URI, searched for identifiers ([externalIdsIn]). */
    private fun externalIdsFromIntent(intentUri: String): ExternalIds? {
        val extras = try {
            Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME).extras
        } catch (e: URISyntaxException) {
            null
        } catch (e: IllegalArgumentException) {
            // Typed extras such as `i.n=abc` throw NumberFormatException, not URISyntaxException.
            null
        } ?: return null
        val strings = extras.keySet().mapNotNull { key ->
            @Suppress("DEPRECATION") // Typed getters don't fit extras of unknown types.
            (extras.get(key) as? String)?.let { key to it }
        }
        return externalIdsIn(strings)
    }

    /** The `logo` string extra of an `intent:` URI, if it is a web image URL. */
    private fun logoFromIntent(intentUri: String): Uri? {
        val logo = try {
            Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME).getStringExtra(LOGO_EXTRA)
        } catch (e: URISyntaxException) {
            null
        } catch (e: IllegalArgumentException) {
            // Typed extras such as `i.n=abc` throw NumberFormatException, not URISyntaxException.
            null
        } ?: return null
        return logo.toUri().takeIf { it.scheme == "https" || it.scheme == "http" }
    }

    private fun progress(position: Long?, duration: Long?): Float? =
        if (position != null && duration != null && duration > 0) {
            (position.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            null
        }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun tableChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            contentResolver.registerContentObserver(WatchNextPrograms.CONTENT_URI, true, observer)
        } catch (e: SecurityException) {
            // Android 8+ refuses to watch a provider that isn't there: read once, then no updates.
            Log.w(TAG, "Can't watch Watch Next for changes", e)
            awaitClose()
            return@callbackFlow
        }
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }

    private fun Cursor.string(column: String): String? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

    /** A text column, or null if it is missing or blank. */
    private fun Cursor.text(column: String): String? = string(column)?.takeIf { it.isNotBlank() }

    private fun Cursor.long(column: String): Long? =
        getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)

    private companion object {
        const val TAG = "WatchNextRepository"

        /** The resume-intent extra some apps put their title art URL in. */
        const val LOGO_EXTRA = "logo"

        /** A public runtime permission without a constant in the SDK. */
        const val READ_TV_LISTINGS = "android.permission.READ_TV_LISTINGS"

        val projection = arrayOf(
            WatchNextPrograms._ID,
            WatchNextPrograms.COLUMN_PACKAGE_NAME,
            WatchNextPrograms.COLUMN_TITLE,
            WatchNextPrograms.COLUMN_EPISODE_TITLE,
            WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
            WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
            WatchNextPrograms.COLUMN_POSTER_ART_URI,
            WatchNextPrograms.COLUMN_THUMBNAIL_URI,
            WatchNextPrograms.COLUMN_INTENT_URI,
            WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
            WatchNextPrograms.COLUMN_DURATION_MILLIS,
            WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
            WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
            WatchNextPrograms.COLUMN_LONG_DESCRIPTION,
            WatchNextPrograms.COLUMN_RELEASE_DATE,
            WatchNextPrograms.COLUMN_CONTENT_RATING,
            WatchNextPrograms.COLUMN_CANONICAL_GENRE,
            WatchNextPrograms.COLUMN_VIDEO_WIDTH,
            WatchNextPrograms.COLUMN_VIDEO_HEIGHT,
            WatchNextPrograms.COLUMN_TYPE,
        )
    }
}
