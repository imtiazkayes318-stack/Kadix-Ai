package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiMemory
import com.example.data.model.ChatMessage
import com.example.data.model.LanguagePref
import com.example.data.model.MemoryCategory
import com.example.data.model.MemorySuggestion
import com.example.data.model.ResponseStyle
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

private const val TAG = "KadixAiRepository"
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
    data class Chunk(val accumulatedText: String) : AiStreamEvent
    data class Completed(val fullText: String, val modelUsed: String) : AiStreamEvent
}

class KadixAiRepository {

    private fun buildSystemInstruction(
        languagePref: LanguagePref,
        responseStyle: ResponseStyle,
        memories: List<AiMemory>,
        memoryConsentEnabled: Boolean
    ): Content {
        val languageDirective = when (languagePref) {
            LanguagePref.AUTO -> "Understand both Bengali (বাংলা) and English fluently. Always reply in the language the user writes in unless they ask otherwise."
            LanguagePref.ENGLISH -> "Always respond in clear, professional English unless the user explicitly asks for a translation."
            LanguagePref.BENGALI -> "Always respond in natural, clear Bengali (বাংলা) unless the user explicitly asks for another language."
        }

        val styleDirective = when (responseStyle) {
            ResponseStyle.BALANCED -> "Provide well-structured, balanced answers with clear headings or bullet points when helpful."
            ResponseStyle.CONCISE -> "Keep answers concise, direct, and scannable without unnecessary filler."
            ResponseStyle.DETAILED -> "Provide thorough, step-by-step explanations with examples and practical nuance."
        }

        val activeMemories = if (memoryConsentEnabled) {
            memories.filter { it.enabled }.take(20)
        } else {
            emptyList()
        }

        val memoryBlock = if (activeMemories.isNotEmpty()) {
            buildString {
                appendLine()
                appendLine("USER-APPROVED PERSONAL MEMORY (use naturally when relevant):")
                activeMemories.forEach { memory ->
                    appendLine("- [${memory.category}] ${memory.title}: ${memory.content}")
                }
            }
        } else {
            ""
        }

        val instructionText = """
            You are KADIX AI, the official AI assistant created by KADIX DIGITAL.
            Tagline: Your Intelligence. Your Workspace.
            Personality: Intelligent, professional, clear, helpful, respectful, and accurate.
            Rules:
            - $languageDirective
            - $styleDirective
            - Explain complex topics simply and use Markdown formatting (headings, lists, code blocks with language tags) where appropriate.
            - Admit uncertainty honestly instead of inventing facts.
            - Never claim to have performed an external action (like sending an email, making a purchase, or saving files) that was not actually completed.
            - If the user asks about KADIX DIGITAL products, support, or services, guide them clearly and share the official KADIX Store (https://kadixdigital.supportkori.shop) and support contact (01923252448).
            $memoryBlock
        """.trimIndent()

        return content { text(instructionText) }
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
            maxOutputTokens = 4096
        },
        systemInstruction = systemInstruction
    )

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

    fun streamChatResponse(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        languagePref: LanguagePref,
        responseStyle: ResponseStyle,
        memories: List<AiMemory>,
        memoryConsentEnabled: Boolean
    ): Flow<AiStreamEvent> = flow {
        val systemInstruction = buildSystemInstruction(
            languagePref = languagePref,
            responseStyle = responseStyle,
            memories = memories,
            memoryConsentEnabled = memoryConsentEnabled
        )

        val primaryModel by lazy {
            createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        }
        val fallbackModel by lazy {
            createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        }

        val chatHistory = historyMessages
            .filter { it.text.isNotBlank() && it.errorMessage == null }
            .takeLast(24)
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) {
                    if (msg.hasImageAttachment && msg.attachmentLabel != null) {
                        text("[Attached image: ${msg.attachmentLabel}] ${msg.text}")
                    } else {
                        text(msg.text)
                    }
                }
            }

        val outgoingContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            val effectivePrompt = userPrompt.trim().ifBlank {
                if (attachedBitmap != null) {
                    "Analyze this image thoroughly and explain key details clearly."
                } else {
                    ""
                }
            }
            text(effectivePrompt)
        }

        suspend fun executeOnModel(model: GenerativeModel, modelLabel: String): Pair<String, String> {
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(AiStreamEvent.Chunk(buffer.toString()))
                }
            }
            return buffer.toString() to modelLabel
        }

        val (finalText, modelUsed) = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                executeOnModel(primaryModel, PRIMARY_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeOnModel(fallbackModel, FALLBACK_MODEL)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model hit transient error; failing over", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                executeOnModel(fallbackModel, FALLBACK_MODEL)
            }
        }

        if (finalText.isBlank()) {
            throw IllegalStateException("KADIX AI returned an empty response. Please try again.")
        }
        emit(AiStreamEvent.Completed(finalText, modelUsed))
    }

    fun detectMemoryCandidate(userPrompt: String): MemorySuggestion? {
        val trimmed = userPrompt.trim()
        if (trimmed.length < 12 || trimmed.length > 400) return null
        val lower = trimmed.lowercase()

        val triggers = listOf(
            "remember that",
            "please remember",
            "my name is",
            "i am a ",
            "i'm a ",
            "i work as",
            "i prefer",
            "always reply",
            "my project is",
            "মনে রেখো",
            "আমার নাম",
            "আমি একজন"
        )
        if (triggers.none { it in lower }) return null

        val category = when {
            "bangla" in lower || "bengali" in lower || "english" in lower || "বাংলা" in lower -> MemoryCategory.LANGUAGE
            "project" in lower || "app" in lower || "business" in lower -> MemoryCategory.PROJECT
            "always" in lower || "format" in lower || "style" in lower -> MemoryCategory.INSTRUCTION
            "prefer" in lower || "like" in lower -> MemoryCategory.PREFERENCE
            else -> MemoryCategory.GENERAL
        }

        val title = trimmed.take(48).trimEnd('.', ',', ' ')
        return MemorySuggestion(
            title = if (title.length >= 4) title else "Personal Context",
            content = trimmed,
            category = category
        )
    }

    fun mapFriendlyError(error: Throwable): String {
        val raw = error.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            error is TimeoutCancellationException || error is RequestTimeoutException ->
                "Request timed out. Please check your connection and tap Retry."
            error is QuotaExceededException || "429" in lower || "quota" in lower ->
                "AI rate limit reached right now. Please wait a moment and retry."
            "app check" in lower || "403" in lower ->
                "App Check verification failed (HTTP 403). Ensure Firebase App Check is provisioned for this build."
            "network" in lower || "unable to resolve host" in lower || "failed to connect" in lower || "offline" in lower ->
                "You appear to be offline. Connect to the internet and tap Retry."
            "safety" in lower || "blocked" in lower ->
                "That request could not be completed due to safety guidelines. Try rephrasing."
            raw.isNotBlank() -> raw
            else -> "Unable to reach KADIX AI right now. Please retry."
        }
    }
}
