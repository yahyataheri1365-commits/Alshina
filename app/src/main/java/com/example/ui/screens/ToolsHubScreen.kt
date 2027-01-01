package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.DarkModeChoice
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.ShinaModelChoice
import com.example.data.UiState
import com.example.data.UsageLog
import com.example.data.UserProfile
import com.example.github.GitHubFileItem
import com.example.github.GitHubRepo
import com.example.ui.GitHubUiState

@Composable
fun ToolsHubScreen(
    initialTab: Int = 0,
    profile: UserProfile?,
    memoriesState: UiState<List<MemoryItem>>,
    usageLogs: List<UsageLog>,
    githubToken: String,
    githubState: GitHubUiState,
    backendUrl: String,
    onToggleMemory: (Boolean) -> Unit,
    onAddMemory: (MemoryCategory, String, String, Boolean) -> Unit,
    onUpdateMemory: (String, MemoryCategory, String, String, Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onSaveGithubToken: (String) -> Unit,
    onRefreshRepos: () -> Unit,
    onOpenRepo: (GitHubRepo) -> Unit,
    onSwitchBranch: (String) -> Unit,
    onOpenEntry: (GitHubFileItem) -> Unit,
    onNavigateUp: () -> Unit,
    onCommitFile: (String, String, String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCreatePr: (String, String, String, String) -> Unit,
    onSelectModel: (ShinaModelChoice) -> Unit,
    onVoiceTuningChanged: (Double, Double) -> Unit,
    onDarkModeChanged: (DarkModeChoice) -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIndex by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val tabs = listOf("حافظه", "GitHub", "کنترل دستگاه", "تنظیمات و آمار")

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = tabIndex,
            edgePadding = 12.dp,
            modifier = Modifier.padding(top = 6.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = tabIndex == index,
                    onClick = { tabIndex = index },
                    text = { Text(title) }
                )
            }
        }

        when (tabIndex) {
            0 -> MemorySection(
                memoryEnabled = profile?.memoryEnabled ?: true,
                memoriesState = memoriesState,
                onToggleMemory = onToggleMemory,
                onAddMemory = onAddMemory,
                onUpdateMemory = onUpdateMemory,
                onDeleteMemory = onDeleteMemory
            )
            1 -> GitHubSection(
                savedToken = githubToken,
                state = githubState,
                onSaveToken = onSaveGithubToken,
                onRefreshRepos = onRefreshRepos,
                onOpenRepo = onOpenRepo,
                onSwitchBranch = onSwitchBranch,
                onOpenEntry = onOpenEntry,
                onNavigateUp = onNavigateUp,
                onCommitFile = onCommitFile,
                onCreateBranch = onCreateBranch,
                onCreatePr = onCreatePr
            )
            2 -> DeviceControlSection()
            else -> SettingsAndAdminSection(
                profile = profile,
                usageLogs = usageLogs,
                savedBackendUrl = backendUrl,
                onSelectModel = onSelectModel,
                onVoiceTuningChanged = onVoiceTuningChanged,
                onDarkModeChanged = onDarkModeChanged,
                onSaveBackendUrl = onSaveBackendUrl,
                onSignOut = onSignOut,
                onDeleteAllData = onDeleteAllData
            )
        }
    }
}
