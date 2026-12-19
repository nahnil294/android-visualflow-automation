# Spike M1: chụp → so khớp → chạm trên thiết bị thật

Mục đích: trả lời bằng **số liệu** ba câu hỏi trước khi xây thêm bất cứ thứ gì lên trên.

1. Chụp màn hình bằng `AccessibilityService.takeScreenshot()` có đủ nhanh và ổn định không?
2. So khớp ảnh (NCC thuần Kotlin) có tìm đúng vị trí và đủ nhanh không?
3. `dispatchGesture` có thật sự chạm được vào game/app đích không?

Đây là mã tạm để đo. `SpikeScreen.kt` sẽ bị xóa khi có UI thật.

## Điều kiện

- **Chỉ áp dụng gói M1 sau khi CI của M0 xanh.** Commit M1 thành một commit riêng (hoặc nhánh `m1-spike`).
- Thiết bị Android 11 trở lên (API 30+) cho `takeScreenshot`. Máy dưới Android 11 sẽ báo chụp thất bại; phương án MediaProjection chưa làm trong spike.
- Nên thử **ít nhất 3 máy**: một máy Android 11–12, một máy Android 14+, và một máy của hãng có ROM tùy biến mạnh (Xiaomi, Oppo, Vivo hoặc Samsung). Thử trên 1 game idle thật bạn định nhắm tới.

## Cài đặt

1. Tải APK debug từ tab **Actions** → lần chạy xanh → artifact `visualflow-debug-apk`. Giải nén và cài lên máy.
2. Vì cài ngoài cửa hàng, Android 13+ có thể chặn bật Accessibility ("restricted setting"). Vào **Cài đặt → Ứng dụng → VisualFlow → ⋮ → Cho phép cài đặt bị hạn chế**, rồi mới bật dịch vụ.
3. Mở app → "Mở cài đặt Accessibility" → bật VisualFlow. Quay lại app, bấm "Kiểm tra lại trạng thái" phải thấy ĐÃ BẬT.

## Chạy thử

**Android dưới 11 (kể cả LDPlayer Android 9):** trước khi chạy nút 1 đến 6, vào màn hình chính và bấm "Cấp quyền chụp màn hình", đồng ý hộp thoại của hệ thống. Xem `docs/CAPTURE.md`.

Từ M3b, màn hình đo nằm sau nút **Công cụ kiểm tra** trên màn hình chính của ứng dụng.

Mỗi nút có 5 giây đếm ngược để bạn chuyển sang game. Kết quả hiện trong app và ghi vào logcat (`adb logcat -s VFSpike`).

| Nút | Làm gì | Đọc kết quả |
|---|---|---|
| 1. Đo tốc độ chụp | Chụp 20 khung liên tiếp | số khung thành công/thất bại, ms mỗi khung |
| 2. Thử so khớp | Chụp khung A, cắt mẫu ở giữa màn hình, chụp khung B sau 1,5 giây, tìm mẫu toàn màn hình và trong ROI | điểm (gần 1,000 là đúng), độ lệch px, thời gian |
| 3. Thử chạm | Chạm vào giữa màn hình | `gửi thành công` và **bạn tự quan sát** màn hình có nhận chạm không |

Thử nút 2 ở một màn hình **tĩnh** (menu, màn hình chờ) và ở một màn hình **có hoạt ảnh**. Thử nút 3 ở màn hình mà một cú chạm giữa màn hình là vô hại.

## Ghi kết quả

| Máy | Android | Độ phân giải | Chụp: thành công/20 | ms/khung (tb) | So khớp tĩnh: điểm | lệch px | ms toàn màn hình | ms ROI | Chạm có tác dụng? | Ghi chú (ROM, game) |
|---|---|---|---|---|---|---|---|---|---|---|
| | | | | | | | | | | |

## Tiêu chí gợi ý cho game idle/theo lượt (tự điều chỉnh)

- Chụp: ≥ 90% thành công và trung bình dưới ~500 ms mỗi khung.
- So khớp màn hình tĩnh: điểm ≥ 0,95 và lệch ≤ vài px; thời gian trong ROI dưới ~300 ms.
- Chạm: dispatched=true **và** game thật sự phản hồi trên cả 3 máy.
- Nếu game phát hiện/chặn cú chạm từ Accessibility, hoặc màn hình chụp ra đen (cờ `FLAG_SECURE`), đó là kết quả quan trọng nhất của spike: ghi lại.

## Quyết định sau spike

- Đạt: chuyển sang M2 (engine, Room), giữ nguyên các interface.
- Chụp chậm/không ổn định: thêm phương án MediaProjection phía sau `FrameSource`.
- So khớp chậm: thay bằng OpenCV phía sau `ImageMatcher`; thêm multi-scale.
- Chạm không tác dụng trên game đích: dừng lại và xem xét lại phạm vi sản phẩm trước khi viết thêm mã.

## Giới hạn đã biết của spike

- `NccImageMatcher` không bất biến theo tỉ lệ: mẫu cắt ở độ phân giải này sẽ không khớp trên máy có độ phân giải khác. Đây là lý do cần multi-scale ở M2.
- Mẫu luôn là vùng giữa màn hình của chính khung A, nên phép thử đo độ chính xác và tốc độ của đường ống, **chưa** đo khả năng nhận diện nút/biểu tượng trong game thật. Nếu muốn, hãy chụp ảnh nút thật làm mẫu ở bước M2.

## Phần 4: thử engine trên thiết bị (nút 4 đến 7)

Sau khi phần 1 đến 3 cho kết quả tốt, thử engine chạy một workflow thật từ đầu đến cuối.

1. **Nút 4 "Tạo demo"**: trong 5 giây đếm ngược, chuyển sang một màn hình **tĩnh** (menu hoặc màn hình chờ của game). Ứng dụng lưu một ảnh mẫu cắt từ giữa màn hình và một workflow gồm hai bước: đợi ảnh đó xuất hiện (tối đa 30 giây), rồi chạm giữa màn hình.
2. **Nút 5 "Chạy demo thử (dry-run)"**: giữ nguyên màn hình đó. Engine đi hết workflow, ghi log nhưng **không chạm**. Kết quả mong đợi: `COMPLETED`, 1 thao tác.
3. **Nút 6 "Chạy demo thật"**: giống nút 5 nhưng cú chạm được gửi thật. Chọn màn hình mà chạm giữa màn hình là vô hại.
4. Thử thêm hai tình huống:
   - Bấm nút 6 rồi **chuyển sang màn hình khác** (ảnh mẫu không còn xuất hiện): engine phải chờ và hết 30 giây thì báo thất bại. Bấm nút 7 để dừng sớm: kết quả phải là `STOPPED`.
   - Nút 4 rồi nút 6, và **kéo thanh thông báo xuống** trong lúc chạy: workflow demo không gắn gói app nên không tự tạm dừng. Phần bảo vệ theo gói app chưa có nút thử; sẽ thử khi có trình soạn thảo.

Ghi lại cho mỗi tình huống: trạng thái cuối, số thao tác, thời gian, và dòng log nếu có lỗi.
