package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.GfProfile
import com.example.data.model.MessageRole
import com.example.data.model.PromptTool
import com.example.ui.components.AttachmentSheet
import com.example.ui.components.MarkdownText
import com.example.ui.components.MessageComposer
import com.example.ui.components.VoiceModeOverlay
import com.example.ui.components.VoiceSoundWaveIndicator
import com.example.ui.theme.LocalLufashColors
import com.example.voice.VoiceUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GfChatScreen(
    gfProfile: GfProfile,
    gfConversations: List<Conversation>,
    activeGfConversationId: String?,
    messages: List<ChatMessage>,
    composerText: String,
    pendingAttachments: List<AttachmentItem>,
    activeTool: PromptTool?,
    isStreaming: Boolean,
    errorMessage: String?,
    voiceState: VoiceUiState,
    showVoiceOverlay: Boolean,
    onBackToNormalChat: () -> Unit,
    onEditProfile: () -> Unit,
    onNewGfChat: () -> Unit,
    onSelectGfConversation: (String) -> Unit,
    onDeleteGfConversation: (String) -> Unit,
    onComposerTextChange: (String) -> Unit,
    onAddAttachment: (AttachmentItem) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSelectTool: (PromptTool?) -> Unit,
    onSendMessage: () -> Unit,
    onSendQuickPrompt: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onRegenerateMessage: (String) -> Unit,
    onClearError: () -> Unit,
    onStartVoiceDictation: () -> Unit,
    onOpenVoiceMode: () -> Unit,
    onCloseVoiceMode: () -> Unit,
    onToggleVoiceListen: () -> Unit,
    onSpeakMessage: (ChatMessage) -> Unit,
    onStopVoicePlayback: () -> Unit,
    onContinueMessage: (String) -> Unit = {},
    showAdultConfirmDialog: Boolean = false,
    onConfirmAdultAge: () -> Unit = {},
    onDeclineAdultAge: () -> Unit = {},
    onPauseVoicePlayback: () -> Unit = {},
    onResumeVoicePlayback: () -> Unit = {},
    onReplayVoicePlayback: () -> Unit = {}
) {
    BackHandler(onBack = onBackToNormalChat)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val lufashColors = LocalLufashColors.current

    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var deleteConfirmConv by remember { mutableStateOf<Conversation?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVoiceAction by remember { mutableStateOf<String?>(null) }

    val hasMicPermission = remember(showVoiceOverlay, voiceState) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    val photoFile = remember(gfProfile.photoPath) { File(gfProfile.photoPath) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        uris.forEach { uri ->
            val name = queryGfDisplayName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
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
            val name = queryGfDisplayName(context, uri) ?: "document.txt"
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
            val file = File(cacheDir, "gf_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (_: Exception) {
            scope.launch { snackbarHostState.showSnackbar("Unable to open camera on this device.") }
        }
    }

    val cameraPermissionNeededMsg = stringResource(R.string.camera_permission_needed)
    val voicePermissionNeededMsg = stringResource(R.string.voice_permission_needed)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraCapture()
        else scope.launch { snackbarHostState.showSnackbar(cameraPermissionNeededMsg) }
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
            scope.launch { snackbarHostState.showSnackbar(voicePermissionNeededMsg) }
        }
        pendingVoiceAction = null
    }

    fun triggerCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraCapture() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun triggerVoiceDictation() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) onStartVoiceDictation()
        else {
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
                        onClick = onBackToNormalChat,
                        modifier = Modifier.testTag("gf_chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.gf_back_to_normal)
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onEditProfile)
                    ) {
                        GfAvatar(photoFile = photoFile, size = 34.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = gfProfile.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "GF MODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = lufashColors.textTertiary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNewGfChat,
                        modifier = Modifier.testTag("gf_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EditNote,
                            contentDescription = stringResource(R.string.gf_new_chat)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("gf_more_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "GF options"
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = lufashColors.composerBackground
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.gf_edit_profile)) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = {
                                    menuExpanded = false
                                    onEditProfile()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("GF chat history") },
                                leadingIcon = { Icon(Icons.Outlined.History, null) },
                                onClick = {
                                    menuExpanded = false
                                    showHistorySheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.gf_back_to_normal)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null) },
                                onClick = {
                                    menuExpanded = false
                                    onBackToNormalChat()
                                }
                            )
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
                // Warm minimal empty state with her photo avatar & name
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    GfAvatar(photoFile = photoFile, size = 84.dp)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Hi ${gfProfile.userNickname} ❤️",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${gfProfile.name} is here to talk with you.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(26.dp))
                    val starters = listOf(
                        "Hey, kaisa raha aaj ka din?",
                        "Miss kar raha tha tumhe ❤️",
                        "Tell me something sweet",
                        "Let's just talk about anything"
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        starters.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { text ->
                                    Surface(
                                        color = lufashColors.composerBackground,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, lufashColors.border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onSendQuickPrompt(text) }
                                    ) {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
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
                        val isSpeakingThis = voiceState.isSpeaking && voiceState.speakingMessageId == msg.id
                        val isLastAssistant = msg.role == MessageRole.ASSISTANT && index == messages.lastIndex

                        if (msg.role == MessageRole.USER) {
                            GfUserBubble(message = msg)
                        } else {
                            GfAssistantRow(
                                photoFile = photoFile,
                                message = msg,
                                isSpeaking = isSpeakingThis,
                                showRegenerate = isLastAssistant && !isStreaming,
                                onCopy = {
                                    scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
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

                    if (!errorMessage.isNullOrBlank()) {
                        item(key = "gf_error_banner") {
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

            AnimatedVisibility(
                visible = showScrollToBottom && messages.isNotEmpty(),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(messages.lastIndex) } },
                    shape = CircleShape,
                    containerColor = lufashColors.composerBackground,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.border(1.dp, lufashColors.borderStrong, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_scroll_bottom)
                    )
                }
            }
        }
    }

    if (showAttachmentSheet) {
        AttachmentSheet(
            activeTool = activeTool,
            onDismiss = { showAttachmentSheet = false },
            onUploadPhotos = {
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onTakePhoto = ::triggerCamera,
            onUploadFiles = {
                filePickerLauncher.launch(arrayOf("text/*", "application/json", "application/xml", "application/pdf", "*/*"))
            },
            onOpenCamera = ::triggerCamera,
            onSelectTool = onSelectTool
        )
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = lufashColors.drawerBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "${gfProfile.name} · Chat History",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                if (gfConversations.isEmpty()) {
                    Text(
                        text = "No saved GF chats yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = lufashColors.textTertiary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    gfConversations.forEach { conv ->
                        val isActive = conv.id == activeGfConversationId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isActive) lufashColors.userBubble else MaterialTheme.colorScheme.surface)
                                .clickable {
                                    showHistorySheet = false
                                    onSelectGfConversation(conv.id)
                                }
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (conv.lastMessagePreview.isNotBlank()) {
                                    Text(
                                        text = conv.lastMessagePreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = lufashColors.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { deleteConfirmConv = conv }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.delete_chat),
                                    tint = lufashColors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleteConfirmConv?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmConv = null },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.delete_chat)) },
            text = { Text("Delete \"${target.title}\" permanently?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteGfConversation(target.id)
                    deleteConfirmConv = null
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmConv = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAdultConfirmDialog) {
        AlertDialog(
            onDismissRequest = onDeclineAdultAge,
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text("18+ Virtual Companion Notice") },
            text = {
                Text(
                    text = "${gfProfile.name} is a virtual AI companion, not a real person.\n\nConfirm that you are 18+ to unlock romantic adult-oriented conversations, or continue in standard sweet & playful mode. Boundaries and consent are always respected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmAdultAge,
                    modifier = Modifier.testTag("gf_confirm_18_button")
                ) {
                    Text("I am 18+")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDeclineAdultAge,
                    modifier = Modifier.testTag("gf_decline_18_button")
                ) {
                    Text("Keep standard mode")
                }
            }
        )
    }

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
private fun GfAvatar(
    photoFile: File,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val lufashColors = LocalLufashColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(lufashColors.composerBackground)
            .border(1.dp, lufashColors.borderStrong, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = photoFile,
            contentDescription = "Girlfriend avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        )
    }
}

@Composable
private fun GfUserBubble(message: ChatMessage) {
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
                    if (uri != null && (name.endsWith(".jpg", true) || name.endsWith(".png", true) || name.startsWith("photo_") || name.startsWith("camera_"))) {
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
                            Icon(Icons.Outlined.Description, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun GfAssistantRow(
    photoFile: File,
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
        GfAvatar(photoFile = photoFile, size = 30.dp, modifier = Modifier.padding(top = 2.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (message.content.isBlank() && message.isStreaming) {
                Text(
                    text = "Typing…",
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

            if (message.isStreaming) {
                TextButton(
                    onClick = onStopGenerating,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Outlined.Stop, stringResource(R.string.stop_generating), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.stop_generating), style = MaterialTheme.typography.labelSmall)
                }
            } else if (message.content.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(message.content))
                        copied = true
                        onCopy()
                    }) {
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
                            modifier = Modifier.testTag("gf_continue_generation_button")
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

private fun queryGfDisplayName(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (_: Exception) {
        null
    }
}
