package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PromptTool
import com.example.ui.theme.LocalLufashColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentSheet(
    activeTool: PromptTool?,
    onDismiss: () -> Unit,
    onUploadPhotos: () -> Unit,
    onTakePhoto: () -> Unit,
    onUploadFiles: () -> Unit,
    onOpenCamera: () -> Unit,
    onSelectTool: (PromptTool?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lufashColors = LocalLufashColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = lufashColors.drawerBackground,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.attachment_menu_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // 4 Quick Media Actions (Upload Photos, Take Photo, Upload Files, Camera)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickMediaTile(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.attachment_upload_photos),
                    onClick = { onDismiss(); onUploadPhotos() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_upload_photos")
                )
                QuickMediaTile(
                    icon = Icons.Outlined.PhotoCamera,
                    label = stringResource(R.string.attachment_take_photo),
                    onClick = { onDismiss(); onTakePhoto() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_take_photo")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickMediaTile(
                    icon = Icons.Outlined.FolderOpen,
                    label = stringResource(R.string.attachment_upload_files),
                    onClick = { onDismiss(); onUploadFiles() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_upload_files")
                )
                QuickMediaTile(
                    icon = Icons.Outlined.CameraAlt,
                    label = stringResource(R.string.attachment_camera),
                    onClick = { onDismiss(); onOpenCamera() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_camera")
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = lufashColors.border, thickness = 1.dp)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Tools",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            PromptTool.entries.forEach { tool ->
                val isSelected = activeTool == tool
                val icon = when (tool) {
                    PromptTool.DEEP_RESEARCH -> Icons.Outlined.AutoAwesome
                    PromptTool.CODE_MODE -> Icons.Outlined.Code
                    PromptTool.STEP_BY_STEP -> Icons.Outlined.FormatListNumbered
                    PromptTool.CONCISE_MODE -> Icons.Outlined.ShortText
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) lufashColors.userBubble else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .clickable {
                            onSelectTool(if (isSelected) null else tool)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("tool_${tool.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(lufashColors.composerBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tool.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMediaTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lufashColors = LocalLufashColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(lufashColors.composerBackground)
            .border(1.dp, lufashColors.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
