# VisualFlow Automation

Ứng dụng Android tự động hóa thao tác trên màn hình dựa trên **nhận diện hình ảnh** và **workflow** do người dùng thiết lập. Mục tiêu đầu tiên: game idle / theo lượt. Về sau: tác vụ lặp lại ngoài game và chạy theo lịch.

> **Trạng thái: M0 (khung dự án).** Mã nguồn đã được viết nhưng **chưa được biên dịch** trên máy thật hay CI. Xem [docs/STATUS.md](docs/STATUS.md). Không coi bất cứ thứ gì là "đã chạy" cho đến khi CI xanh và đã thử trên thiết bị.

## Yêu cầu

- JDK 17
- Android SDK 35 (compileSdk/targetSdk), minSdk 26
- Gradle 8.9, Android Gradle Plugin 8.7.3

## Build

Chưa có Gradle wrapper. Cài Gradle 8.9 rồi chạy:

```bash
gradle :core:test          # kiểm thử logic lõi (JVM thuần, không cần thiết bị)
gradle :app:assembleDebug  # build APK debug
```

Sau lần build xanh đầu tiên, tạo wrapper và commit nó:

```bash
gradle wrapper --gradle-version 8.9
```

## Cấu trúc

| Module | Nội dung |
|---|---|
| `core/` | Kotlin thuần, không phụ thuộc Android: biến đổi tọa độ, mô hình workflow, kiểm tra hợp lệ, máy trạng thái runtime, các interface (`FrameSource`, `ImageMatcher`, `InputInjector`) |
| `app/` | Ứng dụng Android (Compose). Sẽ chứa AccessibilityService, foreground service, overlay, UI |

Chi tiết thiết kế: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Phát hành & chính sách: [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md).

## Lộ trình

| Mốc | Mục tiêu |
|---|---|
| M0 | Git + CI xanh, khung dự án, logic lõi có test |
| M1 | **Spike**: chụp màn hình → so khớp ảnh → chạm, trên 3 máy và 1 game idle thật |
| M2 | Engine hoàn chỉnh (WAIT_UNTIL/IF, giới hạn an toàn), lưu trữ theo thư mục |
| M3 | Trình soạn **luật** ("thấy ảnh X thì chạm vào đó") + Step Editor, vài workflow mẫu → **APK v0.1** |
| M4 | ✅ chụp dự phòng cho Android dưới 11, ✅ nút nổi, ✅ nhập thời gian; còn lại: onboarding quyền, xử lý ROM hãng, xuất/nhập workflow |
| M5 | Closed test, khai báo Accessibility, Play Billing, phát hành |

## Bảo mật

Không commit keystore, mật khẩu hay token. Chữ ký release đọc từ biến môi trường (xem `app/build.gradle.kts`).
