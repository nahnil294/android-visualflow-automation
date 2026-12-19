# Engine: ngữ nghĩa chạy workflow

Mã: `core/engine/WorkflowEngine.kt`. Thuần Kotlin; mọi thứ phụ thuộc nền tảng đi qua các port trong `core/ports`.

## Vòng đời

`run(workflow)` kiểm tra hợp lệ (`WorkflowValidator`), rồi đi theo đồ thị từ `startNodeId`. Mỗi lần chỉ một run (`RunController.tryStart`); lần gọi thứ hai bị từ chối ngay. Điều khiển từ luồng khác: `pause()`, `resume()`, `stop()`. Stop và pause có hiệu lực ở lần kiểm tra kế tiếp (tối đa một `waitSliceMs` hoặc `pollIntervalMs`).

## Một bước (Node)

1. **precondition** (nếu có): kiểm tra liên tục đến khi đúng hoặc hết `timeoutMs`. Hết giờ thì bước thất bại.
2. **action**: thực hiện hành động (chạm, vuốt, chờ, kiểm tra...).
3. **verifyAfter** (nếu có): sau hành động, kiểm tra liên tục đến khi đúng hoặc hết `timeoutMs`. Hết giờ thì bước thất bại.
4. Bước thất bại được thử lại `maxRetries` lần. **Mỗi lần thử lại sẽ thực hiện lại hành động**, nên đừng đặt retry cho thao tác không được lặp lại (mua hàng, xác nhận).
5. Hết lần thử: đi theo cạnh `ON_FAILURE` nếu có, nếu không thì cả run thất bại.

## Hành động

| Action | Hành vi |
|---|---|
| `Tap`, `LongPress`, `Swipe`, `Drag` | Đổi tọa độ chuẩn hóa ra pixel theo kích thước màn hình hiện tại rồi gửi qua `InputInjector`. Hệ thống từ chối cử chỉ thì bước thất bại |
| `DoubleTap` | Hai lần chạm cách nhau `doubleTapGapMs`, tính là một thao tác |
| `Wait` | Chờ, chia lát `waitSliceMs` để dừng/tạm dừng kịp thời |
| `WaitUntil` | Kiểm tra điều kiện mỗi `pollIntervalMs` đến khi đúng hoặc hết `timeoutMs` của bước |
| `Check` | Kiểm tra một lần, đi theo `ON_TRUE` hoặc `ON_FALSE`. Không chụp được màn hình thì bước thất bại |
| `DoNothing` | Không làm gì (nút giữ chỗ) |

Không có cạnh ra cho nhánh vừa chọn thì run kết thúc bình thường (trình kiểm tra đã cảnh báo trước).

## An toàn

- **Giới hạn** (`RunLimits`): quá `maxActions` thao tác hoặc `maxDurationMs` thì run thất bại. Thời gian đang tạm dừng không bị tính.
- **Bảo vệ foreground**: nếu workflow có `targetPackage` mà app khác đang ở phía trước, run tự tạm dừng, và tự chạy lại khi app đích quay lại. Người dùng tạm dừng thủ công thì chỉ chạy lại khi bấm tiếp tục.
- **Chụp lỗi liên tiếp** `maxConsecutiveCaptureFailures` lần thì run thất bại (thay vì chạy mù).
- **Thiếu ảnh mẫu** thì run thất bại ngay.
- **Dry-run** (`EngineConfig.dryRun`): đi hết đồ thị, ghi log từng thao tác, không gửi gì xuống thiết bị.
- Log trong bộ nhớ bị giới hạn `maxLogEntries` (mặc định 500), đủ cho run kéo dài nhiều giờ.

## Chưa có (có chủ ý)

- Cài đặt Android cho `TemplateStore`, `ScreenInfo`, `ForegroundMonitor` và foreground service sở hữu engine: M2b.
- Lưu trữ Room + JSON có `schemaVersion`: M2b.
- Multi-scale/OpenCV: quyết định sau khi có số liệu spike M1.
