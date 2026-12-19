# Phase 05 · Bước 1 — Lịch và chốt ghi danh

**Trạng thái — Đề xuất.** [Phase 05](../05-journey-runtime.md) · [Schema logic](../../mysql-schema.md) · [Hợp đồng hồ sơ](../../profile-search.md)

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

Chưa triển khai. Sau bước này, ghi tệp hoặc trang đã bàn giao, thao tác đã kiểm chứng, bằng chứng và phạm vi chưa xác minh.
