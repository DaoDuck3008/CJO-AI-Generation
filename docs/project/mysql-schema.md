# Schema logic MySQL cho CJO

Mỗi môi trường có một workspace. Các tên dưới đây là tên logic để định hướng migration theo phase. Flyway nền tạo hoặc nâng cấp các bảng PoC. Phase 03–05 tạo các bảng tương ứng khi có chức năng sử dụng.

## Campaign và dữ liệu PoC

Bảng `campaigns` nhóm các Journey theo campaign. V16 xóa `activation_nodes`, `activations` và `prompt_versions` theo thứ tự khóa ngoại. V1 đến V3 còn trong lịch sử Flyway để hỗ trợ nâng cấp database cũ.

## Phase 03 · Hồ sơ, segment và tài nguyên gửi

| Bảng | Dữ liệu chính | Bất biến và chỉ mục |
| --- | --- | --- |
| `cdp_fields` | ID field, mã, nhãn, kiểu, bắt buộc, trạng thái sử dụng | ID bất biến, mã duy nhất. Tạo field mới khi đổi kiểu field có dữ liệu hoặc tham chiếu. |
| `profile_imports` | Loại nguồn CSV hoặc seed, khóa object R2 hoặc phiên bản fixture, checksum, ánh xạ cột, thời điểm xác nhận và trạng thái đợt | Khóa object của đợt CSV duy nhất. Định danh fixture seed duy nhất theo bộ dữ liệu và phiên bản. Chỉ mục theo trạng thái và thời điểm xác nhận để tiếp tục đợt đang xử lý. |
| `profile_import_rows` | Số dòng, ID hồ sơ ES, trạng thái, mã thao tác suy ra từ đợt và số dòng, lỗi và thời điểm thử lại | Duy nhất theo `(import_id, row_number)`. Chỉ mục `(import_id, status, row_number)`. Chỉ lưu kết quả thành công sau khi ES xác nhận phiên bản đã ghi có thể truy vấn. Dấu thao tác trong ES cho phép tiếp tục khi MySQL chưa ghi kết quả. |
| `segments` | Định danh, tên và biểu thức lọc hiện hành theo ID field | ID ổn định. Lưu biểu thức đã chuẩn hóa để xem trước và phát hành hành trình. |
| `channel_connectors`, `message_templates`, `template_versions` | Kết nối theo kênh, tham chiếu secret, phiên bản nội dung hoặc mã mẫu ZNS, ánh xạ tham số | Mã connector và template duy nhất trong kênh tương ứng. Phiên bản template duy nhất trong cùng template. Giữ tham chiếu phiên bản đang dùng. Đọc secret từ cấu hình môi trường khi gửi. |

Thuộc tính hồ sơ nằm trong Elasticsearch. MySQL tham chiếu hồ sơ bằng `profile_id` theo [hợp đồng hồ sơ](profile-search.md). Đây là định danh logic qua hai kho dữ liệu. Các khóa ngoại vật lý áp dụng giữa các bảng MySQL.

Migration V4 của Bước 2 tạo `cdp_fields`, `profile_imports` và `profile_import_rows`. Cột `line_no` lưu số dòng logic. `schema_key` giữ dấu kiểm tra định nghĩa field có liên quan tại lúc xem trước. Dữ liệu CSV dùng để ghi lại được đọc từ object gốc theo checksum, còn thuộc tính sau khi xử lý nằm trong Elasticsearch.

## Phase 04 · Editor và phát hành

| Bảng | Dữ liệu chính | Bất biến và chỉ mục |
| --- | --- | --- |
| `journeys` | ID, campaign, tên, trạng thái vận hành, cấu hình lịch và đầu vào của bản nháp và cấu hình đang phát hành, `draft_revision`, dấu và thời điểm phát hành | Chỉ mục theo campaign và trạng thái. So khớp revision khi lưu hoặc áp dụng đề xuất. Khóa Journey khi chốt ghi danh và phát hành. Dấu phát hành chỉ dùng để nhận ra tiến trình dùng cấu hình đã bị thay. |
| `journey_nodes`, `journey_edges` | Node có khóa ổn định trong graph bản nháp hoặc graph đang phát hành, cấu hình, thứ tự nhánh và tham chiếu tài nguyên | Khóa node duy nhất theo Journey và loại graph. Hai đầu cạnh thuộc cùng graph, một kết quả nhánh chỉ trỏ tới một nơi theo hợp đồng node. Ràng buộc kênh, kiểu node, starter và tham chiếu được validator kiểm tra trước khi phát hành. |
| `audit_log` | Nhật ký thay đổi Journey, revision bản nháp hoặc dấu phát hành, request ID và thời điểm | V8 tạo bảng và chỉ mục theo Journey cùng thời điểm. Ghi audit trong transaction sửa bản nháp hoặc phát hành. |

Khi phát hành, ghi đè graph chạy và sao chép điều kiện Segment cùng lịch trong một giao dịch. Khi còn lượt hoạt động, giữ cấu hình đang phát hành. Giữ ID và tên hoặc loại node cần hiển thị trong nhật ký runtime để đọc các lượt đã kết thúc sau khi graph bị thay hoặc node bị xóa.

## Phase 05 · Runtime theo giờ

| Bảng | Dữ liệu chính | Bất biến |
| --- | --- | --- |
| `journey_runs` | Mốc kỳ dự kiến, thời điểm bắt đầu, trạng thái, dấu phát hành, snapshot graph, số khớp và bỏ qua | Unique theo Journey và mốc. Snapshot phục vụ worker và canvas lịch sử. |
| `journey_node_profile_status` | Hồ sơ, kỳ, ID nhóm lượt, số bước, node, trạng thái, hạn, lease, nhánh, mã lý do, chi tiết lỗi (`reason_detail`, không chứa giá trị hồ sơ), sự kiện | Unique theo kỳ, hồ sơ và số bước. Cập nhật bước và tạo bước kế cùng transaction. |
| `send_operations` | Người nhận, nội dung, trạng thái, khóa gửi ổn định, JSON các lần thử | Một operation mỗi bước gửi. Ghi durable dấu bắt đầu trước khi gọi adapter. |
| `journey_events` | Sự kiện `VIEWED`, `CLICKED` (nguồn `LINK`), trạng thái giao tin (nguồn `RESEND`) và sự kiện giả lập theo lượt hồ sơ và operation | Unique theo nguồn và mã sự kiện. Giữ FK tới operation. |
| `tracking_links` | Token, operation, loại (`VIEW` cho ảnh, `CLICK` cho nút) và trang đích tùy chọn | Token duy nhất. Mỗi operation có tối đa một dòng mỗi loại, tạo cùng transaction với operation. |

| `journey_manual_executions` | Hành động chạy sớm hoặc tiếp tục, dấu phát hành, kỳ, thời điểm và trạng thái lần quét | Khóa Journey trước khi xếp yêu cầu. Frontend polling trạng thái theo ID thao tác. |

V13 chuyển các dòng tiến độ, quyết định, snapshot lịch sử và lần gửi đã có trước khi bỏ bảng cũ. Một dòng `NOT_SENT` thể hiện khách có lượt đang chạy. Worker xác nhận trạng thái Journey và quyền xử lý trong MySQL.

## Phase 07 · Dữ liệu trợ lý

| Bảng | Dữ liệu chính | Bất biến |
| --- | --- | --- |
| `agent_conversations` | ID, tiêu đề, thời gian tạo và hoạt động gần nhất | Một hội thoại có thể đề cập nhiều Journey. Chỉ mục theo thời gian hoạt động và ID. |
| `agent_messages` | ID, hội thoại, số thứ tự, vai trò, nội dung, JSON yêu cầu tool, ID lượt gọi tool, thời gian | Duy nhất theo hội thoại và số thứ tự. Khóa hội thoại khi cấp số. Vai trò quyết định các trường nội dung bắt buộc. |
| `agent_turns` | ID yêu cầu theo hội thoại, tin người dùng, ngữ cảnh trang, trạng thái, lease/token, tin trả lời và mã lỗi | V17 giới hạn một lượt PROCESSING trên mỗi hội thoại. Ghi lượt và tin người dùng cùng giao dịch. Worker kiểm tra token khi lưu kết quả. |
| `agent_proposals` | ID, hội thoại, campaign, Journey đích, revision gốc, loại tạo/sửa, JSON graph, trạng thái và thông tin áp dụng | Đề xuất tạo có campaign. Đề xuất sửa có Journey và revision. Khi áp dụng, ghi ID Journey kết quả và thời điểm trong cùng giao dịch ghi graph. |

V15 bổ sung ba bảng. [Kế hoạch chuyển dữ liệu PoC](plans/07-agent-tool-calling/01-poc-and-agent-storage.md) mô tả bước kiểm kê và điều kiện chuyển đổi.

V18 bổ sung `origin_request_id`, `origin_tool_call_id` và `applied_revision` vào `agent_proposals`. Khóa duy nhất theo hội thoại, request và tool call giúp nhận lại proposal khi lặp lời gọi tool. Revision đã áp dụng dùng cho phản hồi ổn định khi người dùng gửi lại lệnh apply.

V21 thêm `agent_model_calls`, mỗi dòng là một lần gọi model kể cả lần lỗi. Bảng giữ số lần xử lý lượt, vòng, lần gọi trong vòng, model, token đầu vào, token lấy từ cache, token đầu ra, thời gian chạy, lý do dừng, mã HTTP, mã lỗi và mô tả. Số token rỗng khi nhà cung cấp không trả về. `agent_turns` có `attempt_count` và `error_detail`. `error_detail` giữ lỗi gần nhất sau khi thử lại thành công. Không lưu nội dung hội thoại, API key hoặc số tiền trong bảng này.

V22 thêm `agent_proposals.revision` để chống ghi đè khi người dùng và trợ lý cùng sửa. V23 thêm `agent_turns.page_proposal_id` là đề xuất đang mở lúc gửi tin.

## Ràng buộc triển khai theo phase

- Dùng khóa ngoại cho quan hệ mà MySQL quản lý, cùng transaction cho bất biến qua nhiều bảng và ràng buộc duy nhất cho thao tác có thể lặp khi nhiều instance chạy. Mọi ca xử lý lặp cần có kết quả quan sát được.
- Ứng dụng ghi mọi mốc thời gian bằng `Clock`, không dùng `CURRENT_TIMESTAMP` của MySQL trong câu lệnh hoặc giá trị mặc định. Driver đổi mốc theo múi giờ của ứng dụng, nên hai nguồn giờ sẽ lệch nhau khi MySQL chạy UTC. V19 chỉnh các mốc cũ do MySQL ghi theo độ lệch đo trên kết nối, V20 bỏ giá trị mặc định. Các instance dùng chung database phải chạy cùng múi giờ JVM.
- Lưu giờ scheduled, due, occurred và audit theo UTC. Thông tin múi giờ của quy tắc lập lịch được giữ với cấu hình lịch. Dùng cột riêng cho ID, khóa, trạng thái và mốc quét. JSON phù hợp với thuộc tính linh hoạt, cấu hình node và dữ liệu đối soát.
- Phase 02 áp dụng V1 đến V3 cho bốn bảng PoC và lịch sử Flyway. Phase 03 bắt đầu từ version kế tiếp cho định nghĩa field, metadata nạp, segment và tài nguyên. Phase 04 thêm editor và phát hành. Phase 05 thêm runtime. Chi tiết kiểu cột, FK và chỉ mục vật lý được xác nhận khi viết migration của từng nhóm.
