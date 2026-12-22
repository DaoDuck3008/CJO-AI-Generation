# Phase 07 · Bước 4 — Đề xuất và áp dụng Journey

**Trạng thái — Đang thực hiện.** Backend tạo, so sánh và áp dụng proposal đã có. Nghiệm thu mở rộng và giao diện thuộc các bước sau. [Tổng quan](../07-agent-tool-calling.md)
Từ 22/12/2026 đề xuất sửa được bằng tay và bằng trợ lý, `apply` phải gửi `{revision}`. Xem [bước 7](07-proposal-editing.md).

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

- `GET /api/v1/agent/proposals` liệt kê đề xuất của mọi hội thoại, `POST /api/v1/agent/proposals/{id}/reject` từ chối đề xuất đang chờ. Hợp đồng ghi ở [plan giao diện](../frontend-journey-workspace.md#kết-quả-bước-3).

## Kiểm chứng

Tạo mới và sửa graph có nhiều nhánh; xem diff, áp dụng hai lần cùng request và hai request đồng thời; sửa tay trước khi áp dụng nhận 409; lỗi validator và lỗi giữa transaction không ghi dở; template bị thay/xóa, campaign mất, draft chưa tồn tại, proposal đã áp dụng; xác minh published graph và runtime giữ trạng thái cho tới thao tác phát hành riêng. Kiểm tra trên MySQL thử riêng và ghi kết quả.

## Kết quả triển khai

- `AgentProposalRepositoryPort` và `MySqlAgentProposalRepository` phụ trách truy vấn và lưu proposal. Adapter ghi nguồn lượt/tool ngay khi tạo và lưu revision cùng thao tác đánh dấu APPLIED. `AgentProposalService` giữ giao dịch nghiệp vụ và gọi các repository qua port.

- Tool `propose_journey` nhận CREATE với Campaign và tên, hoặc UPDATE với Journey và revision bản nháp. Service kiểm tra graph DRAFT, lưu JSON graph, issues, contract version và snapshot graph gốc cho UPDATE. Lỗi validator trả chi tiết issues cho model. UPDATE với Journey chưa có bản nháp trả lỗi để người vận hành mở draft trước.
- V18 thêm nguồn request/tool call và revision đã áp dụng. Tạo proposal dùng token của lượt và unique theo conversation, request, tool call để lượt thử lại nhận cùng proposal. GET proposal kiểm tra graph theo tài nguyên hiện hành. GET diff so sánh snapshot gốc và đề xuất, báo revision cũ. POST apply khóa proposal và dùng `JourneyDraftService` để kiểm tra, ghi graph, audit và kết quả cùng transaction. Lần apply lặp trả ID và revision đã ghi.
- Một ca tích hợp tạm trên MySQL 8.4.13 chạy Flyway tới V18 và kiểm tra tạo proposal, lặp tool call, áp dụng hai lần, tạo UPDATE, đổi revision trước apply và giữ trạng thái PENDING khi xung đột. Graph trong ca này là draft rỗng. Chưa kiểm tra đồng thời hai instance, rollback do lỗi audit, graph nhiều nhánh hoặc thao tác giao diện.
- `AgentProposalService.diff` chuẩn hóa snapshot gốc và graph AI qua `JourneyGraphJsonReader` trước khi so sánh. Ca kiểm tra hồi quy bao gồm tọa độ `128` và `128.0` tương đương, metadata mặc định được bỏ trống, thay đổi thật trên node và revision gốc khớp.
