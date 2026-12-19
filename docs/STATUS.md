# Trạng thái

Dùng đúng thuật ngữ:

- **Source written**: đã viết mã
- **Static checks passed**: kiểm tra cú pháp/XML/TOML (không phải biên dịch)
- **Kotlin compilation passed**: biên dịch thành công
- **Unit tests passed**: `:core:test` xanh
- **APK assembly passed**: `assembleDebug` thành công
- **Device test passed**: đã chạy trên thiết bị thật/giả lập

| Mốc | Source | Static | Compile | Unit tests | APK | Device |
|---|---|---|---|---|---|---|
| M0 khung dự án + core | ✅ | ✅ | ✅ | ✅ | ✅ | ❌ |
| M1 service, matcher NCC, màn hình đo | ✅ | ✅ | ✅ | ✅ (phần core) | ✅ | ❌ **spike chưa chạy** |
| M2a engine | ✅ | ✅ | ✅ | ✅ | ✅ | ❌ |
| M2b-1 định dạng lưu workflow | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M2b-2 kho lưu trữ theo thư mục, mã hóa ảnh mẫu | ✅ | ✅ | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | n/a |
| M2c cài đặt Android cho các port, service sở hữu engine | ❌ | | | | | |

Bằng chứng: báo cáo test của Gradle 8.9 ngày 19/12/2026 cho thấy 62/62 test của `:core` đạt (tương ứng M0 đến M2b-1); người dùng báo CI xanh. Báo cáo test chỉ phủ `:core`, không phủ mã Android trong `:app` (service, màn hình đo), phần đó chỉ được chứng minh biên dịch được.

## Việc tiếp theo

1. Đẩy M2b-2, xem CI.
2. **Chạy spike M1 trên 3 thiết bị** theo `docs/SPIKE_M1.md` và ghi kết quả. Đây là bước chặn quyết định lớn tiếp theo (cách chụp màn hình, loại service, bộ so khớp).
3. M2c (cài đặt Android cho `ScreenInfo`, `ForegroundMonitor`, kho lưu trữ, service) sau khi có số liệu spike.
