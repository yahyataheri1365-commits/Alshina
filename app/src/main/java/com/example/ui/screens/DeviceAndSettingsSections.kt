package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.findActivity
import com.example.data.DarkModeChoice
import com.example.data.ShinaModelChoice
import com.example.data.UsageLog
import com.example.data.UserProfile
import com.example.device.DeviceController
import com.example.ui.theme.ShinaError
import com.example.ui.theme.ShinaSuccess

@Composable
fun DeviceControlSection() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var volumePercent by remember { mutableFloatStateOf(DeviceController.getMediaVolumePercent(context).toFloat()) }
    var brightness by remember { mutableFloatStateOf(0.8f) }
    var urlInput by remember { mutableStateOf("https://") }
    var alarmHour by remember { mutableStateOf("8") }
    var alarmMinute by remember { mutableStateOf("0") }
    var alarmLabel by remember { mutableStateOf("یادآور شینا") }
    val apps = remember { DeviceController.getLaunchableApps(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("صدای رسانه: ${volumePercent.toInt()}%", style = MaterialTheme.typography.titleMedium)
                    }
                    Slider(
                        value = volumePercent,
                        onValueChange = {
                            volumePercent = it
                            DeviceController.setMediaVolumePercent(context, it.toInt())
                        },
                        valueRange = 0f..100f
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Brightness6, null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("روشنایی صفحه برنامه: ${(brightness * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    }
                    Slider(
                        value = brightness,
                        onValueChange = {
                            brightness = it
                            DeviceController.setWindowBrightness(activity, it)
                        },
                        valueRange = 0.1f..1f
                    )
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("دستورات سریع مجاز", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { DeviceController.openDialer(context) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Call, null, Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تماس")
                        }
                        OutlinedButton(onClick = { DeviceController.openSmsComposer(context) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Message, null, Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("پیامک")
                        }
                        OutlinedButton(onClick = { DeviceController.openSystemSettings(context, Settings.ACTION_SETTINGS) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تنظیمات")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("باز کردن وب‌سایت") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { DeviceController.openWebsite(context, urlInput) }) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = "باز کردن")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = alarmHour, onValueChange = { alarmHour = it.filter(Char::isDigit).take(2) }, label = { Text("ساعت") }, singleLine = true, modifier = Modifier.width(74.dp))
                        OutlinedTextField(value = alarmMinute, onValueChange = { alarmMinute = it.filter(Char::isDigit).take(2) }, label = { Text("دقیقه") }, singleLine = true, modifier = Modifier.width(74.dp))
                        OutlinedTextField(value = alarmLabel, onValueChange = { alarmLabel = it }, label = { Text("عنوان یادآور") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            DeviceController.createAlarm(
                                context,
                                alarmHour.toIntOrNull() ?: 8,
                                alarmMinute.toIntOrNull() ?: 0,
                                alarmLabel
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Alarm, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تنظیم یادآور در ساعت سیستم")
                    }
                }
            }
        }

        if (apps.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Rounded.Apps, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("باز کردن سریع برنامه‌ها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    apps.forEach { app ->
                        Surface(
                            onClick = { DeviceController.launchApp(context, app.packageName) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "حریم خصوصی: تمام کنترل‌ها صرفاً از طریق APIهای رسمی و Intentهای بدون مجوز حساس اندروید (بدون Accessibility یا شنود اعلان‌ها) اجرا می‌شوند.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
fun SettingsAndAdminSection(
    profile: UserProfile?,
    usageLogs: List<UsageLog>,
    savedBackendUrl: String,
    onSelectModel: (ShinaModelChoice) -> Unit,
    onVoiceTuningChanged: (speed: Double, pitch: Double) -> Unit,
    onDarkModeChanged: (DarkModeChoice) -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAllData: () -> Unit
) {
    val selectedModel = ShinaModelChoice.fromRaw(profile?.preferredModel)
    val darkMode = DarkModeChoice.fromRaw(profile?.darkMode)
    var voiceSpeed by remember(profile?.voiceSpeed) { mutableFloatStateOf((profile?.voiceSpeed ?: 1.0).toFloat()) }
    var voicePitch by remember(profile?.voicePitch) { mutableFloatStateOf((profile?.voicePitch ?: 1.0).toFloat()) }
    var backendInput by remember(savedBackendUrl) { mutableStateOf(savedBackendUrl) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val totalLogs = usageLogs.size
    val okLogs = usageLogs.count { it.succeeded }
    val avgLatency = if (usageLogs.isNotEmpty()) usageLogs.map { it.latencyMs }.average().toLong() else 0L

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Admin / Usage Analytics Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("پنل مدیریت و آمار مصرف", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatMini("پیام‌ها", "${profile?.totalMessages ?: 0}")
                        StatMini("توکن تخمینی", "${profile?.totalTokensEstimate ?: 0}")
                        StatMini("موفقیت", "$okLogs/$totalLogs")
                        StatMini("تأخیر", "${avgLatency}ms")
                    }
                }
            }
        }

        // Model & Theme Preferences
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("مدل هوش مصنوعی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShinaModelChoice.entries.forEach { choice ->
                            FilterChip(
                                selected = selectedModel == choice,
                                onClick = { onSelectModel(choice) },
                                label = { Text(choice.persianName) }
                            )
                        }
                    }

                    Text("ظاهر برنامه", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DarkModeChoice.entries.forEach { mode ->
                            FilterChip(
                                selected = darkMode == mode,
                                onClick = { onDarkModeChanged(mode) },
                                label = { Text(mode.persianLabel) }
                            )
                        }
                    }

                    Text("سرعت صدا: ${"%.2f".format(voiceSpeed)}x", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = voiceSpeed,
                        onValueChange = { voiceSpeed = it },
                        onValueChangeFinished = { onVoiceTuningChanged(voiceSpeed.toDouble(), voicePitch.toDouble()) },
                        valueRange = 0.6f..1.8f
                    )

                    Text("زیر و بم صدا (Pitch): ${"%.2f".format(voicePitch)}", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = voicePitch,
                        onValueChange = { voicePitch = it },
                        onValueChangeFinished = { onVoiceTuningChanged(voiceSpeed.toDouble(), voicePitch.toDouble()) },
                        valueRange = 0.6f..1.6f
                    )
                }
            }
        }

        // Optional External Backend Endpoint
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اتصال به سرور اختصاصی (اختیاری)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "برای اتصال مدل‌های OpenAI / Qwen / DeepSeek از طریق Backend امن (FastAPI + PostgreSQL)، نشانی HTTPS سرور خود را ثبت کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = backendInput,
                            onValueChange = { backendInput = it },
                            label = { Text("https://api.example.com") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onSaveBackendUrl(backendInput) }) {
                            Text("ثبت")
                        }
                    }
                }
            }
        }

        // Recent Usage Logs
        if (usageLogs.isNotEmpty()) {
            item {
                Text("گزارش درخواست‌های اخیر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(usageLogs.take(10), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${log.feature} • ${log.modelId}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("ورودی ${log.inputTokens} / خروجی ${log.outputTokens} توکن • ${log.latencyMs}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            if (log.succeeded) "موفق" else "خطا",
                            color = if (log.succeeded) ShinaSuccess else ShinaError,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Account Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Logout, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("خروج از حساب کاربری")
                }
                Button(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ShinaError),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.DeleteForever, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("حذف کامل اطلاعات حساب")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف کامل اطلاعات") },
            text = { Text("تمام گفتگوها، حافظه، پروژه‌های کدنویسی، وظایف عامل و گزارش‌های مصرف شما برای همیشه پاک می‌شوند. آیا مطمئن هستید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShinaError)
                ) { Text("بله، حذف شود") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("انصراف") } }
        )
    }
}

@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
