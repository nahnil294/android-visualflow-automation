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
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.geometry.toDevice
import com.nahnil.visualflow.core.matching.NccImageMatcher
import com.nahnil.visualflow.core.ports.MatchResult
import com.nahnil.visualflow.core.ports.crop
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// TEMPORARY developer screen for the M1 spike. Strings are hardcoded on purpose and
// the whole file is removed once the real UI exists. Results also go to logcat (tag VFSpike).

private const val TAG = "VFSpike"
private const val COUNTDOWN_SECONDS = 5

@Composable
fun SpikeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val serviceReady = refresh >= 0 && VisualFlowAccessibilityService.instance != null

    fun append(line: String) {
        Log.i(TAG, line)
        log.add(line)
    }

    fun runTest(title: String, test: suspend (VisualFlowAccessibilityService) -> Unit) {
        if (busy) return
        val service = VisualFlowAccessibilityService.instance
        if (service == null) {
            append("Dịch vụ Accessibility chưa bật.")
            return
        }
        busy = true
        scope.launch {
            try {
                append("== $title ==")
                append("Chuyển sang màn hình cần thử trong $COUNTDOWN_SECONDS giây...")
                delay(COUNTDOWN_SECONDS * 1000L)
                test(service)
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("VisualFlow - Spike M1", style = MaterialTheme.typography.headlineSmall)
        Text(
            if (serviceReady) "Dịch vụ Accessibility: ĐÃ BẬT" else "Dịch vụ Accessibility: chưa bật",
        )
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text("Mở cài đặt Accessibility")
        }
        Button(onClick = { refresh++ }) { Text("Kiểm tra lại trạng thái") }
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
        Button(onClick = { log.clear() }) { Text("Xóa log") }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            log.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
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
