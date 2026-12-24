# Phase 04 · Bước 2 — Campaign, wizard và API bản nháp

**Trạng thái — Đã triển khai backend và frontend.** [Plan Phase 04](../04-journey-editor-and-publishing.md) · [Hợp đồng graph](01-graph-contract-and-storage.md) · [Quy cách giao diện](../frontend-redesign-cdp.md#quy-cách-thị-giác)

## Mục tiêu và phạm vi

Người vận hành tạo hoặc chọn Campaign, tạo một Journey qua wizard năm bước, lưu bản nháp và mở lại qua URL. Bản nháp lưu đúng ID các Segment, múi giờ, Starter và vị trí node. Campaign dùng bảng `campaigns` hiện có. Bố cục danh sách và wizard tham chiếu nhóm ảnh Campaign Manager và wizard trong quy cách giao diện. Canvas tương tác thuộc [Bước 3](03-journey-canvas-and-node-forms.md), phát hành thuộc [Bước 4](04-preview-and-publish.md).

## Backend

### Tệp và phương thức

Các đường dẫn Java tính từ `src/main/java/com/example/cjoagent/layer/`.

| Tệp | Việc cần làm |
| --- | --- |
| `domain/model/Journey.java` | Record thông tin Journey và bản ghi bản nháp gồm graph, `revision`, thời điểm cập nhật. Dùng `UUID` cho Campaign và Journey. Tính cờ `hasDraft` và `hasPublished` từ metadata và dấu phát hành đã lưu. |
| `application/port/outbound/JourneyRepositoryPort.java`, `infrastructure/adapter/outbound/mysql/MySqlJourneyRepository.java` | Thêm `listByCampaign()`, `find()`, `lock()`, `insert()`, `advanceDraftRevision()`. `lock()` dùng `SELECT … FOR UPDATE` trên Journey. Tạo điều kiện tìm kiếm và sắp xếp từ allowlist, luôn thêm ID làm tiêu chí phụ để phân trang ổn định. |
| `application/service/JourneyDraftService.java` | Thêm `createFromWizard()`, `getDraft()`, `saveDraft()`, `openDraft()`. Dùng `JourneyGraphRepositoryPort` và `JourneyGraphValidator`. Khi lưu, kiểm tra graph chế độ `DRAFT` trên server. Khi mở từ cấu hình chạy, giữ node ID, cạnh và bố cục, giữ ID Segment đã chọn và bỏ metadata chỉ dành cho runtime, gồm snapshot biểu thức và bước gửi nguồn đã tính lúc phát hành. |
| `application/service/CampaignService.java`, `infrastructure/adapter/inbound/web/controller/CampaignController.java` | Thêm danh sách phân trang, tạo, đọc và sửa tên Campaign. Giữ `Campaign` dạng ID và tên. Mở rộng `CampaignAndPromptRepositoryPort` và `MySqlCampaignAndPromptRepository` cho các thao tác này, giữ chữ ký và hành vi `findCampaigns()` mà catalog PoC đang dùng. |
| `infrastructure/adapter/inbound/web/controller/JourneyController.java`, `infrastructure/adapter/inbound/web/support/JourneyGraphRequestReader.java` | Tạo API Journey. Tách logic đọc graph có kiểu nghiêm ngặt từ `JourneyGraphController.validateGraph()` sang reader dùng chung trong lớp web, gồm đường dẫn lỗi, timestamp ISO và discriminator `type`. Dùng DTO graph phẳng giống Bước 1, giữ metadata persistence ngoài response. |
| `infrastructure/adapter/inbound/web/handler/ApiExceptionHandler.java` | Ánh xạ Journey/Campaign vắng sang 404, revision cũ sang `409 DRAFT_REVISION_CONFLICT` với `currentRevision`, graph có lỗi ở chế độ `DRAFT` sang `422 JOURNEY_GRAPH_INVALID` với danh sách `issues`. Dùng `ProblemDetail` và `requestId` hiện có. |

### API và giao dịch

Tất cả route bên dưới có tiền tố `/api/v1`.

| Route | Hành vi |
| --- | --- |
| `GET /campaigns`, `POST /campaigns`, `GET/PUT /campaigns/{id}` | Danh sách tìm theo tên, sắp xếp tên, phân trang. Chi tiết trả ID và tên. Ghi tên đã trim, độ dài khớp schema. |
| `GET /campaigns/{id}/journeys` | Danh sách Journey theo Campaign, tìm theo tên, lọc theo chưa phát hành/đã phát hành, hiển thị cờ có bản nháp riêng, sắp xếp theo tên hoặc cập nhật gần nhất. |
| `POST /journeys` | Nhận `id` do form sinh một lần, một trong `campaignId` hoặc `newCampaign: { name }`, `name` và `graph`. Tạo Campaign mới nếu có yêu cầu, Journey và graph trong một transaction. Response 201 kèm `Location`, Journey và bản nháp đã lưu. Nếu mất phản hồi, UI tra bằng ID vừa dùng trước khi thử lại. |
| `GET /journeys/{id}`, `GET /journeys/{id}/draft` | Metadata Journey tách riêng để danh sách/chi tiết không phải tải graph. Graph bản nháp trả `{ journeyId, revision, graph, updatedAt }`. Bản nháp vắng trả mã lỗi riêng. |
| `POST /journeys/{id}/draft/open` | Nếu đã có bản nháp thì trả bản đó cùng revision hiện tại. Nếu chỉ có graph chạy thì sao chép sang DRAFT trong transaction có khóa Journey và giữ nguyên revision. Hai lần gọi song song nhận cùng bản nháp. |
| `PUT /journeys/{id}/draft` | Nhận `{ revision, graph }`. Khóa Journey, xác minh revision và bản nháp còn mở, validate, thay graph, tăng revision và ghi nhật ký cùng transaction. Trả dữ liệu đã lưu và `issues` cảnh báo. |

- Dùng danh sách trả `{ items, page, pageSize, totalItems }`, mặc định trang đầu 20 dòng, chặn kích thước trang vượt giới hạn và cột sort lạ. Thực hiện tìm/lọc trước phân trang.
- Migration `V8__journey_audit_log.sql` tạo bảng audit tối thiểu `audit_log`. Lưu hành động, Journey ID, revision hoặc dấu phát hành, `requestId` và thời điểm. Nhật ký ghi trạng thái trong transaction của thao tác tạo/lưu/mở hoặc phát hành. Log console tiếp tục phục vụ đối chiếu kỹ thuật.
- Lưu bản nháp chưa hoàn chỉnh khi validator chỉ trả cảnh báo. Lỗi cấu trúc chặn ghi. Chạy truy vấn danh mục và lưu MySQL trong một transaction. Bước này chưa cần gọi Elasticsearch.
- Wizard tạo đúng một Starter. Đổi kiểu lịch khi chỉnh sửa giữ ID, vị trí và cạnh `NEXT` của Starter. Cấu hình lịch chỉ nằm trên Starter. `graph.timeZone` dùng chung cho các ngày giờ trong Journey.
- Thêm phép đổi giờ nhập theo múi giờ Journey ở backend, dùng `JourneyTimeService.resolveLocalTime()` và API `POST /journey-graphs/resolve-time` nhận `{ timeZone, localDateTime, offset? }`. Dùng `ZoneRules.getValidOffsets()`: thời điểm không tồn tại báo lỗi, thời điểm có hai offset yêu cầu người dùng chọn. Trả ISO UTC. Giữ thời điểm rõ ràng ở cả wizard và drawer, tránh dựa vào múi giờ trình duyệt.

### Hợp đồng API cho frontend

- Danh sách nhận `q`, `page` bắt đầu từ 1 và `pageSize` từ 1 đến 100. Campaign nhận `sort=name_asc|name_desc`. Journey nhận `sort=updated_desc|name_asc|name_desc` và `published=true|false`; bỏ `published` để xem cả hai nhóm.
- Metadata Journey trả `id`, `campaignId`, `name`, `status`, `hasDraft`, `hasPublished`, `draftRevision`, `createdAt`, `updatedAt`, `publishedAt`. Tạo Journey trả `{ journey, draft, issues }`. Tạo trùng ID trả `409 JOURNEY_ID_EXISTS`; frontend đọc lại theo ID để phục hồi sau khi mất phản hồi.
- API bản nháp trả graph phẳng theo Bước 1 và danh sách `issues`. Revision bắt đầu từ 1 sau khi tạo. Mỗi lần lưu và mỗi lần phát hành tăng 1. Mở bản nháp, kể cả tạo mới từ bản đã phát hành, không tăng revision (người dùng chốt ngày 23/12/2026).
- `POST /api/v1/journey-graphs/resolve-time` trả `{ utcIso, offset }`. Giờ bị lặp trả `422 LOCAL_TIME_AMBIGUOUS` với `availableOffsets`, giờ bị bỏ qua do đổi DST trả `422 LOCAL_TIME_NOT_FOUND`. Timestamp trả về dưới dạng chuỗi ISO UTC.

## Frontend

| Tệp hoặc route | Việc cần làm |
| --- | --- |
| `src/app/(admin)/campaigns/page.tsx`, `campaigns/[id]/page.tsx` | Danh sách Campaign và chi tiết Campaign có danh sách Journey. Dùng `AdminPage` và `Pagination`. Thanh công cụ có tìm kiếm, lọc phù hợp và sắp xếp trên toàn tập dữ liệu qua API. Giữ tham số tìm/trang ở URL. |
| `src/app/(admin)/journeys/new/page.tsx`, `journeys/[id]/page.tsx` | Wizard tạo mới và trang mở lại bản nháp. Cho truyền Campaign đã chọn từ trang chi tiết. Trang Journey dùng làm điểm vào editor ở Bước 3; trong Bước 2 hiển thị tóm tắt và thao tác đang hoạt động. |
| `src/components/journeys/JourneyWizard.tsx`, `JourneyScheduleFields.tsx` | Dùng `FlowSteps`, React Hook Form và Zod theo từng bước, giữ dữ liệu khi Quay lại. `JourneyScheduleFields` là biểu mẫu dùng lại trong drawer Starter. Hỗ trợ lịch một lần, danh sách lịch lặp, mốc kết thúc và chọn múi giờ. |
| `src/lib/api/journeys.ts`, `src/lib/journeyTime.ts` | Thêm API client dựa trên `apiRequest` và các kiểu graph Bước 1. Dùng TanStack Query cho danh sách, chi tiết và mutation. Hiển thị UTC ở múi giờ Journey bằng `Intl.DateTimeFormat`; gọi API đổi giờ nhập. Dùng cùng kiểu CJO giữa wizard, trang chi tiết và canvas. |
| `src/components/admin/navigation.ts` | Thêm nhóm **Chiến dịch** và mục Campaign khi route đã sẵn sàng. |

- **Campaign** chọn bản có sẵn hoặc nhập tên Campaign mới. **Journey** đặt tên. **Segment** là danh sách checkbox có tìm kiếm và tóm tắt các mục đã chọn. **Lịch** chọn SCHEDULED/RECURRING, hiện rõ múi giờ. **Xem lại** hiển thị Campaign, Journey, danh sách Segment và lịch, rồi lưu bản nháp. Trên desktop để tóm tắt bên phải vùng nhập, tablet xếp dọc.
- Wizard chuyển bước khi phần đang nhập hợp lệ. **Lưu bản nháp** giữ khả năng lưu dữ liệu còn thiếu mà API chấp nhận. Tách lỗi field khỏi lỗi tải dữ liệu; giữ dữ liệu khi POST/PUT thất bại và hiển thị lỗi trong form. Vô hiệu gửi lặp khi đang lưu. Sau khi tạo, chuyển tới URL Journey từ response.
- Khi nhận 409 từ thao tác lưu, giữ nguyên graph và dữ liệu đang gõ ở local. Hiển thị lựa chọn tải bản mới để đối chiếu và yêu cầu xác nhận trước khi bỏ sửa đổi. Không cập nhật revision mới rồi tự ghi đè. Cập nhật query cache dựa vào response thành công và làm mới danh sách liên quan.

## Thứ tự và nghiệm thu

1. Làm port, adapter, phân trang API và giao dịch lưu. Chạy regression API PoC sau khi tách reader graph.
2. Nối Campaign list, Journey list, wizard và trang mở lại. Kiểm tra ngoài múi giờ máy tính.
3. Nghiệm thu trên MySQL thử bằng hai tab cùng revision, hai lần mở bản nháp đồng thời, lỗi ghi giữa transaction, POST mất phản hồi và validate graph chưa hoàn chỉnh. Kiểm tra dữ liệu PoC và payload `ProblemDetail`. Chạy `mvn verify`, frontend format, typecheck và build.
4. Thử desktop/tablet, phân trang sau khi đổi lọc, wizard quay lại vẫn giữ dữ liệu, giờ Journey khác giờ máy tính, mở URL trực tiếp và tải lại. Bàn giao route editor, model bản nháp, hành vi xung đột và `JourneyScheduleFields` cho Bước 3.

## Kết quả backend

- Flyway đã áp dụng V8 trên MySQL thử `cjo_phase02_phase04_draft`. `mvn verify` với JDK 21 đạt 26 ca, 5 ca opt-in bỏ qua theo cấu hình của lượt chạy.
- Bốn ca MySQL mới xác minh tạo và phục hồi Journey theo UUID, tìm/lọc Campaign và Journey, hai request cùng lưu revision chỉ một request thành công, hai request mở từ bản đã phát hành chỉ tạo một bản nháp và lỗi audit rollback dữ liệu đã ghi trong giao dịch.
- Kiểm thử API xác minh chuỗi UTC, giờ bị thiếu/bị lặp do DST, mã lỗi và các offset để UI cho chọn. Luồng AI PoC vẫn qua kiểm thử.

## Kết quả frontend

| Trang | Chức năng đã triển khai |
| --- | --- |
| `/campaigns` | Danh sách Campaign, tạo mới, tìm theo tên, sắp xếp và phân trang. |
| `/campaigns/[id]` | Xem và đổi tên Campaign. Danh sách Journey có tìm kiếm, lọc đã/chưa phát hành, sắp xếp và phân trang. |
| `/journeys/new` | Wizard Campaign → Journey → Segment → Lịch → Xem lại. Chọn Campaign cũ hoặc tạo mới, chọn nhiều Segment, cấu hình lịch một lần/định kỳ theo múi giờ Journey và lưu bản nháp. |
| `/journeys/[id]` | Xem Journey và bản nháp theo URL, mở bản nháp, sửa lịch Starter và lưu theo revision. Khi API báo 409, giao diện giữ dữ liệu đang sửa và cho tải bản mới để đối chiếu. |

## Phạm vi đã kiểm chứng

- Frontend đã qua `format:check`, `typecheck` và production build. Bốn route ở trên trả HTTP 200 với bản production chạy local.
- Qua proxy `/api` của Next.js và MySQL thử đã xác minh tạo/đổi tên/tìm Campaign, phân trang, lọc Journey, tạo Journey với Campaign cũ hoặc tạo Campaign và Journey cùng lúc, lưu hai Segment và Starter, đổi sang lịch lặp giữ ID Starter, chuyển giờ UTC, chặn revision cũ và mở lại bản nháp đúng revision.
- Ca smoke MySQL và ca thử DST riêng của Bước 2 đã chạy ở lượt backend trước và được dọn theo yêu cầu. Giữ bộ kiểm thử có sẵn và cập nhật cách khởi tạo controller trong test Bước 1. Sau khi dọn, `mvn verify` đạt 19 ca, 7 ca opt-in bỏ qua trong lượt này.
- Kiểm tra route và API được thực hiện qua HTTP. Lượt này chưa kiểm tra thao tác trên trình duyệt, bố cục tablet hay hành vi focus bằng bàn phím.

## Phạm vi còn lại

Bước 3 bổ sung canvas kéo thả, biểu mẫu cho các node và nối nhánh. Bước 4 bổ sung preview đối tượng/nội dung gửi, phát hành và màn chỉ đọc. Phase 05 phụ trách scheduler, ghi danh và runtime. Gửi Email/ZNS thật thuộc Phase 06.
