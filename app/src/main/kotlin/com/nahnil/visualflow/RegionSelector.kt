package com.nahnil.visualflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nahnil.visualflow.core.editor.selectionToRect
import com.nahnil.visualflow.core.geometry.NormalizedPoint
import com.nahnil.visualflow.core.geometry.NormalizedRect
import com.nahnil.visualflow.core.geometry.PreviewTransform
import com.nahnil.visualflow.core.geometry.ViewPoint
import com.nahnil.visualflow.core.ports.Frame
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shows a captured screen and lets the user drag a rectangle around the thing to recognise.
 * All coordinate conversion goes through [PreviewTransform] (see docs/ARCHITECTURE.md).
 */
@Composable
fun RegionSelector(
    frame: Frame,
    notice: String?,
    onSelected: (NormalizedRect) -> Unit,
    onCancel: () -> Unit,
) {
    val image = remember(frame) { frame.toImageBitmap() }
    var anchor by remember { mutableStateOf<NormalizedPoint?>(null) }
    var drag by remember { mutableStateOf<NormalizedPoint?>(null) }

    val a = anchor
    val d = drag
    val selection = if (a != null && d != null) selectionToRect(a, d) else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
    ) {
        Text(
            "Kéo ngón tay để khoanh vùng cần nhận diện (một nút, biểu tượng hoặc dòng chữ).",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (notice != null) {
            Text(notice, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(frame) {
                    fun toNormalized(o: Offset): NormalizedPoint =
                        PreviewTransform(frame.width, frame.height, size.width.toDouble(), size.height.toDouble())
                            .viewToNormalizedClamped(ViewPoint(o.x.toDouble(), o.y.toDouble()))

                    detectDragGestures(
                        onDragStart = { offset ->
                            val start = toNormalized(offset)
                            anchor = start
                            drag = start
                        },
                        onDrag = { change, _ -> drag = toNormalized(change.position) },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale = min(size.width / frame.width, size.height / frame.height)
                val drawW = (frame.width * scale).roundToInt()
                val drawH = (frame.height * scale).roundToInt()
                val offsetX = ((size.width - drawW) / 2f).roundToInt()
                val offsetY = ((size.height - drawH) / 2f).roundToInt()
                drawImage(
                    image = image,
                    dstOffset = IntOffset(offsetX, offsetY),
                    dstSize = IntSize(drawW, drawH),
                )
                if (a != null && d != null) {
                    val transform = PreviewTransform(
                        frame.width,
                        frame.height,
                        size.width.toDouble(),
                        size.height.toDouble(),
                    )
                    val p1 = transform.normalizedToView(a)
                    val p2 = transform.normalizedToView(d)
                    drawRect(
                        color = Color.Red,
                        topLeft = Offset(min(p1.x, p2.x).toFloat(), min(p1.y, p2.y).toFloat()),
                        size = Size(abs(p2.x - p1.x).toFloat(), abs(p2.y - p1.y).toFloat()),
                        style = Stroke(width = 4f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onCancel) { Text("Hủy") }
            Button(
                enabled = selection != null,
                onClick = { if (selection != null) onSelected(selection) },
            ) { Text("Dùng vùng này") }
        }
    }
}
