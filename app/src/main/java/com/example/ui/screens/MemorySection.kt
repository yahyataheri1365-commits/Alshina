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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.UiState
import com.example.ui.components.EmptyStateView

@Composable
fun MemorySection(
    memoryEnabled: Boolean,
    memoriesState: UiState<List<MemoryItem>>,
    onToggleMemory: (Boolean) -> Unit,
    onAddMemory: (MemoryCategory, String, String, Boolean) -> Unit,
    onUpdateMemory: (String, MemoryCategory, String, String, Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterCat by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val allMemories = (memoriesState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(allMemories, searchQuery, filterCat) {
        allMemories.filter { item ->
            val matchesCat = filterCat == null || item.category == filterCat?.name
            val q = searchQuery.trim()
            val matchesQ = q.isEmpty() || item.keyTitle.contains(q, true) || item.content.contains(q, true)
            matchesCat && matchesQ
        }.sortedByDescending { it.pinned }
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
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("حافظه بلندمدت هوشمند", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "اطلاعات تنها با تأیید شما ذخیره و کاملاً ایزوله می‌شوند.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = memoryEnabled,
                        onCheckedChange = onToggleMemory,
                        modifier = Modifier.testTag("memory_enabled_switch")
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("جستجو در حافظه...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.height(52.dp).testTag("add_memory_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "افزودن حافظه")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterCat == null,
                    onClick = { filterCat = null },
                    label = { Text("همه (${allMemories.size})") }
                )
                MemoryCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = filterCat == cat,
                        onClick = { filterCat = cat },
                        label = { Text(cat.persianLabel) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Memory,
                    title = "حافظه‌ای یافت نشد",
                    subtitle = "می‌توانید ترجیحات، پروژه‌های فعال یا یادداشت‌های مهم خود را اضافه کنید."
                )
            }
        } else {
            items(filtered, key = { it.id }) { mem ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (mem.pinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (mem.pinned) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = "سنجاق‌شده",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = mem.keyTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = MemoryCategory.fromRaw(mem.category).persianLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = mem.content, style = MaterialTheme.typography.bodyMedium)
                        }
                        Column {
                            IconButton(onClick = { editingItem = mem }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "ویرایش حافظه", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف حافظه", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        MemoryEditDialog(
            titleLabel = "افزودن حافظه جدید",
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { cat, title, content, pinned ->
                onAddMemory(cat, title, content, pinned)
                showCreateDialog = false
            }
        )
    }

    editingItem?.let { item ->
        MemoryEditDialog(
            titleLabel = "ویرایش حافظه",
            initial = item,
            onDismiss = { editingItem = null },
            onSave = { cat, title, content, pinned ->
                onUpdateMemory(item.id, cat, title, content, pinned)
                editingItem = null
            }
        )
    }
}

@Composable
private fun MemoryEditDialog(
    titleLabel: String,
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String, String, Boolean) -> Unit
) {
    var category by remember { mutableStateOf(MemoryCategory.fromRaw(initial?.category)) }
    var keyTitle by remember { mutableStateOf(initial?.keyTitle.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var pinned by remember { mutableStateOf(initial?.pinned ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.persianLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = keyTitle,
                    onValueChange = { keyTitle = it },
                    label = { Text("عنوان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("محتوا") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("سنجاق در بالای فهرست")
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, keyTitle, content, pinned) },
                enabled = keyTitle.isNotBlank() && content.isNotBlank()
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}
