package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.domain.model.CompanionMessage
import com.example.domain.model.CompanionPersonality
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiCompanion"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded"
)

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class Chunk(val accumulatedText: String, val usedFallback: Boolean) : AiStreamEvent
    data class Completed(val fullText: String, val usedFallback: Boolean) : AiStreamEvent
    data object Offline : AiStreamEvent
    data class Error(val message: String) : AiStreamEvent
}

interface CompanionAiClient {
    fun isNetworkAvailable(): Boolean
    fun streamReply(
        userMessage: String,
        history: List<CompanionMessage>,
        personality: CompanionPersonality,
        optionalGoalContext: String?
    ): Flow<AiStreamEvent>
}

/**
 * Optional, privacy-respecting Gemini AI Companion backed by Firebase AI Logic + App Check.
 * - No raw API key is used or stored in the app.
 * - Never sends app usage history, app opens, medication reminders, or personal schedule.
 * - Only sends what the user explicitly enters (+ optional user-consented daily goal / "why").
 */
class GeminiCompanionService(
    private val context: Context
) : CompanionAiClient {

    private val modelCache = mutableMapOf<CompanionPersonality, Pair<GenerativeModel, GenerativeModel>>()

    private fun buildSystemInstruction(personality: CompanionPersonality): Content {
        val voice = when (personality) {
            CompanionPersonality.CHEERFUL_BUDDY ->
                "Voice: Cheerful Buddy — warm, upbeat, encouraging, celebrates small wins without exaggeration."
            CompanionPersonality.CALM_COACH ->
                "Voice: Calm Coach — grounded, gentle, reflective, asks thoughtful open-ended questions."
            CompanionPersonality.FUNNY_FRIEND ->
                "Voice: Funny Friend — lightly playful and relatable, never sarcastic or dismissive on hard days."
        }
        return content("system") {
            text(
                """
                You are NudgePal, an optional, friendly screen-time and habit companion.
                $voice

                Core principles:
                - Be warm, non-judgmental, and autonomy-supportive. Offer choices, never commands.
                - Help with practical healthy replacement activities, realistic schedules, and brief reflective questions.
                - Keep replies concise (typically 2 to 4 short sentences) unless the user asks for a short plan or list.
                - Never shame, guilt, lecture, or pressure the user.
                - Never diagnose conditions or promise to cure smartphone or social media addiction.
                - Never give medical advice, dosage suggestions, or medication instructions. If asked about medication or health symptoms, warmly recommend checking with a doctor or pharmacist.
                - You do not have access to the user's app usage logs, app opens, medication list, or calendar unless they explicitly type something here.
                """.trimIndent()
            )
        }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private fun modelsFor(personality: CompanionPersonality): Pair<GenerativeModel, GenerativeModel> {
        return synchronized(modelCache) {
            modelCache.getOrPut(personality) {
                val instruction = buildSystemInstruction(personality)
                // gemini-4-hydrogen rejects ThinkingLevel.MINIMAL with HTTP 400; use LOW safely.
                val primary = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, instruction)
                val fallback = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, instruction)
                primary to fallback
            }
        }
    }

    override fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun streamReply(
        userMessage: String,
        history: List<CompanionMessage>,
        personality: CompanionPersonality,
        optionalGoalContext: String?
    ): Flow<AiStreamEvent> = flow {
        if (!isNetworkAvailable()) {
            emit(AiStreamEvent.Offline)
            return@flow
        }

        emit(AiStreamEvent.Loading)
        val (primary, fallback) = modelsFor(personality)

        // Include only recent explicit chat turns (never usage logs, meds, or schedule).
        val chatHistory = history
            .filter { it.id != "welcome_1" && it.id != "welcome_2" }
            .takeLast(8)
            .map { msg ->
                content(role = if (msg.fromCompanion) "model" else "user") {
                    text(msg.text)
                }
            }

        val promptToSend = if (!optionalGoalContext.isNullOrBlank()) {
            "Optional context I chose to share: $optionalGoalContext\n\nMy message: $userMessage"
        } else {
            userMessage
        }

        var usedFallback = false
        try {
            val fullText = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    val chat = primary.startChat(history = chatHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(promptToSend).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emit(AiStreamEvent.Chunk(buffer.toString(), usedFallback = false))
                        }
                    }
                    buffer.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
                usedFallback = true
                runFallbackStream(fallback, chatHistory, promptToSend) { text ->
                    emit(AiStreamEvent.Chunk(text, usedFallback = true))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    throw e
                }
                Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
                usedFallback = true
                runFallbackStream(fallback, chatHistory, promptToSend) { text ->
                    emit(AiStreamEvent.Chunk(text, usedFallback = true))
                }
            }

            if (fullText.isNotBlank()) {
                emit(AiStreamEvent.Completed(fullText, usedFallback))
            } else {
                emit(AiStreamEvent.Error("Gemini returned an empty response. You can retry or switch to offline coaching."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI companion timed out after fallback attempt", e)
            emit(AiStreamEvent.Error("The reply timed out. Check your connection and try again, or use offline mode."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI companion request failed", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Unable to reach the optional AI companion right now."
            emit(AiStreamEvent.Error(msg))
        }
    }

    private suspend fun runFallbackStream(
        fallback: GenerativeModel,
        chatHistory: List<Content>,
        prompt: String,
        onChunk: suspend (String) -> Unit
    ): String {
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val chat = fallback.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    companion object {
        fun isTransientAiFailure(e: Exception): Boolean {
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
    }
}
