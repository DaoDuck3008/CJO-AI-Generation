# Phase 07 · Bước 2 — Hợp đồng Journey, tool và prompt

**Trạng thái — Đề xuất.** [Tổng quan](../07-agent-tool-calling.md) · [Hợp đồng editor](../04-journey-editor-and-publishing/01-graph-contract-and-storage.md)

## Mục tiêu

Agent có thông tin đủ chính xác để tạo graph, tìm tài nguyên và kiểm tra qua cùng business service của UI. Định nghĩa tên, JSON schema tham số, kết quả, lỗi và giới hạn cho từng tool.

## Hợp đồng Journey

`get_journey_contract` trả `contractVersion`, cấu trúc graph `timeZone`, `segmentIds`, `nodes`, `edges`, kiểu ID, cấu hình node, cổng và ví dụ JSON đầy đủ. Node thường có `NEXT`, `CHECK_INTERACTION` có `TRUE`/`FALSE`, `CHECK_CONDITION` có cổng theo ID `paths[]` và `NOT_MATCHING`; cạnh kết thúc tường minh và cổng chưa nối khác nhau. Nêu DRAFT/PUBLISH, mã lỗi, vị trí issue, các phụ thuộc và cách xử lý thông tin chưa có.

Đối chiếu **source hiện tại** của `JourneyGraph`, `JourneyNodeConfig`, `JourneyGraphValidator`, `ProfileConditionValidator` và frontend trước khi xuất contract. Mô tả đầy đủ SCHEDULED/RECURRING, WAIT_DURATION/WAIT_UNTIL_TIME, CHECK_CONDITION tối đa 10 nhánh theo thứ tự, CHECK_INTERACTION và nguồn gửi do backend suy ra, EMAIL/ZNS với ID kết nối, template và phiên bản. Bao gồm ISO time, múi giờ IANA, giá trị enum, toán tử theo kiểu field, trường bắt buộc/tùy chọn và quy tắc thiếu dữ liệu. Không tự đặt tên enum mới chỉ dựa trên ví dụ trong plan.

Thiết kế metadata contract dùng chung với validator ở mức có thể; chỗ còn mô tả thủ công phải có ca đối chiếu contract với validator. Contract có version thay khi quy tắc đổi. System prompt yêu cầu gọi lại khi tạo/sửa graph hoặc khi version trong context không còn hiện hành. Mỗi lượt model có thể tái sử dụng kết quả contract đã gửi trong lịch sử phù hợp, không gửi lại toàn bộ cho câu hỏi tiến độ.

## Các tool dự kiến

| Tool | Input và kết quả | Service hiện có hoặc hành vi |
| --- | --- | --- |
| `get_journey_contract` | version tùy chọn → contract hiện hành | Metadata và validator graph. |
| `search_segments`, `get_segment` | query/page hoặc ID → ID, tên, điều kiện | `SegmentService`; lọc trước phân trang. |
| `list_profile_fields` | query/page → ID, tên, kiểu, ràng buộc | Catalog CDPField; không trả hồ sơ khách. |
| `search_email_templates`, `get_email_template` | query hoặc ID/version → trạng thái, biến và mapping cần thiết | Service tài nguyên hiện có. |
| `list_email_connections` | query/page → ID, tên, provider, trạng thái cấu hình | Không trả secret hoặc giá trị credential. |
| `search_journeys`, `get_journey` | query hoặc ID/kind → metadata, revision, graph | Journey draft/read services; phân biệt draft và published. |
| `validate_journey` | graph + mode → valid, issues, interactionSources | `JourneyGraphValidator`; không ghi graph. |
| `preview_journey` | graph và phạm vi preview → kết quả giới hạn | Tái sử dụng preview; mặc định trả số lượng/tổng hợp, không gửi liên hệ thô. |
| `get_journey_runs`, `get_journey_run_detail` | journey ID, run ID, page → trạng thái/tổng số/lỗi tổng hợp | `JourneyRunQueryService`; kiểm tra run thuộc Journey. |
| `propose_journey` | kind, graph, campaign hoặc journey/revision → proposal ID và issues | Gọi nghiệp vụ Bước 04; chỉ tạo đề xuất, không áp dụng. |

Nếu yêu cầu cần ZNS, cung cấp tra template/kết nối ZNS tương ứng với catalog giả lập hiện có và thể hiện trạng thái thật. Chỉ công bố tool có implementation. Chốt tên và DTO sau khi đối chiếu các service, giữ danh mục backend và API tool đồng bộ.

## System prompt và registry

Thêm `src/main/resources/agent/system-prompt.txt` hướng dẫn vai trò, gọi contract trước khi tạo/sửa, tra dữ liệu, hỏi khi mơ hồ, dùng validator, trả tiếng Việt và yêu cầu người dùng áp dụng/phát hành riêng. Truyền prompt và schema tool ở mỗi request model; nội dung catalog và user là dữ liệu. Không đặt bí mật trong prompt.

Dự kiến `AgentToolRegistry`, `AgentToolExecutor`, `JourneyContractService` trong application; `AgentToolDefinition` trong domain; adapter cho từng nhóm tool khi thực sự cần. Registry allowlist, kiểm tra JSON schema và giới hạn kích thước/trang, bắt lỗi có cấu trúc, gắn request ID. Tool đọc không có side effect; tool proposal chỉ ghi proposal. AI không trực tiếp gọi SQL, phát hành hay gửi tin.

## Kiểm chứng

Chạy contract fixture từng node và graph hợp lệ/sai qua validator DRAFT/PUBLISH, gồm 11 nhánh, thiếu nhánh, nguồn tương tác mơ hồ, timezone, sai template/kết nối. Kiểm tra tool tên lạ, tham số sai, pagination, tài nguyên thiếu, không lộ secret/PII và kết quả đúng service. Ghi bằng chứng và các quy tắc chưa được validator hỗ trợ.
