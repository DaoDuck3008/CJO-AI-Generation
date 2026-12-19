# Phase 05 · Bước 5 — Theo dõi và nghiệm thu

**Trạng thái — Đã triển khai, còn ca nghiệm thu.** [Phase 05](../05-journey-runtime.md) · [Thiết kế frontend](../frontend-redesign-cdp.md)

## Mục tiêu và điểm nối với repo

Cho người vận hành đọc kỳ, node và lịch sử từng khách từ JourneyDetail và màn published. Dữ liệu thử dùng seed và adapter giả lập.

## Backend, frontend và thứ tự triển khai

1. Từ Journey Detail và màn published, mở lịch sử các kỳ theo mốc, dấu publish và trạng thái. Từ kỳ vào canvas chỉ đọc và danh sách khách. Panel node hiển thị đang chờ/đã qua/lỗi. Panel khách hiện tiến độ, giờ đến hạn, lý do rẽ nhánh, các lần gửi và sự kiện. Nút runtime dùng hành động khả dụng từ API và modal xác nhận hiện có.
2. Định nghĩa số liệu trước khi vẽ. Đếm riêng hồ sơ khớp, ghi danh, bỏ qua, kết thúc, lỗi và còn hoạt động. Đếm lần gửi theo operation/attempt phù hợp từng trường hiển thị. API lọc/sắp xếp trước phân trang và có thứ tự ổn định. Dùng `ProblemDetail`, trạng thái tải/rỗng/lỗi và mã tra cứu. Hiện rõ kết quả mô phỏng.
3. Đo độ sâu queue, tuổi task quá hạn có thể chạy, số lease hết hạn, lỗi ES và gửi chưa rõ. Dùng ID tương quan trong log, giữ người nhận và nội dung gửi thô ngoài log. Kiểm tra health để biết MySQL/Redis/ES nào chưa sẵn sàng.

## Ma trận nghiệm thu

4. Nghiệm thu qua UI hai kịch bản. **Bảo dưỡng** chạy một lần, Email → chờ thời lượng → xác nhận nghiệp vụ → ZNS dự phòng. **Tư vấn** chạy định kỳ, Email → chờ đến mốc → kiểm tra click → ZNS dự phòng. Thêm graph CHECK_CONDITION để đủ tám node. Trong hai kịch bản, tạo tương tác trước khi bỏ qua chờ cho một khách và để khách kia theo nhánh còn lại.
5. Chạy hai tiến trình dùng chung MySQL, Redis và ES thử. Dừng một tiến trình khi giữ khóa quét và khi giữ quyền task. Đối chiếu tính duy nhất, phục hồi, số liệu, tình huống chưa rõ và tất cả cuộc đua ở Bước 4. Chạy Maven verify bằng JDK 21, kiểm tra format/typecheck/build frontend và thao tác desktop/tablet bằng bàn phím. Theo quy ước repo, chạy ca backend tạm rồi dọn file, ghi số ca đã chạy và kiểm tra lại build.

## Bằng chứng cần lưu

Ghi môi trường, URL, ID Journey/publication/run, số liệu DB/API, ảnh hoặc thao tác UI, lỗi có chủ đích và kết quả hồi phục. Trước khi đóng phase, xác nhận các ca chưa nghiệm thu UI từ Phase 04 nếu chúng ảnh hưởng luồng published. Bàn giao hợp đồng adapter, trạng thái đối soát và sự kiện cho Phase 06.

## API đọc và tệp backend

Tiền tố `/api/v1/journeys/{id}`. Danh sách nhận bộ lọc trước phân trang, sắp theo mốc và có ID làm tiêu chí phụ.

| Route | Dữ liệu |
| --- | --- |
| `GET /runs` | Danh sách kỳ, dấu publish, mốc, trạng thái, lý do và tổng hồ sơ khớp/ghi danh/bỏ qua. Lọc theo trạng thái và khoảng ngày. |
| `GET /runs/{runId}` | Tổng hợp trạng thái khách và số liệu theo node, gồm số đang chờ, đi qua, lỗi và trạng thái gửi. Giữ riêng operation và attempt. |
| `GET /runs/{runId}/graph` | Graph chỉ đọc từ snapshot được ghim vào kỳ, dùng được sau khi phát hành lại. |
| `GET /runs/{runId}/enrollments` | Danh sách khách với trạng thái, bước hiện hành, hạn chờ và lý do kết thúc. Lọc theo node/trạng thái và tìm theo ID hồ sơ. |
| `GET /runs/{runId}/enrollments/{enrollmentId}` | Timeline bước, quyết định nhánh, sự kiện, yêu cầu gửi/lần thử và quyền bỏ qua chờ. |

**Thêm** `JourneyRunQueryService.java`, `JourneyRunQueryPort.java`, `MySqlJourneyRunQueryRepository.java` và `JourneyRunController.java` theo lớp hiện có. Dùng read model riêng cho summary, node metrics và timeline. Thêm health và metrics runtime qua Actuator, kiểm tra dependency trước khi thêm và giữ endpoint quản trị local. Truy vấn từ bảng các bước trước, đo truy vấn với dữ liệu mẫu trước khi thêm chỉ mục mới.

## Màn hình và tệp frontend

| Màn hình | File dự kiến và thao tác |
| --- | --- |
| Lịch sử kỳ | **Thêm** `src/app/(admin)/journeys/[id]/runs/page.tsx` và `JourneyRunList.tsx`. Lọc kỳ, xem mốc dự kiến, trạng thái, lý do, số khách và mở chi tiết. |
| Chi tiết kỳ | **Thêm** `src/app/(admin)/journeys/[id]/runs/[runId]/page.tsx` và `JourneyRunDetail.tsx`. Canvas chỉ đọc dùng lại `JourneyCanvas.tsx`, node có số liệu và drawer. Bảng khách lọc theo node/trạng thái. |
| Chi tiết khách | **Thêm** `JourneyEnrollmentDrawer.tsx`. Timeline từng bước, nút bỏ qua chờ và form tạo sự kiện trong chế độ giả lập. Tải lại dữ liệu sau thao tác, xử lý trạng thái cũ với 409. |
| Điểm vào | **Sửa** `JourneyDetail.tsx`, `JourneyPublication.tsx` để mở lịch sử kỳ. **Mở rộng** `src/lib/api/journeyRuntime.ts` cho API đọc và event thử. |

Các component đặt dưới `frontend/src/components/journeys/`. Kiểm tra route sau reload, focus drawer, đọc bằng bàn phím, desktop và tablet. Hiển thị loading, rỗng, lỗi và thử lại theo mẫu hiện có.

### Nguồn dữ liệu và cách đọc màn hình

| Phần hiển thị | Dữ liệu và ý nghĩa |
| --- | --- |
| Dòng kỳ | `journey_runs` cung cấp mốc dự kiến và trạng thái. `run_segment_matches` của lần đánh giá đã chốt cung cấp số khớp, ghi danh và bỏ qua. Kỳ đang đọc PIT hiển thị đang đánh giá, số trang tạm chưa được công bố. |
| Thẻ khách | `enrollments` cho biết lượt đang hoạt động, hoàn tất, lỗi hay bị dừng. `node_tasks` cung cấp node hiện tại và hạn chạy. |
| Số liệu trên canvas | `node_tasks` và `node_transitions` cho biết khách còn chờ, đã qua node hoặc lỗi. Ghim canvas vào `journey_publications` để nhãn và cạnh luôn đúng với kỳ đang xem. |
| Timeline gửi | `send_operations` đếm yêu cầu nghiệp vụ, `send_attempts` cho biết số lần gọi adapter và phản hồi từng lần. Dùng sự kiện giao tin để thể hiện kết quả giao riêng. |
| Timeline tương tác | `journey_events` hiển thị click/xác nhận. Transition của CHECK trỏ tới sự kiện đã được dùng khi ra quyết định, giúp hiểu vì sao một event đến trễ vẫn thấy trong timeline nhưng nhánh đã đi từ trước. |

### Luồng thao tác nghiệm thu

1. Mở Journey đã phát hành → **Lịch sử kỳ** → kỳ 09:00. Đối chiếu tỷ lệ ghi danh và lý do bỏ qua với bảng khách.
2. Chọn node WAIT trên canvas để lọc khách đang chờ. Mở drawer của A, tạo click giả lập cho đúng Email rồi bấm **Bỏ qua thời gian chờ**. Refresh timeline và kiểm tra A đi nhánh Đúng.
3. Mở B trong cùng kỳ. Cho B hết hạn khi chưa có click, kiểm tra nhánh Sai và yêu cầu ZNS giả lập. Đối chiếu lần gửi, giao tin và tương tác ở các mục riêng.
4. Đóng ghi danh, hoàn thành các lượt và phát hành lại với graph sửa đổi. Mở lại URL kỳ 09:00 để kiểm tra canvas, danh sách khách và timeline vẫn phản ánh lần phát hành cũ.

## Bàn giao

Phase 06 nhận hợp đồng adapter gửi, đối soát và sự kiện. Ghi môi trường, ca đã chạy và ca chưa xác minh.

## Kết quả triển khai

Đã thêm API đọc kỳ, graph theo snapshot, khách và timeline. UI mở lịch sử từ Journey hoặc cấu hình đã phát hành; canvas gắn số đang chờ, đã qua và lỗi theo node, drawer hiển thị bước, yêu cầu gửi, attempt và sự kiện riêng. Health kiểm MySQL, Redis và Elasticsearch qua Actuator. Metrics có queue pending, overdue, lease hết hạn, gửi chưa rõ và khách thất bại.

**Bằng chứng.** Backend smoke chạy bằng JDK 21 trên MySQL 43306 và index ES riêng. MockMvc đọc graph và timeline đúng sự kiện. Hai tiến trình dùng chung MySQL/Redis đã kiểm ở Bước 1–2. Frontend typecheck và production build đã qua. Kiểm tra format áp dụng trên các file đổi; script toàn repo hiện báo các file cũ chưa chuẩn hóa line endings. Không có Email/ZNS thật trong lượt này.

**Kiểm tra trình duyệt.** Đã mở lịch sử kỳ trên frontend thử 48086 thông qua proxy tới backend 48085, vào canvas kỳ có hai khách hoàn tất và ZNS có một khách đi qua. Dùng Enter để mở drawer khách, xác minh nhánh Đúng có ID sự kiện xác nhận, dùng Escape để đóng. Kiểm tra tablet và các ca điều khiển qua UI vẫn thuộc ma trận còn lại. Health qua HTTP trả UP. Đã dọn hai tiến trình và tài nguyên thử.
