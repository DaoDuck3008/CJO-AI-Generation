# Phase 05 · Bước 3 — Tám node, gửi giả lập và sự kiện

**Trạng thái — Đã triển khai, còn ca nghiệm thu.** [Phase 05](../05-journey-runtime.md) · [Cách chạy](00-execution-model.md)

## Mục tiêu và điểm nối với repo

Chạy đủ tám node trên hàng đợi Bước 2. Dùng JourneyNodeConfig, kiểu và toán tử của Segment cùng logic render tài nguyên Phase 03.

## Backend và thứ tự triển khai

| Node | Thực hiện và bằng chứng cần có |
| --- | --- |
| SCHEDULED | Starter nối bước tiếp hoặc kết thúc, đúng kỳ một lần. |
| RECURRING | Starter dùng cùng luồng tiến độ, qua hai kỳ kiểm tra khách đang chạy bị bỏ qua và có thể ghi danh lại sau kết thúc. |
| WAIT_DURATION | Ghi hạn từ lúc vào node cộng thời lượng. Chạy lại task giữ nguyên hạn. |
| WAIT_UNTIL_TIME | Dùng `untilAt` tuyệt đối từ cấu hình phát hành. Nếu đã tới hoặc qua mốc khi vào node thì đi tiếp ngay. Nếu còn ở tương lai thì ghi hạn UTC và để worker nhận lại khi tới hạn. |
| CHECK_CONDITION | Đọc hồ sơ hiện hành, tái sử dụng kiểu và toán tử Segment. Thử hai điều kiện cùng khớp, nhánh đầu thắng; field thiếu xử lý theo quy tắc rỗng; có nhánh Không khớp. |
| EMAIL | Dùng template version và mapping đã ghim, đọc hồ sơ hiện hành, lưu người nhận và payload. Giả lập thành công, biến thiếu, retry và kết quả chưa rõ. |
| ZNS | Dùng template code và tham số đã ghim. Giả lập gửi vào nhánh dự phòng của Email. Kiểm tra số hoặc tham số thiếu và lỗi vĩnh viễn. |
| CHECK_INTERACTION | Dùng node nguồn trong cấu hình phát hành, tra sự kiện theo enrollment và yêu cầu gửi logic tương ứng khi đến node. Thử đúng/sai, click và xác nhận riêng, sự kiện trùng, sai lượt và đến sau quyết định. |

1. Tái sử dụng validator, resolver và bộ kiểu hiện có ở Phase 03–04. Khi ES lỗi tạm thời giữ nguyên node để retry. Hồ sơ thực sự vắng hoặc thiếu dữ liệu gửi bắt buộc kết thúc riêng enrollment và ghi lý do.
2. Tạo một send operation cho mỗi task gửi. Kiểm tra quyền, trạng thái Journey và hạn mức trước khi ghi lần thử. Lưu trạng thái bắt đầu gửi trước I/O, gọi adapter ngoài transaction và cập nhật bằng ID lần thử. Dùng cùng người nhận, payload và khóa idempotency khi retry hợp lệ. Giữ riêng kết quả gửi, giao tin và tương tác.
3. Adapter giả lập có kịch bản chấp nhận, lỗi tạm thời xác định, lỗi vĩnh viễn và chưa rõ. Trường hợp chưa rõ, bao gồm mất worker sau lúc ghi bắt đầu gửi, cần kết quả đối soát trước khi thử lại. Ghi phản hồi đến muộn vào đúng lần thử với ID đối chiếu. Callback không tự tạo tiến độ hoặc mở lại enrollment đã kết thúc.
4. Thêm nguồn sự kiện thử dùng được trong kịch bản demo. Chuẩn hóa ID nguồn để tiếp nhận lặp chỉ có một sự kiện. Ghi lúc xảy ra và lúc tiếp nhận. CHECK ghi bằng chứng sự kiện đã có khi quyết định, hoặc lý do chưa có. Áp dụng chính sách retry và giới hạn gửi đã chốt trong [mô hình thực thi](00-execution-model.md).

## Nghiệm thu

Bao phủ tám dòng trên. Đổi hồ sơ trong ES sau khi ghi danh để kiểm tra CHECK và chuẩn bị gửi đọc dữ liệu mới. Đổi hồ sơ lại sau lần gửi đầu để xác minh retry giữ snapshot. Mô phỏng mất kết nối trước và sau khi adapter nhận yêu cầu. Kiểm tra hạn mức qua hai worker và số lần thử khi task bị dời vì hạn mức.

## Schema, model và adapter

Đề xuất `V11__journey_sends_and_events.sql`.

| Bảng mới | Cột chính và ràng buộc |
| --- | --- |
| `send_operations` | `id` PK, `task_id` FK unique, `connector_id`, `template_id`, `template_version`, `recipient`, `prepared_payload`, `idempotency_key` unique, `state`, `prepared_at`. |
| `send_attempts` | `id` PK, `operation_id` FK, `attempt_no`, `connector_id`, `provider_request_id`, `state`, `started_at`, `finished_at`, `result_code`. Unique `(operation_id, attempt_no)`, chỉ mục `(connector_id, provider_request_id)`. |
| `journey_events` | `id` PK, `enrollment_id` FK, `operation_id` FK, `source`, `source_event_id`, `event_type`, `occurred_at`, `received_at`. Unique `(source, source_event_id)`, chỉ mục `(enrollment_id, event_type, occurred_at)`. |
| `connector_send_slots` | `connector_id` PK, `next_allowed_at`. Cấp lượt theo connector trong transaction trước khi tạo attempt, dùng chung qua các worker. |

- **Thêm** `domain/model/SendOperation.java`, `SendAttempt.java`, `JourneyEvent.java`. **Thêm** `application/service/JourneyNodeExecutionService.java`, `JourneySendService.java`, `JourneyEventService.java` và `JourneySendRepositoryPort.java`, `JourneyEventRepositoryPort.java`, `JourneyChannelSenderPort.java` trong `application/port/outbound/`.
- **Thêm** `infrastructure/adapter/outbound/mysql/MySqlJourneySendRepository.java`, `MySqlJourneyEventRepository.java` và `infrastructure/adapter/outbound/channel/SimulatedJourneyChannelSender.java`. **Sửa** `JourneyWorkerService.java` để dispatch node và `ChannelResources.java` để dùng chung logic điền mẫu.
- Giữ riêng trạng thái operation `PREPARED`, `IN_FLIGHT`, `ACCEPTED`, `UNKNOWN`, `FAILED` và trạng thái giao tin. `UNKNOWN` cần đối soát trước khi retry. CHECK_INTERACTION chỉ dùng sự kiện đã ghi thuộc đúng yêu cầu gửi nguồn trong lượt khách và lưu ID sự kiện làm bằng chứng.

### Ý nghĩa từng bảng và trường

| Bảng | Trường | Mục đích |
| --- | --- | --- |
| `send_operations` | `id`, `task_id` | Đại diện một yêu cầu gửi logic của một node. Mọi lần thử của cùng node dùng chung operation. |
| | `connector_id`, `template_id`, `template_version` | Ghim kết nối và mẫu đã dùng để chuẩn bị nội dung. |
| | `recipient`, `prepared_payload`, `prepared_at` | Người nhận và nội dung đã chuẩn bị lần đầu, cùng thời điểm chốt. Retry đọc lại đúng dữ liệu này từ MySQL. |
| | `idempotency_key`, `state` | Khóa ổn định cho operation và trạng thái xử lý tổng thể. |
| `send_attempts` | `id`, `operation_id`, `attempt_no` | Định danh riêng từng lần gọi adapter và thứ tự thử trong operation. |
| | `connector_id`, `provider_request_id` | Ghép phản hồi hoặc callback với lần gửi, kể cả callback đến sau khi Journey dừng. |
| | `state`, `started_at`, `finished_at`, `result_code` | Bằng chứng đã bắt đầu gọi, đã có phản hồi hay còn chưa rõ. Mã kết quả giải thích retry hoặc kết thúc trong timeline. |
| `journey_events` | `id`, `enrollment_id`, `operation_id` | ID sự kiện và phạm vi lượt khách/yêu cầu gửi nguồn. |
| | `source`, `source_event_id` | Định danh nguồn và mã sự kiện để nhận lặp một lần. |
| | `event_type`, `occurred_at`, `received_at` | Loại click, xác nhận hoặc giao tin, thời điểm xảy ra và lúc hệ thống tiếp nhận. |
| `connector_send_slots` | `connector_id`, `next_allowed_at` | Một dòng cho mỗi connector để hai worker dùng chung mốc cấp lượt tiếp theo. |

### Ví dụ gửi, retry và rẽ nhánh

1. Worker đọc hồ sơ hiện hành và thấy Email của A là địa chỉ X. Nó render mẫu đã ghim và lưu thành một operation. Lần gửi đầu gặp lỗi tạm thời đã xác định. Lần thử sau vẫn dùng địa chỉ X và payload đã chuẩn bị, kể cả khi hồ sơ đã đổi Email.
2. Nếu adapter nhận yêu cầu nhưng worker mất phản hồi, attempt chuyển sang chờ đối soát. Khi kết quả được xác nhận đã nhận, ghi nhận và đi tiếp. Khi xác nhận chưa nhận, operation mới được xét thử lại trong giới hạn. Trạng thái giao tin đi vào dòng sự kiện riêng.
3. Sau WAIT, CHECK_INTERACTION tìm sự kiện đúng loại của đúng operation nguồn. Với mẫu tư vấn, sự kiện click của chính Email ở kỳ này mới dùng để đi **Đúng**. Sự kiện giao tin và click từ kỳ trước giữ trong lịch sử của chúng. Sự kiện đến sau quyết định được lưu timeline, quyết định đã ghi vẫn giữ nguyên.

## API thử và frontend

**Thêm** `JourneyTestEventController.java` với `POST /api/v1/journeys/{id}/runs/{runId}/test-events`. Chỉ bật trong cấu hình giả lập. Body có `enrollmentId`, `operationId`, `eventType`, `sourceEventId`. Server kiểm tra quan hệ Journey → kỳ → lượt → yêu cầu gửi, trả lại cùng event ID khi gửi lặp cùng dữ liệu, trả 409 nếu dùng lại ID nguồn với dữ liệu khác. Bước 3 thử qua HTTP. Form tạo tương tác thử nối vào panel khách ở Bước 5.

## Bàn giao

Bước 4 nhận hợp đồng bắt đầu gửi, đối soát và callback đến muộn. Ghi timeline của từng loại node.

## Kết quả triển khai

Đã thêm V11, executor đủ tám node, kho gửi/sự kiện, adapter giả lập và API sự kiện thử. Worker giữ riêng snapshot gửi, lần thử, trạng thái giao tin và tín hiệu tương tác. Dùng `cjo.runtime.retry-delays` mặc định PT10S, PT30S, PT2M và `cjo.runtime.send-interval` mặc định PT1S. Adapter giả lập hỗ trợ `cjo.runtime.simulated-outcome` (ACCEPTED, RETRY, FAILED, UNKNOWN); đối soát thử ghi SIMULATED_ACCEPTED hoặc SIMULATED_RETRY cho operation đang UNKNOWN. Adapter nhận cùng payload và khóa idempotency từ MySQL ở mỗi lần thử.

**Bằng chứng.** Ca tích hợp trên MySQL 43306 và index ES thử qua với hai graph, đủ tám node. Hai khách của cùng connector nhận lượt lần lượt; một khách xác nhận đi nhánh Đúng, khách còn lại đi nhánh Sai và tạo ZNS giả lập. Gửi lặp mã sự kiện trả lại cùng ID. Ca lỗi ES giữa trang, kiểm hết backoff và callback cũ sau publish chưa được chạy trong lượt này.
