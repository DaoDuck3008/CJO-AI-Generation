# Phase 04 · Bước 4 — Xem trước và phát hành cấu hình chạy

**Trạng thái — Đề xuất, triển khai sau Bước 3.** [Plan Phase 04](../04-journey-editor-and-publishing.md) · [Schema MySQL](../../mysql-schema.md) · [Canvas](03-journey-canvas-and-node-forms.md)

## Mục tiêu

Người vận hành xem trước đối tượng, lịch, Email/ZNS và lỗi graph theo đúng bản nháp đã lưu. **Phát hành** kiểm tra lại và thay đúng một cấu hình chạy. Màn chỉ đọc mở được cấu hình hiện hành. Ghi danh, ngừng ghi danh, giải phóng lượt cũ và gửi thật lần lượt thuộc Phase 05 và Phase 06.

## Backend

### Preview và API

Tất cả route bên dưới có tiền tố `/api/v1/journeys/{id}`.

| Route và phương thức | Việc cần làm |
| --- | --- |
| `POST /preview/audience` · `JourneyPreviewService.previewAudience()` | Nhận `revision`, cursor và limit. Đọc các Segment đã chọn, kiểm tra kiểu biểu thức và gửi một truy vấn OR các nhóm Segment tới ES. Giữ chế độ Tất cả/Bất kỳ bên trong từng nhóm. Mỗi hồ sơ xuất hiện một lần theo `profile_id`. Trả trang và tổng số khớp đầy đủ. |
| `POST /preview/message` · `JourneyPreviewService.previewMessage()` | Nhận `revision`, `nodeId` và `externalId` của hồ sơ mẫu. Đọc template theo bộ ID mẫu, phiên bản và kết nối đã lưu trên node. Dùng lại nội dung render và lỗi biến của `ChannelResources`. |
| `POST /publish` · `JourneyPublishService.publish()` | Nhận `revision`; thực hiện kiểm tra và ghi cấu hình chạy theo giao dịch bên dưới. Trả dấu phát hành, thời điểm và đường dẫn cấu hình hiện hành. Dùng cùng `JourneyGraphValidator` chế độ `PUBLISH`. |
| `GET /published` · `JourneyPublishService.getPublished()` | Trả cấu hình chạy hiện hành, dấu/thời điểm phát hành, Segment snapshot và graph nhận từ kho `PUBLISHED`. Trả 404 riêng khi Journey chưa phát hành. |

Các file chính tính từ `src/main/java/com/example/cjoagent/layer/`:

- Thêm `application/service/JourneyPreviewService.java`, `JourneyPublishService.java` và `infrastructure/adapter/inbound/web/controller/JourneyPublicationController.java`. Tái sử dụng API lịch Bước 3. Kiểm tra revision trên mỗi request preview và publish. `409` khi graph đã đổi, `422` khi dữ liệu không hợp lệ hoặc không khớp hồ sơ, `503` khi ES không sẵn sàng. Trả `ProblemDetail` và issue có `nodeId`/nhánh khi có.
- Mở rộng `ProfileIndex` và `ElasticProfileIndex` để tìm hợp tuyển Segment bằng `bool.should` và `minimum_should_match = 1`. Tách việc dựng query từng Segment từ `ElasticProfileIndex.match()` để dùng chung, giữ hành vi tìm một Segment. Preview dùng `profile_id` để sắp xếp/`search_after`, kèm tổng số chính xác. Trả dấu tính từ revision và biểu thức Segment chuẩn hóa kèm cursor. Request trang sau mang dấu đó; đổi revision hoặc biểu thức thì reset cursor và đọc lại. Trong lần kiểm tra phát hành chỉ cần truy vấn tồn tại một hồ sơ. Từ chối kết quả timeout hoặc shard lỗi. Dành PIT và chốt danh sách trọn kỳ cho Phase 05.
- Tách phần render mẫu trong `ChannelResources.preview()` thành đường dùng chung với `previewStoredTemplate(templateId, version, externalId)`. Đọc đúng phiên bản qua `template(id, version)`. Giữ ánh xạ, format ngày và thoát giá trị HTML hiện có. Hợp đồng preview thư viện tài nguyên tiếp tục phục vụ nội dung đang soạn.
- Thêm `clearDraftGraph()` vào `JourneyGraphRepositoryPort` và adapter để dọn cạnh trước node rồi xóa metadata DRAFT trong giao dịch phát hành. Mở rộng `MySqlJourneyRepository` với cập nhật dấu thời điểm phát hành, trạng thái và revision. Dùng bảng `audit_log` từ Bước 2 để ghi Journey ID, dấu phát hành, `requestId` và thời điểm trong cùng transaction.

### Giao dịch phát hành

1. Đọc graph bản nháp, revision, dấu phát hành hiện hành và biểu thức của từng Segment. Kiểm tra cấu trúc, nguồn tương tác, template và connector được tham chiếu. Chuẩn bị graph có ID nguồn suy ra từ validator. Kiểm tra tồn tại hồ sơ khớp trong ES bằng đúng tập biểu thức này, ngoài giao dịch ghi.
2. Trong transaction ngắn, khóa dòng Journey. So lại revision và dấu phát hành. Khóa/đọc lại các dòng Segment và kết nối liên quan theo thứ tự ID ổn định, so với dữ liệu đã dùng khi kiểm tra. Nếu có thay đổi ảnh hưởng kết quả, trả 409, giữ bản nháp và cấu hình chạy cũ. Các phiên bản mẫu đã được ghim theo ID và version; kiểm tra lại rằng phiên bản đó vẫn đọc được.
3. Kiểm tra điều kiện vận hành trong cùng vùng khóa. Phase 04 chưa có scheduler ghi danh, kiểm chứng hợp đồng chặn qua ca kiểm thử giả lập trạng thái. Phase 05 nối kiểm tra ghi danh đã đóng, lượt cũ đã kết thúc và quyền thực thi đã thu hồi vào cùng khóa Journey. API phải trả xung đột nếu điều kiện này không thỏa.
4. Thay graph `PUBLISHED` cùng lịch, snapshot biểu thức, tham chiếu template và nguồn gửi. Đóng graph `DRAFT`, tăng revision, gán dấu phát hành mới và ghi audit. Lỗi ở bất kỳ thao tác ghi nào rollback cả giao dịch. **Chỉnh sửa** sau đó gọi `openDraft()` Bước 2 để tạo lại bản nháp từ cấu hình đang phát hành.

## Frontend

- Thêm `src/components/journeys/editor/JourneyPreviewDrawer.tsx` gồm **Đối tượng**, **Lịch**, **Nội dung gửi**. Preview dựa trên revision đã lưu. Khi có thay đổi chưa lưu, cho **Lưu và xem trước**. Đối tượng có danh sách và phân trang, reset cursor khi revision/biểu thức thay đổi. Lịch gọi dịch vụ Bước 3. Nội dung cho chọn node gửi và hồ sơ mẫu. Dùng các primitive hiển thị Email/ZNS từ `TemplatePreview.tsx`; giữ iframe cách ly, lỗi biến tại vị trí thích hợp và nhãn **Giả lập**.
- Thêm `PublishJourneyDialog.tsx` để xác nhận hành động. Sau khi lưu bản nháp và kiểm tra graph, cho người dùng bấm **Phát hành**. Khóa nút khi request đang chạy. Nếu mất phản hồi, tải lại trạng thái Journey và dấu phát hành trước khi cho thử lại. 422 đưa focus về lỗi node hoặc panel đối tượng. 409 hiển thị lý do và giữ dữ liệu đang chỉnh. 503 có nút kiểm tra lại. Thành công tải lại trạng thái Journey và mở cấu hình đã phát hành.
- Thêm `src/app/(admin)/journeys/[id]/published/page.tsx` và `JourneyPublishedView.tsx`. Dùng lại canvas ở chế độ chỉ đọc, ẩn cổng thao tác, hiển thị dấu/thời điểm phát hành và tài nguyên đã chọn. Hành động **Chỉnh sửa** mở bản nháp qua API Bước 2. Mở được link chi tiết sau khi reload.

## Nghiệm thu

- Nạp hai Segment chồng lấn, xác nhận tổng số và các trang không lặp ID. Thử ES lỗi, trả shard lỗi, kết quả rỗng và retry sau khi phục hồi. Các ca lỗi giữ graph chạy và bản nháp.
- Ghim một bản template, chỉnh template hiện hành rồi kiểm tra preview và phát hành vẫn dùng bản đã ghim. Thử hai tab, thay đổi Segment trong lúc ES đang kiểm tra, lỗi ghi audit và kiểm tra nguồn tương tác được lưu đúng. Dùng DB thử và adapter ES lỗi có kiểm soát để kiểm chứng transaction.
- Phát hành lần đầu, mở lại bản chỉ đọc, tạo bản nháp mới, thay cấu hình khi đủ điều kiện. Kiểm tra mỗi Journey chỉ có một graph PUBLISHED và API đọc trả đúng dấu mới. Chạy `mvn verify`, smoke MySQL/ES và frontend format, typecheck, build. Kiểm tra ba tab preview và màn chỉ đọc trên desktop/tablet.
