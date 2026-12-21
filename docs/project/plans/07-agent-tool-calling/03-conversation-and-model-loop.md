# Phase 07 · Bước 3 — Hội thoại và vòng gọi model

**Trạng thái — Đề xuất.** [Tổng quan](../07-agent-tool-calling.md)

## Mục tiêu và API

Trợ lý trao đổi nhiều lượt và có thể gọi nhiều tool, kể cả sau khi người dùng mở lại trang. API dự kiến cùng `/api/v1` và dùng `ProblemDetail` hiện có.

| API | Request và response |
| --- | --- |
| `POST /agent/conversations` | Tạo phiên mới, trả ID và thời gian. |
| `GET /agent/conversations` | Phân trang theo cập nhật mới nhất, trả ID, tiêu đề và thời gian. |
| `GET /agent/conversations/{id}/messages` | Phân trang message theo sequence, trả nội dung và tham chiếu proposal có thể hiển thị. |
| `POST /agent/conversations/{id}/messages` | Nhận `content`, `requestId`, optional `pageContext` với Journey đang mở; trả trạng thái lượt và ID để theo dõi. |
| `GET /agent/conversations/{id}/turns/{requestId}` | Trả trạng thái PROCESSING/COMPLETED/FAILED và message cuối hoặc lỗi có thể thử lại. |

Polling cho lượt đang chạy là lựa chọn triển khai ban đầu. Trạng thái được lưu bền, frontend đọc lại sau reload. `pageContext` là gợi ý; agent xác minh đối tượng bằng tool và hỏi lại khi tên hoặc ngữ cảnh mơ hồ. Không tự thay Journey đích vì người dùng điều hướng trang trong lúc lượt đang xử lý.

## Luồng chi tiết

1. Backend kiểm tra độ dài và phiên, ghi message USER cùng `requestId` duy nhất trong transaction ngắn. Hai request cùng ID trả cùng lượt; một phiên đang xử lý trả trạng thái rõ ràng cho lượt mới.
2. Lấy system prompt từ source, tool schema và context. Đưa lịch sử user/assistant/tool theo thứ tự; giữ đủ assistant tool_calls cùng kết quả tương ứng. Không đưa khóa hoặc hồ sơ thô vào model.
3. Gọi DeepSeek ngoài transaction, cấu hình timeout và giới hạn tổng lượt model, số tool, kích thước input/output. Lưu assistant message kể cả khi chứa nhiều `tool_calls`.
4. Xác minh tên, arguments, schema và policy từng call. Chạy tool qua registry, lưu chính xác một kết quả cho mỗi `tool_call_id`, kể cả lỗi có cấu trúc; sau đó gọi model với lịch sử mới. Giới hạn lỗi sửa lặp, trả lỗi rõ ràng khi hết số vòng.
5. Khi model trả text cuối, lưu message và trạng thái COMPLETED. Nếu model hỏi giờ bắt đầu, lưu câu hỏi như assistant message và hoàn tất lượt; lượt người dùng kế tiếp nối vào cùng conversation.
6. Trạng thái PROCESSING có lease/token để xử lý restart và nhiều instance. Không gọi lại tool ghi proposal mù khi kết quả chưa rõ; định danh proposal theo request/tool call và dùng unique constraint. Lượt lỗi bảo toàn lịch sử hợp lệ và cho retry tường minh, tránh nhân đôi message.

## Context dài và lỗi

Không cắt giữa một assistant `tool_calls` và các kết quả. Nếu vượt ngân sách, giữ chỉ dẫn, trao đổi gần nhất và tóm tắt có nguồn đã lưu; lấy lại contract khi cần và dữ liệu thực tế qua tool. Làm rõ dữ kiện đã cũ khi tiếp tục thay graph. Ghi log request/conversation, tên tool, thời gian, trạng thái và token usage nếu có; không log secret, nội dung nhạy cảm hay dữ liệu liên hệ.

## Tệp và kiểm chứng

Dự kiến `AgentConversationController`, `AgentConversationService`, `AgentTurnService`, `AgentModelPort`, `DeepSeekAgentAdapter`, DTO và cấu hình giới hạn; tái sử dụng RestClient/config hiện có sau khi tách khỏi PoC. Adapter giả lập trả tool call xác định. Kiểm tra hai call trong một message, tham số sai, tool lỗi, hỏi rồi trả lời, timeout, restart, cùng request hai lần, hai lượt đồng thời, context dài và model trả JSON sai. Chạy `mvn verify`; ghi rõ smoke DeepSeek thật nếu có.
