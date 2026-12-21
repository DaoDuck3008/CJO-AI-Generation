# Phase 07 · Bước 1 — PoC và dữ liệu trợ lý

**Trạng thái — Hoàn thành.** [Tổng quan](../07-agent-tool-calling.md)

## Mục tiêu

Chuẩn bị dữ liệu để một trợ lý chung có thể tiếp tục hội thoại và lưu đề xuất graph. Kiểm kê các phụ thuộc PoC trước khi thay đường chạy, giữ Journey đang vận hành và dữ liệu đã tạo.

## Dọn luồng PoC

V16 xóa `activation_nodes`, `activations` và `prompt_versions` theo thứ tự khóa ngoại. V1–V3 vẫn nằm trong lịch sử Flyway. [Truy vấn kiểm kê](poc-inventory.sql) dùng trên bản sao database trước V16 để xác định dữ liệu PoC cần lưu ngoài hệ thống. Theo phạm vi dọn đã chốt, dữ liệu PoC bị xóa khi chạy V16.

Gỡ ba endpoint PoC `/api/v1/cjo-drafts`, `/api/v1/prompt-versions` và `/api/v1/journey-catalog` cùng các lớp, cấu hình DeepSeek và prompt tương ứng. `CampaignRepositoryPort` và `MySqlCampaignRepository` dùng JDBC cho các thao tác Campaign. Journey editor dùng validator và API nghiệp vụ hiện hành.
## Schema đề xuất

Thêm Flyway mới tiếp sau version hiện có, giữ nguyên V1–V3. Kiểu UUID theo quy ước MySQL hiện tại, thời điểm tuyệt đối lưu UTC. Không lưu secret trong các bảng.

| Bảng | Mục đích và trường |
| --- | --- |
| `agent_conversations` | Phiên chat chung. `id` UUID PK, `title` VARCHAR nullable, `created_at`, `updated_at`. Index `(updated_at, id)` để hiển thị phiên gần đây. Một phiên có thể đề cập nhiều Journey. |
| `agent_messages` | Thứ tự và nội dung giao tiếp. `id` UUID PK, `conversation_id` FK, `sequence_no` BIGINT, `role` USER/ASSISTANT/TOOL, `content` TEXT nullable, `tool_calls` JSON nullable, `tool_call_id` VARCHAR nullable, `created_at`. Unique `(conversation_id, sequence_no)` và index `(conversation_id, sequence_no)`. Message assistant giữ đủ yêu cầu tool để phục dựng lịch sử; tool lưu ID tương ứng. |
| `agent_proposals` | Đề xuất graph. `id` UUID PK, `conversation_id` FK nullable, `journey_id` FK nullable khi tạo mới, `campaign_id` FK, `base_revision` BIGINT nullable, `kind` CREATE/UPDATE, `proposal_payload` JSON chứa metadata, nodes, edges, `status` PENDING/APPLIED/REJECTED, `created_at`, `applied_at` nullable, `applied_journey_id` FK nullable. Index theo conversation và Journey. Backend kiểm tra UPDATE có journey/revision và CREATE có campaign. |

Khóa hội thoại để cấp sequence và ngăn hai lượt ghi đè. Quy định xóa hội thoại không tự xóa Journey đã áp dụng; chi tiết xóa chat được chốt khi thiết kế giao diện. Một lượt đang xử lý cần mã yêu cầu duy nhất và trạng thái lưu bền để retry/restart không ghi lặp. Bổ sung `request_id`, `turn_status` và `lease_until` ở bảng hoặc cấu trúc phù hợp khi chốt bước 3, kèm unique constraint cho request.

## Backend và kiểm tra

- Dự kiến `domain/model/AgentConversation.java`, `AgentMessage.java`, `AgentProposal.java`; `application/port/outbound/AgentRepositoryPort.java`; `infrastructure/adapter/outbound/mysql/MySqlAgentRepository.java`. Chọn entity hoặc JDBC theo repo hiện hữu.
- Dựng repository lưu/đọc theo thứ tự, phân trang hội thoại, khóa và cập nhật proposal trong transaction. Chưa gọi model hoặc áp dụng graph ở bước này.
- Chạy migration trên DB trống và bản sao fixture PoC, xác minh FK, thứ tự, rollback, idempotency và campaign/Journey cũ. Chạy `mvn verify` với JDK 21, ghi số ca thực tế.

## Kết quả

- `V15__agent_storage.sql` tạo ba bảng. `AgentRepositoryPort` và `MySqlAgentRepository` cung cấp thao tác tạo, đọc và phân trang hội thoại, thêm tin nhắn theo thứ tự, lưu và khóa đề xuất. Thao tác đánh dấu đã áp dụng yêu cầu transaction của caller. Cơ chế lease và chống lặp cả lượt hội thoại thuộc Bước 03.
- `mvn verify` trên JDK 21 thành công, checkout hiện có 0 test tự động. Smoke SQL trên MySQL 8.4.13 riêng chạy V15 trên schema tối thiểu từ V1/V7, cả khi trống và có fixture PoC. Đã kiểm tra thứ tự tin, liên kết lượt gọi tool, đánh dấu đề xuất đã áp dụng, rollback, từ chối FK mồ côi và từ chối đề xuất sửa thiếu revision. Fixture PoC còn đọc được. Chưa chạy toàn chuỗi Flyway hoặc gọi repository Java trên MySQL thử.
- Kiểm chứng sau khi dọn PoC. `mvn clean verify` trên JDK 21 thành công. Toàn chuỗi Flyway chạy đến V16 và validate trên MySQL 8.4.13 thử riêng cho cả database trống và database ở V15 có fixture PoC, Campaign, Journey và hội thoại. Cả hai ca xác nhận ba bảng PoC đã biến mất. Ca nâng cấp giữ được Journey và hội thoại mẫu. Chưa chạy V16 trên database đang dùng.
