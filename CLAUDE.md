# Quy tắc cho AI agent (Claude Code)

Đọc `README.md`, `docs/ARCHITECTURE.md`, `docs/STATUS.md` trước khi làm.

1. **Kiểm tra trước khi sửa.** Đọc mã thật, không dựa vào tóm tắt.
2. **Build trước.** Chạy `gradle :core:test :app:assembleDebug` (hoặc `./gradlew` khi đã có wrapper) và sửa lỗi đầu tiên trước. Không thêm tính năng lên nền không biên dịch được.
3. **Báo cáo trung thực.** Dùng đúng thuật ngữ trong `docs/STATUS.md`. Không viết "build thành công" nếu chưa chạy build. Cập nhật bảng trạng thái sau mỗi thay đổi.
4. **Thay đổi nhỏ, một commit mỗi việc.** Không viết lại module không liên quan.
5. **Không nâng cấp** SDK/AGP/Gradle/Kotlin/thư viện nếu chưa được yêu cầu.
6. **Logic thuần vào `:core`** và có unit test. `:core` không được phụ thuộc Android.
7. **Tọa độ**: chỉ đổi không gian qua `PreviewTransform` / `toDevice`. Không trộn view, normalized, device.
8. **Một mô hình workflow**; đổi định dạng lưu thì phải có `schemaVersion` + migration + test.
9. **Giải phóng tài nguyên** (MediaProjection, VirtualDisplay, ImageReader, Bitmap, cửa sổ overlay).
10. **Không commit bí mật** (keystore, mật khẩu, token). Không đổi `applicationId` khi chưa hỏi.
11. Tuân thủ chính sách Google Play về Accessibility (xem `docs/DISTRIBUTION.md`).
