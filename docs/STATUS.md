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
| M1 spike (service, matcher NCC, màn hình đo) | ✅ | ✅ (XML, TOML) | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | ❌ |
| M2a engine thuần Kotlin (core) | ✅ | ✅ (TOML, ngoặc) | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | ❌ |
| M2b-1 định dạng lưu workflow (JSON, phiên bản, di chuyển dữ liệu) | ✅ | ✅ (TOML, ngoặc) | ❌ chưa chạy | ❌ chưa chạy | ❌ chưa chạy | ❌ |
| M2b-2 Room, kho ảnh mẫu, foreground service, cài đặt Android cho các port | ❌ | | | | | |

**Lưu ý:** M1 và M2a được viết chồng lên M0 khi chưa có CI xác nhận. Áp dụng từng gói một theo thứ tự M0, M1, M2a, mỗi gói một commit, và chỉ sang gói sau khi CI của gói trước xanh.

## Việc tiếp theo

1. Đẩy M0, xem CI, sửa lỗi theo thứ tự (lỗi đầu tiên trước). Cập nhật bảng trên.
2. Tạo Gradle wrapper, chuyển CI sang `./gradlew`.
3. Áp dụng M1 trong commit riêng, CI xanh lần nữa.
4. Chạy spike theo `docs/SPIKE_M1.md` trên 3 máy và ghi kết quả.
