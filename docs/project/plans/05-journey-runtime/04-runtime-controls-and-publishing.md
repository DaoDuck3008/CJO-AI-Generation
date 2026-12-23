# Phase 05 · Bước 4 — Điều khiển Journey

`DRAFT` chưa phát hành, `ACTIVE` đủ điều kiện quét và xử lý, `INACTIVE` dừng cả ghi danh lẫn tiến bước. Tạm dừng giữ tiến độ và hạn chờ. Tiếp tục xử lý ở lượt worker kế. Dừng hẳn cũng hủy các bước đang chờ và khép kỳ chưa chốt. Phản hồi gửi đến muộn vẫn được ghi vào operation.

Các thao tác dưới khóa Journey dùng `runtime_revision` để từ chối yêu cầu cũ. Phát hành mới cần Journey chưa phát hành hoặc INACTIVE và hết lượt đang chạy. Snapshot gắn với kỳ cũ vẫn đọc được. Các nút trên màn published gọi `GET /runtime` và `POST /runtime/actions` với `PAUSE`, `RESUME` hoặc `STOP`.

**Nghiệm thu.** Tạm dừng trước hạn, tiếp tục sau đó, dừng hẳn và kiểm callback muộn. Runtime dùng thao tác cấp kỳ bên dưới để cho qua chờ. Cổng ngừng ghi danh độc lập đã được bỏ.

## Bắt đầu ngay và tiếp tục kỳ

Màn published gọi `GET /api/v1/journeys/{id}/executions` để biết hành động khả dụng. `POST` trên cùng route nhận `action` và `scheduledAt`, trả 202 cùng ID lần kích hoạt. Frontend hỏi `GET /executions/{executionId}` mỗi giây trong khi trạng thái là QUEUED hoặc RUNNING. Khi backend ghi COMPLETED hay FAILED, tải lại trạng thái nút và lịch sử. Lần quét thủ công là tác vụ nền, nhịp scheduler và worker định kỳ vẫn giữ nguyên.

- **Bắt đầu ngay** dùng mốc Starter sắp tới hoặc kỳ đến hạn chưa mở. Unique Journey và mốc lịch giữ đúng một kỳ. Lịch sử hiển thị cả mốc dự kiến và giờ thực tế bắt đầu. Khách đi tới bước chờ đầu tiên rồi chờ đủ thời gian như kỳ chạy theo lịch.
- **Tiếp tục** chỉ khả dụng khi có dòng chờ thuộc kỳ đang hoạt động. Lần quét tiếp tục chỉ nhận tác vụ thuộc kỳ đó. Mỗi lần bấm chỉ cho qua bước chờ khách đang đứng, nhận biết bằng `created_at` của dòng chờ trước `started_at` của lần kích hoạt. Bước chờ kế tiếp vẫn tính đủ thời gian. Người dùng chốt quy tắc này ngày 23/12/2026, thay cách cũ là đi xuyên mọi WAIT. Hai thao tác cùng dùng đường thực thi node, chạy CHECK theo dữ liệu và sự kiện hiện có. Lần gửi lỗi tạm thời hoặc chưa rõ kết quả giữ quy tắc retry và đối soát.
- Khóa Journey và trạng thái thao tác đang chờ/chạy ngăn tạo trùng yêu cầu. Worker định kỳ nhường Journey trong thời gian thao tác thủ công. Giữ kết quả lỗi trong bản ghi thao tác để frontend đọc lại sau khi reload.

V14 thêm `journey_runs.started_at` và `journey_manual_executions`. Bảng mới giữ hành động, Journey, dấu phát hành, kỳ, thời điểm yêu cầu/bắt đầu/kết thúc, trạng thái, mã lỗi và ID đối chiếu.

**Bằng chứng V14 (trước khi đổi quy tắc qua chờ).** Smoke test trên MySQL 8.4 và index ES thử mở kỳ 10:00 lúc 09:00, đi qua cả hai kiểu WAIT, không tạo kỳ trùng khi đến 10:00 và không ảnh hưởng Journey khác. Ca tiếp tục dùng tín hiệu xác nhận có sẵn. Trên trình duyệt, nút Tiếp tục mở hộp thoại, gửi yêu cầu qua HTTP và polling hiển thị Đã quét xong cùng đường dẫn tới kỳ. Kiểm thử dùng adapter giả lập.

**Bằng chứng quy tắc qua chờ (23/12/2026).** Chạy qua HTTP trên MySQL, Redis và index ES thử với kết nối giả lập, Journey có hai bước chờ liền nhau: Bắt đầu ngay gửi email rồi dừng ở bước chờ đầu, lượt quét theo giờ không cho qua sớm, mỗi lần tiếp tục qua đúng một bước chờ. Lượt bấm nút khi khách đang chờ được tính ở bước kiểm tra.
