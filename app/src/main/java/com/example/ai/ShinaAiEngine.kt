package com.example.ai

import android.util.Log
import com.example.data.AgentStep
import com.example.data.ChatMessage
import com.example.data.CodeLanguage
import com.example.data.MemoryItem
import com.example.data.ShinaModelChoice
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ShinaAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedCodeResult(
    val fileName: String,
    val code: String,
    val explanation: String,
    val modelUsed: String
)

data class AgentPlanResult(
    val summary: String,
    val steps: List<AgentStep>,
    val modelUsed: String
)

data class ExtractedMemory(
    val category: String,
    val keyTitle: String,
    val content: String
)

class ShinaAiEngine {

    private val systemPrompt = """
        نام تو «شینا» (ShinaAI) است؛ یک دستیار هوش مصنوعی حرفه‌ای، فارسی‌زبان، دقیق، مودب و هوشمند.
        اصول رفتاری:
        - همیشه به زبان فارسی روان، شفاف و طبیعی پاسخ بده (مگر کاربر زبان دیگری بخواهد).
        - هرگز ادعای انجام عملیاتی را که واقعاً اجرا نشده نکن؛ اگر کاری نیازمند تأیید کاربر یا ابزار خارجی است شفاف بگو.
        - در کدنویسی، کد کامل، تمیز و قابل اجرا ارائه بده و توضیحات فنی را به فارسی بنویس.
        - در مکالمات صوتی، پاسخ‌ها را موجز، طبیعی و خواندنی بنویس.
        - هرگز اطلاعات حساس یا کلید API را تولید یا درخواست نکن.
    """.trimIndent()

    private fun buildTextModel(modelName: String, level: ThinkingLevel, instruction: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(instruction) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val hydrogenModel by lazy {
        buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
    }

    private val flashModel by lazy {
        buildTextModel("gemini-3.8-flash", ThinkingLevel.LOW, systemPrompt)
    }

    private val flashLiteModel by lazy {
        buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)
    }

    // Structured Agent Plan schema
    private val agentPlanSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Brief Persian summary of the plan"),
            "steps" to Schema.array(
                description = "Ordered steps to complete the user's goal (max 8 steps)",
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Step title in Persian"),
                        "tool" to Schema.enumeration(
                            values = listOf("ANALYZER", "CODE_WRITER", "WEB_ARCHITECT", "DOC_WRITER", "DEVICE_ACTION", "GITHUB", "VERIFIER"),
                            description = "Tool category for this step"
                        ),
                        "requiresApproval" to Schema.boolean(description = "True if sensitive/external action needs user confirmation")
                    )
                )
            )
        )
    )

    private fun buildAgentPlannerModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentPlanSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryPlanner by lazy { buildAgentPlannerModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackPlanner by lazy { buildAgentPlannerModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    // Structured Smart Programmer schema
    private val codeSchema = Schema.obj(
        properties = mapOf(
            "fileName" to Schema.string(description = "Appropriate filename with extension"),
            "code" to Schema.string(description = "Complete production-ready source code"),
            "explanation" to Schema.string(description = "Clear Persian explanation of architecture, usage, and any build steps")
        )
    )

    private fun buildCodeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = codeSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryCodeModel by lazy { buildCodeModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackCodeModel by lazy { buildCodeModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    // Structured Memory suggestion schema
    private val memorySchema = Schema.obj(
        properties = mapOf(
            "shouldRemember" to Schema.boolean(description = "True only if user explicitly shared a durable non-sensitive preference, project, or fact"),
            "category" to Schema.enumeration(listOf("PREFERENCE", "PROJECT", "FACT", "SETTING", "COMMAND")),
            "keyTitle" to Schema.string(description = "Short Persian title"),
            "content" to Schema.string(description = "Concise Persian memory value")
        )
    )

    private val memoryExtractorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = memorySchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    fun resolveModelPair(choice: ShinaModelChoice, voiceMode: Boolean): Pair<GenerativeModel, String> {
        return when (choice) {
            ShinaModelChoice.AUTO -> if (voiceMode) {
                flashLiteModel to "gemini-3.5-flash-lite"
            } else {
                hydrogenModel to "gemini-4-hydrogen"
            }
            ShinaModelChoice.GEMINI_4_HYDROGEN -> hydrogenModel to "gemini-4-hydrogen"
            ShinaModelChoice.GEMINI_3_8_FLASH -> flashModel to "gemini-3.8-flash"
            ShinaModelChoice.GEMINI_3_5_FLASH_LITE -> flashLiteModel to "gemini-3.5-flash-lite"
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryId: String,
        fallback: GenerativeModel,
        fallbackId: String,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        if (primaryId == fallbackId) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(primary, primaryId) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryId) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryId timed out; falling back to $fallbackId", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model $primaryId transient failure; falling back to $fallbackId", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, fallbackId) }
    }

    fun estimateTokens(text: String): Long = (text.length / 3.5).toLong().coerceAtLeast(1L)

    data class StreamChunkEvent(val partialText: String, val modelUsed: String)

    fun streamChatReply(
        choice: ShinaModelChoice,
        historyMessages: List<ChatMessage>,
        memories: List<MemoryItem>,
        memoryEnabled: Boolean,
        userMessage: String,
        voiceMode: Boolean
    ): Flow<StreamChunkEvent> = flow {
        val (primaryModel, primaryId) = resolveModelPair(choice, voiceMode)
        val memoryPrefix = if (memoryEnabled && memories.isNotEmpty()) {
            val items = memories.take(12).joinToString("\n") { "- [${it.keyTitle}]: ${it.content}" }
            "حافظه بلندمدت تأییدشده توسط کاربر:\n$items\n\n"
        } else ""

        val voiceHint = if (voiceMode) {
            "کاربر در حالت صوتی است؛ پاسخ کوتاه، روان و محاوره‌ای‌-رسمی فارسی بده.\n\n"
        } else ""

        val history: List<Content> = historyMessages.takeLast(14).map { msg ->
            val roleName = if (msg.role == "USER") "user" else "model"
            content(roleName) { text(msg.content) }
        }

        val composedPrompt = "$memoryPrefix$voiceHint$userMessage"

        var emittedAny = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primaryModel.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(composedPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        emittedAny = true
                        emit(StreamChunkEvent(sb.toString(), primaryId))
                    }
                }
            }
            if (emittedAny) return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (primaryId == "gemini-3.5-flash-lite") throw e
            Log.w(TAG, "Stream timeout on $primaryId, trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAny || primaryId == "gemini-3.5-flash-lite" || !isTransientFailure(e)) throw e
            Log.w(TAG, "Stream transient error on $primaryId, trying fallback", e)
        }

        withTimeout(FALLBACK_TIMEOUT_MS) {
            val chat = flashLiteModel.startChat(history = history)
            val sb = StringBuilder()
            chat.sendMessageStream(composedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    emit(StreamChunkEvent(sb.toString(), "gemini-3.5-flash-lite"))
                }
            }
        }
    }

    suspend fun createAgentPlan(goal: String, memories: List<MemoryItem>): AgentPlanResult {
        val memContext = if (memories.isNotEmpty()) {
            "ترجیحات کاربر:\n" + memories.take(8).joinToString("\n") { "- ${it.keyTitle}: ${it.content}" }
        } else ""
        val prompt = """
            $memContext
            هدف کاربر: $goal
            این درخواست را به ۳ تا ۶ مرحله مشخص و اجرایی تقسیم کن.
            اگر مرحله‌ای نیاز به تغییر فایل، ارسال کد، تغییر تنظیمات یا ارتباط خارجی دارد requiresApproval را true بگذار.
            تمام متن‌ها به فارسی باشند.
        """.trimIndent()

        return runWithFallback(
            primary = primaryPlanner,
            primaryId = "gemini-4-hydrogen",
            fallback = fallbackPlanner,
            fallbackId = "gemini-3.5-flash-lite"
        ) { model, usedId ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            val raw = buf.toString()
            if (raw.isBlank()) throw IllegalStateException("پاسخ خالی از مدل دریافت شد.")
            val json = JSONObject(raw)
            val summary = json.optString("summary", "برنامه اجرای وظیفه آماده است.")
            val arr = json.optJSONArray("steps")
            val steps = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            AgentStep(
                                title = obj.optString("title", "مرحله ${i + 1}"),
                                tool = obj.optString("tool", "ANALYZER"),
                                status = "PENDING",
                                requiresApproval = obj.optBoolean("requiresApproval", false),
                                output = ""
                            )
                        )
                    }
                }
            }
            AgentPlanResult(summary = summary, steps = steps, modelUsed = usedId)
        }
    }

    suspend fun executeAgentStep(goal: String, step: AgentStep, previousOutputs: String): Pair<String, String> {
        val prompt = """
            هدف اصلی: $goal
            مرحله فعلی: ${step.title} (ابزار: ${step.tool})
            خروجی مراحل قبلی:
            ${previousOutputs.take(4000)}

            لطفاً این مرحله را با دقت، کامل و کاملاً عملیاتی به زبان فارسی انجام بده و نتیجه واقعی (کد، ساختار، چک‌لیست یا تحلیل) را تولید کن.
            ادعا نکن که روی سرور یا دستگاه خارجی عملیاتی اجرا شده مگر صرفاً خروجی تولید شده باشد.
        """.trimIndent()

        return runWithFallback(
            primary = hydrogenModel,
            primaryId = "gemini-4-hydrogen",
            fallback = flashLiteModel,
            fallbackId = "gemini-3.5-flash-lite"
        ) { model, usedId ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString() to usedId
        }
    }

    suspend fun generateCode(
        language: CodeLanguage,
        request: String,
        existingCode: String? = null
    ): GeneratedCodeResult {
        val contextBlock = if (!existingCode.isNullOrBlank()) {
            "\nکد فعلی برای اصلاح یا توسعه:\n${existingCode.take(18000)}\n"
        } else ""
        val prompt = """
            زبان/پلتفرم هدف: ${language.persianLabel} (پسوند پیش‌فرض: .${language.extension})
            درخواست کاربر: $request
            $contextBlock
            کد کامل، مدرن، استاندارد و آماده اجرا تولید کن.
            در explanation توضیح معماری، نحوه اجرا/Build واقعی و خطاهای احتمالی را به فارسی بنویس.
        """.trimIndent()

        return runWithFallback(
            primary = primaryCodeModel,
            primaryId = "gemini-4-hydrogen",
            fallback = fallbackCodeModel,
            fallbackId = "gemini-3.5-flash-lite"
        ) { model, usedId ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
            val raw = buf.toString()
            if (raw.isBlank()) throw IllegalStateException("پاسخ خالی از مدل دریافت شد.")
            val json = JSONObject(raw)
            GeneratedCodeResult(
                fileName = json.optString("fileName", language.defaultFile).ifBlank { language.defaultFile },
                code = json.optString("code", ""),
                explanation = json.optString("explanation", ""),
                modelUsed = usedId
            )
        }
    }

    suspend fun analyzeZipSummary(zipSummary: String): Pair<String, String> {
        val prompt = """
            این فهرست و نمونه کد از یک فایل ZIP پروژه است. ساختار، فناوری‌ها، مشکلات احتمالی، خطاهای امنیتی و پیشنهادهای بهبود و Build را به فارسی دقیق تحلیل کن:
            ${zipSummary.take(18000)}
        """.trimIndent()
        return runWithFallback(
            primary = hydrogenModel,
            primaryId = "gemini-4-hydrogen",
            fallback = flashLiteModel,
            fallbackId = "gemini-3.5-flash-lite"
        ) { model, usedId ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString() to usedId
        }
    }

    suspend fun suggestMemoryFromTurn(userText: String): ExtractedMemory? {
        if (userText.length < 8) return null
        return try {
            val prompt = """
                بررسی کن آیا کاربر در این پیام یک ترجیح، نام، پروژه یا واقعیت دائمی و غیرحساس برای یادآوری گفته است یا خیر.
                رمز عبور، شماره کارت، کلید API و اطلاعات حساس را هرگز ذخیره نکن (shouldRemember=false).
                پیام کاربر: "$userText"
            """.trimIndent()
            val raw = withTimeout(12_000L) {
                val buf = StringBuilder()
                memoryExtractorModel.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
            if (raw.isBlank()) return null
            val json = JSONObject(raw)
            if (!json.optBoolean("shouldRemember", false)) return null
            val title = json.optString("keyTitle").trim()
            val content = json.optString("content").trim()
            if (title.isBlank() || content.isBlank()) return null
            ExtractedMemory(
                category = json.optString("category", "FACT"),
                keyTitle = title.take(120),
                content = content.take(500)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Memory suggestion skipped: ${e.message}")
            null
        }
    }
}
