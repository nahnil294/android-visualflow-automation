# Nút nổi (overlay)

Một bảng điều khiển nhỏ nổi trên mọi ứng dụng, để chụp màn hình game mà không phải đếm ngược rồi vội chuyển app, và để dừng một workflow đang chạy ngay trên màn hình game.

Mã: `OverlayController.kt` (cửa sổ), `VisualFlowAccessibilityService.kt` (điều phối), `CaptureInbox.kt` (chuyển ảnh chụp sang trình soạn).

## Không cần cấp quyền "hiển thị trên ứng dụng khác"

Cửa sổ được thêm qua dịch vụ Accessibility với loại `TYPE_ACCESSIBILITY_OVERLAY`, nên người dùng không phải cấp thêm quyền `SYSTEM_ALERT_WINDOW`. Một bước ít hơn khi cài đặt.

## Các chế độ

| Chế độ | Khi nào | Nút |
|---|---|---|
| `CAPTURE` | Từ trình soạn luật bấm "Thêm luật bằng nút Chụp nổi" | **Chụp**, Hủy |
| `CAPTURED` | Ngay sau khi chụp | **Mở VisualFlow**, Hủy |
| `RUN` | Trong lúc một workflow đang chạy | **Dừng**, Tạm dừng / Tiếp tục |

Kéo dòng tiêu đề để di chuyển bảng; vị trí được nhớ cho lần hiện sau.

## Luồng chụp bằng nút nổi

1. Trình soạn luật: bấm "+ Thêm luật bằng nút Chụp nổi". Bảng nổi hiện ra.
2. Chuyển sang game, đến đúng màn hình cần chụp, bấm **Chụp**.
3. Bảng tự **ẩn** khoảng 0,3 giây để không lọt vào ảnh chụp, chụp, rồi hiện "Đã chụp".
4. VisualFlow được mở lại và ảnh đã chờ sẵn để khoanh vùng. Nếu Android chặn việc tự mở ứng dụng từ nền (từ Android 10 có hạn chế này), bấm **Mở VisualFlow** trên bảng nổi.

Vẫn còn cách cũ "chụp sau 5 giây" làm phương án dự phòng.

## Giới hạn đã biết

- **Bảng nổi nằm trong màn hình**, nên khi workflow đang chạy ở chế độ `RUN` nó **có thể lọt vào ảnh mà engine so khớp** và che mất nút cần nhận diện. Hãy kéo bảng ra khỏi vùng cần nhận diện. (Ở chế độ chụp, bảng được ẩn trước khi chụp nên không bị lẫn vào ảnh.)
- Nếu trình soạn luật bị Android đóng khi đang ở nền (thiếu bộ nhớ), ảnh chụp tới thì bản nháp chưa lưu đã mất. Hãy bấm **Lưu** trước khi chuyển sang game.
- Bảng chỉ có chữ, chưa có biểu tượng hay hoạt họa.
