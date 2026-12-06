package com.github.kusl.matchthreekotlin.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Lenient on read so files from older and newer versions of the app keep loading. */
internal val StoreJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    explicitNulls = false
}

private object ProgressSerializer : Serializer<Progress> {
    override val defaultValue = Progress()

    override suspend fun readFrom(input: InputStream): Progress = try {
        StoreJson.decodeFromString(Progress.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Unreadable progress", e)
    } catch (e: IllegalArgumentException) {
        throw CorruptionException("Unreadable progress", e)
    }

    override suspend fun writeTo(t: Progress, output: OutputStream) {
        output.write(StoreJson.encodeToString(Progress.serializer(), t).encodeToByteArray())
    }
}

/** Progress and settings in `files/datastore/progress.json`, written atomically by DataStore. */
class ProgressRepository(context: Context, private val scope: CoroutineScope) {

    private val store: DataStore<Progress> = DataStoreFactory.create(
        serializer = ProgressSerializer,
        // A damaged file would otherwise make every read throw; start fresh instead.
        corruptionHandler = ReplaceFileCorruptionHandler { Progress() },
        scope = CoroutineScope(scope.coroutineContext + Dispatchers.IO),
        produceFile = { context.dataStoreFile("progress.json") },
    )

    /** Starts with defaults for the moment before the file has been read. */
    val state: StateFlow<Progress> = store.data.stateIn(scope, SharingStarted.Eagerly, Progress())

    fun edit(transform: (Progress) -> Progress) {
        scope.launch { store.updateData(transform) }
    }

    fun completeLevel(level: Int, stars: Int, byAutoplay: Boolean) {
        edit { it.completeLevel(level, stars, byAutoplay) }
    }

    fun reset() {
        // Keeps the look and the preferences; only levels and stars go.
        edit { Progress().copy(
            hintsEnabled = it.hintsEnabled,
            hapticsEnabled = it.hapticsEnabled,
            soundEnabled = it.soundEnabled,
            twistLimiterEnabled = it.twistLimiterEnabled,
            disableTimedChallenges = it.disableTimedChallenges,
            autoplayEffort = it.autoplayEffort,
            emojiPreset = it.emojiPreset,
            customEmojis = it.customEmojis,
            crateEmoji = it.crateEmoji,
            colorBombEmoji = it.colorBombEmoji,
            themeId = it.themeId,
        ) }
    }
}
