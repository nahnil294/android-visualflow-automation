# Giao diện (M3b)

Màn hình chính và trình soạn luật nằm trong `app/`. Mọi phép tính có thể kiểm thử (chọn vùng, cắt ảnh, sửa danh sách luật, tạo id) nằm trong `core/editor` và được CI kiểm thử; Compose chỉ là lớp mỏng phía trên.

## Màn hình

- **Chính** (`HomeScreen`): trạng thái dịch vụ Accessibility (kèm nút mở cài đặt), thẻ trạng thái lần chạy hiện tại có nút Dừng, danh sách workflow với Sửa, Chạy, Chạy thử (dry-run), Nhân bản, Xóa (có hộp thoại xác nhận, và từ chối xóa workflow đang chạy). Workflow hỏng vẫn hiện, kèm lý do, chỉ cho phép xóa.
- **Soạn luật** (`RuleEditorScreen`): tên, thời gian nghỉ giữa các vòng, danh sách luật. Mỗi luật có tên, ảnh mẫu, độ giống tối thiểu, công tắc "tìm trên toàn màn hình", danh sách hành động (chạm vào chỗ ảnh, chờ), sắp xếp lên/xuống, xóa.
- **Khoanh vùng** (`RegionSelector`): hiện ảnh chụp màn hình, người dùng kéo để khoanh vùng cần nhận diện.
- **Công cụ kiểm tra**: màn hình đo spike (chụp, so khớp, chạm, thử engine). Vẫn cần cho việc kiểm chứng trên thiết bị.

## Luồng "Thêm luật từ màn hình game"

1. Bấm nút: đếm ngược 5 giây để chuyển sang game.
2. Ứng dụng chụp màn hình (qua dịch vụ Accessibility). Người dùng **quay lại VisualFlow**; ảnh chụp đã chờ sẵn.
3. Khoanh vùng. Vùng quá nhỏ (dưới 12 điểm ảnh) hoặc gần như một màu bị từ chối kèm lời giải thích, vì ma trận so khớp không thể nhận diện chúng.
4. Một luật mới được thêm với hành động mặc định "chạm vào chỗ tìm thấy ảnh", vùng tìm kiếm là vùng đã khoanh mở rộng 15% mỗi phía (nhanh hơn tìm toàn màn hình), độ giống 90%.
5. Ảnh mẫu mới chỉ ghi ra đĩa khi bấm **Lưu**; ảnh không còn luật nào dùng bị dọn.

## Giới hạn đã biết (chưa làm)

- Trạng thái đang soạn **không** được giữ khi xoay màn hình hoặc khi hệ điều hành đóng tiến trình; chưa lưu thì mất.
- Chưa có chọn điểm chạm cố định, vuốt, nhấn giữ; chỉ có "chạm vào chỗ ảnh" và "chờ".
- Chưa có ô chọn app đích (`targetPackage`), nên bảo vệ "tạm dừng khi app khác ở phía trước" chưa dùng được từ giao diện.
- Chưa có Step Editor và chưa có trình soạn dạng đồ thị.
- Văn bản giao diện còn viết cứng bằng tiếng Việt (chưa đưa vào tài nguyên chuỗi).

## Cập nhật M4b

- **Thời gian chờ nhập trực tiếp** (thay cho nút + và -): gõ số giây, chấp nhận `0.5` và `0,5` (dấu phẩy như bàn phím tiếng Việt), tối đa 3 số lẻ, tối đa 24 giờ. Ô chuyển đỏ khi giá trị không hợp lệ và workflow giữ lại giá trị hợp lệ gần nhất. Ô "Nghỉ giữa các vòng" dùng cùng cách nhập.
- **Chụp bằng nút nổi** là cách chính để thêm luật; cách "chụp sau 5 giây" vẫn còn. Xem `docs/OVERLAY.md`.
- **Nút Dừng nổi** hiện khi một workflow đang chạy, để dừng ngay trên màn hình game.

