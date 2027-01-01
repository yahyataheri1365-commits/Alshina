package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ExtractedMemory
import com.example.ai.ShinaAiEngine
import com.example.data.AgentStep
import com.example.data.AgentTask
import com.example.data.AgentTaskStatus
import com.example.data.ChatMessage
import com.example.data.CodeLanguage
import com.example.data.CodeProject
import com.example.data.Conversation
import com.example.data.DarkModeChoice
import com.example.data.LocalPrefsRepository
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ShinaModelChoice
import com.example.data.ShinaRepository
import com.example.data.UiState
import com.example.data.UsageLog
import com.example.data.UserProfile
import com.example.github.GitHubActionRun
import com.example.github.GitHubBranch
import com.example.github.GitHubFileItem
import com.example.github.GitHubRepo
import com.example.github.GitHubService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ShinaViewModel"
private const val STOP_TIMEOUT_MS = 5000L

data class GitHubUiState(
    val tokenConfigured: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
    val repos: List<GitHubRepo> = emptyList(),
    val selectedRepo: GitHubRepo? = null,
    val branches: List<GitHubBranch> = emptyList(),
    val selectedBranch: String = "main",
    val currentPath: String = "",
    val files: List<GitHubFileItem> = emptyList(),
    val openFilePath: String? = null,
    val openFileContent: String = "",
    val openFileSha: String? = null,
    val actionRuns: List<GitHubActionRun> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShinaViewModel(
    private val repository: ShinaRepository,
    private val aiEngine: ShinaAiEngine,
    private val localPrefs: LocalPrefsRepository,
    private val gitHubService: GitHubService,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?,
    initialPhotoUrl: String?
) : ViewModel() {

    private fun unwrapError(error: Throwable, fallback: String): UiState.Error {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w(TAG, fallback, root)
        return UiState.Error(root.message ?: fallback)
    }

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName, initialEmail, initialPhotoUrl)
        }
    }

    // --- Firestore Live Streams ---
    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { emit(unwrapError(it, "خطا در بارگذاری پروفایل")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "خطا در بارگذاری تاریخچه گفتگوها")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId)
            .map<List<MemoryItem>, UiState<List<MemoryItem>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "خطا در بارگذاری حافظه")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val agentTasksState: StateFlow<UiState<List<AgentTask>>> =
        repository.observeAgentTasks(currentUserId)
            .map<List<AgentTask>, UiState<List<AgentTask>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "خطا در بارگذاری وظایف عامل هوشمند")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val codeProjectsState: StateFlow<UiState<List<CodeProject>>> =
        repository.observeCodeProjects(currentUserId)
            .map<List<CodeProject>, UiState<List<CodeProject>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "خطا در بارگذاری پروژه‌های کدنویسی")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val usageLogsState: StateFlow<UiState<List<UsageLog>>> =
        repository.observeUsageLogs(currentUserId)
            .map<List<UsageLog>, UiState<List<UsageLog>>> { UiState.Success(it) }
            .catch { emit(unwrapError(it, "خطا در بارگذاری آمار مصرف")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    // --- Active Chat State ---
    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { emit(unwrapError(it, "خطا در بارگذاری پیام‌ها")) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _activeModelUsed = MutableStateFlow("gemini-4-hydrogen")
    val activeModelUsed: StateFlow<String> = _activeModelUsed.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _suggestedMemory = MutableStateFlow<ExtractedMemory?>(null)
    val suggestedMemory: StateFlow<ExtractedMemory?> = _suggestedMemory.asStateFlow()

    private var chatJob: Job? = null
    private var agentJob: Job? = null

    // --- Smart Programmer Transient State ---
    private val _coderBusy = MutableStateFlow(false)
    val coderBusy: StateFlow<Boolean> = _coderBusy.asStateFlow()

    private val _zipAnalysisReport = MutableStateFlow<String?>(null)
    val zipAnalysisReport: StateFlow<String?> = _zipAnalysisReport.asStateFlow()

    // --- GitHub & Local Prefs State ---
    val githubToken: StateFlow<String> = localPrefs.githubTokenFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), "")

    val backendUrl: StateFlow<String> = localPrefs.backendUrlFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), "")

    private val _githubState = MutableStateFlow(GitHubUiState())
    val githubState: StateFlow<GitHubUiState> = _githubState.asStateFlow()

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        _streamingReply.value = null
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _streamingReply.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                    _bannerMessage.value = "گفتگو حذف شد."
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "خطا در حذف گفتگو" }
        }
    }

    fun stopGeneration() {
        chatJob?.cancel()
        _isGenerating.value = false
        _streamingReply.value = null
    }

    fun sendChatMessage(
        text: String,
        voiceInput: Boolean = false,
        onReplyReadyForSpeech: ((String) -> Unit)? = null
    ) {
        val cleanText = text.trim()
        if (cleanText.isBlank() || _isGenerating.value) return

        val profile = (profileState.value as? UiState.Success)?.data
        val modelChoice = ShinaModelChoice.fromRaw(profile?.preferredModel)
        val memoryEnabled = profile?.memoryEnabled ?: true
        val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
        val history = (messagesState.value as? UiState.Success)?.data.orEmpty()

        chatJob?.cancel()
        chatJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingReply.value = ""
            val startMs = System.currentTimeMillis()
            var usedModelId = modelChoice.modelId
            try {
                val existingConvId = _activeConversationId.value
                val convId = if (existingConvId.isNullOrBlank()) {
                    val created = repository.createConversation(
                        title = cleanText.take(60),
                        modelUsed = usedModelId
                    )
                    val newId = created.getOrThrow()
                    _activeConversationId.value = newId
                    newId
                } else existingConvId

                val inTokens = aiEngine.estimateTokens(cleanText)
                repository.addMessage(
                    conversationId = convId,
                    role = "USER",
                    content = cleanText,
                    modelId = usedModelId,
                    tokensEstimate = inTokens,
                    voiceInput = voiceInput,
                    updateTitleIfFirst = if (history.isEmpty()) cleanText.take(60) else null
                )

                val sb = StringBuilder()
                aiEngine.streamChatReply(
                    choice = modelChoice,
                    historyMessages = history,
                    memories = memories,
                    memoryEnabled = memoryEnabled,
                    userMessage = cleanText,
                    voiceMode = voiceInput
                ).collect { chunk ->
                    usedModelId = chunk.modelUsed
                    _activeModelUsed.value = usedModelId
                    sb.clear()
                    sb.append(chunk.partialText)
                    _streamingReply.value = chunk.partialText
                }

                val finalReply = sb.toString().trim()
                if (finalReply.isBlank()) {
                    _bannerMessage.value = "پاسخ خالی از مدل هوش مصنوعی دریافت شد."
                } else {
                    val outTokens = aiEngine.estimateTokens(finalReply)
                    repository.addMessage(
                        conversationId = convId,
                        role = "MODEL",
                        content = finalReply,
                        modelId = usedModelId,
                        tokensEstimate = outTokens,
                        voiceInput = false
                    )
                    repository.incrementUsageCounters(2L, inTokens + outTokens)
                    repository.logUsage(
                        modelId = usedModelId,
                        feature = if (voiceInput) "VOICE" else "CHAT",
                        inputTokens = inTokens,
                        outputTokens = outTokens,
                        latencyMs = System.currentTimeMillis() - startMs,
                        succeeded = true
                    )
                    onReplyReadyForSpeech?.invoke(finalReply)

                    if (memoryEnabled) {
                        val candidate = aiEngine.suggestMemoryFromTurn(cleanText)
                        if (candidate != null) _suggestedMemory.value = candidate
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _bannerMessage.value = "زمان پاسخ‌گویی به پایان رسید. لطفاً دوباره تلاش کنید."
                repository.logUsage(usedModelId, if (voiceInput) "VOICE" else "CHAT", 0L, 0L, System.currentTimeMillis() - startMs, false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat error", e)
                _bannerMessage.value = e.localizedMessage ?: "خطا در ارتباط با مدل هوش مصنوعی"
                repository.logUsage(usedModelId, if (voiceInput) "VOICE" else "CHAT", 0L, 0L, System.currentTimeMillis() - startMs, false)
            } finally {
                _streamingReply.value = null
                _isGenerating.value = false
            }
        }
    }

    // --- Memory ---
    fun approveSuggestedMemory() {
        val candidate = _suggestedMemory.value ?: return
        _suggestedMemory.value = null
        addMemory(
            category = MemoryCategory.fromRaw(candidate.category),
            title = candidate.keyTitle,
            content = candidate.content,
            pinned = false
        )
    }

    fun dismissSuggestedMemory() {
        _suggestedMemory.value = null
    }

    fun addMemory(category: MemoryCategory, title: String, content: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.addMemory(category, title, content, pinned)
                .onSuccess { _bannerMessage.value = "اطلاعات در حافظه شینا ذخیره شد." }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "خطا در ذخیره حافظه" }
        }
    }

    fun updateMemory(id: String, category: MemoryCategory, title: String, content: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.updateMemory(id, category, title, content, pinned)
                .onSuccess { _bannerMessage.value = "حافظه به‌روزرسانی شد." }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "خطا در ویرایش حافظه" }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            repository.deleteMemory(id)
                .onSuccess { _bannerMessage.value = "مورد حافظه حذف شد." }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "خطا در حذف حافظه" }
        }
    }

    // --- Preferences ---
    fun updateModelChoice(choice: ShinaModelChoice) {
        viewModelScope.launch {
            repository.updateProfilePreferences(preferredModel = choice.name)
                .onSuccess {
                    _activeModelUsed.value = choice.modelId
                    _bannerMessage.value = "مدل فعال روی ${choice.persianName} تنظیم شد."
                }
        }
    }

    fun toggleMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateProfilePreferences(memoryEnabled = enabled) }
    }

    fun toggleWakeWord(enabled: Boolean) {
        viewModelScope.launch { repository.updateProfilePreferences(wakeWordEnabled = enabled) }
    }

    fun updateVoiceTuning(speed: Double, pitch: Double) {
        viewModelScope.launch {
            repository.updateProfilePreferences(voiceSpeed = speed, voicePitch = pitch)
        }
    }

    fun updateDarkMode(choice: DarkModeChoice) {
        viewModelScope.launch { repository.updateProfilePreferences(darkMode = choice.name) }
    }

    fun deleteAllDataAndSignOut(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteAllUserData()
                .onSuccess {
                    localPrefs.saveGithubToken("")
                    localPrefs.saveBackendUrl("")
                    onDone()
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "خطا در حذف کامل اطلاعات" }
        }
    }

    // --- AI Agent ---
    private val _agentBusy = MutableStateFlow(false)
    val agentBusy: StateFlow<Boolean> = _agentBusy.asStateFlow()

    fun planAgentTask(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank() || _agentBusy.value) return
        val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
        agentJob?.cancel()
        agentJob = viewModelScope.launch {
            _agentBusy.value = true
            val startMs = System.currentTimeMillis()
            try {
                val plan = aiEngine.createAgentPlan(cleanGoal, memories)
                repository.createAgentTask(
                    goal = cleanGoal,
                    status = AgentTaskStatus.AWAITING_APPROVAL,
                    summary = plan.summary,
                    steps = plan.steps
                ).onSuccess {
                    _bannerMessage.value = "برنامه عامل هوشمند آماده تأیید شماست."
                }
                repository.logUsage(plan.modelUsed, "AGENT", aiEngine.estimateTokens(cleanGoal), aiEngine.estimateTokens(plan.summary), System.currentTimeMillis() - startMs, true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent planning error", e)
                _bannerMessage.value = e.localizedMessage ?: "خطا در برنامه‌ریزی وظیفه"
            } finally {
                _agentBusy.value = false
            }
        }
    }

    fun executeAgentTask(task: AgentTask) {
        if (_agentBusy.value) return
        agentJob?.cancel()
        agentJob = viewModelScope.launch {
            _agentBusy.value = true
            val mutableSteps = task.parsedSteps().toMutableList()
            val accumulated = StringBuilder()
            try {
                repository.updateAgentTask(
                    taskId = task.id,
                    status = AgentTaskStatus.RUNNING,
                    summary = "در حال اجرای مرحله‌به‌مرحله...",
                    steps = mutableSteps
                )
                for (idx in mutableSteps.indices) {
                    val step = mutableSteps[idx]
                    if (step.status == "COMPLETED") {
                        accumulated.appendLine("### ${step.title}\n${step.output}")
                        continue
                    }
                    mutableSteps[idx] = step.copy(status = "RUNNING")
                    repository.updateAgentTask(task.id, AgentTaskStatus.RUNNING, "اجرای مرحله ${idx + 1} از ${mutableSteps.size}", mutableSteps)

                    val startMs = System.currentTimeMillis()
                    val (output, usedModel) = aiEngine.executeAgentStep(task.goal, step, accumulated.toString())
                    mutableSteps[idx] = step.copy(status = "COMPLETED", output = output.take(2800))
                    accumulated.appendLine("### ${step.title}\n$output")
                    repository.updateAgentTask(task.id, AgentTaskStatus.RUNNING, "مرحله ${idx + 1} تکمیل شد", mutableSteps)
                    repository.logUsage(usedModel, "AGENT", aiEngine.estimateTokens(step.title), aiEngine.estimateTokens(output), System.currentTimeMillis() - startMs, true)
                }
                repository.updateAgentTask(
                    taskId = task.id,
                    status = AgentTaskStatus.COMPLETED,
                    summary = "تمام ${mutableSteps.size} مرحله با موفقیت انجام شد.",
                    steps = mutableSteps
                )
                _bannerMessage.value = "وظیفه عامل هوشمند تکمیل شد."
            } catch (e: CancellationException) {
                repository.updateAgentTask(task.id, AgentTaskStatus.CANCELLED, "توسط کاربر متوقف شد.", mutableSteps)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent execution failed", e)
                repository.updateAgentTask(task.id, AgentTaskStatus.FAILED, e.localizedMessage ?: "خطا در اجرا", mutableSteps)
                _bannerMessage.value = e.localizedMessage ?: "خطا در اجرای وظیفه"
            } finally {
                _agentBusy.value = false
            }
        }
    }

    fun cancelRunningAgent(task: AgentTask?) {
        agentJob?.cancel()
        _agentBusy.value = false
        if (task != null) {
            viewModelScope.launch {
                repository.updateAgentTask(
                    taskId = task.id,
                    status = AgentTaskStatus.CANCELLED,
                    summary = "توسط کاربر متوقف شد.",
                    steps = task.parsedSteps()
                )
            }
        }
    }

    fun deleteAgentTask(taskId: String) {
        viewModelScope.launch { repository.deleteAgentTask(taskId) }
    }

    // --- Smart Programmer ---
    fun generateAndSaveCode(
        name: String,
        language: CodeLanguage,
        prompt: String,
        existingProject: CodeProject? = null
    ) {
        if (prompt.isBlank() || _coderBusy.value) return
        viewModelScope.launch {
            _coderBusy.value = true
            val startMs = System.currentTimeMillis()
            try {
                val res = aiEngine.generateCode(
                    language = language,
                    request = prompt,
                    existingCode = existingProject?.codeContent
                )
                val nextVersion = (existingProject?.version ?: 0L) + 1L
                repository.saveCodeProject(
                    existingId = existingProject?.id,
                    name = name.ifBlank { res.fileName },
                    language = language,
                    description = prompt.take(500),
                    fileName = res.fileName,
                    codeContent = res.code,
                    explanation = res.explanation,
                    version = nextVersion
                ).onSuccess {
                    _bannerMessage.value = "کد ${res.fileName} تولید و ذخیره شد."
                }
                repository.logUsage(res.modelUsed, "CODER", aiEngine.estimateTokens(prompt), aiEngine.estimateTokens(res.code + res.explanation), System.currentTimeMillis() - startMs, true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Code generation failed", e)
                _bannerMessage.value = e.localizedMessage ?: "خطا در تولید کد"
            } finally {
                _coderBusy.value = false
            }
        }
    }

    fun analyzeZipProject(zipSummary: String) {
        if (_coderBusy.value) return
        viewModelScope.launch {
            _coderBusy.value = true
            try {
                val (report, usedModel) = aiEngine.analyzeZipSummary(zipSummary)
                _zipAnalysisReport.value = report
                repository.logUsage(usedModel, "CODER", aiEngine.estimateTokens(zipSummary), aiEngine.estimateTokens(report), 0L, true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bannerMessage.value = e.localizedMessage ?: "خطا در تحلیل فایل ZIP"
            } finally {
                _coderBusy.value = false
            }
        }
    }

    fun clearZipReport() {
        _zipAnalysisReport.value = null
    }

    fun deleteCodeProject(projectId: String) {
        viewModelScope.launch { repository.deleteCodeProject(projectId) }
    }

    // --- GitHub & External Backend Prefs ---
    fun saveGithubToken(token: String) {
        viewModelScope.launch {
            localPrefs.saveGithubToken(token)
            _githubState.value = _githubState.value.copy(
                tokenConfigured = token.isNotBlank(),
                statusMessage = if (token.isNotBlank()) "توکن GitHub ذخیره شد." else "توکن GitHub حذف شد."
            )
            if (token.isNotBlank()) loadGithubRepos(token)
        }
    }

    fun saveBackendUrl(url: String) {
        viewModelScope.launch {
            localPrefs.saveBackendUrl(url)
            _bannerMessage.value = "نشانی سرور اختصاصی ذخیره شد."
        }
    }

    fun loadGithubRepos(tokenOverride: String? = null) {
        val token = tokenOverride ?: githubToken.value
        if (token.isBlank()) {
            _githubState.value = _githubState.value.copy(error = "ابتدا توکن دسترسی GitHub (PAT) را وارد کنید.")
            return
        }
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null, statusMessage = null)
            try {
                val repos = gitHubService.listRepos(token)
                _githubState.value = _githubState.value.copy(loading = false, repos = repos, tokenConfigured = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage ?: "خطا در دریافت مخازن")
            }
        }
    }

    fun openGithubRepo(repo: GitHubRepo) {
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(
                loading = true, error = null, selectedRepo = repo,
                selectedBranch = repo.defaultBranch, currentPath = "", openFilePath = null
            )
            try {
                val branches = gitHubService.listBranches(repo.fullName, token)
                val files = gitHubService.listContents(repo.fullName, "", repo.defaultBranch, token)
                val runs = runCatching { gitHubService.listActionRuns(repo.fullName, token) }.getOrDefault(emptyList())
                _githubState.value = _githubState.value.copy(
                    loading = false, branches = branches, files = files, actionRuns = runs
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage ?: "خطا در باز کردن مخزن")
            }
        }
    }

    fun switchGithubBranch(branch: String) {
        val repo = _githubState.value.selectedRepo ?: return
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null, selectedBranch = branch, currentPath = "", openFilePath = null)
            try {
                val files = gitHubService.listContents(repo.fullName, "", branch, token)
                _githubState.value = _githubState.value.copy(loading = false, files = files)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }

    fun openGithubEntry(item: GitHubFileItem) {
        val repo = _githubState.value.selectedRepo ?: return
        val branch = _githubState.value.selectedBranch
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null)
            try {
                if (item.type == "dir") {
                    val files = gitHubService.listContents(repo.fullName, item.path, branch, token)
                    _githubState.value = _githubState.value.copy(loading = false, currentPath = item.path, files = files, openFilePath = null)
                } else {
                    val (content, sha) = gitHubService.readFile(repo.fullName, item.path, branch, token)
                    _githubState.value = _githubState.value.copy(loading = false, openFilePath = item.path, openFileContent = content, openFileSha = sha)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }

    fun navigateGithubUp() {
        val repo = _githubState.value.selectedRepo ?: return
        if (_githubState.value.openFilePath != null) {
            _githubState.value = _githubState.value.copy(openFilePath = null)
            return
        }
        val parent = _githubState.value.currentPath.substringBeforeLast('/', "")
        val branch = _githubState.value.selectedBranch
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null)
            try {
                val files = gitHubService.listContents(repo.fullName, parent, branch, token)
                _githubState.value = _githubState.value.copy(loading = false, currentPath = parent, files = files)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }

    fun commitGithubFile(path: String, content: String, message: String) {
        val repo = _githubState.value.selectedRepo ?: return
        val branch = _githubState.value.selectedBranch
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null)
            try {
                val sha = if (_githubState.value.openFilePath == path) _githubState.value.openFileSha else null
                gitHubService.commitFile(repo.fullName, path, content, message, branch, sha, token)
                val files = gitHubService.listContents(repo.fullName, _githubState.value.currentPath, branch, token)
                _githubState.value = _githubState.value.copy(loading = false, files = files, statusMessage = "تغییرات با موفقیت Commit شد.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }

    fun createGithubBranch(newBranch: String) {
        val repo = _githubState.value.selectedRepo ?: return
        val currentBranch = _githubState.value.branches.firstOrNull { it.name == _githubState.value.selectedBranch } ?: return
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null)
            try {
                gitHubService.createBranch(repo.fullName, newBranch, currentBranch.sha, token)
                val branches = gitHubService.listBranches(repo.fullName, token)
                _githubState.value = _githubState.value.copy(loading = false, branches = branches, selectedBranch = newBranch, statusMessage = "شاخه $newBranch ایجاد شد.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }

    fun createGithubPr(title: String, body: String, head: String, base: String) {
        val repo = _githubState.value.selectedRepo ?: return
        val token = githubToken.value
        viewModelScope.launch {
            _githubState.value = _githubState.value.copy(loading = true, error = null)
            try {
                val url = gitHubService.createPullRequest(repo.fullName, title, body, head, base, token)
                _githubState.value = _githubState.value.copy(loading = false, statusMessage = "Pull Request ساخته شد: $url")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _githubState.value = _githubState.value.copy(loading = false, error = e.localizedMessage)
            }
        }
    }
}
