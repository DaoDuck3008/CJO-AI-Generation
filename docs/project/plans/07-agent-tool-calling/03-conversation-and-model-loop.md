# Phase 07 · Bước 3 — Hội thoại và vòng gọi model

**Trạng thái — Đang thực hiện.** [Tổng quan](../07-agent-tool-calling.md)

## Mục tiêu và API

Trợ lý trao đổi nhiều lượt và có thể gọi nhiều tool, kể cả sau khi người dùng mở lại trang. API dự kiến cùng `/api/v1` và dùng `ProblemDetail` hiện có.

| API | Request và response |
| --- | --- |
| `POST /agent/conversations` | Tạo phiên mới, trả ID và thời gian. |
| `GET /agent/conversations` | Phân trang theo cập nhật mới nhất, trả ID, tiêu đề và thời gian. |
| `GET /agent/conversations/{id}/messages` | Phân trang message theo sequence, trả nội dung và tham chiếu proposal có thể hiển thị. |
| `POST /agent/conversations/{id}/messages` | Nhận `content`, `requestId`, optional `pageContext` với Journey đang mở; trả trạng thái lượt và ID để theo dõi. |
| `GET /agent/conversations/{id}/turns/{requestId}` | Trả trạng thái PROCESSING/COMPLETED/FAILED và message cuối hoặc lỗi có thể thử lại. |
| `GET /agent/conversations/{id}/turns` | Trả lượt gần nhất để tiếp tục polling sau reload. Trả HTTP 204 nếu chưa có lượt. |
| `POST /agent/conversations/{id}/turns/{requestId}/retry` | Xếp lại lượt thất bại gần nhất với tin người dùng đã lưu. |

Polling cho lượt đang chạy là lựa chọn triển khai ban đầu. Trạng thái được lưu bền, frontend đọc lại sau reload. `pageContext` là gợi ý; agent xác minh đối tượng bằng tool và hỏi lại khi tên hoặc ngữ cảnh mơ hồ. Không tự thay Journey đích vì người dùng điều hướng trang trong lúc lượt đang xử lý.

## Luồng chi tiết

1. Backend kiểm tra độ dài và phiên, ghi message USER cùng `requestId` duy nhất trong transaction ngắn. Hai request cùng ID trả cùng lượt; một phiên đang xử lý trả trạng thái rõ ràng cho lượt mới.
2. Lấy system prompt từ source, tool schema và context. Đưa lịch sử user/assistant/tool theo thứ tự; giữ đủ assistant tool_calls cùng kết quả tương ứng. Không đưa khóa hoặc hồ sơ thô vào model.
3. Gọi DeepSeek ngoài transaction, cấu hình timeout và giới hạn tổng lượt model, số tool, kích thước input/output. Lưu assistant message kể cả khi chứa nhiều `tool_calls`.
4. Xác minh tên, arguments, schema và policy từng call. Chạy tool qua registry, lưu chính xác một kết quả cho mỗi `tool_call_id`, kể cả lỗi có cấu trúc; sau đó gọi model với lịch sử mới. Giới hạn lỗi sửa lặp, trả lỗi rõ ràng khi hết số vòng.
5. Khi model trả text cuối, lưu message và trạng thái COMPLETED. Nếu model hỏi giờ bắt đầu, lưu câu hỏi như assistant message và hoàn tất lượt; lượt người dùng kế tiếp nối vào cùng conversation.
6. Khi transaction commit, backend dispatch lượt vừa gửi bằng executor. Nếu backend dừng, lượt không tự tiếp tục. Frontend có timeout và hiển thị lỗi cùng nút thử lại. Retry tạo token xử lý mới trên cùng lượt. Worker cũ mất quyền ghi kết quả khi token đã đổi.

## Context dài và lỗi

Repo giữ lịch sử đầy đủ. Backend chọn các lượt gần nhất theo nhóm bắt đầu bằng tin USER và giữ nguyên mọi cặp assistant/tool trong nhóm. Phiên bản này giới hạn lịch sử theo số message và ký tự. Nếu riêng lượt hiện tại vượt giới hạn, trả mã `AGENT_CONTEXT_LIMIT`. Khi tiếp tục sửa graph, agent tra lại hợp đồng và tài nguyên cần thiết.

## Tệp và kiểm chứng

Dự kiến `AgentConversationController`, `AgentConversationService`, `AgentTurnService`, `AgentModelPort`, `DeepSeekAgentAdapter`, DTO và cấu hình giới hạn; tái sử dụng RestClient/config hiện có sau khi tách khỏi PoC. Adapter giả lập trả tool call xác định. Kiểm tra hai call trong một message, tham số sai, tool lỗi, hỏi rồi trả lời, timeout, restart, cùng request hai lần, hai lượt đồng thời, context dài và model trả JSON sai. Chạy `mvn verify`; ghi rõ smoke DeepSeek thật nếu có.

## Triển khai

- V17 tạo `agent_turns`. Khóa `(conversation_id, request_id)` chống trùng khi gửi lại. Khóa duy nhất của cột sinh theo trạng thái PROCESSING giới hạn một lượt đang hoạt động mỗi hội thoại. Cùng request ID khác nội dung/ngữ cảnh hoặc gửi lượt mới khi phiên đang bận trả HTTP 409.
- `AgentTurnDispatcher` nhận sự kiện sau commit và chạy đúng lượt bằng executor bất đồng bộ. Worker giữ token và lease để ngăn worker cũ ghi sau khi người dùng thử lại. Cuộc gọi model và tool chạy ngoài giao dịch. Backend ghi assistant cùng toàn bộ kết quả tool trong một giao dịch.
- Mỗi lần nhận việc có tối đa 8 vòng model và chạy 4 tool call đầu trên một phản hồi. Các call còn lại nhận `TOO_MANY_CALLS` để model gọi lại. Kết quả mỗi tool tối đa 24.000 ký tự, lịch sử đưa vào adapter tối đa 120.000 ký tự và xét tối đa 150 message gần nhất. Tin nhắn gửi từ API giới hạn 8.000 ký tự.
- Client lấy đường dẫn từ header `Location` khi nhận HTTP 202 và polling cho tới COMPLETED hoặc FAILED. Khi vượt timeout frontend hiển thị lỗi và nút thử lại, gọi endpoint retry trên cùng request ID. Giá trị timeout và giao diện thuộc Bước 05. Danh sách hiển thị tin USER và câu trả lời ASSISTANT cuối. `pageContext.journeyId` là gợi ý về Journey đang mở.
- Hai ca tích hợp tạm trên MySQL 8.4.13 và DeepSeek giả lập đã đạt. Flyway chạy tới V17 trên DB thử trống. Kiểm chứng qua MockMvc gồm gửi trùng, gửi lượt mới khi phiên bận, hai kết quả tool trong cùng lượt, tool lỗi tham số, hỏi rồi trả lời ở lượt sau, mô phỏng lease hết hạn và thử lại lượt lỗi. Một worker cũ với token hết hạn không gia hạn được lượt. Chưa gọi DeepSeek thật hoặc chạy migration trên database đang sử dụng.
- Lỗi gọi model mang mã riêng cho cấu hình, xác thực, số dư, giới hạn lượt gọi, từ chối, quá hạn và mất kết nối. HTTP 429, 5xx và mất kết nối được thử lại sau 2 và 5 giây. Lỗi quá hạn đọc 150 giây kết thúc lượt. Log ghi mã và trạng thái HTTP. Giới hạn đầu ra mặc định là 8.000 token.
- Kiểm chứng bằng ca tạm trên JDK 21, MySQL 8.4.13 riêng và DeepSeek giả lập. Đã qua luồng tìm Campaign trống, tạo đề xuất CREATE, hai lệnh áp dụng đồng thời chỉ tạo một Journey, phân loại HTTP 400, 401, 402, 429, 503, quá hạn đọc và phản hồi có 6 tool call. Chưa gọi DeepSeek thật.
- V21 ghi token và lỗi của từng lần gọi model vào `agent_model_calls`, thêm `attempt_count` và `error_detail` cho lượt. Lỗi khi ghi nhận chỉ vào log, câu trả lời vẫn được lưu. Xem [schema](../../mysql-schema.md#phase-07--dữ-liệu-trợ-lý).
- V19 và V20 sửa lệch giờ giữa MySQL UTC và ứng dụng. Đã chạy nâng cấp trên bản sao database local ở V18: các mốc do MySQL ghi tăng 7 giờ, mốc kỳ chạy và số dòng giữ nguyên. Ca tạm xác nhận Journey vừa phát hành không chạy bù kỳ trước lúc phát hành.
