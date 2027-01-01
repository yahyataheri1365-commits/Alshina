package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.device.DeviceController
import com.example.github.GitHubFileItem
import com.example.github.GitHubRepo
import com.example.ui.GitHubUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShinaError
import com.example.ui.theme.ShinaSuccess

@Composable
fun GitHubSection(
    savedToken: String,
    state: GitHubUiState,
    onSaveToken: (String) -> Unit,
    onRefreshRepos: () -> Unit,
    onOpenRepo: (GitHubRepo) -> Unit,
    onSwitchBranch: (String) -> Unit,
    onOpenEntry: (GitHubFileItem) -> Unit,
    onNavigateUp: () -> Unit,
    onCommitFile: (path: String, content: String, message: String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCreatePr: (title: String, body: String, head: String, base: String) -> Unit
) {
    val context = LocalContext.current
    var tokenInput by remember(savedToken) { mutableStateOf(savedToken) }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showCommitDialog by remember { mutableStateOf(false) }
    var showPrDialog by remember { mutableStateOf(false) }
    var editableContent by remember(state.openFilePath, state.openFileContent) {
        mutableStateOf(state.openFileContent)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("اتصال امن GitHub", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "توکن شخصی (PAT) فقط در حافظه محلی دستگاه ذخیره می‌شود و در کد یا APK قرار نمی‌گیرد. برای OAuth کامل می‌توانید Backend اختصاصی را متصل کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("GitHub Personal Access Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onSaveToken(tokenInput) }) {
                            Text("اتصال")
                        }
                    }
                    if (savedToken.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = onRefreshRepos, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("به‌روزرسانی مخازن")
                            }
                            TextButton(onClick = { onSaveToken("") }) {
                                Text("قطع اتصال", color = ShinaError)
                            }
                        }
                    }
                }
            }
        }

        if (state.loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        state.error?.let { err ->
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(err, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
                }
            }
        }

        state.statusMessage?.let { msg ->
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                    Text(msg, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val repo = state.selectedRepo
        if (repo == null) {
            items(state.repos, key = { it.id }) { r ->
                Surface(
                    onClick = { onOpenRepo(r) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (r.description.isNotBlank()) {
                                Text(r.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            Text(
                                "${r.language.ifBlank { "عمومی" }} • شاخه: ${r.defaultBranch}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { DeviceController.openWebsite(context, r.htmlUrl) }) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = "باز کردن در مرورگر")
                        }
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onNavigateUp) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت به بالا")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(repo.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    state.openFilePath ?: "/${state.currentPath}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.branches.forEach { b ->
                                FilterChip(
                                    selected = b.name == state.selectedBranch,
                                    onClick = { onSwitchBranch(b.name) },
                                    label = { Text(b.name) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(onClick = { showBranchDialog = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AccountTree, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("شاخه جدید")
                            }
                            OutlinedButton(onClick = { showPrDialog = true }, modifier = Modifier.weight(1f)) {
                                Text("ایجاد PR")
                            }
                        }
                    }
                }
            }

            if (state.openFilePath != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = editableContent,
                                onValueChange = { editableContent = it },
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                minLines = 10,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = { showCommitDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Save, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ثبت Commit با تأیید نهایی")
                        }
                    }
                }
            } else {
                items(state.files, key = { it.path }) { item ->
                    Surface(
                        onClick = { onOpenEntry(item) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (item.type == "dir") Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (item.type == "dir") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(item.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            if (state.actionRuns.isNotEmpty()) {
                item {
                    Text(
                        "وضعیت GitHub Actions و Build",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(state.actionRuns, key = { it.id }) { run ->
                    Surface(
                        onClick = { DeviceController.openWebsite(context, run.htmlUrl) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = if (run.conclusion == "success") ShinaSuccess else MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(run.name, style = MaterialTheme.typography.bodyLarge)
                            }
                            Text(
                                run.conclusion.ifBlank { run.status },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (run.conclusion == "success") ShinaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBranchDialog) {
        var branchName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            title = { Text("ایجاد Branch جدید") },
            text = {
                OutlinedTextField(value = branchName, onValueChange = { branchName = it }, label = { Text("نام شاخه") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { onCreateBranch(branchName.trim()); showBranchDialog = false }, enabled = branchName.isNotBlank()) { Text("ایجاد") }
            },
            dismissButton = { TextButton(onClick = { showBranchDialog = false }) { Text("انصراف") } }
        )
    }

    if (showCommitDialog && state.openFilePath != null) {
        var commitMsg by remember { mutableStateOf("Update ${state.openFilePath}") }
        AlertDialog(
            onDismissRequest = { showCommitDialog = false },
            title = { Text("تأیید Commit در مخزن") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تغییرات روی شاخه ${state.selectedBranch} فایل ${state.openFilePath} ثبت می‌شود.")
                    OutlinedTextField(value = commitMsg, onValueChange = { commitMsg = it }, label = { Text("پیام Commit") })
                }
            },
            confirmButton = {
                Button(onClick = { onCommitFile(state.openFilePath, editableContent, commitMsg); showCommitDialog = false }) { Text("تأیید و Commit") }
            },
            dismissButton = { TextButton(onClick = { showCommitDialog = false }) { Text("انصراف") } }
        )
    }

    if (showPrDialog && state.selectedRepo != null) {
        var prTitle by remember { mutableStateOf("") }
        var prBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPrDialog = false },
            title = { Text("ایجاد Pull Request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("از ${state.selectedBranch} به ${state.selectedRepo.defaultBranch}")
                    OutlinedTextField(value = prTitle, onValueChange = { prTitle = it }, label = { Text("عنوان PR") }, singleLine = true)
                    OutlinedTextField(value = prBody, onValueChange = { prBody = it }, label = { Text("توضیحات") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = { onCreatePr(prTitle, prBody, state.selectedBranch, state.selectedRepo.defaultBranch); showPrDialog = false },
                    enabled = prTitle.isNotBlank() && state.selectedBranch != state.selectedRepo.defaultBranch
                ) { Text("ایجاد") }
            },
            dismissButton = { TextButton(onClick = { showPrDialog = false }) { Text("انصراف") } }
        )
    }
}
