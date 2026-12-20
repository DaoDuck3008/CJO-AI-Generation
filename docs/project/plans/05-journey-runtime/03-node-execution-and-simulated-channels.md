# Phase 05 · Bước 3 — Node, gửi giả lập và sự kiện

`JourneyNodeExecutionService` xử lý STARTER một lần hoặc định kỳ, hai node WAIT, CHECK_CONDITION, CHECK_INTERACTION, Email và ZNS. Chờ dùng `due_at`, điều kiện đọc hồ sơ hiện hành và chọn nhánh khớp đầu tiên. CHECK_INTERACTION đọc sự kiện thuộc operation của node nguồn trong cùng lượt hồ sơ.

`send_operations` giữ `task_id` trỏ tới bước, connector, mẫu và phiên bản, người nhận, payload, khóa gửi ổn định, trạng thái, giờ chuẩn bị và `attempts` JSON. Mỗi phần tử giữ ID, số lần gọi, giờ bắt đầu/kết thúc, trạng thái và mã kết quả. Worker ghi bắt đầu trong MySQL trước I/O. Khi mất kết quả, đưa vào UNKNOWN cho đến khi có đối soát. Retry dùng đúng bản đã chuẩn bị. Adapter Phase 05 mô phỏng kết quả; limiter theo connector đã bỏ.

`journey_events` giữ ID, mã nhóm lượt, operation, loại, nguồn và hai thời điểm. Unique theo nguồn và mã sự kiện. API thử ghi click, xác nhận, giao tin và kết quả đối soát giả lập. Chưa thêm tín hiệu mở Email.

**Nghiệm thu.** Kiểm tra nhánh khi khách xác nhận, retry giữ payload, trùng mã sự kiện và không gửi lại mù cho operation UNKNOWN.
