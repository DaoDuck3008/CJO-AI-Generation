# Phase 05 · Bước 1 — Lịch và chốt ghi danh

**Trạng thái — Đã triển khai, đã kiểm tra smoke.** [Phase 05](../05-journey-runtime.md) · [Schema logic](../../mysql-schema.md) · [Hợp đồng hồ sơ](../../profile-search.md)

## Mục tiêu và điểm nối với repo

Chốt một kỳ từ graph PUBLISHED và tạo tác vụ Starter cho từng hồ sơ đủ điều kiện. Dùng lại JourneySchedulePreviewService và khóa của JourneyPublicationService.

## Backend và thứ tự triển khai

1. Đọc graph PUBLISHED từ adapter hiện có và dùng chung logic lịch với `JourneySchedulePreviewService`. Dùng múi giờ IANA theo graph, mặc định `Asia/Ho_Chi_Minh`, lưu giờ kỳ UTC. Giữ lịch tháng theo ngày neo, quy tắc DST và gộp mốc trùng theo Phase 04.
2. Thêm migration tương thích dữ liệu từ V8 cho cursor, kỳ, kết quả theo lần đánh giá, lượt khách và quyền hoạt động. Schema task Starter vào migration Bước 2. Khởi tạo cursor trong giao dịch publish. Với cấu hình Phase 04 đã tồn tại, lập lại cursor từ mốc publish và áp dụng cửa sổ chạy bù đã chốt. Bảo toàn lịch sử theo publication ID.
3. Dùng Redis khóa quét có TTL và MySQL bảo vệ khóa duy nhất Journey/mốc kỳ. Chọn kỳ đến hạn gần nhất còn trong 3 giờ, tính từ giờ dự kiến. Ghi lý do cho kỳ cũ, quá hạn hoặc chủ động đóng. Lưu cursor và trạng thái kỳ nhất quán để quét lại sau crash. Dùng Clock tiêm được cho kiểm thử.
4. Mở một PIT cho hợp biểu thức Segment đã publish. Duyệt search_after theo ID ổn định, ghi tạm theo run và lần đánh giá. Sau lỗi giữa trang, hủy kết quả dở và đánh giá lại từ PIT mới nếu kỳ còn đủ điều kiện. Chỉ trả kết quả rỗng sau khi duyệt thành công. Đóng PIT khi hoàn tất hoặc lỗi.
5. Khóa Journey và xác nhận kỳ vẫn là lần đánh giá được phép, Journey còn ghi danh và dấu publish trùng. Công bố kết quả, chiếm quyền khách hoạt động, tạo enrollment và task Starter trong cùng giao dịch. Với khách đang hoạt động, ghi lý do bỏ qua. Giữ tác vụ bất khả kiến với worker đến khi commit.

## Nghiệm thu

Hai Segment trùng hồ sơ tạo một lượt khách. Hai scheduler tạo một kỳ. Mốc lặp trùng chỉ chạy một lần. PIT lỗi trang sau không sinh lượt sớm. Thử kỳ mới nhất trong 3 giờ, kỳ quá hạn, kỳ thành công rỗng và phát hành thay thế trong lúc đọc ES. So lịch thực tế với preview ở ngày đổi offset và tháng thiếu ngày neo.

## Schema và model

Đề xuất migration `V9__journey_enrollment.sql`. Dùng giờ UTC có độ chính xác micro giây. ID hồ sơ tham chiếu `profile_id` của ES, các quan hệ nội bộ dùng FK MySQL.

| Bảng mới | Cột chính và ràng buộc |
| --- | --- |
| `journey_publications` | `publication_id` PK, `journey_id` FK, `published_at`, `graph_snapshot` JSON. Snapshot lưu node, cạnh, lịch, Segment và tham chiếu tài nguyên theo hợp đồng published hiện có. |
| `journey_schedule_cursors` | `journey_id` PK, `publication_id` FK, `next_due_at`. Chỉ mục `(next_due_at, journey_id)`. |
| `journey_runs` | `id` PK, `journey_id`, `publication_id`, `scheduled_at`, `state`, `evaluation_no`, `retry_at`, `closed_reason`, `finalized_at`. Unique `(journey_id, scheduled_at)`, chỉ mục `(state, retry_at, id)`. |
| `run_segment_matches` | `run_id`, `evaluation_no`, `profile_id`, `outcome`. PK trên ba cột đầu. Chỉ công bố kết quả thuộc lần đánh giá đã chốt. |
| `enrollments` | `id` PK, `run_id`, `profile_id`, `state`, `current_step_no`, `started_at`, `ended_at`, `end_reason`. Unique `(run_id, profile_id)`. |
| `active_enrollments` | PK `(journey_id, profile_id)`, `enrollment_id` unique và FK. Chỉ xóa khi quyền vẫn trỏ đến đúng lượt kết thúc. |

`node_tasks` dùng bản migration ở Bước 2. Bước 1 có thể kiểm tra lịch và kết quả PIT trước khi nối ghi danh. Khi bật scheduler, commit ghi danh và task Starter phải dùng chung giao dịch.

### Ý nghĩa từng bảng và trường

**`journey_publications` giữ cấu hình bất biến của một lần phát hành.** Graph PUBLISHED hiện hành có thể được ghi đè ở lần phát hành tiếp theo. Worker và canvas lịch sử đọc snapshot theo dấu của kỳ.

| Trường | Ý nghĩa |
| --- | --- |
| `publication_id` | Dấu phát hành do publish sinh, dùng chung với `journeys.publication_id`. |
| `journey_id` | Journey sở hữu cấu hình và dùng để kiểm tra quyền truy cập theo đường dẫn API. |
| `published_at` | Thời điểm phát hành, dùng để tính mốc đầu tiên của lịch và hiển thị lịch sử. |
| `graph_snapshot` | Graph có node, cạnh, lịch và múi giờ, biểu thức Segment đã sao chép, phiên bản mẫu và node nguồn tương tác. |

**`journey_schedule_cursors` giữ vị trí scheduler đã đi tới.** Scheduler tra bảng này để tìm Journey có lịch đến hạn. Với lịch một lần đã xét xong, `next_due_at` có thể để trống.

| Trường | Ý nghĩa |
| --- | --- |
| `journey_id` | Mỗi Journey có một cursor của cấu hình hiện hành. |
| `publication_id` | Dấu phát hành mà cursor được tính từ đó. Publish thay cursor trong cùng giao dịch với thay cấu hình. |
| `next_due_at` | Mốc dự kiến kế tiếp chưa được scheduler xét. Dùng theo chỉ mục đến hạn. |

**`journey_runs` ghi lịch sử mỗi kỳ.** Một kỳ 09:00 có cùng ID kể cả khi ES lỗi và phải chạy lại lúc 09:07.

| Trường | Ý nghĩa |
| --- | --- |
| `id`, `journey_id`, `publication_id` | ID kỳ, Journey sở hữu và cấu hình mà kỳ sẽ chạy. |
| `scheduled_at` | Mốc dự kiến gốc, dùng cùng Journey ID để chống tạo trùng và tính cửa sổ chạy bù 3 giờ. |
| `state` | Đang đánh giá, chờ thử lại, đã chốt, bị bỏ qua hoặc đã đóng. |
| `evaluation_no` | Tăng khi bắt đầu một truy vấn PIT mới. Scheduler dùng số này để từ chối kết quả đến muộn của lần đánh giá cũ. |
| `retry_at` | Thời điểm sớm nhất được thử lại khi ES tạm lỗi. Để trống khi kỳ đã chốt hoặc đã đóng. |
| `closed_reason` | Mã nguyên nhân như quá cửa sổ, bị kỳ mới thay thế hoặc ngừng ghi danh. Dùng cho màn lịch sử. |
| `finalized_at` | Lúc kết quả đầy đủ được công bố và ghi danh được commit. Có giá trị cả khi truy vấn thành công với tập rỗng. |

**`run_segment_matches` giữ kết quả tìm khách theo từng lần đánh giá.** Scheduler ghi từng trang vào đây. API chỉ tính số liệu từ lần đánh giá đã được công bố.

| Trường | Ý nghĩa |
| --- | --- |
| `run_id`, `evaluation_no` | Kỳ và lần mở PIT đã sinh ra dòng kết quả. |
| `profile_id` | ID hồ sơ ổn định từ ES. Khóa ghép bảo đảm một hồ sơ xuất hiện một lần trong lần đánh giá. |
| `outcome` | Chờ chốt, đã ghi danh hoặc bỏ qua vì còn lượt hoạt động. Khi đọc PIT dở, các dòng chờ chốt không tạo tác vụ. |

**`enrollments` giữ lịch sử của từng khách trong kỳ.** Một hồ sơ có thể có nhiều lượt qua các kỳ khác nhau.

| Trường | Ý nghĩa |
| --- | --- |
| `id`, `run_id`, `profile_id` | ID lượt khách, kỳ chứa lượt và hồ sơ trong ES. |
| `state`, `current_step_no` | Trạng thái toàn lượt và số thứ tự bước hiện tại. Worker đối chiếu số bước khi commit tiến độ. |
| `started_at`, `ended_at` | Thời điểm ghi danh và thời điểm kết thúc. `ended_at` trống khi lượt còn hoạt động. |
| `end_reason` | Lý do như kết thúc graph, dữ liệu thiếu, hết retry hoặc người vận hành dừng hẳn. |

**`active_enrollments` giữ quyền chạy hiện tại.** PK `(journey_id, profile_id)` đảm bảo hai kỳ của cùng Journey không thể đồng thời ghi danh khách A. `enrollment_id` trỏ đến lượt sở hữu quyền. Khi khách kết thúc, worker xóa quyền của đúng lượt và giữ các dòng lịch sử trong `enrollments`.

### Ví dụ từ kỳ tới ghi danh

Kỳ 09:00 đọc PIT lần 1 thấy A ở trang đầu rồi lỗi ở trang hai. Kỳ chuyển sang `RETRY_PENDING`, chưa tạo lượt cho A. Lần 2 đọc đủ A và B. Khi chốt, A chưa có quyền đang hoạt động nên nhận enrollment và Starter. B còn lượt từ kỳ trước nên kết quả của B được ghi là bỏ qua. Số liệu kỳ là 2 hồ sơ khớp, 1 ghi danh, 1 bỏ qua.

## Tệp backend dự kiến

Java tính từ `src/main/java/com/example/cjoagent/layer/`.

- **Thêm** `domain/model/JourneyRun.java`, `JourneyScheduleCursor.java` và `Enrollment.java`. Model kỳ có trạng thái `EVALUATING`, `RETRY_PENDING`, `FINALIZED`, `SKIPPED`, `CLOSED`. Trạng thái lượt khách gồm `ACTIVE`, `COMPLETED`, `FAILED`, `STOPPED`.
- **Thêm** `application/service/JourneySchedulerService.java` cho chọn kỳ và chạy bù, `JourneyEnrollmentService.java` cho công bố PIT và ghi danh. `application/port/outbound/JourneyEnrollmentRepositoryPort.java` và `infrastructure/adapter/outbound/mysql/MySqlJourneyEnrollmentRepository.java` giữ thao tác theo kỳ.
- **Thêm** `infrastructure/adapter/inbound/schedule/JourneySchedulerJob.java` và adapter khóa Redis cho lượt quét. Bổ sung dependency và cấu hình Redis theo môi trường, có timeout và TTL riêng.
- **Sửa** `ProfileIndex.java`, `ElasticProfileIndex.java` cho phiên đọc PIT. **Sửa** `JourneyPublicationService.java` và `MySqlJourneyGraphRepository.java` để lưu snapshot theo dấu publish và khởi tạo cursor. Flyway nâng schema trước, mã ứng dụng bổ sung snapshot và cursor còn thiếu từ graph hiện hành theo thao tác có thể lặp.

## API và frontend

Tiếp tục dùng `POST /api/v1/journeys/{id}/publish` và `GET /api/v1/journeys/{id}/published` với DTO hiện có. Chạy scheduler qua tác vụ nền, lịch sử kỳ đưa lên giao diện ở Bước 5.

## Bàn giao

Bước 2 nhận task Starter, dấu phát hành và quyền hoạt động đã commit. Ghi lại ID kỳ và kết quả PIT để đối chiếu.

## Kết quả triển khai

Đã thêm `V9__journey_enrollment.sql`, `JourneySchedulerService`, `JourneyRun`, `JourneyRuntimeRepositoryPort` và `MySqlJourneyRuntimeRepository`. `JourneyPublicationService` ghi snapshot và cursor cùng giao dịch publish. Scheduler dùng lịch hiện có, khóa Redis, dấu phát hành và `evaluation_no` để lập kỳ và kiểm soát kết quả cũ. Adapter ES duyệt PIT bằng `search_after`, ghi từng trang theo lần đánh giá, rồi MySQL dùng cùng giao dịch để công bố đối tượng, tạo lượt khách và task Starter.

Điểm vào chạy thử là `CJO_RUNTIME_ENABLED=true`. Nhịp quét mặc định 5 giây, cửa sổ chạy bù 3 giờ, Redis local cổng 36379. Tắt theo mặc định trong lúc runtime mới hỗ trợ Starter.

**Bằng chứng.** Flyway áp dụng V9–V10 trên MySQL 8.4 thử ở cổng 43306. Smoke test dùng PIT thật với trang một hồ sơ, chạy tranh chấp hai giao dịch tạo kỳ, tiếp quản đánh giá và từ chối công bố dữ liệu của lần cũ. Kiểm tra khóa quét dùng Redis thử ở cổng 46379. Chưa mô phỏng lỗi transport ES ngay giữa các trang và chưa kiểm đủ ma trận DST/tháng ngắn. Ca hai tiến trình dùng chung MySQL và Redis tạo đúng một kỳ, được ghi nhận ở Bước 2.

**Sự cố môi trường.** Ở lần smoke đầu, profile local ghi đè cổng datasource, khiến Flyway áp V9–V10 lên DB local 33306. Fixture của lần chạy đã được dọn theo UUID và xác nhận không còn. Migration đã áp dụng vẫn được giữ. Lần chạy lại ép `SPRING_DATASOURCE_URL` tới DB thử.
