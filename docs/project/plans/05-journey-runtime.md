# 05. Bộ thực thi và theo dõi

**Trạng thái: Đề xuất.** Phụ thuộc dữ liệu, graph và phiên bản từ phase 03–04. Dùng adapter gửi giả để kiểm tra engine. Áp dụng cửa sổ chạy bù mặc định 3 giờ theo [phạm vi](../scope.md). Chốt múi giờ lập lịch, giới hạn gửi và khoảng retry trước khi khóa hợp đồng.

1. Xây scheduler cho `SCHEDULED` và `RECURRING`. Redis khóa lượt quét, MySQL bảo vệ duy nhất theo hành trình và mốc lịch. Chờ ES đạt mốc đồng bộ rồi chụp danh sách segment. Ghi khách bị bỏ qua do còn lượt hoạt động. Khi có kỳ bị lỡ hoặc chờ ES, chỉ chạy bù kỳ gần nhất còn trong cửa sổ tính từ giờ dự kiến.
2. Xây worker nhận tác vụ đến hạn trong transaction ngắn, lưu quyền nhận có thời hạn và kiểm tra mã nhận việc khi cập nhật. Rà soát các điểm tiến độ và thanh ghi gửi phải được ghi nhất quán. Giao tiếp provider ngoài transaction. Công việc còn dang dở có thể tiếp quản sau restart hoặc mất worker.
3. Thực thi đủ tám node. Node chờ lưu hạn. Node kiểm tra đọc ngay khi đến lượt, dùng đúng quy tắc đọc thuộc tính đã chọn, tín hiệu đúng khách/lượt/lần gửi và lưu lý do đi nhánh. Node gửi gọi adapter, ghi attempt, retry lỗi tạm thời có giới hạn và biểu diễn trạng thái chưa xác định để đối soát.
4. Thực hiện phát hành phiên bản mới, pause/resume/stop và nút **Bỏ qua thời gian chờ** theo [scope](../scope.md). Phân biệt khách chưa bắt đầu, đang chờ, đang gửi và đã kết thúc. Callback gửi đã chuyển ra ngoài vẫn có thể cập nhật nhật ký sau khi dừng.
5. Hoàn thiện UI theo lượt, node, khách với số lượng, lịch sử, thời điểm, sự kiện, lý do rẽ nhánh và lỗi. Thêm health/metrics cho queue, tác vụ quá hạn và lỗi. Cung cấp dữ liệu sự kiện thử để kiểm tra hai nhánh trước khi có webhook thật.

**Điều kiện qua phase:** có kịch bản trọn luồng với adapter giả và bằng chứng riêng đủ tám node. Kiểm tra V1/V2 đồng thời, khách đang chạy bị bỏ qua ở kỳ mới, chạy bù, pause/resume/stop và bỏ qua từng kiểu chờ. Chạy hai instance thật trên Redis/MySQL dùng chung, chứng minh một kỳ tạo một lượt và quyền nhận được thu hồi khi worker chết. Kiểm tra lỗi tạm thời, lỗi vĩnh viễn, không chặn khách khác và sự kiện lặp không làm node chạy lại.
