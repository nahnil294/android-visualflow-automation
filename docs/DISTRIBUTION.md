# Phát hành

## APK trực tiếp (giai đoạn đầu)

- Build release ký bằng keystore của bạn; tải lên GitHub Releases kèm ghi chú và giới hạn đã biết.
- Từ Android 13, app cài ngoài store có thể bị "restricted settings": người dùng phải cho phép thủ công trước khi bật Accessibility. App cần màn hình hướng dẫn việc này.
- **Sao lưu keystore ở nơi an toàn, ngoài Git.** Mất khóa là không cập nhật được app cho người dùng APK.
- Ký release qua biến môi trường: `VF_KEYSTORE_PATH`, `VF_KEYSTORE_PASSWORD`, `VF_KEY_ALIAS`, `VF_KEY_PASSWORD`.

## Phát hành APK thử nghiệm qua GitHub Releases

Workflow `.github/workflows/release.yml` build và đính kèm APK **debug** vào một bản phát hành mỗi khi bạn đẩy một tag bắt đầu bằng `v`:

```bash
git tag v0.0.1
git push origin v0.0.1
```

Sau vài phút, trang **Releases** của repo có một bản "pre-release" với file `visualflow-v0.0.1-debug.apk`. Mở trang đó bằng trình duyệt trên điện thoại để tải và cài, không cần giải nén artifact của Actions.

Lưu ý: APK debug dùng cho người thử nghiệm, **không dùng để lên Google Play** (Play cần bản release ký bằng khóa của bạn, định dạng AAB). Bản phát hành cho Play thuộc M5.

## `applicationId`

`com.nahnil.visualflow` hiện là **giá trị tạm**. Quyết định tên cuối cùng trước bản phát hành công khai đầu tiên; sau khi lên Google Play không đổi được.

## Google Play

- Accessibility API: công cụ tự động hóa **không** phải công cụ trợ năng. Tự động hóa theo quy tắc xác định (kịch bản tĩnh do người dùng viết) được phép, nhưng phải có thông báo nổi bật, người dùng chủ động đồng ý, và khai báo trong Play Console. Nguồn: https://support.google.com/googleplay/android-developer/answer/10964491
- Tài khoản cá nhân tạo sau 13/11/2023 phải chạy closed test với ít nhất 12 người, opt-in liên tục 14 ngày, trước khi xin quyền production. Nguồn: https://support.google.com/googleplay/android-developer/answer/14151465 . Tài khoản tổ chức không phải qua bước này.
- Trang cửa hàng: không dùng tên game, logo hay biểu tượng của game; mô tả là công cụ tự động hóa dựa trên hình ảnh.
- Bán tính năng số trong app trên Play: dùng Google Play Billing.

Kiểm tra lại chính sách hiện hành trước khi nộp; chúng thay đổi theo thời gian.
