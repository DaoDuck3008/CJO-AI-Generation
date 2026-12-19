# Phase 05 · Bước 2 — Worker và tiến độ

**Trạng thái — Đề xuất.** [Phase 05](../05-journey-runtime.md) · [Schema logic](../../mysql-schema.md)

## Mục tiêu và điểm nối với repo

Nhận tác vụ Starter từ Bước 1, chạy đến kết thúc và phục hồi từ MySQL sau khi mất worker.

## Backend và thứ tự triển khai

1. Thêm hàng đợi có chỉ mục theo trạng thái và hạn, quyền xử lý có thời hạn và mã nhận việc. Claim theo lô có giới hạn bằng transaction ngắn, kiểm tra `FOR UPDATE SKIP LOCKED` trên MySQL thử. Cùng lúc chỉ cấp một quyền hiện hành cho task. Kiểm tra lại cổng điều khiển Journey và lượt trước khi bắt đầu tác dụng của node.
2. Tách claim, xử lý I/O và commit kết quả. Khi commit, xác minh mã nhận việc/quyền còn hiệu lực và bước hiện tại. Trong cùng giao dịch, ghi transition, tiến độ và đúng một task kế, hoặc kết thúc và giải phóng đúng quyền của enrollment. Dùng thứ tự khóa nhất quán với ghi danh và publish. Đọc graph theo dấu publish được ghim khi ghi danh.
3. Thu hồi task hết hạn khi worker chết. Tiến độ phụ thuộc dữ liệu MySQL. Task từng bắt đầu gửi và chưa có kết quả đi qua đối soát ở Bước 3. Với task trì hoãn, ghi due_at mới cùng nguyên nhân và để worker quét lại.
4. Chạy lát cắt Starter → Kết thúc trước khi mở tám node. Bổ sung log theo run, enrollment, task và claim bằng ID đối chiếu.

## Nghiệm thu

Hai worker tranh cùng task chỉ có một quyền ghi tiến độ. Dừng cưỡng bức worker sau claim, worker kia tiếp quản sau hạn. Kết quả đến muộn từ quyền cũ không tạo node kế. Crash trước commit rollback toàn bộ, crash sau commit tiếp tục đúng task kế. Mỗi kết thúc giải phóng đúng khách; các khách khác tiếp tục.

## Schema và model

Đề xuất `V10__journey_node_tasks.sql`.

| Bảng mới | Cột chính và ràng buộc |
| --- | --- |
| `node_tasks` | `id` PK, `enrollment_id` FK, `step_no`, `node_id`, `state`, `due_at`, `lease_until`, `claim_token`, `failure_count`. Unique `(enrollment_id, step_no)`. Chỉ mục `(state, due_at, id)` và `(state, lease_until, id)`. |
| `node_transitions` | `id` PK, `task_id` FK unique, `from_node_id`, `branch_key`, `to_node_id`, `outcome`, `reason_code`, `evidence` JSON, `decided_at`. |

Task dùng `PENDING`, `CLAIMED`, `DONE`, `CANCELLED`. Retry hoặc chờ quay về `PENDING` với hạn đã lưu. Hợp đồng claim trả task cùng token và thời điểm hết quyền. Commit hoàn tất chịu điều kiện token và bước hiện hành. WAIT ghi hạn khi vào node. Khi được nhận lại sau hạn, WAIT hoàn tất và tạo bước kế. Claim bị thu hồi khiến cập nhật tiến độ cũ trả về không còn quyền.

## Tệp backend dự kiến

- **Thêm** `domain/model/NodeTask.java`, `NodeTransition.java`; `application/service/JourneyWorkerService.java`; `application/port/outbound/NodeTaskRepositoryPort.java`; `infrastructure/adapter/outbound/mysql/MySqlNodeTaskRepository.java`; `infrastructure/adapter/inbound/schedule/JourneyWorkerJob.java`.
- **Sửa** `JourneyEnrollmentService.java` để ghi task Starter với `step_no=1`. Thực thi Starter theo cạnh đã kiểm chứng khi publish. Dùng dấu publish của kỳ để tìm graph, kể cả khi cần đọc timeline cấu hình cũ.
- Cấu hình riêng nhịp quét, kích thước lô và thời hạn claim. Giữ executor giới hạn số tác vụ đang xử lý. Sau khi worker lấy được task, tải graph và gọi ES/adapter ngoài giao dịch claim.

## API và frontend

Worker khởi chạy từ tác vụ nền. Dùng log và smoke DB để kiểm chứng bước này. Nút vận hành và API đọc lịch sử lần lượt vào Bước 4 và 5.

## Bàn giao

Bước 3 nhận hợp đồng nhận việc, dời hạn, hoàn tất bước và kết thúc lượt. Ghi mã nhận việc và kết quả kiểm tra tiếp quản.

## Kết quả triển khai

Chưa triển khai. Sau bước này, ghi tệp hoặc trang đã bàn giao, thao tác đã kiểm chứng, bằng chứng và phạm vi chưa xác minh.
