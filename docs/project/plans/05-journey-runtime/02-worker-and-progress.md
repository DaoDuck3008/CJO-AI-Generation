# Phase 05 · Bước 2 — Worker và tiến độ

**Trạng thái — Đã triển khai, đã kiểm tra smoke.** [Phase 05](../05-journey-runtime.md) · [Schema logic](../../mysql-schema.md)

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

### Ý nghĩa từng bảng và trường

**`node_tasks` là hàng đợi bền vững của các bước.** Worker lấy những dòng có hạn đã tới và Journey cho phép chạy. Khi app khởi động lại, hàng đợi vẫn lưu hạn và quyền nhận việc.

| Trường | Ý nghĩa |
| --- | --- |
| `id`, `enrollment_id`, `step_no` | ID tác vụ, lượt khách và thứ tự bước. Unique theo lượt và thứ tự ngăn tạo hai tác vụ kế sau cùng một bước. |
| `node_id` | Node trong graph đã phát hành mà tác vụ sẽ thực hiện. |
| `state` | `PENDING` chờ nhận, `CLAIMED` đang có worker, `DONE` đã hoàn tất, `CANCELLED` đã hủy. |
| `due_at` | Giờ sớm nhất được nhận. Starter và bước thường có hạn ngay, WAIT và retry có hạn tương lai. |
| `claim_token`, `lease_until` | Mã của lần nhận và giờ hết quyền. Worker cũ ghi trễ sẽ thất bại nếu token đã đổi hoặc quyền hết hạn. |
| `failure_count` | Số lỗi đủ điều kiện tính vào retry của node. Khoảng chờ và trì hoãn do hạn mức không tăng số này. |

**`node_transitions` giải thích vì sao Journey tiến sang bước mới hoặc kết thúc.** Mỗi task hoàn tất có tối đa một transition. Timeline chỉ đọc kết quả đã commit.

| Trường | Ý nghĩa |
| --- | --- |
| `id`, `task_id`, `from_node_id` | ID lịch sử, tác vụ đã thực hiện và node nguồn. |
| `branch_key`, `to_node_id` | Cổng được chọn và node đích. Node đích trống khi nhánh kết thúc. |
| `outcome`, `reason_code` | Kết quả và mã lý do, chẳng hạn điều kiện khớp, hết hạn chờ hoặc kết thúc do lỗi. |
| `evidence`, `decided_at` | Bằng chứng như ID sự kiện tương tác và thời điểm worker ra quyết định. Tránh ghi payload hoặc liên hệ thô. |

### Hai giao dịch worker phải giữ riêng

1. **Nhận việc.** Worker chọn task đến hạn, ghi token và hạn quyền rồi commit. Ví dụ A vào WAIT lúc 09:02. Lần xử lý đầu lưu hạn 09:12 và trả task về `PENDING`. Worker tiếp tục làm việc của B.
2. **Ghi kết quả.** Từ 09:12, worker nhận lại task của A. Trong một giao dịch, xác minh token, ghi WAIT hoàn tất, thêm transition và tạo task CHECK đến hạn ngay. Nếu mất tiến trình trước commit, worker sau nhận lại WAIT. Nếu mất sau commit, worker sau lấy CHECK đã tồn tại.

## Tệp backend dự kiến

- **Thêm** `domain/model/NodeTask.java`, `NodeTransition.java`; `application/service/JourneyWorkerService.java`; `application/port/outbound/NodeTaskRepositoryPort.java`; `infrastructure/adapter/outbound/mysql/MySqlNodeTaskRepository.java`; `infrastructure/adapter/inbound/schedule/JourneyWorkerJob.java`.
- **Sửa** `JourneyEnrollmentService.java` để ghi task Starter với `step_no=1`. Thực thi Starter theo cạnh đã kiểm chứng khi publish. Dùng dấu publish của kỳ để tìm graph, kể cả khi cần đọc timeline cấu hình cũ.
- Cấu hình riêng nhịp quét, kích thước lô và thời hạn claim. Giữ executor giới hạn số tác vụ đang xử lý. Sau khi worker lấy được task, tải graph và gọi ES/adapter ngoài giao dịch claim.

## API và frontend

Worker khởi chạy từ tác vụ nền. Dùng log và smoke DB để kiểm chứng bước này. Nút vận hành và API đọc lịch sử lần lượt vào Bước 4 và 5.

## Bàn giao

Bước 3 nhận hợp đồng nhận việc, dời hạn, hoàn tất bước và kết thúc lượt. Ghi mã nhận việc và kết quả kiểm tra tiếp quản.

## Kết quả triển khai

Đã thêm `V10__journey_node_tasks.sql`, model `NodeTask`, `JourneyWorkerService` và job nền chung `JourneyRuntimeJobs`. Worker quét mặc định mỗi giây, lấy STARTER đến hạn bằng `FOR UPDATE SKIP LOCKED`, ghi lease 30 giây và dùng token để chặn kết quả đến trễ. Ghi transition, tiến độ và bước kế trong cùng giao dịch. Starter kết thúc graph sẽ giải phóng quyền hoạt động. Các task loại khác giữ trạng thái chờ cho Bước 3.

**Bằng chứng.** Hai smoke test tạm qua với JDK 21, MySQL/Redis thử và index ES riêng. Đã xác nhận hai Starter không nhận trùng, worker tiếp quản task hết hạn, token cũ bị từ chối và mỗi Starter kết thúc có đúng một transition. Đã dọn source test tạm theo quy ước repo. `mvn -o clean verify` qua sau khi dọn test.

**Chạy hai tiến trình.** Hai Spring Boot instance trên cổng 48085 và 48086 dùng chung MySQL 43306, Redis 46379 và index ES thử. Fixture scheduler tạo đúng một kỳ ở trạng thái FINALIZED. Task Starter có lease đã hết được xử lý tới DONE và có đúng một transition GRAPH_END. Ca này dùng task đã hết lease được dựng sẵn. Ca dừng tiến trình đang giữ lease và lỗi ES giữa các trang vẫn nằm trong ma trận nghiệm thu. Đã tắt hai tiến trình và dọn stack cùng index thử.
