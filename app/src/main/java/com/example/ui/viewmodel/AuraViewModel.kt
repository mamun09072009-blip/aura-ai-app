package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.AiGeneratedImageResult
import com.example.data.ai.AiRepository
import com.example.data.ai.AiStreamEvent
import com.example.data.ai.AiToolResult
import com.example.data.firebase.AuraFirestoreRepository
import com.example.data.firebase.ChatMessageRecord
import com.example.data.firebase.ConversationRecord
import com.example.data.firebase.MemoryRecord
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.AiPersona
import com.example.domain.model.PreferredLanguage
import com.example.domain.model.StudioTool
import com.example.domain.model.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AuraViewModel"

sealed interface CloudListState<out T> {
    data object Loading : CloudListState<Nothing>
    data class Success<T>(val items: T) : CloudListState<T>
    data class Error(val message: String) : CloudListState<Nothing>
}

sealed interface StudioResultState {
    data object Idle : StudioResultState
    data object Loading : StudioResultState
    data class ToolSuccess(val result: AiToolResult) : StudioResultState
    data class ImageSuccess(val result: AiGeneratedImageResult) : StudioResultState
    data class Error(val message: String) : StudioResultState
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuraViewModel(
    private val firestoreRepo: AuraFirestoreRepository,
    private val aiRepository: AiRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val currentUserId: String
) : ViewModel() {

    val userPreferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserPreferences())

    val conversationsState: StateFlow<CloudListState<List<ConversationRecord>>> =
        firestoreRepo.observeConversations(currentUserId)
            .map<List<ConversationRecord>, CloudListState<List<ConversationRecord>>> {
                CloudListState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(CloudListState.Error(rootError.localizedMessage ?: "Failed to load conversations"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudListState.Loading)

    val memoriesState: StateFlow<CloudListState<List<MemoryRecord>>> =
        firestoreRepo.observeMemories(currentUserId)
            .map<List<MemoryRecord>, CloudListState<List<MemoryRecord>>> {
                CloudListState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing memories", rootError)
                emit(CloudListState.Error(rootError.localizedMessage ?: "Failed to load memories"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudListState.Loading)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val messages: StateFlow<List<ChatMessageRecord>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList())
            else firestoreRepo.observeMessages(currentUserId, convId)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing messages", rootError)
            _errorMessage.value = rootError.localizedMessage ?: "Failed to load messages"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedPersona = MutableStateFlow(AiPersona.GENERAL)
    val selectedPersona: StateFlow<AiPersona> = _selectedPersona.asStateFlow()

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    private val _visionState = MutableStateFlow<StudioResultState>(StudioResultState.Idle)
    val visionState: StateFlow<StudioResultState> = _visionState.asStateFlow()

    private val _imageGenState = MutableStateFlow<StudioResultState>(StudioResultState.Idle)
    val imageGenState: StateFlow<StudioResultState> = _imageGenState.asStateFlow()

    private val _toolState = MutableStateFlow<StudioResultState>(StudioResultState.Idle)
    val toolState: StateFlow<StudioResultState> = _toolState.asStateFlow()

    private var activeGenerationJob: Job? = null

    fun selectPersona(persona: AiPersona) {
        _selectedPersona.value = persona
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _errorMessage.value = null
    }

    fun openConversation(conversation: ConversationRecord) {
        stopGeneration()
        _activeConversationId.value = conversation.id
        _selectedPersona.value = AiPersona.fromId(conversation.personaId)
    }

    fun sendMessage(prompt: String, imageUri: String? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() && imageUri.isNullOrBlank()) return
        if (_isGenerating.value) return

        val effectivePrompt = trimmed.ifEmpty { "Analyze this attached image." }.take(50000)
        val persona = _selectedPersona.value
        val prefs = userPreferences.value

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _isGenerating.value = true
            _errorMessage.value = null
            _streamingText.value = ""

            try {
                val existingConvId = _activeConversationId.value
                val convId = existingConvId ?: UUID.randomUUID().toString()
                val existingConv = (conversationsState.value as? CloudListState.Success)
                    ?.items?.firstOrNull { it.id == convId }
                val convTitle = existingConv?.title ?: effectivePrompt.take(48)

                if (existingConv == null) {
                    firestoreRepo.createConversation(
                        userId = currentUserId,
                        conversationId = convId,
                        title = convTitle,
                        persona = persona,
                        preview = effectivePrompt.take(85)
                    ).onFailure { err ->
                        throw err
                    }
                    _activeConversationId.value = convId
                } else {
                    firestoreRepo.updateConversationMeta(
                        userId = currentUserId,
                        conversationId = convId,
                        title = convTitle,
                        persona = persona,
                        preview = effectivePrompt.take(85)
                    )
                }

                val userMsgId = UUID.randomUUID().toString()
                firestoreRepo.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    messageId = userMsgId,
                    role = "user",
                    content = effectivePrompt,
                    persona = persona,
                    imageUri = imageUri
                ).onFailure { err ->
                    throw err
                }

                val historySnapshot = firestoreRepo.getMessagesSnapshot(currentUserId, convId)
                val memoriesSnapshot = firestoreRepo.getMemoriesSnapshot(currentUserId)

                var completedText = ""
                aiRepository.streamChatReply(
                    prompt = effectivePrompt,
                    persona = persona,
                    history = historySnapshot.dropLast(1),
                    memories = memoriesSnapshot,
                    userName = prefs.userName,
                    language = prefs.preferredLanguage,
                    imageUri = imageUri
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Delta -> {
                            _streamingText.value = event.accumulatedText
                        }
                        is AiStreamEvent.Completed -> {
                            completedText = event.fullText
                        }
                    }
                }

                if (completedText.isNotBlank()) {
                    val replyId = UUID.randomUUID().toString()
                    firestoreRepo.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        messageId = replyId,
                        role = "assistant",
                        content = completedText,
                        persona = persona,
                        imageUri = null
                    )
                    firestoreRepo.updateConversationMeta(
                        userId = currentUserId,
                        conversationId = convId,
                        title = convTitle,
                        persona = persona,
                        preview = completedText.replace("\n", " ").take(85)
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini chat timed out", e)
                _errorMessage.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _errorMessage.value = e.localizedMessage ?: "Failed to generate response."
            } finally {
                _streamingText.value = null
                _isGenerating.value = false
            }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _streamingText.value = null
        _isGenerating.value = false
    }

    fun regenerateLastResponse() {
        val convId = _activeConversationId.value ?: return
        val currentMessages = messages.value
        val lastUser = currentMessages.lastOrNull { it.role == "user" } ?: return
        val lastAssistant = currentMessages.lastOrNull { it.role == "assistant" }
        viewModelScope.launch {
            if (lastAssistant != null) {
                firestoreRepo.deleteMessage(currentUserId, convId, lastAssistant.id)
            }
            sendMessage(lastUser.content, lastUser.imageUri)
        }
    }

    fun updateHistorySearch(query: String) {
        _historySearchQuery.value = query
    }

    fun togglePinConversation(conversationId: String, currentlyPinned: Boolean) {
        viewModelScope.launch {
            firestoreRepo.setConversationPinned(currentUserId, conversationId, !currentlyPinned)
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteConversation(currentUserId, conversationId)
                .onFailure { _errorMessage.value = it.localizedMessage }
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
        }
    }

    fun addMemory(category: String, fact: String) {
        val cleaned = fact.trim()
        if (cleaned.isEmpty() || cleaned.length > 500) {
            _errorMessage.value = "Memory must be between 1 and 500 characters."
            return
        }
        viewModelScope.launch {
            firestoreRepo.addMemory(
                userId = currentUserId,
                memoryId = UUID.randomUUID().toString(),
                category = category,
                fact = cleaned
            ).onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteMemory(currentUserId, memoryId)
                .onFailure { _errorMessage.value = it.localizedMessage }
        }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { prefsRepo.setUserName(name) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setPreferredLanguage(language: PreferredLanguage) {
        viewModelScope.launch { prefsRepo.setPreferredLanguage(language) }
    }

    fun setVoiceAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setVoiceAutoSpeak(enabled) }
    }

    fun analyzeStudioImage(imageUri: String, question: String) {
        viewModelScope.launch {
            _visionState.value = StudioResultState.Loading
            try {
                val result = aiRepository.analyzeImage(
                    imageUri = imageUri,
                    question = question,
                    language = userPreferences.value.preferredLanguage
                )
                _visionState.value = StudioResultState.ToolSuccess(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision analysis timed out", e)
                _visionState.value = StudioResultState.Error("Vision analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _visionState.value = StudioResultState.Error(e.localizedMessage ?: "Analysis failed.")
            }
        }
    }

    fun generateStudioImage(prompt: String, aspectRatio: String) {
        viewModelScope.launch {
            _imageGenState.value = StudioResultState.Loading
            try {
                val result = aiRepository.generateImage(prompt, aspectRatio)
                _imageGenState.value = StudioResultState.ImageSuccess(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _imageGenState.value = StudioResultState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = StudioResultState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun runQuickTool(tool: StudioTool, input: String) {
        viewModelScope.launch {
            _toolState.value = StudioResultState.Loading
            try {
                val result = aiRepository.runQuickTool(
                    tool = tool,
                    input = input,
                    language = userPreferences.value.preferredLanguage
                )
                _toolState.value = StudioResultState.ToolSuccess(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Studio tool timed out", e)
                _toolState.value = StudioResultState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio tool failed", e)
                _toolState.value = StudioResultState.Error(e.localizedMessage ?: "Tool execution failed.")
            }
        }
    }

    fun resetToolState() {
        _toolState.value = StudioResultState.Idle
    }

    fun seedChatWithStudioResult(prompt: String, reply: String, imageUri: String? = null) {
        viewModelScope.launch {
            val convId = UUID.randomUUID().toString()
            val persona = _selectedPersona.value
            val safePrompt = prompt.trim().ifEmpty { "Studio Task" }.take(50000)
            firestoreRepo.createConversation(
                userId = currentUserId,
                conversationId = convId,
                title = safePrompt.take(48),
                persona = persona,
                preview = reply.replace("\n", " ").take(85)
            ).onSuccess {
                firestoreRepo.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    messageId = UUID.randomUUID().toString(),
                    role = "user",
                    content = safePrompt,
                    persona = persona,
                    imageUri = imageUri
                )
                firestoreRepo.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    messageId = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = reply,
                    persona = persona,
                    imageUri = null
                )
                _activeConversationId.value = convId
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    companion object {
        fun provideFactory(
            firestoreRepo: AuraFirestoreRepository,
            aiRepository: AiRepository,
            prefsRepo: UserPreferencesRepository,
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AuraViewModel(
                    firestoreRepo = firestoreRepo,
                    aiRepository = aiRepository,
                    prefsRepo = prefsRepo,
                    currentUserId = currentUserId
                )
            }
        }
    }
}
