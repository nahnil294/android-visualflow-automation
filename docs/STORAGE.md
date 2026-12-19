# Lưu trữ workflow

## Định dạng

Workflow lưu dạng JSON do `WorkflowCodec` tạo ra (`core/model/WorkflowCodec.kt`). Trường `schemaVersion` luôn có mặt trong file.

Quy tắc bất di bất dịch:

1. **Không đổi tên** thuộc tính hay `@SerialName` trong `Workflow.kt`. Chúng là một phần của định dạng file; đổi tên làm hỏng mọi workflow đã lưu.
2. Mọi thay đổi hình dạng dữ liệu: tăng `WORKFLOW_SCHEMA_VERSION`, thêm bước di chuyển (`migrations[phiên bản cũ]`) và một bài kiểm thử cho nó.
3. Ứng dụng **từ chối** file có phiên bản mới hơn thay vì đoán mò.
4. `decode()` không bao giờ ném lỗi; trả về `DecodeResult.Failure` có thông báo. Sau khi giải mã, luôn chạy `WorkflowValidator` trước khi lưu hoặc chạy.
5. Chế độ đọc chặt: trường lạ làm giải mã thất bại. Đây là chủ ý, để file hỏng/giả không âm thầm bị hiểu sai.

## Kế hoạch lưu trên Android (M2b)

- **Room** là nguồn sự thật duy nhất. Bảng `workflows`: `id` (khóa), `name`, `targetPackage`, `updatedAt`, `schemaVersion`, `json` (kết quả `encode`). Không dùng SharedPreferences cho đồ thị.
- **Ảnh mẫu** là file trong bộ nhớ trong của app: `files/templates/<workflowId>/<templateId>.png`, tham chiếu bằng `templateId`. Nhân bản workflow phải sao chép cả thư mục ảnh; xóa workflow phải xóa cả thư mục ảnh.
- **Xuất/nhập** (sau): một file nén gồm `workflow.json` + ảnh mẫu. Nhập file lạ nghĩa là chạy chuỗi thao tác chạm không rõ nguồn gốc, nên luôn qua `decode` rồi `WorkflowValidator`, và cho người dùng xem trước khi chạy.
