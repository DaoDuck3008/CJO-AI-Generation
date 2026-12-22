# 07. Trợ lý chung và tool calling

**Trạng thái — Đang thực hiện.** Trợ lý chung hỗ trợ tra cứu, đề xuất Journey và theo dõi vận hành. Phase 06 tiếp tục với Email đã tích hợp. Gửi ZNS thật chờ ý kiến quản lý.

## Quyết định đã thống nhất

- Trợ lý chung có thể được mở trên các trang quản trị và trao đổi về nhiều Journey, Segment và tài nguyên trong cùng hội thoại.
- Agent tra dữ liệu qua tool, hỏi khi thiếu thông tin, tạo đề xuất và dùng validator hiện có. Người dùng xem thay đổi và bấm **Áp dụng** vào bản nháp; phát hành là thao tác riêng.
- Graph do AI đề xuất lưu trong JSON của `agent_proposals`; không tạo bảng node AI riêng. System prompt lưu trong source; backend cung cấp hợp đồng Journey qua tool khi cần.
- Dọn API, code và ba bảng sinh PoC bằng migration V16 ở Bước 01. Campaign và dữ liệu Journey nghiệp vụ tiếp tục dùng các bảng hiện hành.
- Đề xuất sửa có `journey_id` và revision bản nháp làm căn cứ kiểm tra. Đề xuất tạo mới phải xác định Campaign và các thông tin bắt buộc trước khi áp dụng.

## Các bước triển khai

| Bước | Mục tiêu và bàn giao |
| --- | --- |
| [01. Chuyển PoC và schema agent](07-agent-tool-calling/01-poc-and-agent-storage.md) | Chuẩn bị ba bảng agent và dọn phần sinh PoC. |
| [02. Hợp đồng Journey, tool và prompt](07-agent-tool-calling/02-contract-tools-and-prompt.md) | Đặc tả graph đủ chi tiết, xây registry và tool đọc dữ liệu, kiểm tra và preview. |
| [03. Hội thoại và giao tiếp DeepSeek](07-agent-tool-calling/03-conversation-and-model-loop.md) | API hội thoại, lưu lịch sử và điều phối nhiều vòng model/tool, tiếp tục sau khi người dùng trả lời. |
| [04. Đề xuất và áp dụng Journey](07-agent-tool-calling/04-proposals-and-apply.md) | Lưu graph, xem diff, kiểm tra revision và áp dụng giao dịch nhất quán. |
| [05. Giao diện trợ lý chung](07-agent-tool-calling/05-assistant-ui.md) | Hộp chat toàn hệ thống, chọn hội thoại, hiển thị đề xuất và kết nối canvas. |
| [06. Nghiệm thu và hoàn tất chuyển đổi](07-agent-tool-calling/06-acceptance-and-cutover.md) | Chạy ca đầu cuối, hồi quy và kiểm tra nâng cấp. |

Các bước triển khai theo thứ tự trong bảng.

Bổ sung đang đề xuất: [07. Chỉnh sửa đề xuất và hỗ trợ người dùng](07-agent-tool-calling/07-proposal-editing.md).

## Nghiệm thu

Agent tự tra Segment và mẫu Email, hỏi giờ còn thiếu, tiếp tục sau khi người dùng trả lời, tạo graph, kiểm tra và trình bày diff. Người dùng áp dụng vào bản nháp rồi phát hành riêng. Trợ lý đọc tiến độ Journey khác trong cùng hội thoại. Kiểm tra graph sai, revision cũ, yêu cầu lặp, model/tool lỗi, restart và hai lượt đồng thời. Kiểm thử provider giả trước; chỉ smoke DeepSeek thật khi được cấu hình. Mỗi bước ghi tệp thực tế, API, kết quả kiểm thử và phần còn thiếu vào plan bước đó.
