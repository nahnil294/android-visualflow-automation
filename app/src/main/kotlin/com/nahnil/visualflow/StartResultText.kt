package com.nahnil.visualflow

import com.nahnil.visualflow.core.engine.StartResult

/** User-facing (Vietnamese) explanation of why a run did or did not start. */
internal fun StartResult.toMessage(): String = when (this) {
    StartResult.Started -> "Đã bắt đầu chạy."
    StartResult.AlreadyRunning -> "Đang có một workflow chạy rồi. Hãy dừng nó trước."
    StartResult.NotFound -> "Không tìm thấy workflow."
    is StartResult.Damaged -> "Workflow bị hỏng: $message"
    is StartResult.Invalid -> "Workflow không hợp lệ: ${problems.joinToString("; ")}"
    is StartResult.MissingImages -> "Thiếu ảnh mẫu: ${ids.joinToString()}"
}
