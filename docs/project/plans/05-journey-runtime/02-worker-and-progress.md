# Phase 05 · Bước 2 — Tiến độ và worker

`journey_node_profile_status` lưu bước hiện tại lẫn lịch sử của khách.

| Trường | Vai trò |
| --- | --- |
| `id`, `journey_run_id`, `enrollment_id`, `profile_id`, `step_no` | ID bước, kỳ, mã nhóm lượt cho API, hồ sơ và thứ tự. Unique theo kỳ, hồ sơ và thứ tự. |
| `node_id`, `node_type`, `status` | Node trong snapshot. `NOT_SENT` chờ, `SENT` đã xử lý, `FAILED` lỗi, `CANCELLED` bị dừng. |
| `due_at`, `wait_started_at`, `failure_count` | Giờ được xử lý, lần bắt đầu chờ và số lần lỗi đọc. |
| `claim_token`, `lease_until` | Fencing cho worker, cấp qua MySQL khi nhận dòng đến hạn. |
| `branch_key`, `next_node_id`, `reason_code`, `event_id` | Quyết định đã ghi. Node đích trống khi bước kết thúc. |
| `reason_detail` | Phần làm rõ khi bước lỗi (V27). Biến mẫu ghi dạng `ten_bien:MISSING` hoặc `ten_bien:INVALID`. Không ghi giá trị hồ sơ. |
| `created_at`, `processed_at` | Giờ tạo và giờ chốt kết quả. |

`JourneyRuntimeJobs` xét kỳ trước rồi gọi `JourneyWorkerService` quét các dòng đến hạn. Worker cập nhật dòng hiện tại và thêm bước kế cùng giao dịch. Nếu dòng SENT có đích nhưng chưa có dòng sau, scheduler phục hồi từ snapshot và đích đã ghi. Điều kiện chờ hết giữa hai lần quét được xử lý ở lần quét kế.

**Nghiệm thu.** Dùng đồng hồ thử để đi qua hai lượt quét. Xác minh WAIT giữ cùng kỳ và token cũ không được cập nhật khi lease hết hạn.
