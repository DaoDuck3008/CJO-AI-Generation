# Phase 05 · Bước 1 — Lịch và ghi danh

**Mục tiêu.** Một mốc Starter tạo tối đa một kỳ. Scheduler tìm người nhận mới từ ES và ghi danh sau khi đọc đủ PIT.

| Trường `journey_runs` | Vai trò |
| --- | --- |
| `id`, `journey_id`, `publication_id` | Định danh kỳ, Journey và lần phát hành. |
| `scheduled_at`, `finalized_at` | Mốc dự kiến và thời điểm chốt. Unique theo Journey và mốc dự kiến. |
| `state`, `closed_reason` | Chờ xét lại, đã chốt, đã bỏ qua hoặc bị đóng, kèm lý do khi có. |
| `graph_snapshot` | Graph, múi giờ, biểu thức Segment và nguồn tương tác của đúng kỳ. |
| `matched_count`, `skipped_count` | Tổng hồ sơ khớp và số hồ sơ có lượt cũ còn hoạt động. Hiệu là số ghi danh. |

`JourneySchedulerService` dùng Starter hiện hành và [logic xem lịch Phase 04](../04-journey-editor-and-publishing.md). `ElasticProfileIndex` trả ID theo trang PIT. Kết quả tạm giữ trong bộ nhớ. ES lỗi giữa trang ghi kỳ chờ xét lại, chưa tạo bước cho khách. Khi ghi, khóa Journey, so dấu phát hành và trạng thái ACTIVE. Ghi Starter cùng lúc chốt kỳ. Hồ sơ có bước chưa xử lý ở kỳ khác được tính vào số bỏ qua. Không lưu danh sách kết quả lọc riêng.

**Nghiệm thu.** Xác nhận cùng mốc qua hai lần quét chỉ có một kỳ, lỗi PIT không ghi danh dở, và lịch sử cũ đọc được graph theo kỳ.
