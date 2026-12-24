package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.GraphicEq
import com.example.ui.components.VoiceSoundWaveIndicator
import com.example.voice.VoiceEngineStatus
import com.example.voice.VoiceUiState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.AiMode
import com.example.ai.MemoryEntry
import com.example.ai.UsageSnapshot
import com.example.data.model.AppSettings
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UserSession
import com.example.ui.components.LufashLogo
import com.example.ui.components.PrivacyPolicyDialog
import com.example.ui.components.TermsDialog
import com.example.ui.theme.LocalLufashColors
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Memory
import java.util.Locale

private val SUPPORTED_LANGUAGES = listOf(
    "English",
    "Hinglish",
    "Hindi",
    "Spanish",
    "French",
    "German",
    "Japanese",
    "Portuguese",
    "Arabic"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    session: UserSession,
    settings: AppSettings,
    conversationCount: Int,
    pendingGuestMigrationCount: Int,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (String) -> Unit,
    onPersonalizationSave: (String, ResponseStyle) -> Unit,
    onHistoryToggle: (Boolean) -> Unit,
    onVoiceAutoSpeakToggle: (Boolean) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onExportAllChats: () -> Unit,
    onDeleteAllChats: () -> Unit,
    onMigrateGuestChats: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    normalMemoryEnabled: Boolean = true,
    gfMemoryEnabled: Boolean = true,
    normalMemories: List<MemoryEntry> = emptyList(),
    gfMemories: List<MemoryEntry> = emptyList(),
    activeModelName: String = "gemini-4-hydrogen",
    usageSnapshot: UsageSnapshot = UsageSnapshot(0, 30, 0, 120),
    onNormalMemoryToggle: (Boolean) -> Unit = {},
    onGfMemoryToggle: (Boolean) -> Unit = {},
    onAddMemory: (AiMode, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteMemory: (AiMode, String) -> Unit = { _, _ -> },
    onClearMemories: (AiMode) -> Unit = {},
    gfProfileName: String? = null,
    onEditGfProfile: () -> Unit = {},
    voiceState: VoiceUiState = VoiceUiState(),
    onTestVoice: (String) -> Unit = {},
    onStopVoice: () -> Unit = {},
    onReplayVoice: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val lufashColors = LocalLufashColors.current

    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showPersonalizationDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var manageMemoryMode by remember { mutableStateOf<AiMode?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                ),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Account Section
            item {
                SettingsSectionHeader("Account")
                SettingsCard {
                    val subtitle = when (session) {
                        is UserSession.Authenticated -> session.email ?: "Signed in with Google"
                        is UserSession.Guest -> "ID: ${session.guestSessionId} · Local only"
                        UserSession.Unauthenticated -> "Not signed in"
                    }
                    SettingsRow(
                        icon = Icons.Outlined.AccountCircle,
                        title = when (session) {
                            is UserSession.Authenticated -> session.displayName
                            else -> "Guest Session"
                        },
                        subtitle = subtitle,
                        onClick = {
                            if (session is UserSession.Guest) onSignInClick()
                        }
                    )
                    if (session is UserSession.Guest) {
                        HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                        SettingsRow(
                            icon = Icons.Outlined.CloudUpload,
                            title = stringResource(R.string.sign_in_create_account),
                            subtitle = "Sync chats and keep your guest history safe",
                            onClick = onSignInClick,
                            testTag = "settings_sign_in_row"
                        )
                    } else if (session is UserSession.Authenticated) {
                        if (pendingGuestMigrationCount > 0) {
                            HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                            SettingsRow(
                                icon = Icons.Outlined.CloudUpload,
                                title = "Migrate guest chats ($pendingGuestMigrationCount)",
                                subtitle = "Import local guest history into this account",
                                onClick = onMigrateGuestChats,
                                testTag = "settings_migrate_row"
                            )
                        }
                        HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                        SettingsRow(
                            icon = Icons.AutoMirrored.Outlined.Logout,
                            title = stringResource(R.string.sign_out),
                            subtitle = "Switch back to Welcome screen",
                            isDestructive = true,
                            onClick = onSignOutClick,
                            testTag = "settings_sign_out_row"
                        )
                    }
                }
            }

            // Preferences Section
            item {
                SettingsSectionHeader("Preferences")
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Outlined.Palette,
                        title = stringResource(R.string.appearance),
                        subtitle = settings.themeMode.name.lowercase().replaceFirstChar { it.uppercase() },
                        onClick = { showAppearanceDialog = true },
                        testTag = "settings_appearance_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Language,
                        title = stringResource(R.string.language),
                        subtitle = settings.language,
                        onClick = { showLanguageDialog = true },
                        testTag = "settings_language_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Tune,
                        title = stringResource(R.string.personalization),
                        subtitle = if (settings.personalization.isNotBlank()) {
                            "${settings.responseStyle.label} · Custom instructions active"
                        } else {
                            settings.responseStyle.label
                        },
                        onClick = { showPersonalizationDialog = true },
                        testTag = "settings_personalization_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = stringResource(R.string.gf_edit_profile),
                        subtitle = if (!gfProfileName.isNullOrBlank()) "Current GF: $gfProfileName · Tap to edit" else "Not set up yet · Tap to create GF profile",
                        onClick = onEditGfProfile,
                        testTag = "settings_edit_gf_profile_row"
                    )
                }
            }

            // Voice Section
            item {
                SettingsSectionHeader("Voice")
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Outlined.RecordVoiceOver,
                        title = "Auto-play voice replies",
                        subtitle = "Read assistant answers aloud in Voice Mode",
                        checked = settings.voiceAutoSpeak,
                        onCheckedChange = onVoiceAutoSpeakToggle
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    var localRate by remember(settings.speechRate) { mutableFloatStateOf(settings.speechRate) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Speech rate",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = String.format(Locale.US, "%.1fx", localRate),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = localRate,
                            onValueChange = { localRate = it },
                            onValueChangeFinished = { onSpeechRateChange(localRate) },
                            valueRange = 0.7f..1.6f
                        )
                    }
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.GraphicEq,
                        title = "Voice Engine",
                        subtitle = "${voiceState.engineLabel} · ${voiceState.engineStatus.label}\nChirp 3 HD requires a custom Cloud TTS backend.",
                        onClick = {},
                        testTag = "settings_voice_engine_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                onClick = {
                                    if (voiceState.isSpeaking || voiceState.isSynthesizing) {
                                        onStopVoice()
                                    } else {
                                        val lang = if (settings.language in listOf("Hindi", "Hinglish", "English")) settings.language else "Hinglish"
                                        onTestVoice(lang)
                                    }
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_test_voice_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (voiceState.isSpeaking || voiceState.isSynthesizing) Icons.Outlined.Stop else Icons.Outlined.RecordVoiceOver,
                            contentDescription = "Test female voice",
                            tint = if (voiceState.engineStatus == VoiceEngineStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    voiceState.isSynthesizing -> "Generating voice sample…"
                                    voiceState.isSpeaking -> "Stop voice preview"
                                    else -> "Test female voice (${if (settings.language in listOf("Hindi", "Hinglish", "English")) settings.language else "Hinglish"})"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = voiceState.error ?: "Plays a real Gemini TTS sample using Indian female voice",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (voiceState.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (voiceState.isSpeaking) {
                            Spacer(modifier = Modifier.width(8.dp))
                            VoiceSoundWaveIndicator(
                                isActive = true,
                                color = MaterialTheme.colorScheme.primary,
                                maxHeight = 16.dp
                            )
                        } else if (voiceState.canReplay && !voiceState.isSynthesizing) {
                            IconButton(
                                onClick = onReplayVoice,
                                modifier = Modifier.testTag("settings_replay_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Replay,
                                    contentDescription = "Replay voice sample",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Memory & AI Brain Section (strictly isolated Normal vs GF)
            item {
                SettingsSectionHeader("AI Brain & Memory")
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Outlined.Memory,
                        title = "Active Model",
                        subtitle = "$activeModelName · ${usageSnapshot.hourlyUsed}/${usageSnapshot.hourlyLimit} hr · ${usageSnapshot.dailyUsed}/${usageSnapshot.dailyLimit} day",
                        onClick = {},
                        testTag = "settings_ai_model_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsToggleRow(
                        icon = Icons.Outlined.Psychology,
                        title = "Normal Chat memory",
                        subtitle = if (normalMemoryEnabled) "${normalMemories.size} saved item${if (normalMemories.size == 1) "" else "s"} · Isolated from GF Mode" else "Memory paused for Normal Chat",
                        checked = normalMemoryEnabled,
                        onCheckedChange = onNormalMemoryToggle
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Psychology,
                        title = "Manage Normal Chat memory",
                        subtitle = "Inspect, add, or delete saved preferences",
                        onClick = { manageMemoryMode = AiMode.NORMAL },
                        testTag = "settings_manage_normal_memory_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsToggleRow(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = "GF Mode memory",
                        subtitle = if (gfMemoryEnabled) "${gfMemories.size} saved item${if (gfMemories.size == 1) "" else "s"} · Separate from Normal Chat" else "Memory paused for GF Mode",
                        checked = gfMemoryEnabled,
                        onCheckedChange = onGfMemoryToggle
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = "Manage GF Mode memory",
                        subtitle = "Inspect, add, or delete GF companion memories",
                        onClick = { manageMemoryMode = AiMode.GF },
                        testTag = "settings_manage_gf_memory_row"
                    )
                }
            }

            // Data Controls & Chat History
            item {
                SettingsSectionHeader(stringResource(R.string.data_controls))
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Outlined.History,
                        title = stringResource(R.string.chat_history),
                        subtitle = if (settings.chatHistoryEnabled) {
                            "$conversationCount saved conversation${if (conversationCount == 1) "" else "s"}"
                        } else {
                            "History paused — new chats won't be saved"
                        },
                        checked = settings.chatHistoryEnabled,
                        onCheckedChange = onHistoryToggle
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Share,
                        title = stringResource(R.string.export_chats),
                        subtitle = "Share conversations as Markdown text",
                        onClick = onExportAllChats,
                        testTag = "settings_export_row"
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.DeleteOutline,
                        title = if (session is UserSession.Guest) "Delete all local chats" else "Delete all cloud chats",
                        subtitle = "Permanently remove saved conversations",
                        isDestructive = true,
                        onClick = { showDeleteAllDialog = true },
                        testTag = "settings_delete_all_row"
                    )
                }
            }

            // About & Legal
            item {
                SettingsSectionHeader("About")
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Outlined.Policy,
                        title = stringResource(R.string.privacy_policy),
                        subtitle = "How your local & synced data is handled",
                        onClick = { showPrivacyDialog = true }
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Info,
                        title = "Terms of Service",
                        subtitle = "Usage guidelines and terms",
                        onClick = { showTermsDialog = true }
                    )
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    SettingsRow(
                        icon = Icons.Outlined.Info,
                        title = stringResource(R.string.about_app),
                        subtitle = "Version 1.0 · Native Jetpack Compose",
                        onClick = { showAboutDialog = true }
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showAppearanceDialog = false },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.appearance)) },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onThemeChange(mode)
                                    showAppearanceDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    onThemeChange(mode)
                                    showAppearanceDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppearanceDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    SUPPORTED_LANGUAGES.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onLanguageChange(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.language == lang,
                                onClick = {
                                    onLanguageChange(lang)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = lang, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showPersonalizationDialog) {
        var instructions by remember(settings.personalization) { mutableStateOf(settings.personalization) }
        var style by remember(settings.responseStyle) { mutableStateOf(settings.responseStyle) }
        AlertDialog(
            onDismissRequest = { showPersonalizationDialog = false },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.personalization)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Response style",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ResponseStyle.entries.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { style = item }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = style == item, onClick = { style = item })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = item.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it.take(2000) },
                        label = { Text("Custom instructions") },
                        placeholder = { Text("e.g., I'm a Kotlin developer, prefer concise examples.") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onPersonalizationSave(instructions, style)
                    showPersonalizationDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPersonalizationDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Delete all conversations?") },
            text = {
                Text(
                    text = "This permanently removes all ${if (session is UserSession.Guest) "local guest" else "synced cloud"} conversations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteAllChats()
                    showDeleteAllDialog = false
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showPrivacyDialog) PrivacyPolicyDialog { showPrivacyDialog = false }
    if (showTermsDialog) TermsDialog { showTermsDialog = false }

    manageMemoryMode?.let { mode ->
        val entries = if (mode == AiMode.GF) gfMemories else normalMemories
        var newKey by remember(mode) { mutableStateOf("") }
        var newValue by remember(mode) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { manageMemoryMode = null },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = { Text("${mode.displayName} Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Only user-approved memories stored here are shared with ${mode.displayName}. Memories are never mixed across modes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newKey,
                        onValueChange = { newKey = it.take(60) },
                        label = { Text("Label (e.g., Favorite language)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newValue,
                        onValueChange = { newValue = it.take(240) },
                        label = { Text("Detail to remember") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (entries.isNotEmpty()) {
                            TextButton(onClick = { onClearMemories(mode) }) {
                                Text("Clear all", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }
                        TextButton(
                            onClick = {
                                if (newKey.isNotBlank() && newValue.isNotBlank()) {
                                    onAddMemory(mode, "User", newKey, newValue)
                                    newKey = ""
                                    newValue = ""
                                }
                            }
                        ) {
                            Text("Save memory")
                        }
                    }
                    HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
                    if (entries.isEmpty()) {
                        Text(
                            text = "No saved memories yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = lufashColors.textTertiary
                        )
                    } else {
                        entries.take(8).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.key,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = entry.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteMemory(mode, entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete memory",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { manageMemoryMode = null }) {
                    Text(stringResource(R.string.done))
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = lufashColors.drawerBackground,
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LufashLogo(size = 32.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(R.string.brand_uppercase))
                }
            },
            text = {
                Text(
                    text = "Chat Lufash v1.0\n\nBuilt natively with Kotlin, Jetpack Compose, and Material 3. Guest sessions are persisted locally via Room, optional Google accounts sync via Cloud Firestore, and streaming AI responses run securely through Firebase AI Logic.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.done))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp, top = 6.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val lufashColors = LocalLufashColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(lufashColors.composerBackground)
            .border(1.dp, lufashColors.border, RoundedCornerShape(18.dp))
    ) {
        content()
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = tint
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
