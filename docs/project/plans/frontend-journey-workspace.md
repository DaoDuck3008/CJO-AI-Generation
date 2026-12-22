# Làm lại giao diện Campaign, Journey và quản lý đề xuất AI

**Trạng thái — Đang thực hiện.** [Design system](../design-system.md) · [Trợ lý](07-agent-tool-calling/05-assistant-ui.md)

## Quyết định đã chốt

- Các trang có sơ đồ dùng chung một khung. Sơ đồ phủ vùng nội dung, thông tin và thao tác nằm trên thanh nổi.
- Màu thanh cho biết đang xem gì: tím là đề xuất AI, xanh dương là bản nháp Journey, xanh lá là cấu hình đã phát hành và kỳ chạy.
- Campaign, Segment, lịch, múi giờ và số bước hiển thị bằng pill có icon ở trang đề xuất và trang Journey.
- Ưu tiên icon Lucide cho thao tác phụ, kèm nhãn khi rê chuột và tên truy cập. Thao tác chính như Phát hành, Áp dụng giữ chữ.
- Chi tiết kỳ chạy giữ dạng cuộn với số liệu, sơ đồ và bảng khách.
- Không thay đổi schema database.

## Các bước

| Bước | Nội dung | Trạng thái |
| --- | --- | --- |
| 1 | Khung chung, trang bản nháp Journey, pill ở trang đề xuất | Hoàn thành |
| 2 | Trang đã phát hành, chi tiết và lịch sử kỳ chạy | Chưa làm |
| 3 | Danh sách và quản lý đề xuất AI, API danh sách và từ chối | Chưa làm |
| 4 | Danh sách và chi tiết Campaign, bổ sung số liệu Journey vào API danh sách | Chưa làm |
| 5 | Chỉnh nhẹ trang tạo Journey | Chưa làm |

Sau mỗi bước, kiểm tra trên trình duyệt và để người dùng xem trước khi làm tiếp.

## Thiết kế trang quản lý đề xuất

Route `/agent/proposals`, mục **Đề xuất AI** trong nhóm Chiến dịch. Có tab Chờ áp dụng (mặc định), Đã áp dụng, Đã từ chối và Tất cả, ô tìm tên Journey, bộ lọc Campaign và loại. Nhãn **Đã cũ** cho đề xuất sửa có revision khác bản nháp hiện tại. Bấm dòng để mở trang so sánh với đề xuất sửa hoặc trang xem với đề xuất tạo mới. Từ chối có xác nhận. Áp dụng thực hiện ở trang chi tiết. Không có thao tác xóa.

## Kết quả bước 1

- `JourneyWorkspace.tsx` chứa khung chung, dùng bởi `ProposalReview.tsx` và `JourneyDetail.tsx`. `JourneyCanvas` bỏ thanh công cụ và chân trang riêng, nhận `ref` để mở bảng thêm bước.
- Trang bản nháp có tên Journey, trạng thái chạy, pill thông tin và một nút lưu. Nút Phát hành ghi rõ lý do bị khóa, gồm trường hợp Journey đang chạy. Lỗi kiểm tra và lỗi phát hành nằm ở bảng bên phải. Kết quả kiểm tra hết hiệu lực khi sơ đồ đổi.
- Sơ đồ tự canh vừa khi mở và giữ góc nhìn sau khi người dùng tự di chuyển. Drawer chi tiết bước có nút Chỉnh sửa và Xóa.
- Thông báo toast chuyển xuống góc phải dưới trên toàn ứng dụng.
