# Kiến trúc

## Nguyên tắc

1. **Một mô hình dữ liệu duy nhất.** Workflow là một đồ thị (`core/model/Workflow.kt`). Step Editor chỉ là góc nhìn của đồ thị tuyến tính (`Workflows.sequential`); Node Editor (nếu làm) sửa cùng dữ liệu đó. Không có hai model song song.
2. **Ports & adapters.** Engine chỉ biết các interface trong `core/ports`:
   - `FrameSource`: lấy khung hình màn hình
   - `ImageMatcher`: so khớp ảnh mẫu
   - `InputInjector`: phát thao tác chạm
   Android cung cấp bản cài đặt đầu tiên; ADB/Windows hay backend khác có thể thêm sau mà không sửa engine.
3. **Logic thuần nằm trong `:core`** để test trên JVM, không cần thiết bị.
4. **Một engine duy nhất**, một chủ sở hữu duy nhất (một service Android, không phải Activity). Loại service (chạy ngay trong AccessibilityService hay thêm một foreground service riêng) quyết định **sau spike M1**, vì phụ thuộc vào việc dịch vụ có sống sót được trên ROM của hãng hay không.

## Tọa độ

Ba không gian: *view* (pixel của khung xem trước), *normalized* (0..1 theo khung hình đã chụp, thứ workflow lưu), *device* (pixel thật). Chỉ được đổi qua `PreviewTransform` và `NormalizedPoint.toDevice`. Chạm vào vùng viền đen (letterbox) trả về `null`.

Hạn chế đã biết, cần kiểm chứng ở M1: tọa độ chuẩn hóa tính theo toàn khung hình; game có khung cố định/viền, thanh trạng thái, notch và xoay màn hình có thể cần vùng tham chiếu riêng.

## Nguồn khung hình (chi tiết: [CAPTURE.md](CAPTURE.md))

- `AccessibilityService.takeScreenshot()` (API 30+): không cần hộp thoại MediaProjection, có giới hạn tần suất.
- MediaProjection: dùng cho máy API 26–29 và làm phương án dự phòng.
Cả hai nằm sau `FrameSource`. Game idle/theo lượt chỉ cần chụp từng khung khi cần (poll 0,5–2 giây), không cần luồng liên tục.

## Nhận diện ảnh

Template matching trên vùng tìm kiếm (ROI), thang xám, ít nhất multi-scale cơ bản để chạy được trên nhiều độ phân giải. Dự kiến dùng OpenCV phía sau `ImageMatcher`. Không gọi đây là "AI".

## Lưu trữ

Mỗi workflow một thư mục (JSON có `schemaVersion` + ảnh mẫu), xem [STORAGE.md](STORAGE.md). Không dùng SharedPreferences cho đồ thị.

## An toàn runtime

- Workflow gắn với `targetPackage`; tự tạm dừng khi app khác ở foreground.
- `RunLimits`: giới hạn tổng thời gian và số thao tác.
- Nút dừng khẩn cấp độc lập với overlay.
- Chế độ dry-run (chỉ hiển thị chỗ sẽ chạm).
- `RunController` từ chối chạy chồng.

## Mở rộng sau

`Trigger` (theo giờ, chu kỳ) tách khỏi `Workflow`; `Condition` thêm `NodeText/NodeId` (cây accessibility) cho tác vụ ngoài game.

## Ngoài phạm vi

iOS: không thể làm tương đương trên thiết bị (không có cơ chế chạm liên-app). Chỉ có thể là chế độ điều khiển từ máy tính ở giai đoạn rất xa.
