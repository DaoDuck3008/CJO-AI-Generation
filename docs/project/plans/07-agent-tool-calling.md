# 07. Agent dùng công cụ

**Trạng thái: Đề xuất.** Có thể bắt đầu sau khi catalog, editor và validator ổn định ở phase 03–04. Công cụ đọc tiến độ phụ thuộc phase 05.

1. Định nghĩa công cụ tra segment, field, template, kiểm tra graph, preview và đọc tiến độ. Kết nối trực tiếp tới service nghiệp vụ. Trả tối thiểu metadata cần thiết, tránh gửi credential và dữ liệu liên hệ thô cho model.
2. Mở rộng adapter DeepSeek Chat Completions. Gửi tên/schema các công cụ được phép, nhận và kiểm tra `tool_calls`, chạy qua registry backend và nối từng kết quả với `tool_call_id`. Xử lý nhiều call một lượt, lỗi công cụ, timeout, số vòng tối đa và phản hồi cần hỏi thêm.
3. Lưu phiên chat và đề xuất theo bản nháp cùng revision. Hiện diff trên canvas khi agent tạo đề xuất. Người dùng bấm **Áp dụng** để ghi graph; kiểm tra lại revision và validator trong lúc áp dụng. Người dùng phát hành qua thao tác riêng trên UI. Khi thay cấu hình đang chạy, áp dụng điều kiện ngừng ghi danh và kết thúc các lượt cũ của Phase 04–05.
4. Ghi log công cụ, thời gian và kết quả ở mức đủ giải thích. Kiểm tra bằng DeepSeek giả lập xác định trước, sau đó smoke test bằng tài khoản DeepSeek được cấu hình. Dùng cùng UI và validator cho hành trình dựng tay và hành trình từ agent.

**Điều kiện qua phase:** agent tự tra danh mục, hỏi một dữ kiện còn thiếu, gọi validator và trả diff hợp lệ. Người dùng áp dụng, chỉnh tay được trên canvas và tự phát hành. Kiểm tra tên công cụ lạ, sai tham số, tool lỗi, vượt giới hạn và diff cũ. Người dùng hỏi tiến độ và agent trả lời từ dữ liệu đã ghi nhận, có thể đối chiếu lại trên UI.
