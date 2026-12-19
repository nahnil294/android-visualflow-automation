# Luật (rules): cách viết kịch bản cho game idle

Phần lớn kịch bản cho game idle/theo lượt có cùng một dạng: **"nếu thấy ảnh này thì chạm vào đó"**, lặp lại mãi. Thay vì bắt người dùng vẽ một đồ thị, giao diện sẽ cho họ viết một **danh sách luật**:

> 1. Nếu thấy nút "Nhận thưởng" thì chạm vào nó.
> 2. Nếu thấy nút "Đóng" của cửa sổ quảng cáo thì chạm vào nó, đợi 0,5 giây, rồi chạm vào (0,5; 0,9).
> Mỗi vòng cách nhau 1 giây.

Mã: `core/model/Rules.kt`.

## Luật chỉ là một góc nhìn của đồ thị

Giống danh sách bước, luật **không phải** một bản dữ liệu thứ hai. `RuleWorkflows.build` biến danh sách luật thành `Workflow` (đồ thị chuẩn duy nhất), và `RuleWorkflows.parse` đọc ngược lại.

```
r1_check --ON_TRUE--> r1_a1 -> r1_a2 -> ... -> idle
    \--ON_FALSE--> r2_check --ON_TRUE--> r2_a1 -> ... -> idle
                       \--ON_FALSE--> ... -> rN_check --ON_FALSE--> idle
idle (Wait idleDelayMs) -> r1_check
```

- Id nút theo quy ước `r{i}_check`, `r{i}_a{j}`, `idle`; tên luật nằm ở `label` của nút kiểm tra.
- `parse` chỉ chấp nhận đồ thị mà `build` sẽ tạo ra **y hệt** (nó dựng lại rồi so sánh). Đồ thị đã bị sửa tay ngoài khuôn mẫu này trả về `null`; giao diện khi đó nên mở nó ở chế độ đồ thị thay vì làm hỏng nó.
- Sửa **tham số** (ảnh, ngưỡng, tọa độ, thời gian) không làm mất khả năng đọc ngược; chỉ đổi **hình dạng** mới làm mất.

## Chạm đúng chỗ ảnh xuất hiện: `Action.TapLastMatch`

Hành động mặc định của một luật là `TapLastMatch`: chạm vào **tâm vị trí tìm thấy ảnh** ở lần so khớp thành công gần nhất. Hai lợi ích so với tọa độ cố định:

- Nút nằm lệch chỗ giữa các lần (hoặc khác chút giữa các máy) vẫn trúng.
- Người dùng chỉ cần chỉ vùng ảnh, không phải chấm tọa độ riêng.

Nó dùng kết quả của `Check`/`WaitUntil`/`precondition` ngay trước đó. Nếu chưa có lần khớp nào, bước **thất bại** thay vì chạm bừa.

## Giới hạn mặc định cho luật

`RuleWorkflows.DEFAULT_LIMITS`: 8 giờ và 100.000 thao tác (kịch bản idle chạy lâu hơn mặc định chung 1 giờ). Người dùng chỉnh được.

## Kiểm tra trước khi dựng

`RuleSet.problems()` trả về lý do bằng chữ nếu danh sách luật chưa dùng được: chưa có luật nào, luật không có hành động, luật chứa `Check`, thời gian nghỉ không dương. Sau khi dựng, `WorkflowValidator` vẫn kiểm tra các tham số chi tiết.
