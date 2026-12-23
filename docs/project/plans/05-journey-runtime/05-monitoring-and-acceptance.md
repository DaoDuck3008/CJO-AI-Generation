# Phase 05 · Bước 5 — Theo dõi và nghiệm thu

Màn published giữ điều khiển Journey và đường vào lịch sử. Lịch sử có số khớp, ghi danh, bỏ qua, đang chạy và kết thúc. Chi tiết kỳ đọc canvas từ snapshot của kỳ. Drawer khách đọc các dòng bước, nhánh và lý do từ `journey_node_profile_status`, rồi đọc operation, lần thử JSON và sự kiện. Các API `/runs`, `/runs/{runId}/graph` và `/enrollments` giữ đường dẫn hiện có.

Danh sách khách và drawer hiện họ tên, email đọc từ hồ sơ hiện tại trong ES. Khi ES lỗi, tiến độ vẫn xem được và thiếu hai trường này. Drawer gộp bước, lần gửi và sự kiện vào một dòng thời gian, kèm địa chỉ đã gửi và chi tiết lỗi.

Log viết bằng tiếng Anh, ghi ra console và `_local/logs/cjo.log`. Mỗi lượt scheduler, worker và thao tác thủ công có mã riêng ở cột `requestId`, kèm số lượng và thời gian chạy.

Health và metrics đọc MySQL, Redis và ES. Số bước đến hạn dựa trên `NOT_SENT` và `due_at`. Có thể tạo sự kiện mô phỏng từ drawer. Worker xử lý quyết định ở lượt kế.

**Điều kiện nghiệm thu.** Kiểm migration từ V12 có dữ liệu, chạy kỳ với dữ liệu ES thử, chuyển WAIT qua lần quét sau, dừng/tiếp tục, phân nhánh và đọc timeline. Giữ bằng chứng kiểm thử và nêu các ca chưa đo.


**Bằng chứng V13.** Ca tích hợp JDK 21 với MySQL 8.4 thử tại 43306 đã dựng V12 chứa kỳ, tiến độ cũ và lịch sử gửi rồi áp dụng V13. Kỳ cũ giữ dòng SENT và JSON lần gửi. Các bảng runtime cũ đã được dọn sau chuyển dữ liệu. Ca mới dùng PIT ES thật và đồng hồ thử qua hai mốc cách nhau một giờ, kiểm tra WAIT giữ cùng kỳ, tạm dừng/tiếp tục, nhánh xác nhận, lịch sử lần gửi và lệnh dừng. Frontend typecheck đã qua.
