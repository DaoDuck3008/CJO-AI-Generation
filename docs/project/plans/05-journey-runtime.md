# 05. Bộ thực thi và theo dõi

**Trạng thái — Đang nghiệm thu runtime.** Phát triển trên graph Phase 04 và dữ liệu Phase 03. Phase 05 gửi qua adapter giả lập.

## Các bước triển khai

Đọc [đối chiếu CDP và cách thực thi](05-journey-runtime/00-execution-model.md).

1. [Lịch và ghi danh](05-journey-runtime/01-scheduler-and-enrollment.md).
2. [Worker và tiến độ theo hồ sơ](05-journey-runtime/02-worker-and-progress.md).
3. [Tám node, gửi giả lập và sự kiện](05-journey-runtime/03-node-execution-and-simulated-channels.md).
4. [Điều khiển và phát hành lại](05-journey-runtime/04-runtime-controls-and-publishing.md).
5. [Theo dõi và nghiệm thu](05-journey-runtime/05-monitoring-and-acceptance.md).

Các migration V9–V12 giữ lịch sử nâng cấp. V13 chuyển dữ liệu và áp dụng schema gọn. Runtime bật qua `cjo.runtime.enabled`. Nhịp chạy cấu hình trong `cjo.runtime`:

| Khóa | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `cron` | mỗi phút | Mở kỳ đến hạn. |
| `worker-delay` | `5s` | Khoảng nghỉ giữa hai lượt worker nhận bước đến hạn. |
| `recovery-cron` | phút 20 mỗi giờ | Tạo lại bước kế bị thiếu. |
| `task-lease` | `PT60S` | Thời hạn giữ một bước. |
| `retry-delays` | `PT1M,PT5M,PT30M` | Khoảng thử lại khi đọc hồ sơ, gửi lỗi tạm thời hoặc lỗi ngoài dự kiến. |

Chi tiết và kết quả kiểm chứng nằm trong [mô hình thực thi](05-journey-runtime/00-execution-model.md#tách-scheduler-và-worker-23122026).
