# Phase 04 · Bước 1 — Graph, hợp đồng node và lưu trữ

**Trạng thái — Hoàn thành.** Đây là plan giao việc cho Bước 1. [Plan tổng thể Phase 04](../04-journey-editor-and-publishing.md) · [Schema MySQL](../../mysql-schema.md#phase-04--editor-và-phát-hành) · [Hướng dẫn giao diện](../../skills/cjo-frontend-design/SKILL.md)

## Mục tiêu và điểm nối với repo

Bước 1 bàn giao một hợp đồng graph dùng chung giữa Spring Boot và Next.js, bảng MySQL lưu được graph, validator kiểm tra hai chế độ và API kiểm tra graph chưa lưu. Bước 2 nối hợp đồng vào wizard và API bản nháp có `revision`. Bước 3 dựng canvas tương tác và biểu mẫu. Bước 4 nối preview, điều kiện phát hành và thao tác thay cấu hình chạy.

- Backend đã có tám loại node trong `ActivationNodeType`. Luồng PoC vẫn xử lý `activations` và `activation_nodes` với `previousId` / `previousCheck`. Giữ luồng đó hoạt động song song để Phase 07 có thể chuyển đề xuất AI vào editor bằng adapter riêng.
- Frontend hiện tổ chức UI dưới `src/components` và client dưới `src/lib/api`. Dùng cơ cấu đang có để Bước 2 và 3 ghép vào cùng shell quản trị.
- Mỗi Journey có tối đa một bản nháp và một cấu hình chạy. Lưu lịch sử xử lý theo lượt ở Phase 05. Phiên bản mẫu Email/ZNS vẫn được tham chiếu theo hợp đồng Phase 03.

## Backend

### 1. Schema và lưu trữ

Thêm `src/main/resources/db/migration/V7__journey_graph.sql` sau V6 hiện có. Nếu số migration đã thay đổi khi triển khai, dùng số trống kế tiếp.

| Bảng | Cột và bất biến chính |
| --- | --- |
| `journeys` | `id CHAR(36)`, `campaign_id` FK tới `campaigns.id`, `name`, trạng thái vận hành, thông tin thời điểm tạo/cập nhật. Lưu `draft_revision`, metadata bản nháp (múi giờ, ID Segment được chọn), metadata cấu hình chạy (múi giờ, snapshot biểu thức Segment) và dấu/thời điểm phát hành. Metadata có thể nằm trong hai cột JSON riêng. Metadata vắng biểu thị graph tương ứng chưa có. Giữ `draft_revision` tăng trên cùng Journey qua các lần mở lại. Thêm chỉ mục theo campaign và trạng thái. |
| `journey_nodes` | PK `(journey_id, graph_kind, node_id)`. `graph_kind` nhận `DRAFT` hoặc `PUBLISHED`. Lưu `type`, `label`, tọa độ `x`/`y` và `configuration JSON`. Lịch nằm trong cấu hình node Starter, wizard và canvas dùng cùng dữ liệu. |
| `journey_edges` | PK `(journey_id, graph_kind, source_node_id, branch_key)`. Hai FK ghép cùng `journey_id` và `graph_kind` trỏ vào bảng node. Cạnh có `target_node_id` hoặc `terminal=true` với đích rỗng. Dùng CHECK constraint cho hai trạng thái lưu được. Cổng chưa thiết lập tương ứng với việc chưa có dòng cạnh. |

Dùng UUID cho Journey và node, giữ `nodeId` khi sao chép giữa hai graph. Dùng `branchKey` ổn định cho mỗi cạnh đi ra. Đặt tên nhánh, đổi thứ tự và di chuyển node giữ nguyên ID. Thao tác lưu graph kiểm tra toàn bộ payload trước khi ghi. Ghi node và cạnh trong cùng transaction của thao tác lưu, xóa cạnh trước node và thêm node trước cạnh. Khi đọc, thứ tự nhánh lấy từ cấu hình `CHECK_CONDITION`, còn cạnh được đối chiếu bằng ID.

### 2. Model và tệp chính

Các đường dẫn Java bên dưới tính từ `src/main/java/com/example/cjoagent/layer/`.

| Tệp | Việc cần làm |
| --- | --- |
| `domain/model/JourneyGraph.java` | Tạo record cho graph, node, cạnh và vị trí. Tái sử dụng `ActivationNodeType` / `ActivationNodeCategory`. Thêm cấu hình có kiểu theo từng node trong `domain/model/JourneyNodeConfig.java` và dùng kiểu node làm discriminator duy nhất khi đọc JSON. |
| `domain/model/JourneyGraphValidation.java` | Định nghĩa `DRAFT`, `PUBLISH`, danh sách `issues` và `interactionSources` theo node ID. Issue mang `code`, `message`, `severity`, cùng `nodeId`, `branchKey` hoặc `path` nếu xác định được. |
| `application/validation/JourneyGraphValidator.java` | Viết `validate(graph, mode)` và tách theo ba nhóm kiểm tra bên dưới. Lập index node ID, cạnh vào và cạnh ra một lần. Duyệt graph có thứ tự xác định để danh sách lỗi ổn định. |
| `application/port/outbound/JourneyGraphRepositoryPort.java` | Thêm `findGraph(journeyId, kind)` và `replaceGraph(journeyId, kind, graph)` cho thao tác lưu ở Bước 2/4. Phần khởi tạo Journey và so khớp revision nằm trong service của Bước 2. |
| `infrastructure/adapter/outbound/mysql/MySqlJourneyGraphRepository.java` | Dùng `NamedParameterJdbcTemplate` và `ObjectMapper` theo cách của `MySqlCjoDraftRepository`. Round-trip vị trí, cấu hình, cổng kết thúc và ID nhánh. Bước 1 chứng minh đường ghi/đọc bằng smoke test MySQL; Bước 2 gọi qua API lưu thật. |
| `infrastructure/adapter/inbound/web/controller/JourneyGraphController.java` | Thêm `validateGraph(request)` tại `POST /api/v1/journey-graphs/validate`. Nhận graph đang chỉnh và chế độ. Gọi cùng validator mà Bước 2/4 sẽ dùng phía server. DTO sai dạng đi qua `ApiExceptionHandler` và `ProblemDetail` hiện có. |

**Điều chỉnh phương thức hiện có.** Tách quy tắc kiểu và toán tử trong `SegmentService.encode()` sang `application/validation/ProfileConditionValidator.java`. Đầu vào gồm `SegmentFilter` và tập `CdpField` tra theo ID. `SegmentService.save()` và `preview()` gọi bộ kiểm tra mới với cùng hành vi và đường dẫn lỗi hiện tại. `JourneyGraphValidator` dùng lại nó cho biểu thức của từng nhánh, gắn thêm `nodeId` và `branchKey` khi trả lỗi. Đọc danh mục field một lần mỗi lần chạy validate. Với tài nguyên gửi, dùng `ChannelResourceService.connection(id)` và `template(id, version)` để kiểm tra đúng bản mẫu được chọn; lấy Segment theo `SegmentService.get(id)`. Giữ nguyên `CjoPreviewMapper.orderedNodes()`, `validateChildren()`, `CjoDraftService.confirm()`, DTO và API PoC ở bước này.

### 3. Hợp đồng graph

- Graph mang `timeZone` (IANA, mặc định `Asia/Ho_Chi_Minh`), `segmentIds`, `nodes` và `edges`. Node có `id`, `type`, `label`, `position: { x, y }` và `configuration`. Cạnh có `sourceNodeId`, `branchKey`, `targetNodeId` và `terminal`. Một nhánh kết thúc có `terminal: true` và `targetNodeId: null`; một nhánh chưa cấu hình không có cạnh.
- Cổng ra node thường dùng `NEXT`; node thường không nối tiếp được xem là bước cuối. `CHECK_INTERACTION` dùng `TRUE` và `FALSE`. `CHECK_CONDITION` dùng UUID của nhánh đã khai báo và cổng mặc định `NOT_MATCHING`. Thứ tự phần tử trong `paths` là thứ tự ưu tiên duy nhất.
- Tài nguyên Phase 03 vẫn dùng ID số. Thời điểm tuyệt đối dùng chuỗi ISO có offset và chuẩn hóa UTC khi lưu. Với lịch lặp, giữ múi giờ IANA để bảo toàn ý nghĩa giờ địa phương. Kiểm tra giá trị lịch ở bước này, giao việc sinh kỳ và tính hạn chờ cho các bước sở hữu.

| Node | Trường cấu hình và kiểm tra |
| --- | --- |
| `SCHEDULED` | `startAt` là một thời điểm bắt đầu. |
| `RECURRING` | `schedules[]` gồm `startAt` và `frequency` (`DAILY`, `WEEKLY`, `MONTHLY`); `endAt` tùy chọn và phải sau các mốc bắt đầu. Cho phép các mốc trùng để tầng lập lịch gộp kỳ. |
| `WAIT_DURATION` | `amount` là số nguyên dương, `unit` lấy từ danh sách đơn vị chờ đã có trong `CjoNodeCatalog`. |
| `WAIT_UNTIL_TIME` | `untilAt` là thời điểm tuyệt đối. Quy tắc quá mốc thì đi tiếp được thực thi ở runtime. |
| `CHECK_CONDITION` | `paths[]` từ 1 đến 10 mục có `id`, `label`, `expression` theo `SegmentFilter`. Từng biểu thức dùng Tất cả/Bất kỳ và quy tắc field thiếu của Phase 03. Cổng `NOT_MATCHING` được suy ra. |
| `CHECK_INTERACTION` | `eventType` phân biệt click Email, xác nhận nghiệp vụ và kết quả gửi. Với kết quả gửi, yêu cầu `sendStatus`. Dùng `EMAIL_CLICKED` và `BUSINESS_CONFIRMED` cho hai kịch bản Email demo. `SEND_RESULT` hỗ trợ cả Email/ZNS. Giá trị trạng thái dùng `SUCCESS` / `FAILED` theo quy ước hiện có. `sourceSendNodeId` được backend suy ra và trả trong `interactionSources`; Bước 4 lưu giá trị này vào cấu hình chạy. |
| `EMAIL`, `ZNS` | `connectorId`, `templateId`, `templateVersion`. Kiểm tra loại node, kênh của kết nối/mẫu và kết nối gắn với bản mẫu. Kết nối demo hợp lệ; kết nối thiếu cấu hình phát sinh lỗi chặn phát hành. |

### 4. Validator và API

1. **Cấu trúc.** Chặn ID trùng, cạnh có đầu mút vắng, cổng sai loại, nhiều đích trên một cổng, cạnh vừa kết thúc vừa nối, self-loop, chu trình và cạnh đi vào Starter. Bản nháp được lưu khi thiếu node Starter, thiếu cấu hình bắt buộc, còn node rời hoặc còn nhánh chưa khai báo đích. Các mục chưa hoàn chỉnh hiện dưới dạng cảnh báo khi kiểm tra `DRAFT` và thành lỗi khi kiểm tra `PUBLISH`. Giá trị đã nhập sai kiểu được trả lỗi tại trường tương ứng.
2. **Node và tài nguyên.** Kiểm tra các trường trong bảng trên. Với `CHECK_INTERACTION`, lần ngược từng đường tới node qua cạnh đi vào, dừng khi gặp node Email/ZNS đầu tiên trên đường đó. Mọi đường tới từ Starter phải trả về cùng một ID nguồn. Khi thiếu nguồn, có nhiều nguồn khác nhau hoặc sự kiện sai kênh, trả issue tại node. Khi hợp lệ, trả ID nguồn để UI hiển thị. Dùng dữ liệu danh mục MySQL. Việc truy vấn số hồ sơ khớp Elasticsearch thuộc Bước 4.
3. **Sẵn sàng phát hành.** Yêu cầu đúng một Starter, toàn bộ node đi tới được từ Starter và đủ đích hoặc **Kết thúc** cho các cổng CHECK. Bước 4 vẫn kiểm tra lại phía server trước khi ghi graph đang chạy. Bước 1 kiểm tra graph và tham chiếu, chưa thay trạng thái Journey. Cùng một graph có thể trả cảnh báo chưa hoàn chỉnh ở DRAFT và trả ERROR khi chuyển sang PUBLISH.

Request gửi `{ "mode": "DRAFT", "graph": { "timeZone": "Asia/Ho_Chi_Minh", "segmentIds": [], "nodes": [], "edges": [] } }`. Controller dùng `type` để giải mã `configuration`. Cấu hình node có thể vắng trong bản nháp. Backend suy ra nguồn tương tác từ graph và trả map `interactionSources` theo ID node CHECK.

Response HTTP 200 cho graph đã phân tích được, kể cả khi có lỗi nghiệp vụ, ví dụ `{ "valid": false, "issues": [{ "code": "BRANCH_UNCONNECTED", "severity": "ERROR", "nodeId": "...", "branchKey": "NOT_MATCHING", "message": "Nối nhánh Không khớp hoặc chọn Kết thúc." }], "interactionSources": {} }`. `valid` xét theo chế độ vừa yêu cầu. Với lỗi cú pháp/kiểu JSON hoặc sự cố kỹ thuật, trả `ProblemDetail` có `requestId`. API kiểm tra chỉ đọc danh mục; không lưu bản nháp hay phát hành.

## Frontend

### Phần làm trong Bước 1

| Tệp | Việc cần làm |
| --- | --- |
| `frontend/src/lib/api/journeyGraph.ts` | Định nghĩa `JourneyGraph`, union của node theo `type`, cấu hình từng node, cạnh, và kiểu response `GraphValidation`. Dùng lại kiểu `Expression` từ `segments.ts`. Khai báo `validate(graph, mode)` gọi `POST /api/v1/journey-graphs/validate` bằng `apiRequest` hiện có. Giữ `ApiError` cho lỗi mạng/HTTP. Đọc response graph bằng schema Zod gọn ở biên để bắt dữ liệu sai dạng. |
| `frontend/src/lib/journeyGraph.ts` | Tạo `getOutputPorts(node)` trả cổng theo đúng thứ tự và ID ổn định. Tạo `groupGraphIssues(issues)` tách lỗi cấp graph và nhóm lỗi theo node/nhánh để Bước 3 đặt trạng thái đúng chỗ. Dùng graph mẫu để kiểm tra hai hàm thuần. Kết quả nghiệp vụ lấy từ validator backend. |

Bước 1 kiểm chứng hợp đồng TypeScript và API độc lập. Chưa đăng ký trang hay mục sidebar tại bước này vì luồng mở Journey đi qua wizard Bước 2 và canvas Bước 3. Chưa thêm dependency canvas. Tài liệu này là đặc tả bố trí và liên kết trạng thái cho phần UI sẽ nối vào Bước 3.

### Bố trí và tương tác để Bước 3 triển khai

- Màn canvas nằm trong shell quản trị hiện có. Thanh trên có tên Journey, trạng thái bản nháp, **Lưu bản nháp**, **Kiểm tra** và **Phát hành** theo quyền thao tác của từng bước. Vùng chính là canvas nền chấm, node trắng, sắc độ nhận diện theo nhóm Starter/Wait/Check/Channel. Dùng token trong `globals.css` và icon Lucide đã có. Tọa độ `position` của graph là tọa độ canvas, độc lập pan/zoom và kích thước màn.
- Khi chọn node, drawer bên phải hiển thị trường cấu hình và lỗi từ server. Giữ focus khi đóng drawer. Dùng primitive `Drawer.tsx` đang có nếu luồng modal phù hợp trên tablet; desktop cần panel cùng canvas để người dùng còn nhìn được liên kết. Vùng tóm tắt lỗi cho phép chọn một thông báo để đưa focus về node và cổng liên quan. Lỗi mạng hiển thị tại khu kiểm tra với **Thử lại**. Các lỗi graph hiển thị tại node/cổng, tránh phát một toast cho từng issue.
- Node CHECK hiển thị cổng theo `getOutputPorts`. `CHECK_CONDITION` hiển thị tên trên đường dẫn theo thứ tự, với nhánh **Mặc định** (`NOT_MATCHING`) ở cuối. `CHECK_INTERACTION` có **Đúng/Sai** và dòng **Bước gửi nguồn** lấy từ `interactionSources`. Khi phải đổi đường nối, làm mới kết quả kiểm tra. Cổng trống có hành động **Thêm bước** hoặc **Kết thúc**. Cổng đã kết thúc hiển thị trạng thái **Kết thúc** và có hành động hoàn tác. Khi bỏ một nhánh điều kiện có cạnh, xác nhận thao tác xóa cạnh tương ứng.
- Khi bấm **Kiểm tra**, kiểm tra graph hiện tại bằng chế độ `PUBLISH` để hiện các điểm cần sửa trước phát hành. Gắn kết quả với snapshot yêu cầu và bỏ phản hồi cũ nếu người dùng sửa graph trong lúc chờ. Bước 2 kiểm tra chế độ `DRAFT` khi lưu. Bước 4 gọi validator lại ở backend khi phát hành.

## Thứ tự triển khai và nghiệm thu

1. Tạo migration và model, xác nhận Flyway nâng cấp bản sao PoC. Sau đó làm adapter MySQL và round-trip một graph.
2. Tách bộ kiểm tra biểu thức từ `SegmentService`, làm validator graph, rồi nối endpoint. Chạy lại kiểm thử Segment và API PoC sau khi tách.
3. Nối kiểu TypeScript và API client. So response thực của endpoint với contract, gồm lỗi toàn graph, lỗi gắn node/nhánh và một `interactionSources` thành công.

| Kiểm tra | Bằng chứng cần có |
| --- | --- |
| Migration và storage | Flyway chạy trên DB thử trống và fixture PoC. Dữ liệu `campaigns`, `activations`, `activation_nodes` còn đọc được. Cùng ID node dùng được trong DRAFT/PUBLISHED của cùng Journey. MySQL chặn cạnh chéo graph, cổng trùng và cạnh kết thúc có đích. Thử rollback khi lưu đồ thị lỗi giữa chừng. |
| Validator | Graph cho đủ tám loại node. Bản nháp còn cổng trống cho lưu và trả cảnh báo; kiểm tra phát hành trả lỗi. Thử node rời, hai Starter, chu trình, branch ID đã xóa, nhánh thứ 11, thứ tự nhánh sau khi round-trip, kết thúc tường minh và các ca tài nguyên sai kênh/sai phiên bản. |
| Nguồn tương tác | `Email A → Email B → Chờ → CHECK_INTERACTION` xác định B; đường đi thiếu bước gửi hoặc hai đường tới từ hai bước gửi khác nhau báo lỗi có `nodeId`. |
| Hồi quy | Chạy `mvn verify` (JDK 21). Mở rộng `MySqlSmokeTest` hoặc dùng `JourneyGraphMySqlSmokeTest` trên DB thử riêng với opt-in, ghi rõ smoke nào thực sự chạy. Chạy `JourneyDraftFlowTest` và các kiểm thử Segment hiện có với dữ liệu thử. |
| Frontend | Trong `frontend/`, chạy `npm.cmd run format:check`, `npm.cmd run typecheck`, `npm.cmd run build`. Kiểm tra graph mẫu phân biệt đúng cổng trống với cổng **Kết thúc**, giữ cổng khi đổi tên và ánh xạ issue đúng node/nhánh. Kiểm tra canvas trên trình duyệt thuộc Bước 3. |

### Kết quả backend

- Flyway áp dụng V7 trên MySQL 8.4 trống (`cjo_phase02_phase04_graph`) và bản sao schema PoC có fixture (`cjo_phase02_legacy`). Dữ liệu campaign, activation, node PoC đọc lại được. Smoke test lưu và đọc hai loại graph, giữ thứ tự nhánh, xác nhận MySQL chặn cạnh sai và rollback giữ graph cũ.
- `mvn verify` với JDK 21 trên DB thử trống sau migration đạt 23 ca, 3 ca opt-in bỏ qua trong lượt đó. Chạy riêng graph và hồi quy PoC trên DB legacy đạt 3 ca. `SegmentSmokeTest` đạt trên MySQL và Elasticsearch thử riêng (`cjo_segment_test`). API đã chạy qua MockMvc với Segment và template thật trong DB thử, trả ID nguồn cho `CHECK_INTERACTION`.
- Bàn giao Bước 2 gọi `JourneyGraphValidator.validate(graph, DRAFT)` trước khi lưu và kiểm tra `draft_revision` trong cùng giao dịch ghi. Bước 4 dùng `PUBLISH` và lưu nguồn gửi do backend suy ra. API validate chỉ đọc.

### Kết quả frontend

- Đã bàn giao kiểu TypeScript, API validate có schema Zod và các hàm lấy cổng, phân biệt trạng thái cạnh, nhóm lỗi theo node hoặc nhánh.
- Đã chạy lại frontend format, typecheck và production build. Wizard và canvas được triển khai ở Bước 2 và Bước 3.
