# Phase 07 · Bước 4 — Đề xuất và áp dụng Journey

**Trạng thái — Đề xuất.** [Tổng quan](../07-agent-tool-calling.md)

## Mục tiêu

Lưu một graph AI đề xuất, cho người dùng xem ảnh hưởng, sau đó áp dụng thông qua cùng nghiệp vụ Journey editor. Graph đề xuất là dữ liệu JSON trong `agent_proposals`, không phải cấu hình đang chạy.

## Hai trường hợp

| Trường hợp | Dữ liệu proposal | Khi áp dụng |
| --- | --- | --- |
| CREATE | `campaignId`, tên, metadata Journey, graph đầy đủ; `journeyId` và `baseRevision` rỗng | Kiểm tra Campaign và tài nguyên còn hợp lệ, tạo Journey bản nháp và graph trong transaction, gắn `appliedJourneyId`. |
| UPDATE | `journeyId`, `baseRevision`, snapshot graph đề xuất | Khóa Journey và proposal, so revision hiện tại với base, validate rồi thay graph bản nháp và tăng revision trong cùng transaction. |

Quy định cụ thể cách mở bản nháp cho Journey đã xuất bản nhưng chưa có draft theo service hiện tại; nếu hành động tạo draft làm thay đổi revision thì thực hiện trước khi chốt proposal, hoặc trả yêu cầu mở draft và tạo lại proposal. Không tự thay cấu hình đang phát hành.

Tool `propose_journey` nhận graph và tham chiếu, dùng cùng validator `DRAFT`, lưu proposal có issues và contract version. Đề xuất được đánh dấu sẵn sàng khi graph đáp ứng điều kiện đã chọn; UI hiển thị cảnh báo chưa hoàn chỉnh. Tại áp dụng, kiểm tra lại tài nguyên, validate theo quy tắc lưu draft, revision và trạng thái Journey. Phát hành sau đó vẫn chạy validator PUBLISH và các ràng buộc runtime.

## API và transaction

- `GET /api/v1/agent/proposals/{id}` trả metadata, graph và issues; `GET /api/v1/agent/proposals/{id}/diff` trả trước/sau, nodes/edges thêm, sửa, xóa và metadata thay đổi. Với CREATE hiển thị toàn bộ graph đề xuất. Nếu revision hiện tại đã đổi, đánh dấu đề xuất cũ, không tính diff như thể đang dựa trên graph mới.
- `POST /api/v1/agent/proposals/{id}/apply` nhận request ID, trả Journey ID và revision. Khóa proposal, kiểm tra APPLIED để trả kết quả cũ cho retry; khóa Journey với UPDATE, kiểm tra revision, ghi graph, audit và APPLIED trong một transaction. Xung đột 409 trả revision hiện tại và hướng tạo lại đề xuất, giữ nguyên dữ liệu.
- Dự kiến `AgentProposalService`, `AgentProposalController`, `AgentProposalRepositoryPort`, adapter MySQL; tái sử dụng `JourneyDraftService`, validator và repository graph. Refactor service để dùng lại transaction nghiệp vụ, tránh gọi HTTP nội bộ hoặc sao chép SQL ghi graph.

## Kiểm chứng

Tạo mới và sửa graph có nhiều nhánh; xem diff, áp dụng hai lần cùng request và hai request đồng thời; sửa tay trước khi áp dụng nhận 409; lỗi validator và lỗi giữa transaction không ghi dở; template bị thay/xóa, campaign mất, draft chưa tồn tại, proposal đã áp dụng; xác minh published graph và runtime giữ trạng thái cho tới thao tác phát hành riêng. Kiểm tra trên MySQL thử riêng và ghi kết quả.
