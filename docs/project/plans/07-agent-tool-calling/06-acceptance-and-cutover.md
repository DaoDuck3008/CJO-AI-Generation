# Phase 07 · Bước 6 — Nghiệm thu và hoàn tất chuyển đổi

**Trạng thái — Đề xuất.** [Tổng quan](../07-agent-tool-calling.md)

## Nghiệm thu đầu cuối

1. Từ trang bất kỳ mở trợ lý, yêu cầu Journey Email cho khách bảo dưỡng mà thiếu lịch. Agent tra Segment/template/kết nối, hỏi thời gian; trả lời ở lượt sau và kiểm tra history được tiếp tục.
2. Đề xuất graph STARTER → EMAIL → WAIT → CHECK_INTERACTION với hai nhánh; xem contract được gọi, validation, diff và áp dụng bản nháp. Chỉnh tay và phát hành riêng khi điều kiện phát hành đủ.
3. Yêu cầu CHECK_CONDITION nhiều nhánh, nhánh mặc định và kiểm tra giới hạn. Đối chiếu node/cạnh với editor và validator; thử hợp đồng cũ, dữ liệu thiếu và tool trả lỗi.
4. Hỏi tiến độ Journey khác trong cùng conversation; xác nhận đúng Journey/kỳ và số liệu. Refresh và điều hướng, mở lại phiên và trạng thái đang xử lý.
5. Sửa bản nháp sau khi AI tạo đề xuất, kiểm tra 409. Thử áp dụng đồng thời, retry request, restart giữa lượt, model timeout, tool lặp và JSON sai. Xác nhận không tạo graph hoặc proposal trùng.

## Hồi quy nâng cấp

Dọn PoC đã chuyển về Bước 01. Khi nghiệm thu, kiểm tra cả database mới và database nâng cấp có Campaign, Journey và dữ liệu runtime từ trước V16.

## Kiểm tra và bàn giao

Chạy `mvn verify` JDK 21, frontend format/typecheck/build, kiểm tra API và browser theo bước trước. Dùng adapter model giả lập cho tình huống lỗi xác định; nếu có cấu hình DeepSeek thì chạy smoke thật, ghi model và kết quả không ghi khóa. Phase 06 mới có Email; không gửi thật trong test thường, không lấy việc ZNS thật làm điều kiện hoàn tất trợ lý. Ghi số ca chạy thực tế, bằng chứng migration, điểm chưa nghiệm thu và cập nhật trạng thái từng plan.
