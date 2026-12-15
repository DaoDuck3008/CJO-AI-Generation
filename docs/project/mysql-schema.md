# Schema logic MySQL cho CJO

Mỗi môi trường có một workspace. Các tên dưới đây là tên logic để định hướng migration theo phase. Flyway nền tạo hoặc nâng cấp các bảng PoC. Phase 03–05 tạo các bảng tương ứng khi có chức năng sử dụng.

## Bảng đã có trong PoC

| Bảng | Vai trò | Khóa và quan hệ |
| --- | --- | --- |
| `campaigns` | Nhóm hành trình theo campaign | ID là khóa chính. |
| `prompt_versions` | Prompt có phiên bản cho agent | Tên phiên bản duy nhất. Bản đang được tham chiếu giữ nội dung để đọc lại. |
| `activations` | Đề xuất AI và trạng thái bản nháp của PoC | Tham chiếu campaign và prompt. Payload, lỗi và usage được lưu cùng bản nháp. |
| `activation_nodes` | Node đã xác nhận từ bản nháp PoC | Tham chiếu activation. Khóa ngoại tổng hợp bảo đảm node cha thuộc cùng activation. |

Khi bổ sung editor ở Phase 04, dùng thao tác áp dụng và phát hành của CJO để đưa bản nháp vào mô hình hành trình. Trạng thái `CONFIRMED` của PoC biểu thị đã lưu node và vẫn cần bước phát hành để tạo phiên bản có thể chạy.

## Phase 03 · Hồ sơ, segment và tài nguyên gửi

| Bảng | Dữ liệu chính | Bất biến và chỉ mục |
| --- | --- | --- |
| `cdp_fields` | ID field, mã, nhãn, kiểu, bắt buộc, trạng thái sử dụng | ID bất biến, mã duy nhất. Tạo field mới khi đổi kiểu field có dữ liệu hoặc tham chiếu. |
| `profile_imports` | Loại nguồn CSV hoặc seed, khóa object R2 hoặc phiên bản fixture, checksum, ánh xạ cột, thời điểm xác nhận và trạng thái đợt | Khóa object của đợt CSV duy nhất. Định danh fixture seed duy nhất theo bộ dữ liệu và phiên bản. Chỉ mục theo trạng thái và thời điểm xác nhận để tiếp tục đợt đang xử lý. |
| `profile_import_rows` | Số dòng, ID hồ sơ ES, trạng thái, mã thao tác suy ra từ đợt và số dòng, lỗi và thời điểm thử lại | Duy nhất theo `(import_id, row_number)`. Chỉ mục `(import_id, status, row_number)`. Chỉ lưu kết quả thành công sau khi ES xác nhận phiên bản đã ghi có thể truy vấn. Dấu thao tác trong ES cho phép tiếp tục khi MySQL chưa ghi kết quả. |
| `segments` | Định danh, tên và biểu thức lọc hiện hành theo ID field | ID ổn định. Lưu biểu thức đã chuẩn hóa để xem trước và phát hành hành trình. |
| `channel_connectors`, `message_templates`, `template_versions` | Kết nối theo kênh, tham chiếu secret, phiên bản nội dung hoặc mã mẫu ZNS, ánh xạ tham số | Mã connector và template duy nhất trong kênh tương ứng. Phiên bản template duy nhất trong cùng template. Giữ tham chiếu phiên bản đang dùng. Đọc secret từ cấu hình môi trường khi gửi. |
| `audit_log` | Nhật ký thay đổi nghiệp vụ | Ghi hành động, đối tượng, thời điểm và ID đối chiếu. Chỉ mục theo đối tượng và thời gian. |

Thuộc tính hồ sơ nằm trong Elasticsearch. MySQL tham chiếu hồ sơ bằng `profile_id` theo [hợp đồng hồ sơ](profile-search.md). Đây là định danh logic qua hai kho dữ liệu. Các khóa ngoại vật lý áp dụng giữa các bảng MySQL.

Migration V4 của Bước 2 tạo `cdp_fields`, `profile_imports` và `profile_import_rows`. Cột `line_no` lưu số dòng logic. `schema_key` giữ dấu kiểm tra định nghĩa field có liên quan tại lúc xem trước. Dữ liệu CSV dùng để ghi lại được đọc từ object gốc theo checksum, còn thuộc tính sau khi xử lý nằm trong Elasticsearch.

## Phase 04 · Editor và phát hành

| Bảng | Dữ liệu chính | Bất biến và chỉ mục |
| --- | --- | --- |
| `journeys` | ID, campaign, tên, trạng thái vận hành, phiên bản đang phát hành | Chỉ mục theo campaign và trạng thái. Con trỏ phát hành phải thuộc cùng journey. |
| `journey_versions` | Số phiên bản, trạng thái bản nháp/phát hành, lịch, định nghĩa đầu vào, bản sao biểu thức segment, người và thời điểm phát hành | Duy nhất theo `(journey_id, version_no)`. Cập nhật bản nháp có kiểm tra phiên bản chỉnh sửa. Khi phát hành, khóa journey, xác minh graph, lưu biểu thức bộ lọc đã kiểm tra, đổi con trỏ và ghi audit trong cùng transaction. Phiên bản phát hành bất biến. |
| `journey_nodes`, `journey_edges` | Node có khóa ổn định trong từng phiên bản, cấu hình, thứ tự nhánh và tham chiếu tài nguyên | Khóa node duy nhất trong cùng phiên bản. Hai đầu cạnh thuộc cùng graph, một kết quả nhánh chỉ trỏ tới một nơi theo hợp đồng node. Ràng buộc kênh, kiểu node, starter và tham chiếu được validator kiểm tra trước khi phát hành. |

Khi phát hành, sao chép điều kiện segment hiện hành vào `journey_versions` cùng phiên bản graph. Mỗi lượt chạy trỏ tới đúng phiên bản hành trình và dùng bản sao điều kiện đó để truy vấn hồ sơ hiện hành trong Elasticsearch. Để hành trình dùng điều kiện segment đã sửa, cần phát hành phiên bản mới.

## Phase 05 · Scheduler, thực thi và theo dõi

| Bảng | Dữ liệu chính | Bất biến và chỉ mục |
| --- | --- | --- |
| `journey_schedule_cursors`, `journey_runs` | Mốc lịch kế tiếp, thời gian kỳ theo UTC, phiên bản chạy, trạng thái đánh giá và lý do bỏ qua | Duy nhất theo `(journey_id, scheduled_at)` xuyên phiên bản. Chỉ mục đến hạn cho scheduler. Mỗi run có phiên bản cố định và ghi trạng thái khi ES tạm lỗi, chốt danh sách hoặc quá hạn. |
| `run_segment_matches` | ID hồ sơ đọc từ một lần đánh giá segment và kết quả ghi danh | Duy nhất theo `(run_id, evaluation_no, profile_id)`. Chỉ danh sách đã đọc đủ mới được công bố. Có thể ghi rõ khách bị bỏ qua do còn lượt hoạt động. |
| `enrollments`, `active_enrollments` | Lịch sử lượt của khách và dòng giữ quyền hoạt động hiện tại | Duy nhất `(run_id, profile_id)`. Bảng quyền hoạt động có PK `(journey_id, profile_id)` và trỏ tới lượt tương ứng trong cùng journey. Tạo lượt và chiếm quyền trong một transaction. Khi kết thúc, ghi lý do và giải phóng đúng quyền trong cùng transaction. |
| `node_tasks`, `node_transitions` | Tác vụ đến hạn, lease, mã nhận việc và lịch sử chuyển bước | Duy nhất theo `(enrollment_id, step_no)`. Chỉ mục `(status, due_at, id)` cho tác vụ đến hạn và `(status, lease_until)` cho tiếp quản. Hoàn tất bước, ghi lý do, tạo bước kế và cập nhật lượt trong transaction có kiểm tra mã nhận việc. |
| `send_operations`, `send_attempts` | Dữ liệu gửi đã chuẩn bị, khóa chống gửi trùng, lần thử và kết quả trả về | Một yêu cầu gửi logic cho một node task. Các lần thử phân biệt theo `(send_operation_id, attempt_no)`. Retry dùng snapshot đã chuẩn bị. Với phản hồi chưa rõ, đối soát trước khi thử lại. Gọi provider ngoài transaction nhận việc. Có chỉ mục tìm theo connector và mã yêu cầu của provider. |
| `journey_events` | Sự kiện click, nghiệp vụ và trạng thái giao tin, gắn với đúng người và ngữ cảnh gửi | Duy nhất theo nguồn và mã sự kiện chuẩn hóa. Chỉ mục `(enrollment_id, event_type, occurred_at)`. Khi có lần gửi liên quan, tham chiếu đúng yêu cầu gửi. Giữ thời điểm nhà cung cấp ghi nhận và thời điểm ứng dụng tiếp nhận. |

## Ràng buộc triển khai theo phase

- Dùng khóa ngoại cho quan hệ mà MySQL quản lý, cùng transaction cho bất biến qua nhiều bảng và ràng buộc duy nhất cho thao tác có thể lặp khi nhiều instance chạy. Mọi ca xử lý lặp cần có kết quả quan sát được.
- Lưu giờ scheduled, due, occurred và audit theo UTC. Thông tin múi giờ của quy tắc lập lịch được giữ với cấu hình phiên bản. Dùng cột riêng cho ID, khóa, trạng thái và mốc quét. JSON phù hợp với thuộc tính linh hoạt, cấu hình node và dữ liệu đối soát.
- Phase 02 áp dụng V1 đến V3 cho bốn bảng PoC và lịch sử Flyway. Phase 03 bắt đầu từ version kế tiếp cho định nghĩa field, metadata nạp, segment và tài nguyên. Phase 04 thêm editor và phát hành. Phase 05 thêm runtime. Chi tiết kiểu cột, FK và chỉ mục vật lý được xác nhận khi viết migration của từng nhóm.
