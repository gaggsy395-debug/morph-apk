package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.core.firebase.configureAppCheck
import com.example.core.firebase.ensureFirebaseAppInitialized
import com.example.core.firebase.lastFirebaseInitError
import com.example.domain.models.Song
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiPlaylistRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val STRUCTURED_MAX_OUTPUT_TOKENS = 8192

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiPlaylistRepository(
    private val appContext: Context
) {

    private val genreBatchSchema = Schema.obj(
        properties = mapOf(
            "genres" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Clean genre playlist name, e.g. Indie, Hip-Hop, Ambient, Pop, Lo-Fi"),
                        "trackKeys" to Schema.array(
                            items = Schema.string(),
                            description = "Exact short track keys from the input belonging to this genre"
                        )
                    )
                ),
                description = "Cohesive genre groups covering the supplied tracks"
            )
        )
    )

    private val moodPlaylistSchema = Schema.obj(
        properties = mapOf(
            "playlistName" to Schema.string(description = "Short, evocative playlist title (2-4 words) matching the mood"),
            "description" to Schema.string(description = "One short sentence describing the vibe"),
            "trackKeys" to Schema.array(
                items = Schema.string(),
                description = "Ordered exact short track keys from the input that best fit the mood"
            )
        ),
        optionalProperties = listOf("description")
    )

    private val genreSystemInstruction = content {
        text(
            "You are a careful music librarian. Classify the provided local tracks into broad, " +
                "clean, cohesive music genres (prefer 3 to 8 useful genres per batch, avoid overly " +
                "obscure one-song genres when a broader genre fits well). Assign every track key " +
                "to its single best-matching genre using existing tag hints when helpful. " +
                "Only use exact track keys from the input list and never invent keys."
        )
    }

    private val moodSystemInstruction = content {
        text(
            "You are a thoughtful music curator. Given a listener's mood prompt and a list of " +
                "tracks with title, artist, album, optional genre tag, and duration, pick the songs " +
                "that genuinely match the requested mood and order them smoothly for listening. " +
                "Only return exact track keys from the input list. If no tracks reasonably fit the " +
                "mood, return an empty trackKeys array."
        )
    }

    private fun requireFirebaseApp(): FirebaseApp {
        val app = ensureFirebaseAppInitialized(appContext)
            ?: throw IllegalStateException(
                lastFirebaseInitError
                    ?: "Firebase is not initialized. Please rebuild the app with google-services.json."
            )
        configureAppCheck(appContext, null)
        return app
    }

    private fun createGenreModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(app = requireFirebaseApp()).generativeModel(
            modelName = modelName,
            systemInstruction = genreSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = genreBatchSchema
                maxOutputTokens = STRUCTURED_MAX_OUTPUT_TOKENS
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createMoodModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(app = requireFirebaseApp()).generativeModel(
            modelName = modelName,
            systemInstruction = moodSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = moodPlaylistSchema
                maxOutputTokens = STRUCTURED_MAX_OUTPUT_TOKENS
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryGenreModel by lazy {
        // gemini-4-hydrogen rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createGenreModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackGenreModel by lazy {
        createGenreModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryMoodModel by lazy {
        createMoodModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackMoodModel by lazy {
        createMoodModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        buffer.toString()
    }

    /**
     * Sorts the supplied library songs by genre in compact metadata-only batches.
     * Invokes [onBatchCompleted] after each batch so completed playlists can be saved
     * immediately and progress updates stay live.
     */
    suspend fun sortLibraryByGenre(
        songs: List<Song>,
        onProgress: (GenreSortProgress) -> Unit,
        onBatchCompleted: suspend (Map<String, List<String>>) -> Unit
    ) {
        val inputs = AiPlaylistPlanner.toMetadataInputs(songs)
        val batches = AiPlaylistPlanner.chunkTracks(inputs, AiPlaylistPlanner.GENRE_BATCH_SIZE)
        if (batches.isEmpty()) return

        var completedTracks = 0
        batches.forEachIndexed { batchIdx, batch ->
            currentCoroutineContext().ensureActive()
            onProgress(
                GenreSortProgress(
                    completedTracks = completedTracks,
                    totalTracks = inputs.size,
                    currentBatch = batchIdx + 1,
                    totalBatches = batches.size
                )
            )

            val keyToSongId = batch.associate { it.key to it.songId }
            val prompt = buildString {
                appendLine("Group every track below into cohesive music genre playlists.")
                appendLine("Format: key | title — artist | optional album | optional tag | optional duration")
                appendLine()
                batch.forEach { appendLine(AiPlaylistPlanner.formatCompactTrackLine(it)) }
            }

            val jsonText = streamJson(primaryGenreModel, fallbackGenreModel, prompt)
            if (jsonText.isBlank()) {
                throw IllegalStateException("AI returned an empty genre response.")
            }

            val rawBuckets = parseGenreBucketsJson(jsonText)
            val validated = AiPlaylistPlanner.validateAndGroupGenreBuckets(rawBuckets, keyToSongId)
            if (validated.isNotEmpty()) {
                onBatchCompleted(validated)
            }

            completedTracks += batch.size
            onProgress(
                GenreSortProgress(
                    completedTracks = completedTracks,
                    totalTracks = inputs.size,
                    currentBatch = batchIdx + 1,
                    totalBatches = batches.size
                )
            )
        }
    }

    /**
     * Creates a mood-matched playlist from the user's library metadata using Gemini.
     * Automatically batches very large libraries so free-tier token budgets stay safe.
     */
    suspend fun createMoodPlaylist(
        moodPrompt: String,
        songs: List<Song>
    ): MoodPlaylistDraft {
        val trimmedMood = moodPrompt.trim()
        val inputs = AiPlaylistPlanner.toMetadataInputs(songs)
        if (inputs.isEmpty()) {
            return MoodPlaylistDraft(
                name = AiPlaylistPlanner.cleanPlaylistName(trimmedMood, "Mood Mix"),
                description = "",
                trackIds = emptyList()
            )
        }

        if (inputs.size <= AiPlaylistPlanner.MOOD_SINGLE_CALL_THRESHOLD) {
            val keyToSongId = inputs.associate { it.key to it.songId }
            val prompt = buildMoodPrompt(trimmedMood, inputs, maxPick = AiPlaylistPlanner.MAX_MOOD_TRACKS)
            val jsonText = streamJson(primaryMoodModel, fallbackMoodModel, prompt)
            if (jsonText.isBlank()) {
                throw IllegalStateException("AI returned an empty mood playlist response.")
            }
            val parsed = parseMoodPlaylistJson(jsonText)
            val validIds = AiPlaylistPlanner.validateMoodTrackIds(
                rawKeys = parsed.trackKeys,
                keyToSongId = keyToSongId,
                maxTracks = AiPlaylistPlanner.MAX_MOOD_TRACKS
            )
            return MoodPlaylistDraft(
                name = AiPlaylistPlanner.cleanPlaylistName(parsed.playlistName, trimmedMood),
                description = parsed.description,
                trackIds = validIds
            )
        }

        // Large libraries: pick top candidates from each batch and interleave best matches.
        val batches = AiPlaylistPlanner.chunkTracks(inputs, AiPlaylistPlanner.MOOD_BATCH_SIZE)
        val batchSelections = mutableListOf<List<String>>()
        var chosenTitle = ""
        var chosenDescription = ""
        val perBatchLimit = 18

        batches.forEach { batch ->
            currentCoroutineContext().ensureActive()
            val keyToSongId = batch.associate { it.key to it.songId }
            val prompt = buildMoodPrompt(trimmedMood, batch, maxPick = perBatchLimit)
            val jsonText = streamJson(primaryMoodModel, fallbackMoodModel, prompt)
            if (jsonText.isBlank()) return@forEach
            val parsed = parseMoodPlaylistJson(jsonText)
            if (chosenTitle.isBlank() && parsed.playlistName.isNotBlank()) {
                chosenTitle = parsed.playlistName
            }
            if (chosenDescription.isBlank() && parsed.description.isNotBlank()) {
                chosenDescription = parsed.description
            }
            val validIds = AiPlaylistPlanner.validateMoodTrackIds(
                rawKeys = parsed.trackKeys,
                keyToSongId = keyToSongId,
                maxTracks = perBatchLimit
            )
            if (validIds.isNotEmpty()) {
                batchSelections.add(validIds)
            }
        }

        val mergedIds = AiPlaylistPlanner.mergeMoodTrackBatches(
            batchSelections = batchSelections,
            maxTracks = AiPlaylistPlanner.MAX_MOOD_TRACKS
        )
        return MoodPlaylistDraft(
            name = AiPlaylistPlanner.cleanPlaylistName(chosenTitle, trimmedMood),
            description = chosenDescription,
            trackIds = mergedIds
        )
    }

    private fun buildMoodPrompt(
        moodPrompt: String,
        tracks: List<TrackMetadataInput>,
        maxPick: Int
    ): String = buildString {
        appendLine("Listener mood or moment: \"$moodPrompt\"")
        appendLine("Select up to $maxPick songs from the library below that best match this mood.")
        appendLine("Order them for a smooth listening flow. Return an empty trackKeys array if none fit.")
        appendLine("Format: key | title — artist | optional album | optional tag | optional duration")
        appendLine()
        tracks.forEach { appendLine(AiPlaylistPlanner.formatCompactTrackLine(it)) }
    }

    private fun parseGenreBucketsJson(jsonText: String): List<Pair<String, List<String>>> {
        val root = JSONObject(jsonText)
        val genresArray = root.optJSONArray("genres") ?: return emptyList()
        val result = mutableListOf<Pair<String, List<String>>>()
        for (i in 0 until genresArray.length()) {
            val obj = genresArray.optJSONObject(i) ?: continue
            val name = obj.optString("name", "")
            val keysArray = obj.optJSONArray("trackKeys") ?: continue
            val keys = buildList {
                for (j in 0 until keysArray.length()) {
                    val key = keysArray.optString(j, "")
                    if (key.isNotBlank()) add(key)
                }
            }
            result.add(name to keys)
        }
        return result
    }

    private data class ParsedMoodResponse(
        val playlistName: String,
        val description: String,
        val trackKeys: List<String>
    )

    private fun parseMoodPlaylistJson(jsonText: String): ParsedMoodResponse {
        val root = JSONObject(jsonText)
        val playlistName = root.optString("playlistName", "")
        val description = root.optString("description", "")
        val keysArray = root.optJSONArray("trackKeys")
        val keys = buildList {
            if (keysArray != null) {
                for (i in 0 until keysArray.length()) {
                    val key = keysArray.optString(i, "")
                    if (key.isNotBlank()) add(key)
                }
            }
        }
        return ParsedMoodResponse(playlistName, description, keys)
    }
}
