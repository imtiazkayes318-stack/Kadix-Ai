package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiStreamEvent
import com.example.ai.KadixAiRepository
import com.example.core.LocalAppPreferences
import com.example.core.PreferencesRepository
import com.example.core.extractFirestoreMessage
import com.example.data.model.AiMemory
import com.example.data.model.AppThemeMode
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.LanguagePref
import com.example.data.model.MemoryCategory
import com.example.data.model.MemorySuggestion
import com.example.data.model.ResponseStyle
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.KadixFirestoreRepository
import com.example.media.PreparedImage
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "KadixWorkspaceVM"

class AppPreferencesViewModel(
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<LocalAppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = LocalAppPreferences()
        )

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setPreferredLanguage(language: LanguagePref) {
        viewModelScope.launch { preferencesRepository.setPreferredLanguage(language) }
    }

    fun setResponseStyle(style: ResponseStyle) {
        viewModelScope.launch { preferencesRepository.setResponseStyle(style) }
    }

    fun setVoiceAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setVoiceAutoSpeak(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepository.setSpeechRate(rate) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(completed) }
    }

    fun setMemoryConsentEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setMemoryConsentEnabled(enabled) }
    }
}

data class ActiveChatUiState(
    val activeChatId: String? = null,
    val isGenerating: Boolean = false,
    val streamingMessageId: String? = null,
    val streamingText: String = "",
    val attachedImage: PreparedImage? = null,
    val lastError: String? = null,
    val lastFailedPrompt: String? = null,
    val memorySuggestion: MemorySuggestion? = null,
    val statusBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class KadixWorkspaceViewModel(
    private val currentUserId: String?,
    private val currentUser: FirebaseUser?,
    private val firestoreRepository: KadixFirestoreRepository?,
    private val aiRepository: KadixAiRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _chatUiState = MutableStateFlow(ActiveChatUiState())
    val chatUiState: StateFlow<ActiveChatUiState> = _chatUiState.asStateFlow()

    // Guest session local messages (used ONLY when currentUserId == null)
    private val _guestMessages = MutableStateFlow<List<ChatMessage>>(emptyList())

    private var generationJob: Job? = null
    private var lastSubmittedBitmap: PreparedImage? = null

    val preferences: StateFlow<LocalAppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LocalAppPreferences())

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        if (currentUserId != null && firestoreRepository != null) {
            firestoreRepository.observeUserProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                .catch { error ->
                    emitFirestoreFlowError(error, "Failed to load profile.")
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Success(null))
        }

    val chatsState: StateFlow<UiState<List<ChatSession>>> =
        if (currentUserId != null && firestoreRepository != null) {
            firestoreRepository.observeChats(currentUserId)
                .map<List<ChatSession>, UiState<List<ChatSession>>> { UiState.Success(it) }
                .catch { error ->
                    emitFirestoreFlowError(error, "Failed to load chat history.")
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val memoriesState: StateFlow<UiState<List<AiMemory>>> =
        if (currentUserId != null && firestoreRepository != null) {
            firestoreRepository.observeMemories(currentUserId)
                .map<List<AiMemory>, UiState<List<AiMemory>>> { UiState.Success(it) }
                .catch { error ->
                    emitFirestoreFlowError(error, "Failed to load personal memory.")
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Loading)
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        if (currentUserId != null && firestoreRepository != null) {
            _activeChatId.flatMapLatest { chatId ->
                if (chatId.isNullOrBlank()) {
                    flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                } else {
                    firestoreRepository.observeMessages(currentUserId, chatId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            emitFirestoreFlowError(error, "Failed to load messages.")
                        }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Success(emptyList()))
        } else {
            _guestMessages
                .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UiState.Success(emptyList()))
        }

    init {
        if (currentUserId != null && currentUser != null && firestoreRepository != null) {
            viewModelScope.launch {
                val prefs = preferences.value
                firestoreRepository.ensureUserProfile(
                    userId = currentUserId,
                    displayName = currentUser.displayName ?: "KADIX User",
                    email = currentUser.email,
                    photoUrl = currentUser.photoUrl?.toString(),
                    preferredLanguage = prefs.preferredLanguage.code,
                    responseStyle = prefs.responseStyle.code,
                    memoryConsentEnabled = prefs.memoryConsentEnabled
                )
            }
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitFirestoreFlowError(
        error: Throwable,
        fallback: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, fallback, firestoreError ?: error)
        emit(UiState.Error(extractFirestoreMessage(error, fallback)))
    }

    fun startNewChat() {
        stopGeneration()
        _activeChatId.value = null
        _guestMessages.value = emptyList()
        _chatUiState.update {
            it.copy(
                activeChatId = null,
                isGenerating = false,
                streamingMessageId = null,
                streamingText = "",
                lastError = null,
                lastFailedPrompt = null,
                memorySuggestion = null
            )
        }
    }

    fun openChat(chatId: String) {
        stopGeneration()
        _activeChatId.value = chatId
        _chatUiState.update {
            it.copy(
                activeChatId = chatId,
                isGenerating = false,
                streamingMessageId = null,
                streamingText = "",
                lastError = null,
                lastFailedPrompt = null
            )
        }
    }

    fun attachImage(image: PreparedImage) {
        _chatUiState.update { it.copy(attachedImage = image, lastError = null) }
    }

    fun removeAttachedImage() {
        _chatUiState.update { it.copy(attachedImage = null) }
    }

    fun clearError() {
        _chatUiState.update { it.copy(lastError = null) }
    }

    fun clearStatusBanner() {
        _chatUiState.update { it.copy(statusBanner = null) }
    }

    fun dismissMemorySuggestion() {
        _chatUiState.update { it.copy(memorySuggestion = null) }
    }

    fun sendMessage(
        rawPrompt: String,
        onCompletedSpeak: ((messageId: String, replyText: String) -> Unit)? = null
    ) {
        val attached = _chatUiState.value.attachedImage
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() && attached == null) return
        if (_chatUiState.value.isGenerating) return

        val effectivePrompt = prompt.ifBlank {
            "Analyze this image thoroughly and describe key insights clearly."
        }
        lastSubmittedBitmap = attached

        val existingMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val nextSeq = (existingMessages.maxOfOrNull { it.sequenceNumber } ?: -1L) + 1L

        val candidateMemory = if (currentUserId != null && preferences.value.memoryConsentEnabled) {
            aiRepository.detectMemoryCandidate(effectivePrompt)
        } else {
            null
        }

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _chatUiState.update {
                it.copy(
                    isGenerating = true,
                    streamingText = "",
                    attachedImage = null,
                    lastError = null,
                    lastFailedPrompt = null,
                    memorySuggestion = candidateMemory ?: it.memorySuggestion
                )
            }

            var targetChatId = _activeChatId.value
            var modelMsgId = "guest_${System.currentTimeMillis() + 1}"

            if (currentUserId != null && firestoreRepository != null) {
                val turnResult = firestoreRepository.saveTurnStart(
                    userId = currentUserId,
                    existingChatId = targetChatId,
                    userText = effectivePrompt,
                    hasImageAttachment = attached != null,
                    attachmentLabel = attached?.displayName,
                    nextSequenceNumber = nextSeq
                )
                val turnIds = turnResult.getOrNull()
                if (turnIds == null) {
                    val err = turnResult.exceptionOrNull()?.localizedMessage ?: "Failed to save conversation."
                    _chatUiState.update {
                        it.copy(
                            isGenerating = false,
                            lastError = err,
                            lastFailedPrompt = effectivePrompt,
                            attachedImage = attached
                        )
                    }
                    return@launch
                }
                targetChatId = turnIds.chatId
                modelMsgId = turnIds.modelMessageId
                _activeChatId.value = targetChatId
                _chatUiState.update {
                    it.copy(activeChatId = targetChatId, streamingMessageId = modelMsgId)
                }
            } else {
                val userMsg = ChatMessage(
                    id = "guest_${System.currentTimeMillis()}",
                    role = "user",
                    text = effectivePrompt,
                    hasImageAttachment = attached != null,
                    attachmentLabel = attached?.displayName,
                    sequenceNumber = nextSeq,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                val modelPlaceholder = ChatMessage(
                    id = modelMsgId,
                    role = "model",
                    text = "",
                    sequenceNumber = nextSeq + 1L,
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                _guestMessages.update { it + userMsg + modelPlaceholder }
                _chatUiState.update { it.copy(streamingMessageId = modelMsgId) }
            }

            val prefs = preferences.value
            val activeMemories = (memoriesState.value as? UiState.Success)?.data.orEmpty()

            try {
                var finalReply = ""
                aiRepository.streamChatResponse(
                    historyMessages = existingMessages,
                    userPrompt = effectivePrompt,
                    attachedBitmap = attached?.bitmap,
                    languagePref = prefs.preferredLanguage,
                    responseStyle = prefs.responseStyle,
                    memories = activeMemories,
                    memoryConsentEnabled = prefs.memoryConsentEnabled
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            _chatUiState.update { it.copy(streamingText = event.accumulatedText) }
                            if (currentUserId == null) {
                                updateGuestModelMessage(modelMsgId, event.accumulatedText, null)
                            }
                        }
                        is AiStreamEvent.Completed -> {
                            finalReply = event.fullText
                        }
                    }
                }

                if (currentUserId != null && firestoreRepository != null && targetChatId != null) {
                    firestoreRepository.finalizeModelMessage(
                        userId = currentUserId,
                        chatId = targetChatId,
                        modelMessageId = modelMsgId,
                        text = finalReply,
                        errorMessage = null
                    )
                } else {
                    updateGuestModelMessage(modelMsgId, finalReply, null)
                }

                _chatUiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingMessageId = null,
                        streamingText = ""
                    )
                }

                if (prefs.voiceAutoSpeak && finalReply.isNotBlank()) {
                    onCompletedSpeak?.invoke(modelMsgId, finalReply)
                }
            } catch (e: CancellationException) {
                val partial = _chatUiState.value.streamingText
                if (partial.isNotBlank()) {
                    if (currentUserId != null && firestoreRepository != null && targetChatId != null) {
                        firestoreRepository.finalizeModelMessage(
                            userId = currentUserId,
                            chatId = targetChatId,
                            modelMessageId = modelMsgId,
                            text = partial,
                            errorMessage = null
                        )
                    } else {
                        updateGuestModelMessage(modelMsgId, partial, null)
                    }
                }
                _chatUiState.update {
                    it.copy(isGenerating = false, streamingMessageId = null, streamingText = "")
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini stream error", e)
                val friendly = aiRepository.mapFriendlyError(e)
                if (currentUserId != null && firestoreRepository != null && targetChatId != null) {
                    firestoreRepository.finalizeModelMessage(
                        userId = currentUserId,
                        chatId = targetChatId,
                        modelMessageId = modelMsgId,
                        text = _chatUiState.value.streamingText,
                        errorMessage = friendly
                    )
                } else {
                    updateGuestModelMessage(modelMsgId, _chatUiState.value.streamingText, friendly)
                }
                _chatUiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingMessageId = null,
                        streamingText = "",
                        lastError = friendly,
                        lastFailedPrompt = effectivePrompt
                    )
                }
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _chatUiState.update { it.copy(isGenerating = false, streamingMessageId = null) }
    }

    fun retryLastRequest() {
        val lastPrompt = _chatUiState.value.lastFailedPrompt
            ?: (messagesState.value as? UiState.Success)?.data
                ?.lastOrNull { it.role == "user" }?.text
        if (!lastPrompt.isNullOrBlank()) {
            if (lastSubmittedBitmap != null) {
                _chatUiState.update { it.copy(attachedImage = lastSubmittedBitmap) }
            }
            sendMessage(lastPrompt)
        }
    }

    fun regenerateLastResponse(onCompletedSpeak: ((String, String) -> Unit)? = null) {
        val messages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val lastUserPrompt = messages.lastOrNull { it.role == "user" }?.text
        if (!lastUserPrompt.isNullOrBlank()) {
            sendMessage(lastUserPrompt, onCompletedSpeak)
        }
    }

    fun clearActiveConversation() {
        val chatId = _activeChatId.value
        if (currentUserId != null && firestoreRepository != null && !chatId.isNullOrBlank()) {
            viewModelScope.launch {
                val res = firestoreRepository.deleteChat(currentUserId, chatId)
                if (res.isFailure) {
                    _chatUiState.update {
                        it.copy(lastError = res.exceptionOrNull()?.localizedMessage ?: "Could not clear chat.")
                    }
                } else {
                    startNewChat()
                }
            }
        } else {
            startNewChat()
        }
    }

    fun renameChat(chatId: String, newTitle: String) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.renameChat(uid, chatId, newTitle)
            _chatUiState.update {
                it.copy(
                    statusBanner = if (res.isSuccess) "Conversation renamed." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun togglePinChat(chatId: String, pinned: Boolean) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            repo.togglePinChat(uid, chatId, pinned)
        }
    }

    fun deleteChat(chatId: String) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.deleteChat(uid, chatId)
            if (_activeChatId.value == chatId) {
                _activeChatId.value = null
            }
            _chatUiState.update {
                it.copy(
                    statusBanner = if (res.isSuccess) "Conversation deleted." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun clearAllChats() {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.clearAllChats(uid)
            _activeChatId.value = null
            _chatUiState.update {
                it.copy(
                    statusBanner = if (res.isSuccess) "All cloud chat history cleared." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun saveMemory(title: String, content: String, category: MemoryCategory) {
        val uid = currentUserId
        val repo = firestoreRepository
        if (uid == null || repo == null) {
            _chatUiState.update { it.copy(statusBanner = "Sign in with Google to save personal AI memory.") }
            return
        }
        viewModelScope.launch {
            val res = repo.addMemory(uid, title, content, category)
            _chatUiState.update {
                it.copy(
                    memorySuggestion = null,
                    statusBanner = if (res.isSuccess) "Saved to Personal AI Memory." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun approveMemorySuggestion(suggestion: MemorySuggestion) {
        saveMemory(suggestion.title, suggestion.content, suggestion.category)
    }

    fun updateMemory(
        memoryId: String,
        title: String,
        content: String,
        category: MemoryCategory,
        enabled: Boolean
    ) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.updateMemory(uid, memoryId, title, content, category, enabled)
            if (res.isFailure) {
                _chatUiState.update { it.copy(statusBanner = res.exceptionOrNull()?.localizedMessage) }
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.deleteMemory(uid, memoryId)
            _chatUiState.update {
                it.copy(
                    statusBanner = if (res.isSuccess) "Memory removed." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun clearAllMemories() {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            val res = repo.clearAllMemories(uid)
            _chatUiState.update {
                it.copy(
                    statusBanner = if (res.isSuccess) "All personal AI memories cleared." else res.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun syncCloudPreferences(
        preferredLanguage: LanguagePref,
        responseStyle: ResponseStyle,
        memoryConsentEnabled: Boolean
    ) {
        val uid = currentUserId ?: return
        val repo = firestoreRepository ?: return
        viewModelScope.launch {
            repo.updateCloudPreferences(
                userId = uid,
                preferredLanguage = preferredLanguage.code,
                responseStyle = responseStyle.code,
                memoryConsentEnabled = memoryConsentEnabled
            )
        }
    }

    private fun updateGuestModelMessage(messageId: String, text: String, error: String?) {
        _guestMessages.update { list ->
            list.map { msg ->
                if (msg.id == messageId) msg.copy(text = text, errorMessage = error) else msg
            }
        }
    }
}
