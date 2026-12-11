package com.iguiyo.tujian.ui.plan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.iguiyo.tujian.AppGraph
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.ui.Routes
import com.iguiyo.tujian.ui.components.ConfirmDialog
import com.iguiyo.tujian.ui.components.EmptyState
import com.iguiyo.tujian.ui.components.toast
import com.iguiyo.tujian.util.DateUtils
import com.iguiyo.tujian.util.PermissionUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(navController: NavHostController, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val activePlans by AppGraph.planRepository.activePlans.collectAsStateWithLifecycle(emptyList())
    val archivedPlans by AppGraph.planRepository.archivedPlans.collectAsStateWithLifecycle(emptyList())
    val allCheckIns by AppGraph.planRepository.allCheckIns.collectAsStateWithLifecycle(emptyList())

    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PlanGoal?>(null) }
    var checkInTarget by remember { mutableStateOf<PlanGoal?>(null) }
    var deleteTarget by remember { mutableStateOf<PlanGoal?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    val today = DateUtils.startOfToday()
    val todayCheckedPlans = remember(allCheckIns, today) {
        allCheckIns.filter { DateUtils.startOfDay(it.checkDate) == today }
            .map { it.planId }
            .toSet()
    }
    val sumsByPlan: Map<Long, Map<Long, Double>> = remember(allCheckIns) {
        allCheckIns.groupBy { it.planId }.mapValues { entry ->
            entry.value.groupBy { DateUtils.startOfDay(it.checkDate) }
                .mapValues { group -> group.value.sumOf { it.value } }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("计划") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null; showEditor = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新建计划") }
            )
        }
    ) { padding ->
        if (activePlans.isEmpty() && archivedPlans.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("还没有计划\n新建一个目标，开始每日打卡")
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(activePlans, key = { it.id }) { plan ->
                val sums = sumsByPlan[plan.id] ?: emptyMap()
                PlanCard(
                    plan = plan,
                    todayValue = sums[today] ?: 0.0,
                    checkedToday = plan.id in todayCheckedPlans,
                    streak = AppGraph.planRepository.computeStreak(plan, sums, today),
                    onClick = { navController.navigate(Routes.planDetail(plan.id)) },
                    onCheckIn = {
                        if (plan.trackType == TrackType.BOOLEAN) {
                            if (plan.id in todayCheckedPlans) {
                                context.toast("今日已打卡")
                            } else {
                                scope.launch {
                                    val added = AppGraph.planRepository.addBooleanCheckInOnce(
                                        PlanCheckIn(
                                            planId = plan.id,
                                            checkDate = today,
                                            value = 1.0,
                                            note = "快速打卡"
                                        )
                                    )
                                    context.toast(if (added) "今日打卡成功" else "今日已打卡")
                                }
                            }
                        } else {
                            checkInTarget = plan
                        }
                    },
                    onEdit = { editing = plan; showEditor = true },
                    onArchive = {
                        scope.launch { AppGraph.planRepository.setArchived(plan, true) }
                    },
                    onDelete = { deleteTarget = plan }
                )
            }

            if (archivedPlans.isNotEmpty()) {
                item(key = "archived_header") {
                    TextButton(onClick = { showArchived = !showArchived }) {
                        Text(if (showArchived) "收起已归档（${archivedPlans.size}）" else "已归档（${archivedPlans.size}）")
                    }
                }
            }
            if (showArchived) {
                items(archivedPlans, key = { "a_${it.id}" }) { plan ->
                    val sums = sumsByPlan[plan.id] ?: emptyMap()
                    PlanCard(
                        plan = plan,
                        todayValue = sums[today] ?: 0.0,
                        checkedToday = plan.id in todayCheckedPlans,
                        streak = AppGraph.planRepository.computeStreak(plan, sums, today),
                        onClick = { navController.navigate(Routes.planDetail(plan.id)) },
                        onCheckIn = {},
                        onEdit = { editing = plan; showEditor = true },
                        onArchive = {
                            scope.launch { AppGraph.planRepository.setArchived(plan, false) }
                        },
                        onDelete = { deleteTarget = plan },
                        archived = true
                    )
                }
            }
            item { Spacer(Modifier.height(70.dp)) }
        }
    }

    if (showEditor) {
        PlanEditorDialog(
            existing = editing,
            onDismiss = { showEditor = false; editing = null },
            onSave = { goal ->
                scope.launch {
                    val savedId: Long
                    if (editing == null) {
                        savedId = AppGraph.planRepository.createPlan(goal)
                    } else {
                        AppGraph.planRepository.updatePlan(goal)
                        savedId = editing!!.id
                    }
                    if (goal.reminderEnabled) {
                        com.iguiyo.tujian.worker.ReminderScheduler.schedule(
                            AppGraph.appContext, goal.copy(id = savedId)
                        )
                        val notifyPerm = PermissionUtils.notifications()
                        if (notifyPerm != null && !PermissionUtils.granted(context, notifyPerm)) {
                            notificationPermission.launch(notifyPerm)
                        }
                    } else {
                        com.iguiyo.tujian.worker.ReminderScheduler.cancel(AppGraph.appContext, savedId)
                    }
                    showEditor = false
                    editing = null
                }
            }
        )
    }

    checkInTarget?.let { plan ->
        CheckInDialog(
            plan = plan,
            initialDate = today,
            onDismiss = { checkInTarget = null },
            onChanged = { }
        )
    }

    deleteTarget?.let { plan ->
        ConfirmDialog(
            title = "删除计划",
            message = "「${plan.name}」的全部打卡记录都会被删除，且无法恢复。",
            confirmText = "删除",
            onConfirm = {
                scope.launch {
                    AppGraph.planRepository.deletePlan(plan)
                    com.iguiyo.tujian.worker.ReminderScheduler.cancel(
                        com.iguiyo.tujian.AppGraph.appContext, plan.id
                    )
                }
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun PlanCard(
    plan: PlanGoal,
    todayValue: Double,
    checkedToday: Boolean,
    streak: Int,
    onClick: () -> Unit,
    onCheckIn: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    archived: Boolean = false
) {
    var menuOpen by remember { mutableStateOf(false) }
    val target = if (plan.targetValue <= 0.0) 1.0 else plan.targetValue
    val progress = (todayValue / target).coerceIn(0.0, 1.0).toFloat()
    val achieved = todayValue >= target

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(plan.color).copy(alpha = 0.18f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text(plan.icon, style = MaterialTheme.typography.titleLarge) }
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.name, fontWeight = FontWeight.SemiBold)
                        if (archived) {
                            Spacer(Modifier.size(6.dp))
                            Text(
                                "已归档",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        listOf(
                            trackTypeLabel(plan.trackType),
                            cycleLabel(plan),
                            plan.category.takeIf { it.isNotBlank() } ?: ""
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (streak > 0) {
                    Text("🔥 $streak", fontWeight = FontWeight.SemiBold, color = Color(0xFFE07A1F))
                    Spacer(Modifier.size(6.dp))
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("编辑") },
                            onClick = { menuOpen = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (archived) "取消归档" else "归档") },
                            onClick = { menuOpen = false; onArchive() }
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.weight(1f).height(6.dp),
                    color = Color(plan.color),
                    trackColor = Color(plan.color).copy(alpha = 0.15f)
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    "${formatValue(todayValue)}/${formatValue(target)}${plan.unit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!archived) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onCheckIn,
                    enabled = plan.trackType == TrackType.BOOLEAN || !achieved,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            plan.trackType == TrackType.BOOLEAN && checkedToday -> "✓ 今日已打卡"
                            achieved -> "今日已达标"
                            else -> "今日打卡"
                        }
                    )
                }
            }
        }
    }
}
