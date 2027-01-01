package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ShinaModelChoice
import com.example.ui.components.ModelPill
import com.example.ui.components.ShinaOrbVisualizer
import com.example.ui.components.VoiceStatusChip
import com.example.ui.components.VoiceWaveBars
import com.example.voice.VoiceStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    displayName: String,
    activeModelId: String,
    selectedModelChoice: ShinaModelChoice,
    voiceStatus: VoiceStatus,
    audioLevel: Float,
    partialTranscript: String,
    voiceError: String?,
    continuousServiceRunning: Boolean,
    isGenerating: Boolean,
    memoryCount: Int,
    onMicClick: () -> Unit,
    onStopSpeakingClick: () -> Unit,
    onToggleContinuousService: (Boolean) -> Unit,
    onSendPrompt: (String) -> Unit,
    onSelectModel: (ShinaModelChoice) -> Unit,
    onOpenChat: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenCoder: () -> Unit,
    onOpenMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var messageInput by remember { mutableStateOf("") }
    var showModelSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "شینا | ShinaAI",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "سلام $displayName، چطور کمکت کنم؟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ModelPill(
                modelId = activeModelId,
                onClick = { showModelSheet = true },
                modifier = Modifier.testTag("home_model_pill")
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Live Voice Status Indicator
        VoiceStatusChip(status = voiceStatus)

        Spacer(modifier = Modifier.height(8.dp))

        // Glowing Shina Orb
        ShinaOrbVisualizer(
            voiceStatus = voiceStatus,
            audioLevel = audioLevel,
            orbSize = 188.dp,
            onClick = onMicClick,
            modifier = Modifier.testTag("shina_orb_button")
        )

        // Waveform & Transcript
        VoiceWaveBars(
            active = voiceStatus == VoiceStatus.LISTENING || voiceStatus == VoiceStatus.SPEAKING,
            audioLevel = audioLevel,
            color = if (voiceStatus == VoiceStatus.SPEAKING) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
        )

        AnimatedVisibility(visible = partialTranscript.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(top = 8.dp)
            ) {
                Text(
                    text = partialTranscript,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        AnimatedVisibility(visible = voiceError != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(top = 8.dp)
            ) {
                Text(
                    text = voiceError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Primary Mic & Interrupt Controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (voiceStatus == VoiceStatus.SPEAKING) {
                IconButton(
                    onClick = onStopSpeakingClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier.testTag("interrupt_speech_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeOff,
                        contentDescription = "قطع صحبت شینا",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            FloatingActionButton(
                onClick = onMicClick,
                shape = CircleShape,
                containerColor = if (voiceStatus == VoiceStatus.LISTENING) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                modifier = Modifier.size(72.dp).testTag("home_mic_button")
            ) {
                Icon(
                    imageVector = if (voiceStatus == VoiceStatus.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (voiceStatus == VoiceStatus.LISTENING) "توقف شنود" else "شروع گفتگو صوتی",
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = onOpenChat,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier.testTag("open_chat_history_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "تاریخچه گفتگوها",
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Wake Word Foreground Service Card
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.dp,
                if (continuousServiceRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hearing,
                        contentDescription = null,
                        tint = if (continuousServiceRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "شنود مداوم «سلام شینا»",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "همراه با اعلان دائمی اندروید و رعایت محدودیت باتری",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = continuousServiceRunning,
                    onCheckedChange = onToggleContinuousService,
                    modifier = Modifier.testTag("wake_word_switch")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Quick Input Composer
        Row(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                placeholder = { Text("پیامی برای شینا بنویسید...") },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.weight(1f).testTag("home_message_input")
            )
            FilledIconButton(
                onClick = {
                    if (messageInput.isNotBlank()) {
                        val txt = messageInput
                        messageInput = ""
                        onSendPrompt(txt)
                    }
                },
                enabled = messageInput.isNotBlank() && !isGenerating,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.size(50.dp).testTag("home_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "ارسال پیام"
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Quick Access Shortcuts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = onOpenAgent,
                label = { Text("عامل هوشمند") },
                leadingIcon = { Icon(Icons.Rounded.RocketLaunch, null, Modifier.size(18.dp)) }
            )
            AssistChip(
                onClick = onOpenCoder,
                label = { Text("برنامه‌نویس هوشمند") },
                leadingIcon = { Icon(Icons.Rounded.Code, null, Modifier.size(18.dp)) }
            )
            AssistChip(
                onClick = onOpenMemory,
                label = { Text("حافظه ($memoryCount)") },
                leadingIcon = { Icon(Icons.Rounded.Memory, null, Modifier.size(18.dp)) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Suggested Persian Prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "برنامه امروز من را بچین",
                "یک صفحه وب فارسی طراحی کن",
                "تفاوت Kotlin و Python چیست؟",
                "یک یادآور برای ساعت ۸ بساز"
            ).forEach { prompt ->
                Surface(
                    onClick = { onSendPrompt(prompt) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showModelSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = "انتخاب مدل هوش مصنوعی",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "تمام مدل‌های Gemini به‌صورت امن از طریق Firebase AI Logic بدون کلید داخل APK اجرا می‌شوند.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                ShinaModelChoice.entries.forEach { choice ->
                    Surface(
                        onClick = {
                            onSelectModel(choice)
                            showModelSheet = false
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = if (choice == selectedModelChoice) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            RadioButton(
                                selected = choice == selectedModelChoice,
                                onClick = {
                                    onSelectModel(choice)
                                    showModelSheet = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = choice.persianName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = choice.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
