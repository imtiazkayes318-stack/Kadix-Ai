package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppThemeMode(val label: String) {
    DARK("Midnight Dark"),
    LIGHT("Soft Light"),
    SYSTEM("System Default");

    companion object {
        fun fromName(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class LanguagePref(val code: String, val label: String) {
    AUTO("auto", "Auto (English & বাংলা)"),
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা (Bengali)");

    companion object {
        fun fromCode(raw: String?): LanguagePref =
            entries.firstOrNull { it.code == raw } ?: AUTO
    }
}

enum class ResponseStyle(val code: String, val label: String, val description: String) {
    BALANCED("balanced", "Balanced", "Clear structure with practical depth"),
    CONCISE("concise", "Concise", "Direct, brief answers without fluff"),
    DETAILED("detailed", "Detailed", "Comprehensive step-by-step explanations");

    companion object {
        fun fromCode(raw: String?): ResponseStyle =
            entries.firstOrNull { it.code == raw } ?: BALANCED
    }
}

enum class MemoryCategory(val code: String, val label: String) {
    PREFERENCE("preference", "Preference"),
    LANGUAGE("language", "Language"),
    PROJECT("project", "Project"),
    INSTRUCTION("instruction", "Instruction"),
    GENERAL("general", "General");

    companion object {
        fun fromCode(raw: String?): MemoryCategory =
            entries.firstOrNull { it.code == raw } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "KADIX User",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredLanguage: String = "auto",
    val responseStyle: String = "balanced",
    val memoryConsentEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chatId: String = "",
    val role: String = "user",
    val text: String = "",
    val hasImageAttachment: Boolean = false,
    val attachmentLabel: String? = null,
    val errorMessage: String? = null,
    val sequenceNumber: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "general",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MemorySuggestion(
    val title: String,
    val content: String,
    val category: MemoryCategory
)

data class ExplorePrompt(
    val title: String,
    val subtitle: String,
    val prompt: String
)

data class ExploreCategoryGroup(
    val id: String,
    val title: String,
    val description: String,
    val prompts: List<ExplorePrompt>
)

data class StoreProduct(
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val highlights: List<String>,
    val url: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
