package com.example.device

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream

data class InstalledAppSummary(
    val label: String,
    val packageName: String
)

/**
 * Play Creator Program compliant device controller.
 * Uses only official zero-permission Intents, AudioManager, Window attributes, and SAF URIs.
 * Does NOT use AccessibilityService, NotificationListenerService, or QUERY_ALL_PACKAGES.
 */
object DeviceController {

    fun openWebsite(context: Context, url: String): Boolean = runCatching {
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openDialer(context: Context, phoneNumber: String = ""): Boolean = runCatching {
        val uri = if (phoneNumber.isBlank()) Uri.parse("tel:") else Uri.parse("tel:${Uri.encode(phoneNumber)}")
        val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openSmsComposer(context: Context, phoneNumber: String = "", body: String = ""): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun createAlarm(context: Context, hour: Int, minute: Int, label: String): Boolean = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "یادآور شینا" })
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openSystemSettings(context: Context, action: String = Settings.ACTION_SETTINGS): Boolean = runCatching {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun getMediaVolumePercent(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current * 100f) / max).toInt().coerceIn(0, 100)
    }

    fun setMediaVolumePercent(context: Context, percent: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt().coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    fun setWindowBrightness(activity: Activity?, brightness01: Float) {
        val window = activity?.window ?: return
        val params = window.attributes
        params.screenBrightness = brightness01.coerceIn(0.05f, 1.0f)
        window.attributes = params
    }

    fun shareText(context: Context, title: String, text: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "اشتراک‌گذاری با").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    fun getLaunchableApps(context: Context): List<InstalledAppSummary> = runCatching {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { resolveInfo ->
                InstalledAppSummary(
                    label = resolveInfo.loadLabel(pm).toString(),
                    packageName = resolveInfo.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .sortedBy { it.label.lowercase() }
            .take(24)
    }.getOrDefault(emptyList())

    fun launchApp(context: Context, packageName: String): Boolean = runCatching {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        true
    }.getOrDefault(false)

    /**
     * Reads file names and short text snippets from a user-selected ZIP URI via SAF.
     */
    fun inspectZipUri(context: Context, uri: Uri): String {
        val sb = StringBuilder()
        var entryCount = 0
        var snippetBudget = 12_000
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                sb.appendLine("ساختار فایل ZIP انتخاب‌شده:")
                while (entry != null && entryCount < 120) {
                    entryCount++
                    sb.appendLine("- ${entry.name} (${entry.size} bytes)")
                    val isReadable = !entry.isDirectory && listOf(
                        ".kt", ".java", ".py", ".js", ".ts", ".html", ".css", ".json", ".xml", ".md", ".gradle", ".kts"
                    ).any { entry.name.endsWith(it, ignoreCase = true) }

                    if (isReadable && snippetBudget > 200) {
                        val reader = BufferedReader(InputStreamReader(zip))
                        val snippet = buildString {
                            var lines = 0
                            while (lines < 40 && length < 1500) {
                                val line = reader.readLine() ?: break
                                appendLine(line)
                                lines++
                            }
                        }
                        if (snippet.isNotBlank()) {
                            sb.appendLine("```")
                            sb.append(snippet)
                            sb.appendLine("```")
                            snippetBudget -= snippet.length
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw IllegalStateException("امکان خواندن فایل انتخاب‌شده وجود ندارد.")
        return sb.toString()
    }
}
