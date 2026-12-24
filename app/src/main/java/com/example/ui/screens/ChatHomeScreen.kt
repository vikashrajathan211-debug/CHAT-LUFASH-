package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationTimeGroup
import com.example.data.model.MessageRole
import com.example.data.model.PromptTool
import com.example.data.model.UserSession
import com.example.ui.components.AttachmentSheet
import com.example.ui.components.LufashLogo
import com.example.ui.components.MarkdownText
import com.example.ui.components.MessageComposer
import com.example.ui.components.UpgradePlanDialog
import com.example.ui.components.VoiceModeOverlay
import com.example.ui.components.VoiceSoundWaveIndicator
import com.example.ui.theme.LocalLufashColors
import com.example.voice.VoiceUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private data class StarterPrompt(
    val title: String,
    val prompt: String
)

private val STARTER_PROMPTS = listOf(
    StarterPrompt("Explain a concept", "Explain quantum entanglement simply with an everyday analogy."),
    StarterPrompt("Write Kotlin code", "Write a clean Kotlin Coroutines retry helper with exponential backoff."),
    StarterPrompt("Plan my day", "Help me structure a focused 4-hour deep work schedule."),
    StarterPrompt("Draft a message", "Draft a polite, concise follow-up email after a product interview.")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatHomeScreen(
    session: UserSession,
    settings: AppSettings,
    groupedConversations: Map<ConversationTimeGroup, List<Conversation>>,
    activeConversationId: String?,
    activeConversationTitle: String?,
    messages: List<ChatMessage>,
    composerText: String,
    pendingAttachments: List<AttachmentItem>,
    activeTool: PromptTool?,
    isStreaming: Boolean,
    errorMessage: String?,
    voiceState: VoiceUiState,
    showVoiceOverlay: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onComposerTextChange: (String) -> Unit,
    onAddAttachment: (AttachmentItem) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSelectTool: (PromptTool?) -> Unit,
    onSendMessage: () -> Unit,
    onSendQuickPrompt: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onRegenerateMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onTogglePinConversation: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onSignInClick: () -> Unit,
    onClearError: () -> Unit,
    onStartVoiceDictation: () -> Unit,
    onOpenVoiceMode: () -> Unit,
    onCloseVoiceMode: () -> Unit,
    onToggleVoiceListen: () -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopVoicePlayback: () -> Unit,
    onExportActiveChat: () -> Unit,
    gfProfile: com.example.data.model.GfProfile? = null,
    onOpenGfMode: () -> Unit = {},
    onContinueMessage: (String) -> Unit = {},
    onPauseVoicePlayback: () -> Unit = {},
    onResumeVoicePlayback: () -> Unit = {},
    onReplayVoicePlayback: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val lufashColors = LocalLufashColors.current

    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showUpgradeDialog by remember { mutableStateOf(false) }
    var topMenuExpanded by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVoiceAction by remember { mutableStateOf<String?>(null) } // "dictate" or "mode"

    val hasMicPermission = remember(showVoiceOverlay, voiceState) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    // Photo Picker launcher (zero-permission, Play-policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        uris.forEach { uri ->
            val name = queryDisplayName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            onAddAttachment(
                AttachmentItem(
                    id = UUID.randomUUID().toString(),
                    uriString = uri.toString(),
                    name = name,
                    mimeType = mime,
                    type = AttachmentType.IMAGE
                )
            )
        }
    }

    // SAF File Picker launcher (zero-permission, Play-policy compliant)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val name = queryDisplayName(context, uri) ?: "document.txt"
            val mime = context.contentResolver.getType(uri) ?: "text/plain"
            val type = if (mime.startsWith("image/")) AttachmentType.IMAGE else AttachmentType.FILE
            onAddAttachment(
                AttachmentItem(
                    id = UUID.randomUUID().toString(),
                    uriString = uri.toString(),
                    name = name,
                    mimeType = mime,
                    type = type
                )
            )
        }
    }

    // Camera capture launcher via FileProvider
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onAddAttachment(
                AttachmentItem(
                    id = UUID.randomUUID().toString(),
                    uriString = uri.toString(),
                    name = "camera_${System.currentTimeMillis()}.jpg",
                    mimeType = "image/jpeg",
                    type = AttachmentType.IMAGE
                )
            )
        }
        pendingCameraUri = null
    }

    fun launchCameraCapture() {
        try {
            val cacheDir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val file = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            scope.launch {
                snackbarHostState.showSnackbar("Unable to open camera on this device.")
            }
        }
    }

    val cameraPermissionNeededMsg = stringResource(R.string.camera_permission_needed)
    val voicePermissionNeededMsg = stringResource(R.string.voice_permission_needed)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(cameraPermissionNeededMsg)
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            when (pendingVoiceAction) {
                "dictate" -> onStartVoiceDictation()
                "mode" -> onOpenVoiceMode()
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(voicePermissionNeededMsg)
            }
        }
        pendingVoiceAction = null
    }

    fun triggerCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun triggerVoiceDictation() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartVoiceDictation()
        } else {
            pendingVoiceAction = "dictate"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun triggerVoiceMode() {
        onOpenVoiceMode()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            pendingVoiceAction = "mode"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Surface voice errors subtly via snackbar when overlay is closed
    LaunchedEffect(voiceState.error, showVoiceOverlay) {
        val err = voiceState.error
        if (!err.isNullOrBlank() && !showVoiceOverlay) {
            snackbarHostState.showSnackbar(err)
        }
    }

    // Auto-scroll when new messages arrive or streaming expands
    val showScrollToBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible < total - 2
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty() && !showScrollToBottom) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChatDrawerContent(
                session = session,
                groupedConversations = groupedConversations,
                activeConversationId = activeConversationId,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                onNewChatClick = {
                    scope.launch { drawerState.close() }
                    onNewChat()
                },
                onSelectConversation = { convId ->
                    scope.launch { drawerState.close() }
                    onSelectConversation(convId)
                },
                onRenameConversation = onRenameConversation,
                onTogglePinConversation = onTogglePinConversation,
                onDeleteConversation = onDeleteConversation,
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                },
                onSignInClick = {
                    scope.launch { drawerState.close() }
                    onSignInClick()
                },
                onUpgradeClick = {
                    scope.launch { drawerState.close() }
                    showUpgradeDialog = true
                },
                gfProfile = gfProfile,
                onOpenGfMode = {
                    scope.launch { drawerState.close() }
                    onOpenGfMode()
                },
                onNormalChatClick = {
                    scope.launch { drawerState.close() }
                }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("sidebar_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.cd_open_sidebar),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activeConversationTitle?.takeIf { it.isNotBlank() && it != "New Chat" }
                                    ?: stringResource(R.string.brand_uppercase),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = if (activeConversationTitle.isNullOrBlank() || activeConversationTitle == "New Chat") 1.2.sp else 0.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (session is UserSession.Guest) {
                                Surface(
                                    color = lufashColors.composerBackground,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, lufashColors.border)
                                ) {
                                    Text(
                                        text = "Guest",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onNewChat,
                            modifier = Modifier.testTag("topbar_new_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = stringResource(R.string.cd_new_chat),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        if (activeConversationId != null && messages.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { topMenuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "Conversation options"
                                    )
                                }
                                DropdownMenu(
                                    expanded = topMenuExpanded,
                                    onDismissRequest = { topMenuExpanded = false },
                                    containerColor = lufashColors.composerBackground
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Share chat") },
                                        leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                        onClick = {
                                            topMenuExpanded = false
                                            onExportActiveChat()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.settings)) },
                                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) },
                                        onClick = {
                                            topMenuExpanded = false
                                            onOpenSettings()
                                        }
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.statusBarsPadding()
                )
            },
            bottomBar = {
                MessageComposer(
                    text = composerText,
                    onTextChange = onComposerTextChange,
                    attachments = pendingAttachments,
                    onRemoveAttachment = onRemoveAttachment,
                    activeTool = activeTool,
                    onClearTool = { onSelectTool(null) },
                    isStreaming = isStreaming,
                    onAttachClick = { showAttachmentSheet = true },
                    onMicClick = ::triggerVoiceDictation,
                    onVoiceModeClick = ::triggerVoiceMode,
                    onSendClick = onSendMessage,
                    onStopClick = onStopGenerating
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (messages.isEmpty()) {
                    // Screen 2: Centered minimalist ChatGPT home greeting
                    EmptyChatHome(
                        language = settings.language,
                        onPromptSelected = onSendQuickPrompt
                    )
                } else {
                    // Screen 3: Streaming Conversation Thread
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .widthIn(max = 820.dp)
                            .fillMaxSize()
                            .align(Alignment.TopCenter)
                    ) {
                        itemsIndexed(
                            items = messages,
                            key = { _, msg -> msg.id }
                        ) { index, msg ->
                            val showTimestamp = index == 0 ||
                                (msg.createdAtMillis - messages[index - 1].createdAtMillis) > 10 * 60 * 1000L
                            val isSpeakingThis = voiceState.isSpeaking && voiceState.speakingMessageId == msg.id
                            val isLastAssistant = msg.role == MessageRole.ASSISTANT && index == messages.lastIndex

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showTimestamp) {
                                    Text(
                                        text = formatMessageTimestamp(msg.createdAtMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lufashColors.textTertiary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp)
                                    )
                                }
                                if (msg.role == MessageRole.USER) {
                                    UserMessageBubble(message = msg)
                                } else {
                                    AssistantMessageRow(
                                        message = msg,
                                        isSpeaking = isSpeakingThis,
                                        showRegenerate = isLastAssistant && !isStreaming,
                                        onCopy = {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Copied to clipboard")
                                            }
                                        },
                                        onRegenerate = { onRegenerateMessage(msg.id) },
                                        onContinue = { onContinueMessage(msg.id) },
                                        onReadAloud = {
                                            if (isSpeakingThis) onStopVoicePlayback() else onSpeakMessage(msg)
                                        },
                                        onStopGenerating = onStopGenerating
                                    )
                                }
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            item(key = "error_banner") {
                                Surface(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ErrorOutline,
                                            contentDescription = "Error",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = errorMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onClearError) {
                                            Text("Dismiss")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating Scroll-to-latest-message button
                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToBottom && messages.isNotEmpty(),
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch {
                                listState.animateScrollToItem(messages.lastIndex)
                            }
                        },
                        shape = CircleShape,
                        containerColor = lufashColors.composerBackground,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .border(1.dp, lufashColors.borderStrong, CircleShape)
                            .testTag("scroll_bottom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_scroll_bottom)
                        )
                    }
                }
            }
        }
    }

    // Screen 5: Attachment Bottom Sheet
    if (showAttachmentSheet) {
        AttachmentSheet(
            activeTool = activeTool,
            onDismiss = { showAttachmentSheet = false },
            onUploadPhotos = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = ::triggerCamera,
            onUploadFiles = {
                filePickerLauncher.launch(
                    arrayOf("text/*", "application/json", "application/xml", "application/pdf", "*/*")
                )
            },
            onOpenCamera = ::triggerCamera,
            onSelectTool = onSelectTool
        )
    }

    // Upgrade / Sync info dialog
    if (showUpgradeDialog) {
        UpgradePlanDialog(
            isGuest = session is UserSession.Guest,
            onSignInClick = onSignInClick,
            onDismiss = { showUpgradeDialog = false }
        )
    }

    // Screen 6: Full-screen Voice Mode Overlay
    AnimatedVisibility(
        visible = showVoiceOverlay,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        VoiceModeOverlay(
            voiceState = voiceState,
            isAiThinking = isStreaming && messages.lastOrNull()?.content.isNullOrBlank(),
            latestAssistantReply = messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty(),
            hasMicPermission = hasMicPermission,
            onRequestPermission = {
                pendingVoiceAction = "mode"
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onToggleListen = onToggleVoiceListen,
            onStopPlayback = onStopVoicePlayback,
            onPausePlayback = onPauseVoicePlayback,
            onResumePlayback = onResumeVoicePlayback,
            onReplayPlayback = onReplayVoicePlayback,
            onDismiss = onCloseVoiceMode
        )
    }
}

@Composable
private fun EmptyChatHome(
    language: String,
    onPromptSelected: (String) -> Unit
) {
    val lufashColors = LocalLufashColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LufashLogo(size = 56.dp, circular = true, showBorder = true)
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.home_greeting),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))

        // Subtle horizontal starter chips
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 500.dp)
        ) {
            STARTER_PROMPTS.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { starter ->
                        Surface(
                            color = lufashColors.composerBackground,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, lufashColors.border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onPromptSelected(starter.prompt) }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = starter.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = starter.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lufashColors.textTertiary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserMessageBubble(message: ChatMessage) {
    val lufashColors = LocalLufashColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        if (message.attachmentUris.isNotEmpty() || message.attachmentNames.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                message.attachmentNames.forEachIndexed { idx, name ->
                    val uri = message.attachmentUris.getOrNull(idx)
                    if (uri != null && (name.endsWith(".jpg", true) || name.endsWith(".png", true) || name.endsWith(".webp", true) || name.startsWith("photo_") || name.startsWith("camera_"))) {
                        AsyncImage(
                            model = uri,
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, lufashColors.border, RoundedCornerShape(14.dp))
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(lufashColors.composerBackground)
                                .border(1.dp, lufashColors.border, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (message.content.isNotBlank()) {
            Surface(
                color = lufashColors.userBubble,
                shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantMessageRow(
    message: ChatMessage,
    isSpeaking: Boolean,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onContinue: () -> Unit,
    onReadAloud: () -> Unit,
    onStopGenerating: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val lufashColors = LocalLufashColors.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        LufashLogo(
            size = 28.dp,
            circular = true,
            showBorder = true,
            modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (message.content.isBlank() && message.isStreaming) {
                Text(
                    text = "Thinking…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else if (message.isError) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                MarkdownText(
                    markdown = message.content,
                    isStreaming = message.isStreaming
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Action Bar
            if (message.isStreaming) {
                TextButton(
                    onClick = onStopGenerating,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = stringResource(R.string.stop_generating),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.stop_generating),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            } else if (message.content.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(message.content))
                            copied = true
                            onCopy()
                        }
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.copy_response),
                            tint = if (copied) lufashColors.success else lufashColors.textTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onReadAloud) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Outlined.Stop else Icons.Outlined.VolumeUp,
                            contentDescription = if (isSpeaking) stringResource(R.string.voice_stop_playback) else stringResource(R.string.read_aloud),
                            tint = if (isSpeaking) MaterialTheme.colorScheme.primary else lufashColors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (isSpeaking) {
                        VoiceSoundWaveIndicator(
                            isActive = true,
                            color = MaterialTheme.colorScheme.primary,
                            barCount = 4,
                            maxHeight = 14.dp,
                            barWidth = 2.5.dp,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    if (showRegenerate || message.isError) {
                        IconButton(onClick = onRegenerate) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.regenerate),
                                tint = lufashColors.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (showRegenerate && !message.isError) {
                        TextButton(
                            onClick = onContinue,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("continue_generation_button")
                        ) {
                            Text(
                                text = "Continue",
                                style = MaterialTheme.typography.labelSmall,
                                color = lufashColors.textTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMessageTimestamp(epochMillis: Long): String {
    val formatter = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}
