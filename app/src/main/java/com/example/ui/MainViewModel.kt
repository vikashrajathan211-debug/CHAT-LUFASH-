package com.example.ui

import android.app.Application
import android.content.Intent
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AIEngine
import com.example.ai.AiMode
import com.example.ai.ContextManager
import com.example.ai.ConversationRepository
import com.example.ai.EngineContextInput
import com.example.ai.FirebaseAIEngine
import com.example.ai.GFChatEngine
import com.example.ai.ImageUnderstandingManager
import com.example.ai.MemoryDatabase
import com.example.ai.MemoryEntry
import com.example.ai.MemoryManager
import com.example.ai.NormalChatEngine
import com.example.ai.StreamEvent
import com.example.ai.StreamingResponseManager
import com.example.ai.UsageSnapshot
import com.example.ai.UserSessionManager
import com.example.data.local.ChatDatabase
import com.example.data.local.GfChatDatabase
import com.example.data.local.GfChatRepository
import com.example.data.local.GuestChatRepository
import com.example.data.local.PreferencesManager
import com.example.data.model.AppSettings
import com.example.data.model.AttachmentItem
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationTimeGroup
import com.example.data.model.GfProfile
import com.example.data.model.MessageRole
import com.example.data.model.PromptTool
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UserSession
import com.example.data.remote.FirestoreChatRepository
import com.example.voice.VoiceController
import com.example.voice.VoiceUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

private const val TAG = "MainViewModel"

enum class AppScreen {
    WELCOME,
    HOME,
    SETTINGS,
    GF_SETUP,
    GF_CHAT
}

data class ChatUiState(
    val currentScreen: AppScreen = AppScreen.WELCOME,
    val session: UserSession = UserSession.Unauthenticated,
    val isSigningIn: Boolean = false,
    val authError: String? = null,
    val activeConversationId: String? = null,
    val transientMessages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val composerText: String = "",
    val pendingAttachments: List<AttachmentItem> = emptyList(),
    val activeTool: PromptTool? = null,
    val isStreaming: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val showVoiceOverlay: Boolean = false,
    val pendingGuestMigrationCount: Int = 0,
    val showMigrateDialog: Boolean = false,
    val isMigrating: Boolean = false,
    val isSavingGfProfile: Boolean = false,
    val gfSaveError: String? = null,
    val activeGfConversationId: String? = null,
    val gfStreamingMessage: ChatMessage? = null,
    val gfIsStreaming: Boolean = false,
    val gfErrorMessage: String? = null,
    val gfComposerText: String = "",
    val gfPendingAttachments: List<AttachmentItem> = emptyList(),
    val gfActiveTool: PromptTool? = null,
    val gfShowVoiceOverlay: Boolean = false,
    val gfEditingFromChat: Boolean = false,
    val gfReturnToSettings: Boolean = false,
    val showGfAdultConfirmDialog: Boolean = false,
    val activeModelName: String = "gemini-4-hydrogen",
    val usageSnapshot: UsageSnapshot = UsageSnapshot(0, 30, 0, 120)
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = PreferencesManager(appContext)
    private val guestRepo = GuestChatRepository(ChatDatabase.getInstance(appContext).chatDao())
    private val gfRepo = GfChatRepository(GfChatDatabase.getInstance(appContext).gfChatDao())
    private val firestoreRepo = FirestoreChatRepository(appContext)
    private val voiceController = VoiceController(appContext)

    // Modular AI Brain Engine
    private val aiEngine: AIEngine = FirebaseAIEngine(appContext)
    private val memoryManager = MemoryManager(MemoryDatabase.getInstance(appContext).memoryDao(), aiEngine)
    private val normalChatEngine = NormalChatEngine()
    private val gfChatEngine = GFChatEngine()
    private val imageUnderstandingManager = ImageUnderstandingManager(appContext)
    private val contextManager = ContextManager(
        aiEngine = aiEngine,
        normalChatEngine = normalChatEngine,
        gfChatEngine = gfChatEngine,
        memoryManager = memoryManager,
        imageUnderstandingManager = imageUnderstandingManager
    )
    private val sessionManager = UserSessionManager(preferences)
    private val streamingManager = StreamingResponseManager(aiEngine, contextManager, sessionManager)
    private val conversationRepo = ConversationRepository(guestRepo, firestoreRepo, gfRepo)

    private val _uiState = MutableStateFlow(ChatUiState(activeModelName = aiEngine.config.primaryModelName))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppSettings()
    )

    val normalMemoryEnabled: StateFlow<Boolean> = preferences.normalMemoryEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = true
    )

    val gfMemoryEnabled: StateFlow<Boolean> = preferences.gfMemoryEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = true
    )

    val gfAdultConfirmed: StateFlow<Boolean> = preferences.gfAdultConfirmed.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = false
    )

    val gfProfile: StateFlow<GfProfile?> = preferences.gfProfile.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    val gfConversations: StateFlow<List<Conversation>> = conversationRepo.observeGfConversations().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val _activeGfConvIdFlow = MutableStateFlow<String?>(null)
    private var gfStreamJob: Job? = null

    private val gfPersistedMessages: StateFlow<List<ChatMessage>> = _activeGfConvIdFlow
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else gfRepo.observeMessages(convId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val gfMessages: StateFlow<List<ChatMessage>> = combine(
        gfPersistedMessages,
        _uiState
    ) { stored, state ->
        val streaming = state.gfStreamingMessage
        if (streaming != null) {
            if (stored.any { it.id == streaming.id }) {
                stored.map { if (it.id == streaming.id) streaming else it }
            } else {
                stored + streaming
            }
        } else {
            stored
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val voiceState: StateFlow<VoiceUiState> = voiceController.state

    private val _sessionFlow = MutableStateFlow<UserSession>(UserSession.Unauthenticated)
    private val _activeConvIdFlow = MutableStateFlow<String?>(null)

    private var streamJob: Job? = null
    private var voiceModeTriggeredSend = false

    val normalMemories: StateFlow<List<MemoryEntry>> = _sessionFlow
        .flatMapLatest { session ->
            val ownerId = sessionManager.resolveMemoryOwnerId(session, AiMode.NORMAL)
            if (session is UserSession.Unauthenticated) flowOf(emptyList())
            else memoryManager.observeMemories(AiMode.NORMAL, ownerId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val gfMemories: StateFlow<List<MemoryEntry>> = _sessionFlow
        .flatMapLatest { session ->
            val ownerId = sessionManager.resolveMemoryOwnerId(session, AiMode.GF)
            memoryManager.observeMemories(AiMode.GF, ownerId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val conversations: StateFlow<List<Conversation>> = _sessionFlow
        .flatMapLatest { session ->
            when (session) {
                is UserSession.Guest -> guestRepo.observeConversations(session.guestSessionId)
                is UserSession.Authenticated -> firestoreRepo.observeConversations(session.uid)
                    .catch { error ->
                        val fsErr = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsErr == null && error is CancellationException) throw error
                        Log.e(TAG, "Cloud conversations stream error", fsErr ?: error)
                        _uiState.update { it.copy(errorMessage = (fsErr ?: error).message ?: "Failed to sync conversations.") }
                        emit(emptyList())
                    }
                UserSession.Unauthenticated -> flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val groupedConversations: StateFlow<Map<ConversationTimeGroup, List<Conversation>>> = combine(
        conversations,
        _uiState
    ) { list, state ->
        val query = state.searchQuery.trim()
        val filtered = if (query.isBlank()) list else list.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.lastMessagePreview.contains(query, ignoreCase = true)
        }
        groupConversationsByTime(filtered)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyMap()
    )

    private val persistedMessages: StateFlow<List<ChatMessage>> = combine(
        _sessionFlow,
        _activeConvIdFlow
    ) { session, convId -> session to convId }
        .flatMapLatest { (session, convId) ->
            if (convId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                when (session) {
                    is UserSession.Guest -> guestRepo.observeMessages(convId)
                    is UserSession.Authenticated -> firestoreRepo.observeMessages(session.uid, convId)
                        .catch { error ->
                            val fsErr = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fsErr == null && error is CancellationException) throw error
                            Log.e(TAG, "Cloud messages stream error", fsErr ?: error)
                            emit(emptyList())
                        }
                    UserSession.Unauthenticated -> flowOf(emptyList())
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val messages: StateFlow<List<ChatMessage>> = combine(
        persistedMessages,
        _uiState
    ) { stored, state ->
        val base = if (settings.value.chatHistoryEnabled || state.activeConversationId != null && stored.isNotEmpty()) {
            stored
        } else {
            state.transientMessages
        }
        val streaming = state.streamingMessage
        if (streaming != null) {
            if (base.any { it.id == streaming.id }) {
                base.map { if (it.id == streaming.id) streaming else it }
            } else {
                base + streaming
            }
        } else {
            base
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        val fbUser = auth.currentUser
        if (fbUser != null) {
            val session = UserSession.Authenticated(
                uid = fbUser.uid,
                displayName = fbUser.displayName?.takeIf { it.isNotBlank() } ?: "Chat Lufash User",
                email = fbUser.email,
                photoUrl = fbUser.photoUrl?.toString()
            )
            onAuthenticatedSession(session)
        }
    }

    init {
        Firebase.auth.addAuthStateListener(authListener)
        restoreInitialSession()
        refreshUsageSnapshot()
    }

    private fun refreshUsageSnapshot() {
        viewModelScope.launch {
            val isGuest = _sessionFlow.value !is UserSession.Authenticated
            val snap = sessionManager.getUsageSnapshot(isGuest, aiEngine.config)
            _uiState.update { it.copy(usageSnapshot = snap) }
        }
    }

    private fun restoreInitialSession() {
        viewModelScope.launch {
            val fbUser = Firebase.auth.currentUser
            if (fbUser != null) {
                val session = UserSession.Authenticated(
                    uid = fbUser.uid,
                    displayName = fbUser.displayName?.takeIf { it.isNotBlank() } ?: "Chat Lufash User",
                    email = fbUser.email,
                    photoUrl = fbUser.photoUrl?.toString()
                )
                onAuthenticatedSession(session)
                return@launch
            }
            val guestActive = preferences.guestModeActive.first()
            if (guestActive) {
                val guestId = preferences.getOrCreateGuestSessionId()
                val guestSession = UserSession.Guest(guestId)
                _sessionFlow.value = guestSession
                _uiState.update {
                    it.copy(
                        session = guestSession,
                        currentScreen = AppScreen.HOME
                    )
                }
            }
        }
    }

    private fun onAuthenticatedSession(session: UserSession.Authenticated) {
        val prev = _sessionFlow.value
        val switchedAccount = prev !is UserSession.Authenticated || prev.uid != session.uid
        _sessionFlow.value = session
        _uiState.update {
            it.copy(
                session = session,
                isSigningIn = false,
                authError = null,
                currentScreen = if (it.currentScreen == AppScreen.WELCOME) AppScreen.HOME else it.currentScreen,
                activeConversationId = if (switchedAccount) null else it.activeConversationId,
                transientMessages = if (switchedAccount) emptyList() else it.transientMessages
            )
        }
        if (switchedAccount) {
            _activeConvIdFlow.value = null
            viewModelScope.launch {
                preferences.setGuestModeActive(false)
                // Sync profile safely
                firestoreRepo.upsertUserProfile(
                    displayName = session.displayName,
                    email = session.email,
                    settings = settings.value
                )
                // Check if user has local guest chats they might want to migrate
                val guestId = preferences.guestSessionId.first()
                if (!guestId.isNullOrBlank()) {
                    val guestItems = guestRepo.getConversationsWithMessages(guestId)
                    if (guestItems.isNotEmpty()) {
                        _uiState.update {
                            it.copy(
                                pendingGuestMigrationCount = guestItems.size,
                                showMigrateDialog = true
                            )
                        }
                    }
                }
            }
        }
    }

    fun continueAsGuest() {
        viewModelScope.launch {
            val guestId = preferences.getOrCreateGuestSessionId()
            preferences.setGuestModeActive(true)
            val session = UserSession.Guest(guestId)
            _sessionFlow.value = session
            _activeConvIdFlow.value = null
            _uiState.update {
                it.copy(
                    session = session,
                    currentScreen = AppScreen.HOME,
                    authError = null,
                    activeConversationId = null,
                    transientMessages = emptyList()
                )
            }
        }
    }

    fun setSigningIn(loading: Boolean) {
        _uiState.update { it.copy(isSigningIn = loading, authError = if (loading) null else it.authError) }
    }

    fun setAuthError(message: String?) {
        _uiState.update { it.copy(isSigningIn = false, authError = message) }
    }

    fun handleSignOutComplete() {
        stopGenerating()
        voiceController.stopSpeaking()
        voiceController.cancelListening()
        viewModelScope.launch {
            preferences.setGuestModeActive(false)
            _sessionFlow.value = UserSession.Unauthenticated
            _activeConvIdFlow.value = null
            _uiState.value = ChatUiState(currentScreen = AppScreen.WELCOME)
        }
    }

    fun migrateGuestChatsToAccount() {
        val current = _sessionFlow.value
        if (current !is UserSession.Authenticated) return
        viewModelScope.launch {
            _uiState.update { it.copy(isMigrating = true) }
            val guestId = preferences.guestSessionId.first()
            if (guestId.isNullOrBlank()) {
                _uiState.update { it.copy(isMigrating = false, showMigrateDialog = false, pendingGuestMigrationCount = 0) }
                return@launch
            }
            val items = guestRepo.getConversationsWithMessages(guestId)
            val result = firestoreRepo.migrateGuestConversations(items)
            if (result.isSuccess) {
                guestRepo.deleteAllConversations(guestId)
                _uiState.update {
                    it.copy(
                        isMigrating = false,
                        showMigrateDialog = false,
                        pendingGuestMigrationCount = 0,
                        errorMessage = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isMigrating = false,
                        showMigrateDialog = false,
                        errorMessage = "Migration failed: ${result.exceptionOrNull()?.localizedMessage ?: "Please try again from Settings."}"
                    )
                }
            }
        }
    }

    fun dismissMigrateDialog() {
        _uiState.update { it.copy(showMigrateDialog = false) }
    }

    fun openSettings() {
        _uiState.update { it.copy(currentScreen = AppScreen.SETTINGS) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(currentScreen = AppScreen.HOME) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateComposerText(text: String) {
        _uiState.update { it.copy(composerText = text) }
    }

    fun addAttachment(item: AttachmentItem) {
        _uiState.update { state ->
            if (state.pendingAttachments.size >= 6) state
            else state.copy(pendingAttachments = state.pendingAttachments + item)
        }
    }

    fun removeAttachment(id: String) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.id == id })
        }
    }

    fun selectTool(tool: PromptTool?) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun startNewChat() {
        stopGenerating()
        voiceController.stopSpeaking()
        _activeConvIdFlow.value = null
        _uiState.update {
            it.copy(
                activeConversationId = null,
                transientMessages = emptyList(),
                streamingMessage = null,
                pendingAttachments = emptyList(),
                errorMessage = null,
                currentScreen = AppScreen.HOME
            )
        }
    }

    fun selectConversation(conversationId: String) {
        stopGenerating()
        voiceController.stopSpeaking()
        _activeConvIdFlow.value = conversationId
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                transientMessages = emptyList(),
                streamingMessage = null,
                errorMessage = null,
                currentScreen = AppScreen.HOME
            )
        }
    }

    fun sendQuickPrompt(prompt: String) {
        _uiState.update { it.copy(composerText = prompt) }
        sendMessage()
    }

    fun sendMessage(fromVoiceMode: Boolean = false) {
        val state = _uiState.value
        val prompt = state.composerText.trim()
        val attachments = state.pendingAttachments
        if (prompt.isBlank() && attachments.isEmpty()) return
        if (state.isStreaming) return

        val session = _sessionFlow.value
        if (session is UserSession.Unauthenticated) return

        val saveHistory = settings.value.chatHistoryEnabled
        val existingConvId = state.activeConversationId
        val isNewConversation = existingConvId == null
        val convId = existingConvId ?: "conv-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val historySnapshot = messages.value.filter { !it.isStreaming && !it.isError }

        val userMsg = ChatMessage(
            id = "msg-${UUID.randomUUID()}",
            conversationId = convId,
            role = MessageRole.USER,
            content = prompt,
            attachmentNames = attachments.map { it.name },
            attachmentUris = attachments.map { it.uriString },
            createdAtMillis = now
        )
        val assistantMsgId = "msg-${UUID.randomUUID()}"
        val placeholderAssistant = ChatMessage(
            id = assistantMsgId,
            conversationId = convId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtMillis = now + 10L,
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                composerText = "",
                pendingAttachments = emptyList(),
                activeConversationId = convId,
                streamingMessage = placeholderAssistant,
                transientMessages = if (!saveHistory) historySnapshot + userMsg else it.transientMessages,
                isStreaming = true,
                errorMessage = null
            )
        }
        if (saveHistory) {
            _activeConvIdFlow.value = convId
        }

        val activeTool = state.activeTool
        val currentSettings = settings.value
        voiceModeTriggeredSend = fromVoiceMode

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            try {
                // Persist new conversation + user message first
                if (saveHistory) {
                    if (isNewConversation) {
                        val initialTitle = prompt.ifBlank { attachments.firstOrNull()?.name ?: "New Chat" }
                            .replace("\n", " ")
                            .take(48)
                        val newConv = Conversation(
                            id = convId,
                            title = initialTitle,
                            lastMessagePreview = prompt.take(200),
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        when (session) {
                            is UserSession.Guest -> guestRepo.createConversation(session.guestSessionId, newConv)
                            is UserSession.Authenticated -> firestoreRepo.createConversation(newConv)
                            UserSession.Unauthenticated -> {}
                        }
                    }
                    when (session) {
                        is UserSession.Guest -> {
                            guestRepo.saveMessage(userMsg)
                            guestRepo.updateConversationPreview(convId, prompt.ifBlank { "Attachment" })
                        }
                        is UserSession.Authenticated -> {
                            firestoreRepo.saveMessage(userMsg)
                            firestoreRepo.updateConversationPreview(convId, prompt.ifBlank { "Attachment" })
                        }
                        UserSession.Unauthenticated -> {}
                    }
                }

                // Auto-generate clean conversation title in parallel for new chats
                if (isNewConversation && saveHistory && prompt.isNotBlank()) {
                    launch {
                        val generatedTitle = streamingManager.generateConversationTitle(prompt)
                        conversationRepo.renameNormalConversation(session, convId, generatedTitle)
                    }
                }

                val normalOwnerId = sessionManager.resolveMemoryOwnerId(session, AiMode.NORMAL)
                val isGuest = session !is UserSession.Authenticated
                val memEnabled = normalMemoryEnabled.value

                var completedText: String? = null
                var completedModel: String = aiEngine.config.primaryModelName
                var failedMessage: String? = null

                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.NORMAL,
                        ownerId = normalOwnerId,
                        conversationId = convId,
                        historyMessages = historySnapshot,
                        userPrompt = prompt,
                        attachments = attachments
                    ),
                    settings = currentSettings,
                    activeTool = activeTool,
                    memoryEnabled = memEnabled,
                    isGuest = isGuest
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Started -> {
                            _uiState.update { it.copy(activeModelName = event.modelName) }
                        }
                        is StreamEvent.Delta -> {
                            _uiState.update { st ->
                                st.copy(
                                    streamingMessage = st.streamingMessage?.copy(
                                        content = event.accumulatedText,
                                        modelName = event.modelName,
                                        isStreaming = true
                                    )
                                )
                            }
                        }
                        is StreamEvent.Completed -> {
                            completedText = event.fullText
                            completedModel = event.modelName
                        }
                        is StreamEvent.Stopped -> {
                            if (event.partialText.isNotBlank() && saveHistory) {
                                conversationRepo.saveNormalMessage(
                                    session,
                                    placeholderAssistant.copy(
                                        content = event.partialText,
                                        modelName = event.modelName,
                                        isStreaming = false
                                    )
                                )
                            }
                        }
                        is StreamEvent.Error -> {
                            failedMessage = event.message
                        }
                    }
                }

                refreshUsageSnapshot()

                val err = failedMessage
                val finalContent = completedText
                if (err != null) {
                    handleStreamFailure(placeholderAssistant, err, saveHistory)
                    voiceModeTriggeredSend = false
                    return@launch
                }
                if (finalContent == null) {
                    handleStreamFailure(placeholderAssistant, "The AI returned an empty response. Please try again.", saveHistory)
                    voiceModeTriggeredSend = false
                    return@launch
                }

                val finalAssistantMsg = placeholderAssistant.copy(
                    content = finalContent,
                    modelName = completedModel,
                    isStreaming = false,
                    isError = false
                )

                if (saveHistory) {
                    conversationRepo.saveNormalMessage(session, finalAssistantMsg)
                    conversationRepo.updateNormalPreview(session, convId, finalContent)
                    if (memEnabled) {
                        val updatedHistory = historySnapshot + userMsg + finalAssistantMsg
                        launch {
                            memoryManager.summarizeOlderMessagesIfNeeded(
                                conversationId = convId,
                                mode = AiMode.NORMAL,
                                ownerId = normalOwnerId,
                                allMessages = updatedHistory,
                                memoryEnabled = memEnabled
                            )
                        }
                    }
                }

                _uiState.update { st ->
                    st.copy(
                        isStreaming = false,
                        streamingMessage = null,
                        transientMessages = if (!saveHistory) st.transientMessages + finalAssistantMsg else st.transientMessages
                    )
                }

                // Auto-speak reply if initiated from Voice Mode and setting enabled
                if (voiceModeTriggeredSend && currentSettings.voiceAutoSpeak) {
                    voiceController.speak(
                        text = finalContent,
                        messageId = finalAssistantMsg.id,
                        languageName = currentSettings.language,
                        speechRate = currentSettings.speechRate
                    )
                }
                voiceModeTriggeredSend = false
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI response timed out", e)
                handleStreamFailure(placeholderAssistant, "Generation timed out. Please check your connection and try again.", saveHistory)
            } catch (e: CancellationException) {
                val partial = _uiState.value.streamingMessage
                if (partial != null && partial.content.isNotBlank() && saveHistory) {
                    val stoppedMsg = partial.copy(isStreaming = false)
                    viewModelScope.launch {
                        conversationRepo.saveNormalMessage(session, stoppedMsg)
                    }
                }
                _uiState.update { it.copy(isStreaming = false, streamingMessage = null) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI call failed", e)
                handleStreamFailure(placeholderAssistant, e.localizedMessage ?: "Failed to generate a response. Please try again.", saveHistory)
            }
        }
    }

    private fun handleStreamFailure(placeholder: ChatMessage, errorText: String, saveHistory: Boolean) {
        val errMsg = placeholder.copy(
            content = errorText,
            isStreaming = false,
            isError = true
        )
        _uiState.update { st ->
            st.copy(
                isStreaming = false,
                streamingMessage = null,
                errorMessage = errorText,
                transientMessages = if (!saveHistory) st.transientMessages + errMsg else st.transientMessages
            )
        }
    }

    fun stopGenerating() {
        streamJob?.cancel()
        streamJob = null
        _uiState.update { it.copy(isStreaming = false) }
    }

    fun regenerateMessage(assistantMessageId: String) {
        val currentList = messages.value
        val idx = currentList.indexOfFirst { it.id == assistantMessageId }
        val userMsg = if (idx > 0) {
            currentList.subList(0, idx).lastOrNull { it.role == MessageRole.USER }
        } else {
            currentList.lastOrNull { it.role == MessageRole.USER }
        } ?: return

        val session = _sessionFlow.value
        val convId = _uiState.value.activeConversationId ?: return
        val saveHistory = settings.value.chatHistoryEnabled
        val historyBeforeUser = currentList.takeWhile { it.id != userMsg.id }
            .filter { !it.isStreaming && !it.isError }

        val newAssistantId = "msg-${UUID.randomUUID()}"
        val placeholder = ChatMessage(
            id = newAssistantId,
            conversationId = convId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtMillis = System.currentTimeMillis(),
            isStreaming = true
        )

        stopGenerating()
        streamJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isStreaming = true,
                    streamingMessage = placeholder,
                    errorMessage = null
                )
            }
            try {
                // Delete old assistant response if saved
                if (saveHistory) {
                    conversationRepo.deleteNormalMessage(session, convId, assistantMessageId)
                }
                val normalOwnerId = sessionManager.resolveMemoryOwnerId(session, AiMode.NORMAL)
                var completedText: String? = null
                var completedModel: String = aiEngine.config.primaryModelName
                var errMsg: String? = null

                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.NORMAL,
                        ownerId = normalOwnerId,
                        conversationId = convId,
                        historyMessages = historyBeforeUser,
                        userPrompt = userMsg.content,
                        attachments = emptyList()
                    ),
                    settings = settings.value,
                    activeTool = _uiState.value.activeTool,
                    memoryEnabled = normalMemoryEnabled.value,
                    isGuest = session !is UserSession.Authenticated
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> _uiState.update { st ->
                            st.copy(
                                streamingMessage = st.streamingMessage?.copy(
                                    content = event.accumulatedText,
                                    modelName = event.modelName
                                )
                            )
                        }
                        is StreamEvent.Completed -> {
                            completedText = event.fullText
                            completedModel = event.modelName
                        }
                        is StreamEvent.Error -> errMsg = event.message
                        else -> Unit
                    }
                }
                refreshUsageSnapshot()
                if (errMsg != null || completedText == null) {
                    handleStreamFailure(placeholder, errMsg ?: "Failed to regenerate response.", saveHistory)
                    return@launch
                }
                val finalMsg = placeholder.copy(
                    content = completedText!!,
                    modelName = completedModel,
                    isStreaming = false
                )
                if (saveHistory) {
                    conversationRepo.saveNormalMessage(session, finalMsg)
                }
                _uiState.update { st ->
                    st.copy(
                        isStreaming = false,
                        streamingMessage = null,
                        transientMessages = if (!saveHistory) {
                            st.transientMessages.filterNot { it.id == assistantMessageId } + finalMsg
                        } else st.transientMessages
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isStreaming = false, streamingMessage = null) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                handleStreamFailure(placeholder, e.localizedMessage ?: "Failed to regenerate response.", saveHistory)
            }
        }
    }

    fun continueMessage(assistantMessageId: String) {
        val currentList = messages.value
        val target = currentList.firstOrNull { it.id == assistantMessageId && it.role == MessageRole.ASSISTANT } ?: return
        if (_uiState.value.isStreaming) return
        val session = _sessionFlow.value
        val convId = _uiState.value.activeConversationId ?: return
        val saveHistory = settings.value.chatHistoryEnabled
        val ownerId = sessionManager.resolveMemoryOwnerId(session, AiMode.NORMAL)

        val continuationPrompt = "Continue your previous response seamlessly from right after: \"${target.content.takeLast(120)}\""
        val placeholder = target.copy(isStreaming = true, isError = false)
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _uiState.update { it.copy(isStreaming = true, streamingMessage = placeholder, errorMessage = null) }
            try {
                var appended = ""
                var usedModel = target.modelName ?: aiEngine.config.primaryModelName
                var errMsg: String? = null
                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.NORMAL,
                        ownerId = ownerId,
                        conversationId = convId,
                        historyMessages = currentList.filter { !it.isStreaming && !it.isError },
                        userPrompt = continuationPrompt,
                        attachments = emptyList(),
                        isContinuation = true
                    ),
                    settings = settings.value,
                    activeTool = _uiState.value.activeTool,
                    memoryEnabled = normalMemoryEnabled.value,
                    isGuest = session !is UserSession.Authenticated
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            appended = event.accumulatedText
                            usedModel = event.modelName
                            val merged = target.content + "\n" + appended
                            _uiState.update { st ->
                                st.copy(streamingMessage = st.streamingMessage?.copy(content = merged, modelName = usedModel))
                            }
                        }
                        is StreamEvent.Completed -> {
                            appended = event.fullText
                            usedModel = event.modelName
                        }
                        is StreamEvent.Error -> errMsg = event.message
                        else -> Unit
                    }
                }
                refreshUsageSnapshot()
                if (errMsg != null || appended.isBlank()) {
                    _uiState.update { it.copy(isStreaming = false, streamingMessage = null, errorMessage = errMsg ?: "Could not continue response.") }
                    return@launch
                }
                val updatedMsg = target.copy(
                    content = target.content + "\n" + appended,
                    modelName = usedModel,
                    isStreaming = false
                )
                if (saveHistory) {
                    conversationRepo.saveNormalMessage(session, updatedMsg)
                }
                _uiState.update { st ->
                    st.copy(
                        isStreaming = false,
                        streamingMessage = null,
                        transientMessages = if (!saveHistory) {
                            st.transientMessages.map { if (it.id == target.id) updatedMsg else it }
                        } else st.transientMessages
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isStreaming = false, streamingMessage = null) }
                throw e
            }
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        val session = _sessionFlow.value
        viewModelScope.launch {
            when (session) {
                is UserSession.Guest -> guestRepo.renameConversation(conversationId, newTitle)
                is UserSession.Authenticated -> firestoreRepo.renameConversation(conversationId, newTitle)
                UserSession.Unauthenticated -> {}
            }
        }
    }

    fun togglePinConversation(conversationId: String, pinned: Boolean) {
        val session = _sessionFlow.value
        viewModelScope.launch {
            when (session) {
                is UserSession.Guest -> guestRepo.setConversationPinned(conversationId, pinned)
                is UserSession.Authenticated -> firestoreRepo.setConversationPinned(conversationId, pinned)
                UserSession.Unauthenticated -> {}
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        val session = _sessionFlow.value
        viewModelScope.launch {
            when (session) {
                is UserSession.Guest -> guestRepo.deleteConversation(conversationId)
                is UserSession.Authenticated -> firestoreRepo.deleteConversation(conversationId)
                UserSession.Unauthenticated -> {}
            }
            if (_uiState.value.activeConversationId == conversationId) {
                startNewChat()
            }
        }
    }

    fun deleteAllChats() {
        val session = _sessionFlow.value
        viewModelScope.launch {
            when (session) {
                is UserSession.Guest -> guestRepo.deleteAllConversations(session.guestSessionId)
                is UserSession.Authenticated -> firestoreRepo.deleteAllConversations()
                UserSession.Unauthenticated -> {}
            }
            startNewChat()
        }
    }

    // --- Voice controls ---

    fun startVoiceDictation() {
        voiceController.startListening(settings.value.language) { transcript ->
            _uiState.update { state ->
                val combined = if (state.composerText.isBlank()) transcript else "${state.composerText} $transcript"
                state.copy(composerText = combined)
            }
        }
    }

    fun openVoiceMode() {
        voiceController.clearError()
        _uiState.update { it.copy(showVoiceOverlay = true) }
    }

    fun closeVoiceMode() {
        voiceController.cancelListening()
        voiceController.stopSpeaking()
        _uiState.update { it.copy(showVoiceOverlay = false) }
    }

    fun toggleVoiceModeListen() {
        if (voiceController.state.value.isListening) {
            voiceController.stopListening()
        } else {
            voiceController.startListening(settings.value.language) { transcript ->
                _uiState.update { it.copy(composerText = transcript) }
                sendMessage(fromVoiceMode = true)
            }
        }
    }

    fun speakMessage(message: ChatMessage) {
        voiceController.speak(
            text = message.content,
            messageId = message.id,
            languageName = settings.value.language,
            speechRate = settings.value.speechRate
        )
    }

    fun stopVoicePlayback() {
        voiceController.stopSpeaking()
    }

    fun pauseVoicePlayback() {
        voiceController.pauseSpeaking()
    }

    fun resumeVoicePlayback() {
        voiceController.resumeSpeaking()
    }

    fun replayVoicePlayback() {
        voiceController.replayLast()
    }

    fun testVoicePlayback(languageName: String) {
        voiceController.testVoice(languageName = languageName, speechRate = settings.value.speechRate)
    }

    // --- Settings updates ---

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferences.updateThemeMode(mode)
            syncProfileIfSignedIn()
        }
    }

    fun updateLanguage(language: String) {
        viewModelScope.launch {
            preferences.updateLanguage(language)
            syncProfileIfSignedIn()
        }
    }

    fun updatePersonalization(instructions: String, style: ResponseStyle) {
        viewModelScope.launch {
            preferences.updatePersonalization(instructions, style)
            syncProfileIfSignedIn()
        }
    }

    fun updateChatHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateChatHistoryEnabled(enabled)
        }
    }

    fun updateVoiceAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateVoiceAutoSpeak(enabled)
        }
    }

    fun updateSpeechRate(rate: Float) {
        viewModelScope.launch {
            preferences.updateSpeechRate(rate)
        }
    }

    private fun syncProfileIfSignedIn() {
        val session = _sessionFlow.value
        if (session is UserSession.Authenticated) {
            viewModelScope.launch {
                firestoreRepo.upsertUserProfile(
                    displayName = session.displayName,
                    email = session.email,
                    settings = settings.value
                )
            }
        }
    }

    fun shareActiveChat() {
        val msgs = messages.value
        if (msgs.isEmpty()) return
        val title = conversations.value.firstOrNull { it.id == _uiState.value.activeConversationId }?.title ?: "Chat Lufash"
        val transcript = buildString {
            appendLine("# $title")
            appendLine()
            msgs.forEach { msg ->
                val author = if (msg.role == MessageRole.USER) "You" else "Chat Lufash"
                appendLine("### $author")
                appendLine(msg.content)
                appendLine()
            }
        }
        shareText(transcript, title)
    }

    fun shareAllChats() {
        viewModelScope.launch {
            val session = _sessionFlow.value
            val convs = conversations.value
            if (convs.isEmpty()) return@launch
            val exportText = buildString {
                appendLine("# Chat Lufash Export")
                appendLine()
                when (session) {
                    is UserSession.Guest -> {
                        val all = guestRepo.getConversationsWithMessages(session.guestSessionId)
                        all.forEach { (conv, msgs) ->
                            appendLine("## ${conv.title}")
                            msgs.forEach { msg ->
                                appendLine("**${if (msg.role == MessageRole.USER) "You" else "Chat Lufash"}:** ${msg.content}")
                                appendLine()
                            }
                            appendLine("---")
                            appendLine()
                        }
                    }
                    else -> {
                        convs.forEach { conv ->
                            appendLine("- **${conv.title}** — ${conv.lastMessagePreview}")
                        }
                    }
                }
            }
            shareText(exportText, "Chat Lufash Export")
        }
    }

    private fun shareText(content: String, subject: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, content)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, "Export chat").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(chooser)
    }

    private fun groupConversationsByTime(items: List<Conversation>): Map<ConversationTimeGroup, List<Conversation>> {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startOfToday = cal.timeInMillis
        val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L
        val startOf7Days = startOfToday - 7L * 24L * 60L * 60L * 1000L
        val startOf30Days = startOfToday - 30L * 24L * 60L * 60L * 1000L

        val grouped = linkedMapOf<ConversationTimeGroup, MutableList<Conversation>>()
        ConversationTimeGroup.entries.forEach { grouped[it] = mutableListOf() }

        for (conv in items) {
            val group = when {
                conv.pinned -> ConversationTimeGroup.PINNED
                conv.updatedAtMillis >= startOfToday -> ConversationTimeGroup.TODAY
                conv.updatedAtMillis >= startOfYesterday -> ConversationTimeGroup.YESTERDAY
                conv.updatedAtMillis >= startOf7Days -> ConversationTimeGroup.PREVIOUS_7_DAYS
                conv.updatedAtMillis >= startOf30Days -> ConversationTimeGroup.PREVIOUS_30_DAYS
                else -> ConversationTimeGroup.OLDER
            }
            grouped[group]?.add(conv)
        }
        return grouped.filterValues { it.isNotEmpty() }
    }

    // --- GF MODE Navigation, Setup, and Separate AI Chat ---

    fun openGfMode() {
        viewModelScope.launch {
            val existing = preferences.gfProfile.first()
            if (existing == null) {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.GF_SETUP,
                        gfSaveError = null,
                        gfEditingFromChat = false
                    )
                }
            } else {
                val targetConvId = _uiState.value.activeGfConversationId ?: gfConversations.value.firstOrNull()?.id
                _activeGfConvIdFlow.value = targetConvId
                val confirmed = preferences.gfAdultConfirmed.first()
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.GF_CHAT,
                        activeGfConversationId = targetConvId,
                        gfErrorMessage = null,
                        showGfAdultConfirmDialog = !confirmed
                    )
                }
            }
        }
    }

    fun confirmGfAdultAge() {
        viewModelScope.launch {
            preferences.updateGfAdultConfirmed(true)
            _uiState.update { it.copy(showGfAdultConfirmDialog = false) }
        }
    }

    fun declineGfAdultAge() {
        _uiState.update { it.copy(showGfAdultConfirmDialog = false) }
    }

    // --- Privacy-Controlled Memory Controls (strictly isolated by mode) ---

    fun updateNormalMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.updateNormalMemoryEnabled(enabled) }
    }

    fun updateGfMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.updateGfMemoryEnabled(enabled) }
    }

    fun saveMemory(mode: AiMode, category: String, key: String, value: String) {
        val ownerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, mode)
        viewModelScope.launch {
            try {
                memoryManager.saveApprovedMemory(mode, ownerId, category, key, value)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save memory: ${e.message}")
            }
        }
    }

    fun deleteMemory(mode: AiMode, id: String) {
        val ownerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, mode)
        viewModelScope.launch {
            memoryManager.deleteMemory(id, mode, ownerId)
        }
    }

    fun clearMemories(mode: AiMode) {
        val ownerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, mode)
        viewModelScope.launch {
            memoryManager.clearAllMemories(mode, ownerId)
            memoryManager.clearAllSummaries(mode, ownerId)
        }
    }

    fun openGfProfileEdit() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.GF_SETUP,
                gfSaveError = null,
                gfEditingFromChat = gfProfile.value != null,
                gfReturnToSettings = false
            )
        }
    }

    fun openGfProfileEditFromSettings() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.GF_SETUP,
                gfSaveError = null,
                gfEditingFromChat = gfProfile.value != null,
                gfReturnToSettings = true
            )
        }
    }

    fun closeGfSetup() {
        val state = _uiState.value
        val nextScreen = when {
            state.gfReturnToSettings -> AppScreen.SETTINGS
            state.gfEditingFromChat && gfProfile.value != null -> AppScreen.GF_CHAT
            else -> AppScreen.HOME
        }
        _uiState.update {
            it.copy(
                currentScreen = nextScreen,
                gfSaveError = null,
                gfEditingFromChat = false,
                gfReturnToSettings = false
            )
        }
    }

    fun backFromGfChatToNormal() {
        stopGfGenerating()
        voiceController.stopSpeaking()
        voiceController.cancelListening()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                gfShowVoiceOverlay = false
            )
        }
    }

    fun saveGfProfile(name: String, userNickname: String, photoUriOrPath: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingGfProfile = true, gfSaveError = null) }
            try {
                preferences.saveGfProfile(name, userNickname, photoUriOrPath)
                val targetConvId = _uiState.value.activeGfConversationId ?: gfConversations.value.firstOrNull()?.id
                _activeGfConvIdFlow.value = targetConvId
                val confirmed = preferences.gfAdultConfirmed.first()
                _uiState.update {
                    it.copy(
                        isSavingGfProfile = false,
                        gfSaveError = null,
                        gfEditingFromChat = false,
                        gfReturnToSettings = false,
                        activeGfConversationId = targetConvId,
                        currentScreen = AppScreen.GF_CHAT,
                        showGfAdultConfirmDialog = !confirmed
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save GF profile", e)
                _uiState.update {
                    it.copy(
                        isSavingGfProfile = false,
                        gfSaveError = e.localizedMessage ?: "Failed to save profile photo."
                    )
                }
            }
        }
    }

    fun updateGfComposerText(text: String) {
        _uiState.update { it.copy(gfComposerText = text) }
    }

    fun addGfAttachment(item: AttachmentItem) {
        _uiState.update { state ->
            if (state.gfPendingAttachments.size >= 6) state
            else state.copy(gfPendingAttachments = state.gfPendingAttachments + item)
        }
    }

    fun removeGfAttachment(id: String) {
        _uiState.update { state ->
            state.copy(gfPendingAttachments = state.gfPendingAttachments.filterNot { it.id == id })
        }
    }

    fun selectGfTool(tool: PromptTool?) {
        _uiState.update { it.copy(gfActiveTool = tool) }
    }

    fun clearGfError() {
        _uiState.update { it.copy(gfErrorMessage = null) }
    }

    fun startNewGfChat() {
        stopGfGenerating()
        voiceController.stopSpeaking()
        _activeGfConvIdFlow.value = null
        _uiState.update {
            it.copy(
                activeGfConversationId = null,
                gfStreamingMessage = null,
                gfPendingAttachments = emptyList(),
                gfErrorMessage = null
            )
        }
    }

    fun selectGfConversation(conversationId: String) {
        stopGfGenerating()
        voiceController.stopSpeaking()
        _activeGfConvIdFlow.value = conversationId
        _uiState.update {
            it.copy(
                activeGfConversationId = conversationId,
                gfStreamingMessage = null,
                gfErrorMessage = null
            )
        }
    }

    fun deleteGfConversation(conversationId: String) {
        viewModelScope.launch {
            gfRepo.deleteConversation(conversationId)
            if (_uiState.value.activeGfConversationId == conversationId) {
                startNewGfChat()
            }
        }
    }

    fun sendGfQuickPrompt(prompt: String) {
        _uiState.update { it.copy(gfComposerText = prompt) }
        sendGfMessage()
    }

    fun sendGfMessage(fromVoiceMode: Boolean = false) {
        val state = _uiState.value
        val activeGf = gfProfile.value ?: return
        val prompt = state.gfComposerText.trim()
        val attachments = state.gfPendingAttachments
        if (prompt.isBlank() && attachments.isEmpty()) return
        if (state.gfIsStreaming) return

        val existingConvId = state.activeGfConversationId
        val isNewConv = existingConvId == null
        val convId = existingConvId ?: "gf-conv-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val historySnapshot = gfMessages.value.filter { !it.isStreaming && !it.isError }

        val userMsg = ChatMessage(
            id = "gf-msg-${UUID.randomUUID()}",
            conversationId = convId,
            role = MessageRole.USER,
            content = prompt,
            attachmentNames = attachments.map { it.name },
            attachmentUris = attachments.map { it.uriString },
            createdAtMillis = now
        )
        val assistantMsgId = "gf-msg-${UUID.randomUUID()}"
        val placeholder = ChatMessage(
            id = assistantMsgId,
            conversationId = convId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtMillis = now + 10L,
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                gfComposerText = "",
                gfPendingAttachments = emptyList(),
                activeGfConversationId = convId,
                gfStreamingMessage = placeholder,
                gfIsStreaming = true,
                gfErrorMessage = null
            )
        }
        _activeGfConvIdFlow.value = convId

        val currentSettings = settings.value
        val currentTool = state.gfActiveTool

        gfStreamJob?.cancel()
        gfStreamJob = viewModelScope.launch {
            try {
                if (isNewConv) {
                    val title = prompt.ifBlank { "Chat with ${activeGf.name}" }.replace("\n", " ").take(48)
                    gfRepo.createConversation(
                        Conversation(
                            id = convId,
                            title = title,
                            lastMessagePreview = prompt.take(200),
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    )
                }
                gfRepo.saveMessage(userMsg)
                gfRepo.updateConversationPreview(convId, prompt.ifBlank { "Attachment" })

                val gfOwnerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, AiMode.GF)
                val gfMemEnabled = gfMemoryEnabled.value
                var completedText: String? = null
                var completedModel: String = aiEngine.config.primaryModelName
                var errMsg: String? = null

                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.GF,
                        ownerId = gfOwnerId,
                        conversationId = convId,
                        historyMessages = historySnapshot,
                        userPrompt = prompt,
                        attachments = attachments
                    ),
                    settings = currentSettings,
                    activeTool = currentTool,
                    memoryEnabled = gfMemEnabled,
                    isGuest = _sessionFlow.value !is UserSession.Authenticated,
                    gfProfile = activeGf,
                    gfAdultConfirmed = gfAdultConfirmed.value
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Started -> {
                            _uiState.update { it.copy(activeModelName = event.modelName) }
                        }
                        is StreamEvent.Delta -> {
                            _uiState.update { st ->
                                st.copy(
                                    gfStreamingMessage = st.gfStreamingMessage?.copy(
                                        content = event.accumulatedText,
                                        modelName = event.modelName,
                                        isStreaming = true
                                    )
                                )
                            }
                        }
                        is StreamEvent.Completed -> {
                            completedText = event.fullText
                            completedModel = event.modelName
                        }
                        is StreamEvent.Stopped -> {
                            if (event.partialText.isNotBlank()) {
                                conversationRepo.saveGfMessage(
                                    placeholder.copy(
                                        content = event.partialText,
                                        modelName = event.modelName,
                                        isStreaming = false
                                    )
                                )
                            }
                        }
                        is StreamEvent.Error -> {
                            errMsg = event.message
                        }
                    }
                }
                refreshUsageSnapshot()

                if (errMsg != null || completedText == null) {
                    _uiState.update {
                        it.copy(
                            gfIsStreaming = false,
                            gfStreamingMessage = null,
                            gfErrorMessage = errMsg ?: "Failed to generate a reply. Please try again."
                        )
                    }
                    return@launch
                }

                val finalMsg = placeholder.copy(
                    content = completedText!!,
                    modelName = completedModel,
                    isStreaming = false,
                    isError = false
                )
                conversationRepo.saveGfMessage(finalMsg)
                conversationRepo.updateGfPreview(convId, completedText!!)
                if (gfMemEnabled) {
                    val updatedHistory = historySnapshot + userMsg + finalMsg
                    launch {
                        memoryManager.summarizeOlderMessagesIfNeeded(
                            conversationId = convId,
                            mode = AiMode.GF,
                            ownerId = gfOwnerId,
                            allMessages = updatedHistory,
                            memoryEnabled = gfMemEnabled
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        gfIsStreaming = false,
                        gfStreamingMessage = null
                    )
                }

                if (fromVoiceMode && currentSettings.voiceAutoSpeak) {
                    voiceController.speak(
                        text = completedText!!,
                        messageId = finalMsg.id,
                        languageName = currentSettings.language,
                        speechRate = currentSettings.speechRate
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "GF AI response timed out", e)
                _uiState.update {
                    it.copy(
                        gfIsStreaming = false,
                        gfStreamingMessage = null,
                        gfErrorMessage = "Response timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                val partial = _uiState.value.gfStreamingMessage
                if (partial != null && partial.content.isNotBlank()) {
                    viewModelScope.launch { conversationRepo.saveGfMessage(partial.copy(isStreaming = false)) }
                }
                _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "GF AI call failed", e)
                _uiState.update {
                    it.copy(
                        gfIsStreaming = false,
                        gfStreamingMessage = null,
                        gfErrorMessage = e.localizedMessage ?: "Failed to generate a reply. Please try again."
                    )
                }
            }
        }
    }

    fun stopGfGenerating() {
        gfStreamJob?.cancel()
        gfStreamJob = null
        _uiState.update { it.copy(gfIsStreaming = false) }
    }

    fun regenerateGfMessage(assistantMessageId: String) {
        val activeGf = gfProfile.value ?: return
        val currentList = gfMessages.value
        val idx = currentList.indexOfFirst { it.id == assistantMessageId }
        val userMsg = (if (idx > 0) currentList.subList(0, idx).lastOrNull { it.role == MessageRole.USER }
        else currentList.lastOrNull { it.role == MessageRole.USER }) ?: return
        val convId = _uiState.value.activeGfConversationId ?: return
        val historyBeforeUser = currentList.takeWhile { it.id != userMsg.id }.filter { !it.isStreaming && !it.isError }
        val gfOwnerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, AiMode.GF)

        val placeholder = ChatMessage(
            id = "gf-msg-${UUID.randomUUID()}",
            conversationId = convId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtMillis = System.currentTimeMillis(),
            isStreaming = true
        )
        stopGfGenerating()
        gfStreamJob = viewModelScope.launch {
            _uiState.update {
                it.copy(gfIsStreaming = true, gfStreamingMessage = placeholder, gfErrorMessage = null)
            }
            try {
                conversationRepo.deleteGfMessage(assistantMessageId)
                var completedText: String? = null
                var completedModel: String = aiEngine.config.primaryModelName
                var errMsg: String? = null

                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.GF,
                        ownerId = gfOwnerId,
                        conversationId = convId,
                        historyMessages = historyBeforeUser,
                        userPrompt = userMsg.content,
                        attachments = emptyList()
                    ),
                    settings = settings.value,
                    activeTool = _uiState.value.gfActiveTool,
                    memoryEnabled = gfMemoryEnabled.value,
                    isGuest = _sessionFlow.value !is UserSession.Authenticated,
                    gfProfile = activeGf,
                    gfAdultConfirmed = gfAdultConfirmed.value
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> _uiState.update { st ->
                            st.copy(
                                gfStreamingMessage = st.gfStreamingMessage?.copy(
                                    content = event.accumulatedText,
                                    modelName = event.modelName
                                )
                            )
                        }
                        is StreamEvent.Completed -> {
                            completedText = event.fullText
                            completedModel = event.modelName
                        }
                        is StreamEvent.Error -> errMsg = event.message
                        else -> Unit
                    }
                }
                refreshUsageSnapshot()
                if (errMsg != null || completedText == null) {
                    _uiState.update {
                        it.copy(gfIsStreaming = false, gfStreamingMessage = null, gfErrorMessage = errMsg ?: "Failed to regenerate reply.")
                    }
                    return@launch
                }
                conversationRepo.saveGfMessage(placeholder.copy(content = completedText!!, modelName = completedModel, isStreaming = false))
                _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "GF regenerate failed", e)
                _uiState.update {
                    it.copy(
                        gfIsStreaming = false,
                        gfStreamingMessage = null,
                        gfErrorMessage = e.localizedMessage ?: "Failed to regenerate reply."
                    )
                }
            }
        }
    }

    fun continueGfMessage(assistantMessageId: String) {
        val activeGf = gfProfile.value ?: return
        val currentList = gfMessages.value
        val target = currentList.firstOrNull { it.id == assistantMessageId && it.role == MessageRole.ASSISTANT } ?: return
        if (_uiState.value.gfIsStreaming) return
        val convId = _uiState.value.activeGfConversationId ?: return
        val gfOwnerId = sessionManager.resolveMemoryOwnerId(_sessionFlow.value, AiMode.GF)

        val continuationPrompt = "Continue your previous message naturally from right after: \"${target.content.takeLast(120)}\""
        val placeholder = target.copy(isStreaming = true, isError = false)
        gfStreamJob?.cancel()
        gfStreamJob = viewModelScope.launch {
            _uiState.update { it.copy(gfIsStreaming = true, gfStreamingMessage = placeholder, gfErrorMessage = null) }
            try {
                var appended = ""
                var usedModel = target.modelName ?: aiEngine.config.primaryModelName
                var errMsg: String? = null
                streamingManager.executeStream(
                    input = EngineContextInput(
                        mode = AiMode.GF,
                        ownerId = gfOwnerId,
                        conversationId = convId,
                        historyMessages = currentList.filter { !it.isStreaming && !it.isError },
                        userPrompt = continuationPrompt,
                        attachments = emptyList(),
                        isContinuation = true
                    ),
                    settings = settings.value,
                    activeTool = _uiState.value.gfActiveTool,
                    memoryEnabled = gfMemoryEnabled.value,
                    isGuest = _sessionFlow.value !is UserSession.Authenticated,
                    gfProfile = activeGf,
                    gfAdultConfirmed = gfAdultConfirmed.value
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            appended = event.accumulatedText
                            usedModel = event.modelName
                            val merged = target.content + "\n" + appended
                            _uiState.update { st ->
                                st.copy(gfStreamingMessage = st.gfStreamingMessage?.copy(content = merged, modelName = usedModel))
                            }
                        }
                        is StreamEvent.Completed -> {
                            appended = event.fullText
                            usedModel = event.modelName
                        }
                        is StreamEvent.Error -> errMsg = event.message
                        else -> Unit
                    }
                }
                refreshUsageSnapshot()
                if (errMsg != null || appended.isBlank()) {
                    _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null, gfErrorMessage = errMsg ?: "Could not continue reply.") }
                    return@launch
                }
                val updated = target.copy(content = target.content + "\n" + appended, modelName = usedModel, isStreaming = false)
                conversationRepo.saveGfMessage(updated)
                _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(gfIsStreaming = false, gfStreamingMessage = null) }
                throw e
            }
        }
    }

    fun startGfVoiceDictation() {
        voiceController.startListening(settings.value.language) { transcript ->
            _uiState.update { state ->
                val combined = if (state.gfComposerText.isBlank()) transcript else "${state.gfComposerText} $transcript"
                state.copy(gfComposerText = combined)
            }
        }
    }

    fun openGfVoiceMode() {
        voiceController.clearError()
        _uiState.update { it.copy(gfShowVoiceOverlay = true) }
    }

    fun closeGfVoiceMode() {
        voiceController.cancelListening()
        voiceController.stopSpeaking()
        _uiState.update { it.copy(gfShowVoiceOverlay = false) }
    }

    fun toggleGfVoiceModeListen() {
        if (voiceController.state.value.isListening) {
            voiceController.stopListening()
        } else {
            voiceController.startListening(settings.value.language) { transcript ->
                _uiState.update { it.copy(gfComposerText = transcript) }
                sendGfMessage(fromVoiceMode = true)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        Firebase.auth.removeAuthStateListener(authListener)
        streamJob?.cancel()
        gfStreamJob?.cancel()
        voiceController.release()
    }
}
