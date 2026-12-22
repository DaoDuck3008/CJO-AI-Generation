# Phase 07 · Bước 2 — Hợp đồng Journey, tool và prompt

**Trạng thái — Đang thực hiện.** [Tổng quan](../07-agent-tool-calling.md) · [Hợp đồng editor](../04-journey-editor-and-publishing/01-graph-contract-and-storage.md)

## Mục tiêu

Agent có thông tin đủ chính xác để tạo graph, tìm tài nguyên và kiểm tra qua cùng business service của UI. Định nghĩa tên, JSON schema tham số, kết quả, lỗi và giới hạn cho từng tool.

## Hợp đồng Journey

[Bản nháp hợp đồng Journey v1](../../../../src/main/resources/agent/journey-contract.md) mô tả JSON graph, cấu hình từng node, các cổng, quy tắc liên node và phản hồi validator. `get_journey_contract` đọc nội dung UTF-8 từ `classpath:agent/journey-contract.md` và trả kèm `contractVersion`. Cách đọc qua classpath dùng được từ IDE và JAR.

`get_journey_contract` trả `contractVersion`, cấu trúc graph `timeZone`, `segmentIds`, `nodes`, `edges`, kiểu ID, cấu hình node, cổng và ví dụ JSON đầy đủ. Node thường có `NEXT`, `CHECK_INTERACTION` có `TRUE`/`FALSE`, `CHECK_CONDITION` có cổng theo ID `paths[]` và `NOT_MATCHING`; cạnh kết thúc tường minh và cổng chưa nối khác nhau. Nêu DRAFT/PUBLISH, mã lỗi, vị trí issue, các phụ thuộc và cách xử lý thông tin chưa có.

Đối chiếu **source hiện tại** của `JourneyGraph`, `JourneyNodeConfig`, `JourneyGraphValidator`, `ProfileConditionValidator` và frontend trước khi xuất contract. Mô tả đầy đủ SCHEDULED/RECURRING, WAIT_DURATION/WAIT_UNTIL_TIME, CHECK_CONDITION tối đa 10 nhánh theo thứ tự, CHECK_INTERACTION và nguồn gửi do backend suy ra, EMAIL/ZNS với ID kết nối, template và phiên bản. Bao gồm ISO time, múi giờ IANA, giá trị enum, toán tử theo kiểu field, trường bắt buộc/tùy chọn và quy tắc thiếu dữ liệu. Không tự đặt tên enum mới chỉ dựa trên ví dụ trong plan.

Thiết kế metadata contract dùng chung với validator ở mức có thể; chỗ còn mô tả thủ công phải có ca đối chiếu contract với validator. Contract có version thay khi quy tắc đổi. System prompt yêu cầu gọi lại khi tạo/sửa graph hoặc khi version trong context không còn hiện hành. Mỗi lượt model có thể tái sử dụng kết quả contract đã gửi trong lịch sử phù hợp, không gửi lại toàn bộ cho câu hỏi tiến độ.

## Các tool dự kiến

| Tool | Input và kết quả | Service hiện có hoặc hành vi |
| --- | --- | --- |
| `get_journey_contract` | `{}` → contract hiện hành và phiên bản | Tài nguyên Markdown đóng gói trong backend. |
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

## Đợt triển khai Catalog

- `CatalogTools` đăng ký sáu công cụ đọc Segment, CDPField, mẫu Email và kết nối Email. Công cụ tìm kiếm lọc trước khi phân trang, dùng trang bắt đầu từ 1, mặc định 10 và tối đa 25 kết quả. Chi tiết mẫu lưu ID phiên bản và mapping biến. Phép chiếu kết nối giữ trạng thái cấu hình và bỏ tham chiếu secret.
- `AgentToolRegistry` dùng chung mô tả tham số để sinh schema gửi model và kiểm tra JSON khi thực thi. Công cụ trả `{ok, data}` hoặc `{ok, error}`. Lỗi kỹ thuật chỉ đưa mã và thông báo cố định vào ngữ cảnh model.
- `DeepSeekAgentAdapter` triển khai `AgentModelPort.complete(history)` cho một request Chat Completions. Adapter đặt system prompt từ classpath trước lịch sử, đính kèm các tool có sẵn và trả nguyên assistant message cùng finish reason và usage. Cấu hình đọc `cjo.agent.deepseek.api-key`, `model` và `max-tokens`. Key cũng có thể đến từ `DEEPSEEK_API_KEY`. Backend chỉ yêu cầu key khi gọi model.
- Phần điều phối ở Bước 03 sẽ đưa kết quả registry vào message `tool` có cùng `tool_call_id`, rồi gọi lại model.
- Ba ca smoke tạm trên JDK 21 đạt. Đã kiểm tra lọc trước phân trang, lỗi tham số/ID/tên tool, phép chiếu kết nối, và hai request DeepSeek giả lập với system prompt, schema tool và kết quả mang đúng `tool_call_id`. Ca kiểm tra dùng service mock và HTTP giả lập.

## Bổ sung trước nghiệm thu

- `search_campaigns` tìm Campaign theo tên, gồm cả Campaign chưa có Journey, để đề xuất CREATE có `campaignId` hợp lệ. Registry có 18 tool.
- Tin mới nhất của người dùng kèm thời điểm hiện tại theo `Asia/Ho_Chi_Minh`, lấy từ đồng hồ ứng dụng. Model dùng mốc này để hiểu các cách nói như “sáng mai”.
- Node có cổng `NEXT` được phép không có cạnh ra theo hợp đồng. `JourneyNodeExecutionService` kết thúc lượt khách tại node đó.

## Đợt triển khai Journey và kỳ chạy

- `JourneyTools` đăng ký `get_journey_contract`, `search_journeys`, `get_journey`, `validate_journey` và `preview_journey`. Tìm theo tên trên toàn bộ Campaign tại MySQL. Đọc graph yêu cầu chọn `DRAFT` hoặc `PUBLISHED`, trả graph phẳng và revision bản nháp hoặc ID phát hành tương ứng.
- `JourneyGraphJsonReader` phục vụ tool và HTTP editor. Graph sai kiểu trả `INVALID_JSON` kèm đường dẫn. Validator trả issue và nguồn bước gửi theo chế độ kiểm tra được yêu cầu. `preview_journey` kiểm tra ở chế độ DRAFT và đọc tổng hồ sơ khớp Segment của graph chưa lưu. Phản hồi preview gồm tổng số và issue.
- `JourneyRunTools` đăng ký hai tool đọc tổng hợp. Danh sách dùng phân trang offset và trả `nextOffset`. Chi tiết kiểm tra kỳ thuộc Journey qua service hiện có. `CatalogTools` bổ sung bộ tra mẫu và kết nối ZNS theo cùng cách với Email, giữ trạng thái demo/cấu hình do catalog trả.
- Registry công bố tổng cộng 16 tool đọc. `propose_journey` thuộc Bước 04 vì phụ thuộc nghiệp vụ lưu đề xuất.
- Năm ca smoke tạm trên JDK 21 đạt. Validator thật chấp nhận graph mẫu của hợp đồng và suy ra đúng nguồn Email. Các ca còn lại kiểm tra thiếu nhánh theo DRAFT/PUBLISH, sai kiểu JSON, nhánh điều kiện thứ 11, preview tổng hợp và phạm vi kỳ chạy. Các dependency tra tài nguyên và dữ liệu runtime được giả lập.
