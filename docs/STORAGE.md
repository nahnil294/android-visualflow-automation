# Lưu trữ workflow

## Định dạng workflow

Workflow lưu dạng JSON do `WorkflowCodec` tạo ra (`core/model/WorkflowCodec.kt`). Trường `schemaVersion` luôn có mặt trong file.

Quy tắc bất di bất dịch:

1. **Không đổi tên** thuộc tính hay `@SerialName` trong `Workflow.kt`. Chúng là một phần của định dạng file; đổi tên làm hỏng mọi workflow đã lưu.
2. Mọi thay đổi hình dạng dữ liệu: tăng `WORKFLOW_SCHEMA_VERSION`, thêm bước di chuyển (`migrations[phiên bản cũ]`) và một bài kiểm thử cho nó.
3. Ứng dụng **từ chối** file có phiên bản mới hơn thay vì đoán mò.
4. `decode()` không bao giờ ném lỗi; trả về `DecodeResult.Failure` có thông báo. Sau khi giải mã, luôn chạy `WorkflowValidator` trước khi lưu hoặc chạy.
5. Chế độ đọc chặt: trường lạ làm giải mã thất bại, để file hỏng/giả không âm thầm bị hiểu sai.

## Kho lưu trữ: mỗi workflow một thư mục

`FileWorkflowRepository` (`core/storage`), thuần JVM nên được kiểm thử trên CI:

```
<root>/<workflowId>/workflow.json
<root>/<workflowId>/templates/<templateId>.vft
```

- JSON và ảnh mẫu nằm chung một thư mục, nên **nhân bản, xóa, xuất file** đều là thao tác trên thư mục, không thể lệch nhau.
- Ghi file bằng cách ghi ra file tạm rồi thay thế, để mất điện/crash giữa chừng không làm hỏng bản cũ.
- Workflow hỏng vẫn **hiện trong danh sách** kèm lý do (`problem`), không bị âm thầm ẩn đi.
- **Id an toàn:** `workflowId` và `templateId` trở thành tên file, nên chỉ cho phép `[A-Za-z0-9_-]` dài tối đa 64 ký tự. Id từ file nhập vào mà không hợp lệ bị từ chối, chặn việc ghi ra ngoài thư mục (path traversal).
- Ảnh mẫu dùng định dạng nhị phân `VFT1` riêng (`FrameCodec`): không phụ thuộc Bitmap/PNG của Android, không mất dữ liệu, và giải mã từ chối file hỏng/kích thước phi lý.
- `pruneTemplates` xóa ảnh mà không bước nào còn tham chiếu.

## Vì sao không dùng Room

Kế hoạch trước đó là Room. Đã đổi vì với dữ liệu này (vài chục workflow, mỗi cái một tài liệu JSON cộng vài ảnh) Room không mang lại gì mà thêm hai thứ không cần: KSP và nguồn sự thật thứ hai, đúng loại rủi ro lệch dữ liệu đã chỉ ra ở bản README cũ. Nếu sau này cần truy vấn (lịch sử chạy, thống kê), dùng Room **riêng cho lịch sử chạy**, không đụng đến workflow.

## Xuất/nhập (sau)

Một file nén gồm cả thư mục workflow. Nhập file lạ nghĩa là chạy chuỗi thao tác chạm không rõ nguồn gốc, nên luôn qua `decode`, `WorkflowValidator`, kiểm tra id an toàn, và cho người dùng xem trước khi chạy.

## Ghi chú trước khi phát hành

Trường tùy chọn `Node.label` và hành động `tap_last_match` được thêm vào phiên bản 1 mà **không tăng `schemaVersion`**, vì chưa có bản phát hành nào và chưa có file người dùng nào cần di chuyển. Từ bản phát hành đầu tiên, mọi thay đổi dạng này phải tăng phiên bản và có bước di chuyển (xem quy tắc 2 ở trên).
