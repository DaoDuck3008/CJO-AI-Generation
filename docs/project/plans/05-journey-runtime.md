# 05. Bộ thực thi và theo dõi

**Trạng thái — Đang nghiệm thu runtime theo giờ.** Phát triển trên graph Phase 04 và dữ liệu Phase 03. Phase 05 gửi qua adapter giả lập.

## Các bước triển khai

Đọc [đối chiếu CDP và cách thực thi](05-journey-runtime/00-execution-model.md).

1. [Lịch và ghi danh](05-journey-runtime/01-scheduler-and-enrollment.md).
2. [Worker và tiến độ theo hồ sơ](05-journey-runtime/02-worker-and-progress.md).
3. [Tám node, gửi giả lập và sự kiện](05-journey-runtime/03-node-execution-and-simulated-channels.md).
4. [Điều khiển và phát hành lại](05-journey-runtime/04-runtime-controls-and-publishing.md).
5. [Theo dõi và nghiệm thu](05-journey-runtime/05-monitoring-and-acceptance.md).

Các migration V9–V12 giữ lịch sử nâng cấp. V13 chuyển dữ liệu và áp dụng schema gọn. Bật `CJO_RUNTIME_ENABLED=true` để chạy mô phỏng. `CJO_RUNTIME_CRON` mặc định chạy đầu mỗi giờ UTC.
