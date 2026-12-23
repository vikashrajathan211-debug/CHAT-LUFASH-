package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalLufashColors

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val lufashColors = LocalLufashColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lufashColors.drawerBackground,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.privacy_policy),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PolicySection(
                    title = "Guest Mode Storage",
                    body = "When using Chat Lufash as a guest, all conversations are stored locally on your device inside an encrypted app database. You can delete individual chats or clear all local data at any time."
                )
                PolicySection(
                    title = "Optional Google Account Sync",
                    body = "If you choose to sign in with Google, your synced conversations and preferences are isolated to your account in Cloud Firestore and protected by strict owner-only security rules."
                )
                PolicySection(
                    title = "AI Processing & Security",
                    body = "Messages and attachments you send are processed securely via Firebase AI Logic with App Check attestation. No API keys are stored in the client app."
                )
                PolicySection(
                    title = "Microphone & Camera",
                    body = "Microphone access is used only while you actively use voice dictation or Voice Mode. Camera and photo selections are used only for the images you choose to attach."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.done))
            }
        }
    )
}

@Composable
fun TermsDialog(onDismiss: () -> Unit) {
    val lufashColors = LocalLufashColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lufashColors.drawerBackground,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Terms of Service",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PolicySection(
                    title = "Use of Chat Lufash",
                    body = "Chat Lufash is an AI assistant designed for writing, coding, research, and conversation. Please review important AI-generated answers independently before relying on them."
                )
                PolicySection(
                    title = "Guest & Registered Sessions",
                    body = "Guest mode requires no account and remains local to your device. Creating or signing in with a Google account unlocks cloud synchronization and optional migration of your guest chats."
                )
                PolicySection(
                    title = "Responsible Use",
                    body = "Do not use the service to generate harmful, illegal, or abusive content. You retain control over your conversation history and may export or delete it at any time."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.done))
            }
        }
    )
}

@Composable
fun MigrateGuestDialog(
    guestChatCount: Int,
    isMigrating: Boolean,
    onMigrate: () -> Unit,
    onKeepSeparate: () -> Unit
) {
    val lufashColors = LocalLufashColors.current
    AlertDialog(
        onDismissRequest = { if (!isMigrating) onKeepSeparate() },
        containerColor = lufashColors.drawerBackground,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.migrate_guest_title),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Text(
                text = "You have $guestChatCount local guest conversation${if (guestChatCount == 1) "" else "s"} on this device. Would you like to copy them safely into your Google account so nothing is lost?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onMigrate,
                enabled = !isMigrating,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(if (isMigrating) "Migrating…" else stringResource(R.string.migrate_now))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepSeparate,
                enabled = !isMigrating
            ) {
                Text(stringResource(R.string.keep_separate))
            }
        }
    )
}

@Composable
fun UpgradePlanDialog(
    isGuest: Boolean,
    onSignInClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val lufashColors = LocalLufashColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lufashColors.drawerBackground,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Chat Lufash Sync",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isGuest) {
                        "Sign in with your Google account to unlock multi-device Cloud Sync, backup for your guest history, and synced personalization—at no extra cost."
                    } else {
                        "Your account already includes Gemini streaming chat, multimodal image & file attachments, voice mode, and encrypted Firestore sync across your devices."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text("• Real-time streaming with automatic model failover", style = MaterialTheme.typography.bodySmall)
                Text("• Photo, camera & document attachments", style = MaterialTheme.typography.bodySmall)
                Text("• Hands-free Voice Mode & TTS playback", style = MaterialTheme.typography.bodySmall)
                Text("• Safe migration from local guest mode", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            if (isGuest) {
                Button(
                    onClick = { onDismiss(); onSignInClick() },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(stringResource(R.string.continue_with_google))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.done))
                }
            }
        },
        dismissButton = {
            if (isGuest) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun PolicySection(title: String, body: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
