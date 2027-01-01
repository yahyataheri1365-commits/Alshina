package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ShinaModelChoice(
    val persianName: String,
    val description: String,
    val modelId: String
) {
    AUTO(
        persianName = "انتخاب خودکار هوشمند",
        description = "بهترین مدل را بر اساس نوع وظیفه انتخاب می‌کند",
        modelId = "gemini-4-hydrogen"
    ),
    GEMINI_4_HYDROGEN(
        persianName = "Gemini 4 Hydrogen",
        description = "تعادل عالی بین هوش، کدنویسی و سرعت",
        modelId = "gemini-4-hydrogen"
    ),
    GEMINI_3_8_FLASH(
        persianName = "Gemini 3.8 Flash",
        description = "قدرتمند برای تحلیل، برنامه‌ریزی و متن طولانی",
        modelId = "gemini-3.8-flash"
    ),
    GEMINI_3_5_FLASH_LITE(
        persianName = "Gemini 3.5 Flash-Lite",
        description = "فوق‌العاده سریع برای پاسخ صوتی و دستورات کوتاه",
        modelId = "gemini-3.5-flash-lite"
    );

    companion object {
        fun fromRaw(raw: String?): ShinaModelChoice =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

enum class DarkModeChoice(val persianLabel: String) {
    DARK("تاریک"),
    LIGHT("روشن"),
    SYSTEM("هماهنگ با سیستم");

    companion object {
        fun fromRaw(raw: String?): DarkModeChoice =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class MemoryCategory(val persianLabel: String) {
    PREFERENCE("ترجیحات"),
    PROJECT("پروژه‌ها"),
    FACT("اطلاعات"),
    SETTING("تنظیمات"),
    COMMAND("دستورات");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: FACT
    }
}

enum class CodeLanguage(val persianLabel: String, val extension: String, val defaultFile: String) {
    KOTLIN("Kotlin", "kt", "Main.kt"),
    ANDROID_COMPOSE("Android Compose", "kt", "Screen.kt"),
    PYTHON("Python", "py", "app.py"),
    JAVA("Java", "java", "Main.java"),
    WEB("HTML / CSS / JS", "html", "index.html"),
    DESKTOP("Windows Desktop (C#)", "cs", "Program.cs");

    companion object {
        fun fromRaw(raw: String?): CodeLanguage =
            entries.firstOrNull { it.name == raw } ?: KOTLIN
    }
}

enum class AgentTaskStatus(val persianLabel: String) {
    PLANNING("در حال برنامه‌ریزی"),
    AWAITING_APPROVAL("منتظر تأیید شما"),
    RUNNING("در حال اجرا"),
    COMPLETED("تکمیل شد"),
    FAILED("خطا"),
    CANCELLED("متوقف شد");

    companion object {
        fun fromRaw(raw: String?): AgentTaskStatus =
            entries.firstOrNull { it.name == raw } ?: PLANNING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "کاربر شینا",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredModel: String = ShinaModelChoice.AUTO.name,
    val memoryEnabled: Boolean = true,
    val voiceSpeed: Double = 1.0,
    val voicePitch: Double = 1.0,
    val darkMode: String = DarkModeChoice.DARK.name,
    val wakeWordEnabled: Boolean = false,
    val totalMessages: Long = 0L,
    val totalTokensEstimate: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "گفتگوی جدید",
    val modelUsed: String = "gemini-4-hydrogen",
    val messageCount: Long = 0L,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "USER",
    val content: String = "",
    val modelId: String = "gemini-4-hydrogen",
    val tokensEstimate: Long = 0L,
    val voiceInput: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.FACT.name,
    val keyTitle: String = "",
    val content: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentStep(
    val title: String = "",
    val tool: String = "GENERAL",
    val status: String = "PENDING",
    val requiresApproval: Boolean = false,
    val output: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "title" to title.take(200),
        "tool" to tool.take(60),
        "status" to status,
        "requiresApproval" to requiresApproval,
        "output" to output.take(3000)
    )
}

@Keep
@IgnoreExtraProperties
data class AgentTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goal: String = "",
    val status: String = AgentTaskStatus.PLANNING.name,
    val summary: String = "",
    val steps: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSteps(): List<AgentStep> = steps.map { m ->
        AgentStep(
            title = (m["title"] as? String).orEmpty(),
            tool = (m["tool"] as? String).orEmpty().ifBlank { "GENERAL" },
            status = (m["status"] as? String).orEmpty().ifBlank { "PENDING" },
            requiresApproval = (m["requiresApproval"] as? Boolean) ?: false,
            output = (m["output"] as? String).orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CodeProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val language: String = CodeLanguage.KOTLIN.name,
    val description: String = "",
    val fileName: String = "Main.kt",
    val codeContent: String = "",
    val explanation: String = "",
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsageLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val modelId: String = "gemini-4-hydrogen",
    val feature: String = "CHAT",
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val latencyMs: Long = 0L,
    val succeeded: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
