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
| M3b-2 (app) màn hình chính, soạn luật, khoanh vùng | ✅ | ✅ | ✅ | n/a | ✅ | ⚠️ soạn luật và khoanh vùng hoạt động trên LDPlayer (người dùng báo); chưa chạy thử cả flow |
| M4a-1 (core) chuyển đổi điểm ảnh chụp màn hình | ✅ | ✅ | ✅ | ❓ chờ báo cáo test | ✅ | n/a |
| M4a-2 (app) chụp bằng MediaProjection cho Android dưới 11 | ✅ | ✅ | ✅ | n/a | ✅ | ⚠️ chụp màn hình hoạt động trên LDPlayer Android 9 (người dùng báo) |
| M4b-1 (core) nhập thời gian chờ bằng số giây | ✅ | ✅ | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | n/a |
| M4b-2 (app) nút nổi, nhập thời gian trực tiếp | ✅ | ✅ | ❌ chưa chạy | n/a | ❌ chưa chạy | ❌ chưa thử |

## Bằng chứng

- Báo cáo test Gradle ngày 19/12/2026 lúc 08:18: **108/108** test của `:core` đạt (tương ứng M0 đến M3a).
- Ảnh chụp màn hình ngày 19/12/2026 lúc 20:45 trên **LDPlayer (Android 9, 540x960)**: ứng dụng chạy, màn hình "Soạn luật" hiển thị đúng; bấm "Thêm luật từ màn hình game" báo không chụp được màn hình. Vì mã Android (M1 đến M3b-2) đã chạy được trên máy, các cột Compile và APK của chúng được tính là ✅.
- Báo cáo test cho M3b-1 (126 test dự kiến) chưa nhận được nên cột Unit tests ghi ❓.

- Người dùng báo (không kèm bằng chứng đo được) rằng chụp màn hình và chọn vùng hoạt động trên LDPlayer Android 9; **chưa chạy thử cả flow** (lưu, chạy, thấy ảnh, chạm).

## Việc tiếp theo

1. Áp dụng gói M4b, chờ CI xanh.
2. **Chạy thử cả flow trên LDPlayer**: tạo workflow bằng nút Chụp nổi, **Chạy thử (dry-run)** trước (không chạm), rồi **Chạy**. Đây là phép thử đầu tiên của engine trên máy; mọi thứ khác đã được kiểm tra riêng lẻ.
3. Gửi ảnh chụp màn hình kết quả (trạng thái engine và vài dòng log).
4. Còn lại của M4: onboarding quyền, xử lý ROM hãng, xuất/nhập workflow.
