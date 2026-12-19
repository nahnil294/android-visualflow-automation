# Chụp màn hình

Engine chỉ biết interface `FrameSource` (`core/ports`). Có hai cách chụp, đều nằm trong `VisualFlowAccessibilityService.capture()`:

| Cách | Android | Cần gì | Ghi chú |
|---|---|---|---|
| `AccessibilityService.takeScreenshot()` | 11 trở lên | Dịch vụ Accessibility bật | Không có hộp thoại xin quyền; có giới hạn tần suất |
| MediaProjection (`ProjectionCapture`) | mọi bản; **bắt buộc dưới 11** | Người dùng cấp quyền, và `ProjectionService` đang chạy (foreground service có thông báo) | Quyền phải cấp lại sau mỗi lần ứng dụng khởi động lại |

Thứ tự: thử `takeScreenshot` trước (nếu Android 11 trở lên); nếu không có hoặc thất bại thì dùng MediaProjection nếu đã cấp quyền; nếu không thì trả về `null` và giao diện hiển thị gợi ý (`captureFailureHint`).

## Phát hiện từ thiết bị thật (19/12/2026)

LDPlayer chạy Android 9: ứng dụng cài và chạy được, nhưng chụp màn hình thất bại vì Android 9 không có `takeScreenshot`. Đó là lý do có đường MediaProjection.

## Đặc điểm của MediaProjection cần biết

- **Màn hình tĩnh không sinh ảnh mới.** Màn hình ảo chỉ tạo ảnh khi nội dung thay đổi. Ngay sau khi cấp quyền, `capture()` chờ tối đa 1,5 giây cho ảnh đầu tiên. Sau đó, nếu 0,15 giây trôi qua mà không có ảnh mới thì màn hình không đổi, và ảnh gần nhất được trả về (đúng, vì màn hình giống hệt). Hệ quả: trên Android dưới 11, **thời gian một lần chụp ở màn hình tĩnh khoảng 0,15 giây, không phải tốc độ chụp thật**; số đo ở nút 1 của công cụ kiểm tra cần đọc với lưu ý này.
- **Xoay màn hình / đổi kích thước:** thay đổi cỡ của màn hình ảo hiện có thay vì tạo cái mới, vì Android 14 cấm tạo màn hình ảo thứ hai trên cùng một quyền.
- **Android 14:** quyền chỉ dùng được một lần cho mỗi phiên; phải đăng ký callback trước khi tạo màn hình ảo (đã làm).
- **Thông báo:** dịch vụ phải hiện một thông báo đang chạy. Trên Android 13 trở lên, nếu người dùng chưa cho phép thông báo, thông báo có thể không hiện nhưng dịch vụ vẫn chạy.
- **Cờ `FLAG_SECURE`:** màn hình có cờ này (ngân hàng, một số game) bị chụp ra màu đen với cả hai cách.

## Chuyển đổi điểm ảnh

`core/capture/PixelConversion.kt` đổi bộ đệm RGBA (có đệm cuối mỗi hàng) sang ARGB, thuần Kotlin và được kiểm thử trên CI. Kênh alpha bị bỏ qua và luôn đặt là đục, vì một số màn hình ảo báo alpha bằng 0.
