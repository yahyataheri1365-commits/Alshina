package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.AgentTask
import com.example.data.AgentTaskStatus
import com.example.data.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.ShinaError
import com.example.ui.theme.ShinaSuccess
import com.example.ui.theme.ShinaWarning

@Composable
fun AgentScreen(
    tasksState: UiState<List<AgentTask>>,
    agentBusy: Boolean,
    onPlanGoal: (String) -> Unit,
    onExecuteTask: (AgentTask) -> Unit,
    onCancelTask: (AgentTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var goalInput by remember { mutableStateOf("") }
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "عامل هوشمند شینا",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "درخواست‌های چندمرحله‌ای را برنامه‌ریزی، بررسی و با تأیید شما اجرا می‌کند.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    OutlinedTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it },
                        label = { Text("هدف یا پروژه را توضیح دهید") },
                        placeholder = { Text("مثلاً: یک وب‌سایت معرفی فارسی طراحی کن و راهنمای انتشار را بنویس") },
                        minLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("agent_goal_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "طراحی وب‌سایت معرفی فارسی",
                            "معماری اپ اندروید فروشگاهی",
                            "چک‌لیست امنیت و انتشار APK"
                        ).forEach { template ->
                            AssistChip(onClick = { goalInput = template }, label = { Text(template) })
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (goalInput.isNotBlank()) {
                                onPlanGoal(goalInput)
                                goalInput = ""
                            }
                        },
                        enabled = goalInput.isNotBlank() && !agentBusy,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("agent_plan_button")
                    ) {
                        if (agentBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("در حال پردازش...")
                        } else {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("برنامه‌ریزی مرحله‌به‌مرحله")
                        }
                    }
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.RocketLaunch,
                    title = "هنوز وظیفه‌ای ثبت نشده است",
                    subtitle = "یک هدف وارد کنید تا شینا آن را به مراحل اجرایی تقسیم کند و منتظر تأیید شما بماند."
                )
            }
        } else {
            items(tasks, key = { it.id }) { task ->
                AgentTaskCard(
                    task = task,
                    agentBusy = agentBusy,
                    onExecute = { onExecuteTask(task) },
                    onCancel = { onCancelTask(task) },
                    onDelete = { onDeleteTask(task.id) }
                )
            }
        }
    }
}

@Composable
private fun AgentTaskCard(
    task: AgentTask,
    agentBusy: Boolean,
    onExecute: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val status = AgentTaskStatus.fromRaw(task.status)
    val steps = task.parsedSteps()
    var expanded by remember { mutableStateOf(status == AgentTaskStatus.AWAITING_APPROVAL || status == AgentTaskStatus.RUNNING) }

    val badgeColor = when (status) {
        AgentTaskStatus.COMPLETED -> ShinaSuccess
        AgentTaskStatus.RUNNING -> MaterialTheme.colorScheme.primary
        AgentTaskStatus.AWAITING_APPROVAL -> ShinaWarning
        AgentTaskStatus.FAILED, AgentTaskStatus.CANCELLED -> ShinaError
        AgentTaskStatus.PLANNING -> MaterialTheme.colorScheme.secondary
    }

    Surface(
        onClick = { expanded = !expanded },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.goal,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${status.persianLabel} • ${steps.size} مرحله",
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeColor
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف وظیفه",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (status == AgentTaskStatus.RUNNING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (task.summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = task.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    steps.forEachIndexed { idx, step ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (step.status == "COMPLETED") Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (step.status == "COMPLETED") ShinaSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${idx + 1}. ${step.title}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (step.requiresApproval) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = "نیازمند تأیید",
                                            tint = ShinaWarning,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "ابزار: ${step.tool}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                if (step.output.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = step.output,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (status == AgentTaskStatus.AWAITING_APPROVAL) {
                            Button(
                                onClick = onExecute,
                                enabled = !agentBusy,
                                modifier = Modifier.weight(1f).testTag("agent_approve_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تأیید و اجرای مراحل")
                            }
                        }
                        if (status == AgentTaskStatus.RUNNING || status == AgentTaskStatus.AWAITING_APPROVAL) {
                            OutlinedButton(
                                onClick = onCancel,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShinaError),
                                modifier = Modifier.weight(if (status == AgentTaskStatus.AWAITING_APPROVAL) 0.7f else 1f)
                            ) {
                                Icon(Icons.Rounded.Stop, null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("توقف")
                            }
                        }
                    }
                }
            }
        }
    }
}
