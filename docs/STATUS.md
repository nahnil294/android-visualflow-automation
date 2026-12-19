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
| M2b-2 kho lưu trữ theo thư mục, mã hóa ảnh mẫu | ✅ | ✅ | ✅ | ✅ | ✅ | n/a |
| M2c-1 (core) EngineHost, ForegroundTracker, trạng thái quan sát được | ✅ | ✅ | ✅ | ✅ | ❓ chờ xác nhận CI | n/a |
| M2c-2 (app) service sở hữu engine, theo dõi app phía trước, màn hình thử engine | ✅ | ✅ | ❓ chờ xác nhận CI | n/a | ❓ chờ xác nhận CI | ❌ chưa chạy |
| M3a (core) luật (rules), `TapLastMatch`, `Node.label` | ✅ | ✅ | ✅ | ✅ | ❓ chờ xác nhận CI | n/a |
| M3b-1 (core) logic soạn luật: chọn vùng, cắt ảnh, sửa danh sách luật, id | ✅ | ✅ | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | n/a |
| M3b-2 (app) màn hình chính, soạn luật, khoanh vùng ảnh | ✅ | ✅ | ❌ chưa chạy | n/a | ❌ chưa chạy | ❌ chưa chạy |

Bằng chứng: báo cáo test của Gradle ngày 19/12/2026 lúc 08:18 cho thấy **108/108** test của `:core` đạt (engine 37, geometry 5, matching 6, model 30, ports 2, runtime 11, storage 17). Báo cáo này chỉ phủ `:core`: nó chứng minh logic đúng và `:core` biên dịch, **không** chứng minh `:app` (service, màn hình đo) biên dịch hay APK build được. Cột "APK" ghi ❓ cho đến khi bạn xác nhận bước `assembleDebug` của CI xanh.

## Việc tiếp theo

1. **Chạy spike M1 trên 3 thiết bị** theo `docs/SPIKE_M1.md` và ghi kết quả. Đây là bước chặn quyết định lớn tiếp theo (cách chụp màn hình, loại service, bộ so khớp).
2. Đẩy M2c, xem CI, rồi thử phần 4 của `docs/SPIKE_M1.md` (nút 4 đến 7) cùng với spike.
3. M3b (giao diện soạn luật) chỉ nên bắt đầu sau khi spike và phần 4 cho kết quả tốt trên thiết bị thật: nếu game chặn cú chạm Accessibility hoặc chụp ra màn hình đen thì giao diện đó vô dụng.
