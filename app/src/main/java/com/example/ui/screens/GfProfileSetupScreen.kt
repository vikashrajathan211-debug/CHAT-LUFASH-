package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GfProfile
import com.example.ui.theme.LocalLufashColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GfProfileSetupScreen(
    existingProfile: GfProfile?,
    isSaving: Boolean,
    saveError: String?,
    onBack: () -> Unit,
    onCreateProfile: (name: String, userNickname: String, photoUriOrPath: String) -> Unit
) {
    BackHandler(onBack = onBack)
    val lufashColors = LocalLufashColors.current

    var photoUriOrPath by remember(existingProfile) {
        mutableStateOf(existingProfile?.photoPath.orEmpty())
    }
    var gfName by remember(existingProfile) {
        mutableStateOf(existingProfile?.name.orEmpty())
    }
    var userNickname by remember(existingProfile) {
        mutableStateOf(existingProfile?.userNickname.orEmpty())
    }

    var photoError by remember { mutableStateOf<String?>(null) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var nicknameError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoUriOrPath = uri.toString()
            photoError = null
        }
    }

    val imageModel: Any? = remember(photoUriOrPath) {
        when {
            photoUriOrPath.isBlank() -> null
            photoUriOrPath.startsWith("content://") || photoUriOrPath.startsWith("file://") -> photoUriOrPath
            else -> File(photoUriOrPath)
        }
    }

    val isEditing = existingProfile != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) stringResource(R.string.gf_edit_profile) else stringResource(R.string.gf_mode),
                        style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.8.sp)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gf_setup_back_button")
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isEditing) stringResource(R.string.gf_edit_profile) else stringResource(R.string.gf_setup_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                // 1. GIRLFRIEND PHOTO (Large circular placeholder + preview + Upload/Replace Photo button)
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .clip(CircleShape)
                        .background(lufashColors.composerBackground)
                        .border(
                            width = 2.dp,
                            color = if (photoError != null) MaterialTheme.colorScheme.error else lufashColors.borderStrong,
                            shape = CircleShape
                        )
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("gf_photo_picker_circle"),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageModel != null) {
                        AsyncImage(
                            model = imageModel,
                            contentDescription = "Selected girlfriend photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = "Girlfriend photo placeholder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, lufashColors.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = lufashColors.composerBackground,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    modifier = Modifier.testTag("gf_upload_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (imageModel != null) {
                            stringResource(R.string.gf_replace_photo)
                        } else {
                            stringResource(R.string.gf_upload_photo)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (photoError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = photoError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                // 2. GIRLFRIEND NAME
                OutlinedTextField(
                    value = gfName,
                    onValueChange = {
                        gfName = it.take(60)
                        if (nameError != null) nameError = null
                    },
                    label = { Text(stringResource(R.string.gf_name_label)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = lufashColors.borderStrong,
                        focusedContainerColor = lufashColors.composerBackground,
                        unfocusedContainerColor = lufashColors.composerBackground
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gf_name_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 3. USER NICKNAME
                OutlinedTextField(
                    value = userNickname,
                    onValueChange = {
                        userNickname = it.take(40)
                        if (nicknameError != null) nicknameError = null
                    },
                    label = { Text(stringResource(R.string.gf_nickname_label)) },
                    placeholder = { Text(stringResource(R.string.gf_nickname_hint)) },
                    singleLine = true,
                    isError = nicknameError != null,
                    supportingText = nicknameError?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words
                    ),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = lufashColors.borderStrong,
                        focusedContainerColor = lufashColors.composerBackground,
                        unfocusedContainerColor = lufashColors.composerBackground
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gf_nickname_input")
                )

                if (!saveError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = saveError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.weight(1f, fill = true))
                Spacer(modifier = Modifier.height(28.dp))

                // CREATE BUTTON
                Button(
                    onClick = {
                        val validPhoto = photoUriOrPath.isNotBlank()
                        val validName = gfName.trim().isNotBlank()
                        val validNick = userNickname.trim().isNotBlank()

                        photoError = if (!validPhoto) "Please upload a photo to continue." else null
                        nameError = if (!validName) "Please enter her name." else null
                        nicknameError = if (!validNick) "Please enter what she should call you." else null

                        if (validPhoto && validName && validNick) {
                            onCreateProfile(gfName.trim(), userNickname.trim(), photoUriOrPath)
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("gf_create_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (isEditing) stringResource(R.string.gf_save_changes) else stringResource(R.string.gf_create_button),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
