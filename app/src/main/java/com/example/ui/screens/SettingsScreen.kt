package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppPreferences
import com.example.data.catalog.KadixCatalog
import com.example.data.model.AppThemeMode
import com.example.data.model.LanguagePref
import com.example.data.model.ResponseStyle
import com.example.ui.components.KadixBrandBadge
import com.example.voice.VoiceLocale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    isAuthenticated: Boolean,
    preferences: LocalAppPreferences,
    voiceLocale: VoiceLocale,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onLanguageChange: (LanguagePref) -> Unit,
    onResponseStyleChange: (ResponseStyle) -> Unit,
    onVoiceLocaleChange: (VoiceLocale) -> Unit,
    onVoiceAutoSpeakChange: (Boolean) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onMemoryConsentChange: (Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenHistory: () -> Unit,
    onClearAllMemories: () -> Unit,
    onClearAllChats: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var confirmAction by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Appearance
            item {
                SettingsSectionCard(title = "Appearance") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            // Language Preference
            item {
                SettingsSectionCard(title = "Language Preference") {
                    Text(
                        text = "Choose how KADIX AI understands and responds across English and বাংলা.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LanguagePref.entries.forEach { lang ->
                            FilterChip(
                                selected = preferences.preferredLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                }
            }

            // AI Response Preferences
            item {
                SettingsSectionCard(title = "AI Response Style") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ResponseStyle.entries.forEach { style ->
                            FilterChip(
                                selected = preferences.responseStyle == style,
                                onClick = { onResponseStyleChange(style) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Text(
                        text = preferences.responseStyle.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Voice Settings
            item {
                SettingsSectionCard(title = "Voice Settings") {
                    Text(
                        text = "Speech Recognition Language",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceLocale.entries.forEach { locale ->
                            FilterChip(
                                selected = voiceLocale == locale,
                                onClick = { onVoiceLocaleChange(locale) },
                                label = { Text("${locale.label} (${locale.tag})") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Speak AI Replies", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Read completed replies aloud automatically",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.voiceAutoSpeak,
                            onCheckedChange = onVoiceAutoSpeakChange
                        )
                    }
                    Text(
                        text = "Speech Rate: ${(preferences.speechRate * 10).roundToInt() / 10f}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = preferences.speechRate,
                        onValueChange = onSpeechRateChange,
                        valueRange = 0.6f..1.6f
                    )
                }
            }

            // Memory Management
            item {
                SettingsSectionCard(title = "Memory Management") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Personal AI Memory", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Allow approved memories to personalize Gemini replies",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.memoryConsentEnabled,
                            onCheckedChange = onMemoryConsentChange
                        )
                    }
                    SettingsActionRow(
                        icon = Icons.Rounded.Psychology,
                        label = "Manage Saved Memories",
                        onClick = onOpenMemory
                    )
                    if (isAuthenticated) {
                        SettingsActionRow(
                            icon = Icons.Rounded.DeleteForever,
                            label = "Clear All Personal Memory",
                            isDestructive = true,
                            onClick = { confirmAction = "memory" }
                        )
                    }
                }
            }

            // Chat History Management
            item {
                SettingsSectionCard(title = "Chat History Management") {
                    SettingsActionRow(
                        icon = Icons.Rounded.History,
                        label = "Browse Saved Conversations",
                        onClick = onOpenHistory
                    )
                    if (isAuthenticated) {
                        SettingsActionRow(
                            icon = Icons.Rounded.DeleteForever,
                            label = "Clear All Chat History",
                            isDestructive = true,
                            onClick = { confirmAction = "history" }
                        )
                    }
                }
            }

            // Privacy & Brand Info
            item {
                SettingsSectionCard(title = "Privacy, Support & About") {
                    SettingsActionRow(
                        icon = Icons.Rounded.Phone,
                        label = "Contact Support (${KadixCatalog.OFFICIAL_CONTACT_PHONE})",
                        onClick = { KadixCatalog.openPhoneDialer(context) }
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.PrivacyTip,
                        label = "Privacy & Data Controls",
                        onClick = { showPrivacyDialog = true }
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Info,
                        label = "About KADIX AI & KADIX DIGITAL",
                        onClick = { showAboutDialog = true }
                    )
                }
            }

            // Account Action
            item {
                if (isAuthenticated) {
                    Button(
                        onClick = onSignOutClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("settings_sign_out_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                } else {
                    Button(
                        onClick = onSignInClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("settings_sign_in_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign In with Google")
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Information") },
            text = {
                Text(
                    "• Your conversations and personal memories are strictly isolated to your authenticated Google account.\n" +
                        "• KADIX AI never saves conversations into permanent memory without your explicit approval.\n" +
                        "• Images attached for analysis stay local on your device and are sent only for the active Gemini request.\n" +
                        "• Microphone access is triggered only when you tap Voice Input.\n" +
                        "• KADIX Store purchases happen exclusively on the official SupportKori storefront."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KadixBrandBadge(sizeDp = 38)
                    Column {
                        Text("KADIX AI", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("by KADIX DIGITAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            },
            text = {
                Text(
                    "Version 1.0 — Professional Full Edition\n\n" +
                        "Your Intelligence. Your Workspace.\n\n" +
                        "KADIX AI is the official intelligent workspace assistant by KADIX DIGITAL, combining bilingual Gemini reasoning, voice interaction, multimodal vision, user-controlled memory, and direct store access.\n\n" +
                        "Store: ${KadixCatalog.OFFICIAL_STORE_URL}\n" +
                        "Contact: ${KadixCatalog.OFFICIAL_CONTACT_PHONE}"
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("OK") }
            }
        )
    }

    confirmAction?.let { action ->
        val isMemory = action == "memory"
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(if (isMemory) "Clear Personal Memory?" else "Clear Chat History?") },
            text = {
                Text(
                    if (isMemory) {
                        "This permanently removes all saved personal AI memories from your account."
                    } else {
                        "This permanently deletes all saved cloud conversations and messages."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmAction = null
                        if (isMemory) onClearAllMemories() else onClearAllChats()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmAction = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = tint)
        }
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}
