# Cải thiện các màn quản trị ngoài Campaign, Journey và đề xuất AI

**Trạng thái: Đang thực hiện.**

## Mục tiêu và phạm vi

Bổ sung thao tác quản lý và thông tin còn thiếu ở Hồ sơ, Thuộc tính, Nhập CSV, Segment và Tài nguyên gửi.

## Quyết định đang áp dụng

- Chỉ xóa Segment, mẫu gửi, kết nối và thuộc tính khi không còn Journey (bản nháp, bản phát hành, ảnh chụp kỳ chạy), tài nguyên khác hoặc lịch sử gửi tham chiếu. API trả 409 kèm nơi đang dùng.
- Xóa thuộc tính là ngừng dùng (`active = FALSE`) để giữ mapping Elasticsearch. Mã và kiểu không sửa được. `full_name`, `email`, `phone` không xóa được.
- Gửi thử qua kết nối thật chỉ tới địa chỉ có trong `resend.allowed_recipients`. Kết nối giả lập không gửi ra ngoài.
- Kiểm tra cấu hình kết nối không gọi nhà cung cấp.

## Đã triển khai

- API: `DELETE` Segment, mẫu, kết nối, thuộc tính. `PUT /profiles/fields/{id}`. `POST /segments/preview/count`. `POST /channel-connectors/{id}/check`. `POST /message-templates/test-send`. `GET /profiles/imports/{id}/errors.csv`, lọc dòng theo `status`. Đợt nhập trả thời gian, tên tệp và số đếm.
- Migration `V24__resource_management.sql`: `segments.updated_at`, `profile_imports.file_name`.
- Giao diện: số khách khớp, nhân bản, xóa, gửi thử, kiểm tra cấu hình, khai báo biến còn thiếu, nút Hủy và cảnh báo đóng tab, khung chờ, tiêu đề tab.
- Hồ sơ xem trước mẫu chọn từ kho thật.

## Kiểm chứng

Chạy trên MySQL tạm, chỉ mục Elasticsearch tạm, tắt runtime và gửi thật: HTTP cho các API mới, thao tác trình duyệt cho các màn chính. `mvn clean verify` dùng JDK 21 (JDK 25 làm Lombok không chạy). `tsc --noEmit` đạt. Chưa gửi email thật, chưa thử ở bề rộng tablet và bằng bàn phím.

## Đợt hai

- Hồ sơ: lọc theo thuộc tính, tổng số, xóa nhiều, chọn cột, lịch sử hành trình (`POST /profiles/search`, `POST /profiles/delete`, `GET /profiles/{id}/journeys`).
- Trang xem Segment (`/segments/{id}`, sửa ở `/segments/{id}/edit`), phiên bản mẫu, phân trang lịch sử nhập, hỏi lại khi rời trang chưa lưu, trang Tổng quan (người dùng yêu cầu làm cùng các phần còn lại).
- Sửa lỗi không cuộn được bản xem trước email. Cập nhật hướng dẫn cho trợ lý.

Kiểm chứng đợt hai: `mvn clean verify`, `tsc --noEmit` và một lượt gọi API trên DB tạm đạt. Trình duyệt chỉ kiểm tra cuộn bản xem trước. Các màn mới còn lại chưa xem.

## Còn lại

- Nút Back của trình duyệt chưa hỏi lại khi còn thay đổi chưa lưu.
