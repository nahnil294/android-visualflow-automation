package com.nahnil.visualflow

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nahnil.visualflow.core.editor.WorkflowIds
import com.nahnil.visualflow.core.engine.HostStatus
import com.nahnil.visualflow.core.storage.WorkflowSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val HomeIdleStatus = MutableStateFlow(HostStatus())

@Composable
fun HomeScreen(onNew: () -> Unit, onEdit: (String) -> Unit, onTools: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { context.appRepository }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<WorkflowSummary>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<WorkflowSummary?>(null) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refresh) {
        items = withContext(Dispatchers.IO) { repo.list() }
    }

    val service = VisualFlowAccessibilityService.instance
    val status by (service?.host?.status ?: HomeIdleStatus).collectAsState()
    val projectionActive by ProjectionCapture.active.collectAsState()
    val needsProjection = Build.VERSION.SDK_INT < Build.VERSION_CODES.R
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ProjectionService.start(context, result.resultCode, data)
        } else {
            message = "Bạn đã từ chối quyền chụp màn hình."
        }
    }

    fun startRun(summary: WorkflowSummary, dryRun: Boolean) {
        val svc = VisualFlowAccessibilityService.instance
        if (svc == null) {
            message = "Hãy bật dịch vụ Accessibility trước."
            return
        }
        scope.launch { message = svc.host.start(summary.id, dryRun).toMessage() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("VisualFlow", style = MaterialTheme.typography.headlineMedium)

        if (service == null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dịch vụ Accessibility chưa bật. Cần bật để chụp màn hình và chạm thay bạn.")
                    Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Mở cài đặt Accessibility")
                    }
                }
            }
        }

        if (needsProjection) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (projectionActive) {
                        Text("Đang cho phép chụp màn hình.")
                        OutlinedButton(onClick = { ProjectionService.stop(context) }) { Text("Dừng chụp màn hình") }
                    } else {
                        Text(
                            "Android dưới 11 cần quyền chụp màn hình để nhận diện ảnh. " +
                                "Quyền này phải cấp lại mỗi khi khởi động lại ứng dụng.",
                        )
                        Button(
                            onClick = {
                                val manager = context.getSystemService(MediaProjectionManager::class.java)
                                consentLauncher.launch(manager.createScreenCaptureIntent())
                            },
                        ) { Text("Cấp quyền chụp màn hình") }
                    }
                }
            }
        }

        if (status.workflowId != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Workflow ${status.workflowId}: ${status.state}", style = MaterialTheme.typography.titleSmall)
                    status.lastResult?.let { result ->
                        Text(
                            "Kết quả: ${result.state}, ${result.actionsExecuted} thao tác" +
                                (result.reason?.let { " - $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    status.log.takeLast(4).forEach {
                        Text(it.message, style = MaterialTheme.typography.bodySmall)
                    }
                    if (status.state.isActive) {
                        Button(onClick = { service?.host?.stop() }) { Text("Dừng") }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onNew) { Text("+ Workflow mới") }
            OutlinedButton(onClick = onTools) { Text("Công cụ kiểm tra") }
        }

        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        if (items.isEmpty()) {
            Text("Chưa có workflow nào. Bấm \"+ Workflow mới\" để bắt đầu.", style = MaterialTheme.typography.bodyMedium)
        }
        items.forEach { summary ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(summary.name ?: summary.id, style = MaterialTheme.typography.titleMedium)
                    summary.problem?.let {
                        Text("Lỗi: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    val usable = summary.problem == null
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(enabled = usable, onClick = { onEdit(summary.id) }) { Text("Sửa") }
                        TextButton(enabled = usable, onClick = { startRun(summary, false) }) { Text("Chạy") }
                        TextButton(enabled = usable, onClick = { startRun(summary, true) }) { Text("Chạy thử") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            enabled = usable,
                            onClick = {
                                scope.launch {
                                    val copy = withContext(Dispatchers.IO) {
                                        repo.duplicate(
                                            summary.id,
                                            WorkflowIds.generate(),
                                            (summary.name ?: summary.id) + " (bản sao)",
                                        )
                                    }
                                    message = if (copy == null) "Không nhân bản được." else "Đã nhân bản."
                                    refresh++
                                }
                            },
                        ) { Text("Nhân bản") }
                        TextButton(onClick = { pendingDelete = summary }) { Text("Xóa") }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Xóa workflow?") },
            text = { Text("\"${target.name ?: target.id}\" và các ảnh mẫu của nó sẽ bị xóa vĩnh viễn.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        if (status.workflowId == target.id && status.state.isActive) {
                            message = "Hãy dừng workflow này trước khi xóa."
                        } else {
                            scope.launch {
                                withContext(Dispatchers.IO) { repo.delete(target.id) }
                                refresh++
                            }
                        }
                    },
                ) { Text("Xóa") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Hủy") } },
        )
    }
}
