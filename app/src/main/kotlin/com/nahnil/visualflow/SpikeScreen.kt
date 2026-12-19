package com.nahnil.visualflow

import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nahnil.visualflow.core.engine.HostStatus
import com.nahnil.visualflow.core.engine.StartResult
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.geometry.toDevice
import com.nahnil.visualflow.core.matching.NccImageMatcher
import com.nahnil.visualflow.core.model.Action
import com.nahnil.visualflow.core.model.Condition
import com.nahnil.visualflow.core.model.Edge
import com.nahnil.visualflow.core.model.Node
import com.nahnil.visualflow.core.model.Workflow
import com.nahnil.visualflow.core.ports.MatchResult
import com.nahnil.visualflow.core.ports.crop
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// TEMPORARY developer screen for the device spike. Strings are hardcoded on purpose and the
// whole file is removed once the real UI exists. Results also go to logcat (tag VFSpike).

private const val TAG = "VFSpike"
private const val COUNTDOWN_SECONDS = 5
private const val DEMO_ID = "demo"

private val IdleStatus = MutableStateFlow(HostStatus())

@Composable
fun SpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val service = if (refresh >= 0) VisualFlowAccessibilityService.instance else null
    val status by (service?.host?.status ?: IdleStatus).collectAsState()

    fun append(line: String) {
        Log.i(TAG, line)
        log.add(line)
    }

    fun runTest(title: String, test: suspend (VisualFlowAccessibilityService) -> Unit) {
        if (busy) return
        val current = VisualFlowAccessibilityService.instance
        if (current == null) {
            append("Dịch vụ Accessibility chưa bật.")
            return
        }
        busy = true
        scope.launch {
            try {
                append("== $title ==")
                append("Chuyển sang màn hình cần thử trong $COUNTDOWN_SECONDS giây...")
                delay(COUNTDOWN_SECONDS * 1000L)
                test(current)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                append("Lỗi: ${t.javaClass.simpleName}: ${t.message}")
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("VisualFlow - Kiểm tra thiết bị", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (service != null) "Dịch vụ Accessibility: ĐÃ BẬT" else "Dịch vụ Accessibility: chưa bật",
        )
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text("Mở cài đặt Accessibility")
        }
        Button(onClick = { refresh++ }) { Text("Kiểm tra lại trạng thái") }

        Text("Spike M1", style = MaterialTheme.typography.titleMedium)
        Button(
            enabled = !busy,
            onClick = { runTest("Đo tốc độ chụp màn hình") { benchmarkCapture(it, ::append) } },
        ) { Text("1. Đo tốc độ chụp (20 khung)") }
        Button(
            enabled = !busy,
            onClick = { runTest("Thử so khớp ảnh") { matchTest(it, ::append) } },
        ) { Text("2. Thử so khớp ảnh") }
        Button(
            enabled = !busy,
            onClick = { runTest("Thử chạm giữa màn hình") { tapTest(it, ::append) } },
        ) { Text("3. Thử chạm giữa màn hình") }

        Text("Engine (M2)", style = MaterialTheme.typography.titleMedium)
        Button(
            enabled = !busy,
            onClick = { runTest("Tạo workflow demo") { createDemo(it, ::append) } },
        ) { Text("4. Tạo demo: chờ ảnh giữa màn hình rồi chạm") }
        Button(
            enabled = !busy,
            onClick = { runTest("Chạy demo (dry-run)") { startDemo(it, true, ::append) } },
        ) { Text("5. Chạy demo thử (dry-run, không chạm)") }
        Button(
            enabled = !busy,
            onClick = { runTest("Chạy demo (thật)") { startDemo(it, false, ::append) } },
        ) { Text("6. Chạy demo thật") }
        Button(
            onClick = {
                val stopped = VisualFlowAccessibilityService.instance?.host?.stop() ?: false
                append(if (stopped) "Đã gửi lệnh dừng." else "Không có lần chạy nào để dừng.")
            },
        ) { Text("7. Dừng") }

        Text(
            "Engine: ${status.state}" + (status.workflowId?.let { " ($it)" } ?: ""),
            style = MaterialTheme.typography.bodyMedium,
        )
        status.lastResult?.let { result ->
            Text(
                "Kết quả: ${result.state}, ${result.actionsExecuted} thao tác, ${result.elapsedMs} ms" +
                    (result.reason?.let { " - $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        status.log.takeLast(8).forEach {
            Text("${it.timeMs} ms  ${it.message}", style = MaterialTheme.typography.bodySmall)
        }

        Button(onClick = { log.clear() }) { Text("Xóa log") }
        log.takeLast(60).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun Double.fmt(): String = String.format(Locale.US, "%.3f", this)

private suspend fun <T> timed(block: suspend () -> T): Pair<T, Long> {
    val start = System.nanoTime()
    val result = block()
    return result to (System.nanoTime() - start) / 1_000_000
}

private suspend fun benchmarkCapture(
    service: VisualFlowAccessibilityService,
    append: (String) -> Unit,
) {
    val times = mutableListOf<Long>()
    var failures = 0
    var size = ""
    repeat(20) {
        val (frame, ms) = timed { service.capture() }
        if (frame == null) {
            failures++
        } else {
            times += ms
            size = "${frame.width}x${frame.height}"
        }
    }
    append("Chụp 20 khung: thành công ${times.size}, thất bại $failures. Kích thước khung: $size")
    if (times.isNotEmpty()) {
        append(
            "Thời gian mỗi khung: trung bình ${times.average().roundToInt()} ms, " +
                "nhanh nhất ${times.min()} ms, chậm nhất ${times.max()} ms",
        )
    }
    if (failures > 0) {
        append("Thất bại thường do giới hạn tần suất của takeScreenshot hoặc Android < 11.")
    }
}

private suspend fun matchTest(
    service: VisualFlowAccessibilityService,
    append: (String) -> Unit,
) {
    val a = service.capture()
    if (a == null) {
        append("Không chụp được khung A.")
        return
    }
    val tplW = (a.width * 0.15).toInt().coerceAtLeast(16)
    val tplH = (a.height * 0.06).toInt().coerceAtLeast(16)
    val x0 = (a.width - tplW) / 2
    val y0 = (a.height - tplH) / 2
    val template = a.crop(x0, y0, tplW, tplH)
    append("Khung ${a.width}x${a.height}; mẫu ${tplW}x$tplH cắt ở giữa màn hình. Chờ 1,5 giây rồi chụp khung B...")
    delay(1500)
    val b = service.capture()
    if (b == null) {
        append("Không chụp được khung B.")
        return
    }
    val matcher = NccImageMatcher()
    val expectedX = (x0 + tplW / 2.0) / a.width
    val expectedY = (y0 + tplH / 2.0) / a.height

    fun report(label: String, result: MatchResult, ms: Long) {
        val loc = result.location
        val where = if (loc == null) {
            "không có vị trí"
        } else {
            val dx = ((loc.x - expectedX) * b.width).roundToInt()
            val dy = ((loc.y - expectedY) * b.height).roundToInt()
            "lệch so với vị trí gốc: $dx, $dy px"
        }
        append("$label: điểm ${result.score.fmt()}, khớp=${result.matched}, $where, mất $ms ms")
    }

    val (full, fullMs) = timed {
        withContext(Dispatchers.Default) {
            matcher.match(b, template, NormalizedRect(0.0, 0.0, 1.0, 1.0), 0.9)
        }
    }
    report("Tìm toàn màn hình", full, fullMs)

    val (roi, roiMs) = timed {
        withContext(Dispatchers.Default) {
            matcher.match(b, template, NormalizedRect(0.25, 0.35, 0.75, 0.65), 0.9)
        }
    }
    report("Tìm trong vùng giữa (ROI)", roi, roiMs)
    append("Màn hình tĩnh thì điểm phải gần 1,000. Màn hình có hoạt ảnh sẽ thấp hơn, đó cũng là dữ liệu cần ghi lại.")
}

private suspend fun tapTest(
    service: VisualFlowAccessibilityService,
    append: (String) -> Unit,
) {
    val frame = service.capture()
    if (frame == null) {
        append("Không chụp được khung để biết kích thước màn hình.")
        return
    }
    val target = NormalizedPoint(0.5, 0.5).toDevice(frame.width, frame.height)
    val (ok, ms) = timed { service.tap(target) }
    append("Chạm tại (${target.x}, ${target.y}) trên màn hình ${frame.width}x${frame.height}: gửi thành công=$ok, mất $ms ms")
    append("Hãy xem màn hình có thật sự nhận cú chạm không (chọn màn hình an toàn để thử).")
}

/** Saves a one-image workflow: wait until the centre of the screen looks like now, then tap it. */
private suspend fun createDemo(
    service: VisualFlowAccessibilityService,
    append: (String) -> Unit,
) {
    val frame = service.capture()
    if (frame == null) {
        append("Không chụp được màn hình.")
        return
    }
    val tplW = (frame.width * 0.15).toInt().coerceAtLeast(16)
    val tplH = (frame.height * 0.06).toInt().coerceAtLeast(16)
    val template = frame.crop((frame.width - tplW) / 2, (frame.height - tplH) / 2, tplW, tplH)
    val condition = Condition.ImageVisible("demo", NormalizedRect(0.25, 0.35, 0.75, 0.65), 0.9)
    val workflow = Workflow(
        id = DEMO_ID,
        name = "Demo: chờ ảnh giữa màn hình rồi chạm",
        startNodeId = "wait",
        nodes = listOf(
            Node("wait", Action.WaitUntil(condition), timeoutMs = 30_000L),
            Node("tap", Action.Tap(NormalizedPoint(0.5, 0.5))),
        ),
        edges = listOf(Edge("wait", "tap")),
    )
    withContext(Dispatchers.IO) {
        service.repository.save(workflow)
        service.repository.saveTemplate(DEMO_ID, "demo", template)
    }
    append("Đã lưu workflow demo với ảnh mẫu ${tplW}x$tplH cắt ở giữa màn hình hiện tại.")
    append("Giữ nguyên màn hình này rồi bấm nút 5 hoặc 6: engine sẽ đợi ảnh xuất hiện rồi chạm giữa màn hình.")
}

private suspend fun startDemo(
    service: VisualFlowAccessibilityService,
    dryRun: Boolean,
    append: (String) -> Unit,
) {
    append(service.host.start(DEMO_ID, dryRun).describe())
}

private fun StartResult.describe(): String = when (this) {
    StartResult.Started -> "Đã bắt đầu chạy. Xem trạng thái engine bên dưới."
    StartResult.AlreadyRunning -> "Đang có một workflow chạy rồi (bấm 7 để dừng)."
    StartResult.NotFound -> "Chưa có workflow demo. Hãy bấm nút 4 trước."
    is StartResult.Damaged -> "Workflow bị hỏng: $message"
    is StartResult.Invalid -> "Workflow không hợp lệ: ${problems.joinToString("; ")}"
    is StartResult.MissingImages -> "Thiếu ảnh mẫu: ${ids.joinToString()}"
}
