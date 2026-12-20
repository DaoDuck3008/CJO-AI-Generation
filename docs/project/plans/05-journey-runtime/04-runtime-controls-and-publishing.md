# Phase 05 · Bước 4 — Điều khiển Journey

`DRAFT` chưa phát hành, `ACTIVE` đủ điều kiện quét và xử lý, `INACTIVE` dừng cả ghi danh lẫn tiến bước. Tạm dừng giữ tiến độ và hạn chờ. Tiếp tục xử lý ở nhịp theo giờ. Dừng hẳn cũng hủy các bước đang chờ và khép kỳ chưa chốt. Phản hồi gửi đến muộn vẫn được ghi vào operation.

Các thao tác dưới khóa Journey dùng `runtime_revision` để từ chối yêu cầu cũ. Phát hành mới cần Journey chưa phát hành hoặc INACTIVE và hết lượt đang chạy. Snapshot gắn với kỳ cũ vẫn đọc được. Các nút trên màn published gọi `GET /runtime` và `POST /runtime/actions` với `PAUSE`, `RESUME` hoặc `STOP`.

**Nghiệm thu.** Tạm dừng trước hạn, tiếp tục sau đó, dừng hẳn và kiểm callback muộn. Runtime theo giờ bỏ thao tác bỏ qua chờ và cổng ngừng ghi danh độc lập.
