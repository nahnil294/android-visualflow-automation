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
| M0 khung dự án + core | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ cài và mở được trên LDPlayer |
| M1 service, matcher NCC, màn hình đo | ✅ | ✅ | ✅ | ✅ | ✅ | ⚠️ chụp màn hình thất bại trên Android 9 (đúng dự đoán); chạm chưa thử |
| M2a engine | ✅ | ✅ | ✅ | ✅ | ✅ | ❌ |
| M2b-1 định dạng lưu workflow | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M2b-2 kho lưu trữ theo thư mục | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M2c-1 (core) EngineHost, ForegroundTracker | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M2c-2 (app) service sở hữu engine | ✅ | ✅ | ✅ | n/a | ✅ | ❌ engine chưa chạy trên máy |
| M3a (core) luật, `TapLastMatch` | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M3b-1 (core) logic soạn luật | ✅ | ✅ | ✅ | ❓ chờ báo cáo test | ✅ | n/a |
| M3b-2 (app) màn hình chính, soạn luật, khoanh vùng | ✅ | ✅ | ✅ | n/a | ✅ | ⚠️ màn hình soạn luật hiển thị đúng; chưa khoanh được vùng vì chưa chụp được |
| M4a-1 (core) chuyển đổi điểm ảnh chụp màn hình | ✅ | ✅ | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | n/a |
| M4a-2 (app) chụp bằng MediaProjection cho Android dưới 11 | ✅ | ✅ | ❌ chưa chạy | n/a | ❌ chưa chạy | ❌ chưa thử |

## Bằng chứng

- Báo cáo test Gradle ngày 19/12/2026 lúc 08:18: **108/108** test của `:core` đạt (tương ứng M0 đến M3a).
- Ảnh chụp màn hình ngày 19/12/2026 lúc 20:45 trên **LDPlayer (Android 9, 540x960)**: ứng dụng chạy, màn hình "Soạn luật" hiển thị đúng; bấm "Thêm luật từ màn hình game" báo không chụp được màn hình. Vì mã Android (M1 đến M3b-2) đã chạy được trên máy, các cột Compile và APK của chúng được tính là ✅.
- Báo cáo test cho M3b-1 (126 test dự kiến) chưa nhận được nên cột Unit tests ghi ❓.

## Việc tiếp theo

1. Áp dụng gói M4a, chờ CI xanh (dự kiến **130** test của `:core`).
2. Trên LDPlayer: màn hình chính, "Cấp quyền chụp màn hình", đồng ý hộp thoại hệ thống; rồi **Công cụ kiểm tra** nút 1 đến 3 (xem `docs/SPIKE_M1.md`), và thử luồng "Thêm luật từ màn hình game".
3. Gửi kết quả (chụp màn hình) cho tôi.
