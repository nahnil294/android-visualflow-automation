# Trạng thái

Dùng đúng thuật ngữ:

- **Source written**: đã viết mã
- **Static checks passed**: kiểm tra cú pháp/XML/TOML (không phải biên dịch)
- **Kotlin compilation passed**: `compileDebugKotlin` thành công
- **Unit tests passed**: `:core:test` xanh
- **APK assembly passed**: `assembleDebug` thành công
- **Device test passed**: đã chạy trên thiết bị thật/giả lập

| Mốc | Source written | Static checks | Compile | Unit tests | APK | Device |
|---|---|---|---|---|---|---|
| M0 khung dự án + core | ✅ | ✅ (XML, TOML) | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | ❌ |
| M1 spike | ❌ | | | | | |

## Việc tiếp theo

1. Đẩy M0 lên repo, xem lần chạy CI đầu tiên.
2. Sửa lỗi theo thứ tự (lỗi đầu tiên trước). Ghi lại kết quả vào bảng trên.
3. Tạo Gradle wrapper, chuyển CI sang `./gradlew`.
4. Bắt đầu M1.
