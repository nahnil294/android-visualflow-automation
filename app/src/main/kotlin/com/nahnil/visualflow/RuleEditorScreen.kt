package com.nahnil.visualflow

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nahnil.visualflow.core.editor.MIN_TEMPLATE_PIXELS
import com.nahnil.visualflow.core.editor.WHOLE_SCREEN
import com.nahnil.visualflow.core.editor.addRule
import com.nahnil.visualflow.core.editor.cropNormalized
import com.nahnil.visualflow.core.editor.expand
import com.nahnil.visualflow.core.editor.formatMsAsSeconds
import com.nahnil.visualflow.core.editor.hasEnoughDetail
import com.nahnil.visualflow.core.editor.moveRule
import com.nahnil.visualflow.core.editor.nextTemplateId
import com.nahnil.visualflow.core.editor.parseSecondsToMs
import com.nahnil.visualflow.core.editor.removeRule
import com.nahnil.visualflow.core.editor.updateRule
import com.nahnil.visualflow.core.editor.withAction
import com.nahnil.visualflow.core.editor.withActionAt
import com.nahnil.visualflow.core.editor.withRegion
import com.nahnil.visualflow.core.editor.withThreshold
import com.nahnil.visualflow.core.editor.withoutAction
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.DecodeResult
import com.nahnil.visualflow.core.model.Rule
import com.nahnil.visualflow.core.model.RuleSet
import com.nahnil.visualflow.core.model.RuleWorkflows
import com.nahnil.visualflow.core.model.Severity
import com.nahnil.visualflow.core.model.WorkflowValidator
import com.nahnil.visualflow.core.ports.Frame
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val COUNTDOWN_SECONDS = 5

private sealed interface CaptureState {
    data object Idle : CaptureState
    data class Countdown(val seconds: Int) : CaptureState
    data object Busy : CaptureState
    data object WaitingOverlay : CaptureState
    data class Selecting(val frame: Frame) : CaptureState
}

/**
 * Edits a workflow as a list of rules ("when this image is visible, do this").
 * New reference images are kept in memory and only written to disk when the user saves.
 */
@Composable
fun RuleEditorScreen(workflowId: String, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { context.appRepository }
    val scope = rememberCoroutineScope()

    var loadError by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("Workflow mới") }
    var ruleSet by remember { mutableStateOf(RuleSet(emptyList())) }
    var idleText by remember { mutableStateOf("1") }
    var targetPackage by remember { mutableStateOf<String?>(null) }
    var limits by remember { mutableStateOf(RuleWorkflows.DEFAULT_LIMITS) }
    val pending = remember { mutableStateMapOf<String, Frame>() }
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    val remembered = remember { mutableStateMapOf<String, NormalizedRect>() }
    var capture by remember { mutableStateOf<CaptureState>(CaptureState.Idle) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectorNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(workflowId) {
        if (isNew) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) { repo.load(workflowId) }
        when (result) {
            null -> loadError = "Không tìm thấy workflow."
            is DecodeResult.Failure -> loadError = "Workflow bị hỏng: ${result.message}"
            is DecodeResult.Success -> {
                val workflow = result.workflow
                val parsed = RuleWorkflows.parse(workflow)
                if (parsed == null) {
                    loadError = "Workflow này không phải dạng luật nên chưa sửa được ở màn hình này."
                } else {
                    name = workflow.name
                    ruleSet = parsed
                    idleText = formatMsAsSeconds(parsed.idleDelayMs)
                    targetPackage = workflow.targetPackage
                    limits = workflow.limits
                    for (rule in parsed.rules) {
                        val id = rule.condition.templateId
                        if (rule.condition.region != WHOLE_SCREEN) remembered[id] = rule.condition.region
                        val template = withContext(Dispatchers.IO) { repo.loadTemplate(workflowId, id) }
                        if (template != null) thumbs[id] = template.toImageBitmap()
                    }
                }
            }
        }
    }

    // A screenshot taken from the floating button arrives here.
    val inbox by CaptureInbox.frame.collectAsState()
    LaunchedEffect(inbox) {
        val delivered = inbox
        if (delivered != null) {
            CaptureInbox.clear()
            VisualFlowAccessibilityService.instance?.hideCaptureOverlay()
            selectorNotice = null
            capture = CaptureState.Selecting(delivered)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            VisualFlowAccessibilityService.instance?.hideCaptureOverlay()
            CaptureInbox.clear()
        }
    }

    fun startOverlayCapture() {
        val service = VisualFlowAccessibilityService.instance
        if (service == null) {
            message = "Hãy bật dịch vụ Accessibility trước (màn hình chính)."
            return
        }
        if (!canCaptureNow()) {
            message = captureFailureHint()
            return
        }
        message = null
        capture = CaptureState.WaitingOverlay
        service.startOverlayCapture()
    }

    fun startCapture() {
        val service = VisualFlowAccessibilityService.instance
        if (service == null) {
            message = "Hãy bật dịch vụ Accessibility trước (màn hình chính)."
            return
        }
        if (!canCaptureNow()) {
            message = captureFailureHint()
            return
        }
        scope.launch {
            for (s in COUNTDOWN_SECONDS downTo 1) {
                capture = CaptureState.Countdown(s)
                delay(1000)
            }
            capture = CaptureState.Busy
            val frame = service.capture()
            if (frame == null) {
                capture = CaptureState.Idle
                message = captureFailureHint()
            } else {
                selectorNotice = null
                capture = CaptureState.Selecting(frame)
            }
        }
    }

    fun save(thenRun: Boolean) {
        val issues = ruleSet.problems()
        if (name.isBlank()) {
            message = "Hãy đặt tên cho workflow."
            return
        }
        if (issues.isNotEmpty()) {
            message = issues.joinToString("; ")
            return
        }
        val workflow = RuleWorkflows.build(workflowId, name.trim(), ruleSet, targetPackage, limits)
        val errors = WorkflowValidator.validate(workflow).filter { it.severity == Severity.ERROR }
        if (errors.isNotEmpty()) {
            message = errors.joinToString("; ") { it.message }
            return
        }
        val toSave = pending.toMap()
        scope.launch {
            withContext(Dispatchers.IO) {
                repo.save(workflow)
                for ((id, frame) in toSave) repo.saveTemplate(workflowId, id, frame)
                repo.pruneTemplates(workflowId)
            }
            pending.clear()
            if (!thenRun) {
                message = "Đã lưu."
                return@launch
            }
            val service = VisualFlowAccessibilityService.instance
            message = if (service == null) {
                "Đã lưu. Hãy bật dịch vụ Accessibility để chạy."
            } else {
                "Đã lưu. " + service.host.start(workflowId).toMessage()
            }
        }
    }

    val current = capture
    if (current is CaptureState.Selecting) {
        RegionSelector(
            frame = current.frame,
            notice = selectorNotice,
            onCancel = { capture = CaptureState.Idle },
            onSelected = { rect ->
                val template = current.frame.cropNormalized(rect)
                when {
                    template.width < MIN_TEMPLATE_PIXELS || template.height < MIN_TEMPLATE_PIXELS ->
                        selectorNotice = "Vùng chọn quá nhỏ. Hãy khoanh rộng hơn."
                    !template.hasEnoughDetail() ->
                        selectorNotice = "Vùng chọn gần như một màu, không nhận diện được. Hãy chọn vùng có chữ hoặc hình."
                    else -> {
                        val used = ruleSet.rules.map { it.condition.templateId }.toSet() + pending.keys
                        val id = nextTemplateId(used)
                        val area = rect.expand(0.15, 0.15)
                        pending[id] = template
                        thumbs[id] = template.toImageBitmap()
                        remembered[id] = area
                        ruleSet = ruleSet.addRule(
                            Rule(
                                name = "Luật ${ruleSet.rules.size + 1}",
                                condition = Condition.ImageVisible(id, area, 0.9),
                                actions = listOf(Action.TapLastMatch),
                            ),
                        )
                        selectorNotice = null
                        capture = CaptureState.Idle
                    }
                }
            },
        )
        return
    }

    val error = loadError
    if (error != null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(error, color = MaterialTheme.colorScheme.error)
            Button(onClick = onClose) { Text("Quay lại") }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Soạn luật", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Tên workflow") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = idleText,
            onValueChange = { text ->
                idleText = text
                val ms = parseSecondsToMs(text)
                if (ms != null) ruleSet = ruleSet.copy(idleDelayMs = ms)
            },
            isError = parseSecondsToMs(idleText) == null,
            label = { Text("Nghỉ giữa các vòng kiểm tra (giây)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            "Các luật được kiểm tra lần lượt từ trên xuống. Luật đầu tiên thấy ảnh của nó sẽ chạy các hành động, rồi cả danh sách lặp lại.",
            style = MaterialTheme.typography.bodySmall,
        )

        ruleSet.rules.forEachIndexed { index, rule ->
            val id = rule.condition.templateId
            RuleCard(
                index = index,
                count = ruleSet.rules.size,
                rule = rule,
                thumb = thumbs[id],
                canNarrow = remembered.containsKey(id),
                onRename = { newName -> ruleSet = ruleSet.updateRule(index) { it.copy(name = newName) } },
                onThreshold = { t -> ruleSet = ruleSet.updateRule(index) { it.withThreshold(t) } },
                onWholeScreen = { whole ->
                    val region = if (whole) WHOLE_SCREEN else remembered[id] ?: WHOLE_SCREEN
                    ruleSet = ruleSet.updateRule(index) { it.withRegion(region) }
                },
                onAddWait = { ruleSet = ruleSet.updateRule(index) { it.withAction(Action.Wait(500L)) } },
                onAddTap = { ruleSet = ruleSet.updateRule(index) { it.withAction(Action.TapLastMatch) } },
                onChangeWait = { j, ms ->
                    ruleSet = ruleSet.updateRule(index) { it.withActionAt(j, Action.Wait(ms)) }
                },
                onRemoveAction = { j -> ruleSet = ruleSet.updateRule(index) { it.withoutAction(j) } },
                onMoveUp = { ruleSet = ruleSet.moveRule(index, index - 1) },
                onMoveDown = { ruleSet = ruleSet.moveRule(index, index + 1) },
                onDelete = { ruleSet = ruleSet.removeRule(index) },
            )
        }

        val progress = current
        when (progress) {
            is CaptureState.Countdown ->
                Text("Chuyển sang màn hình game. Chụp sau ${progress.seconds} giây, rồi quay lại VisualFlow để khoanh vùng.")
            CaptureState.Busy -> Text("Đang chụp màn hình...")
            CaptureState.WaitingOverlay -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chuyển sang game, rồi bấm nút \"Chụp\" nổi trên màn hình. Sau khi chụp, VisualFlow tự mở lại để bạn khoanh vùng.")
                OutlinedButton(
                    onClick = {
                        VisualFlowAccessibilityService.instance?.hideCaptureOverlay()
                        capture = CaptureState.Idle
                    },
                ) { Text("Hủy chụp") }
            }
            else -> Unit
        }
        Button(
            enabled = progress is CaptureState.Idle,
            onClick = { startOverlayCapture() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("+ Thêm luật bằng nút Chụp nổi (khuyên dùng)") }
        OutlinedButton(
            enabled = progress is CaptureState.Idle,
            onClick = { startCapture() },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("+ Thêm luật: chụp sau 5 giây") }

        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        HorizontalDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { save(false) }) { Text("Lưu") }
            Button(onClick = { save(true) }) { Text("Lưu và chạy") }
            OutlinedButton(onClick = onClose) { Text("Đóng") }
        }
    }
}

@Composable
private fun RuleCard(
    index: Int,
    count: Int,
    rule: Rule,
    thumb: ImageBitmap?,
    canNarrow: Boolean,
    onRename: (String) -> Unit,
    onThreshold: (Double) -> Unit,
    onWholeScreen: (Boolean) -> Unit,
    onAddWait: () -> Unit,
    onAddTap: () -> Unit,
    onChangeWait: (Int, Long) -> Unit,
    onRemoveAction: (Int) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val wholeScreen = rule.condition.region == WHOLE_SCREEN
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(64.dp),
                    )
                }
                OutlinedTextField(
                    value = rule.name,
                    onValueChange = onRename,
                    label = { Text("Tên luật ${index + 1}") },
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Độ giống tối thiểu: ${(rule.condition.threshold * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
            )
            Slider(
                value = rule.condition.threshold.toFloat(),
                onValueChange = { onThreshold((it * 100).roundToInt() / 100.0) },
                valueRange = 0.6f..1.0f,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Switch(
                    checked = wholeScreen,
                    enabled = !wholeScreen || canNarrow,
                    onCheckedChange = onWholeScreen,
                )
                Text(
                    "Tìm trên toàn màn hình (chậm hơn)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text("Khi thấy ảnh này, làm lần lượt:", style = MaterialTheme.typography.bodyMedium)
            rule.actions.forEachIndexed { j, action ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (action is Action.Wait) {
                        WaitField(
                            durationMs = action.durationMs,
                            onChange = { ms -> onChangeWait(j, ms) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(describe(action), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onRemoveAction(j) }) { Text("Xóa") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onAddTap) { Text("+ Chạm vào chỗ ảnh") }
                TextButton(onClick = onAddWait) { Text("+ Chờ") }
            }

            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = index > 0, onClick = onMoveUp) { Text("Lên") }
                TextButton(enabled = index < count - 1, onClick = onMoveDown) { Text("Xuống") }
                TextButton(onClick = onDelete) { Text("Xóa luật") }
            }
        }
    }
}

/** Wait time typed in seconds ("0.5" or "0,5"). The model only changes while the text is a valid duration. */
@Composable
private fun WaitField(durationMs: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(formatMsAsSeconds(durationMs)) }
    // If the list shifted (another action was removed), show this action's own value again.
    LaunchedEffect(durationMs) {
        if (parseSecondsToMs(text) != durationMs) text = formatMsAsSeconds(durationMs)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed
            val ms = parseSecondsToMs(typed)
            if (ms != null) onChange(ms)
        },
        isError = parseSecondsToMs(text) == null,
        singleLine = true,
        label = { Text("Chờ (giây)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

private fun describe(action: Action): String = when (action) {
    Action.TapLastMatch -> "Chạm vào chỗ tìm thấy ảnh"
    is Action.Wait -> "Chờ ${action.durationMs} ms"
    is Action.Tap -> "Chạm tại (${(action.at.x * 100).roundToInt()}%, ${(action.at.y * 100).roundToInt()}%)"
    else -> action::class.simpleName ?: "Hành động"
}
