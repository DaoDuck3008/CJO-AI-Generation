# Kiến trúc và quyết định kỹ thuật

## Hạ tầng

Phương án hiện tại gồm **Next.js + Spring Boot API/worker + MySQL + Elasticsearch + Redis + Cloudflare R2 + HTTPS công khai**. Tận dụng Spring Boot, MySQL và tích hợp DeepSeek của PoC. Mỗi môi trường là một workspace độc lập. Xác định cấu hình chạy local, migration MySQL, mapping Elasticsearch, secret theo môi trường, health check, nhật ký và chỉ số tác vụ quá hạn khi triển khai các phase tương ứng. Kafka là phương án mở rộng nếu xuất hiện nhu cầu luồng sự kiện nhiều bên sử dụng hoặc cần phát lại độc lập.

| Thành phần | Trách nhiệm |
| --- | --- |
| MySQL | Kho chính của hồ sơ đã xử lý. Lưu định nghĩa `cdp_fields`, đợt nhập, segment, template, connector, campaign, phiên bản, graph, danh sách ghi danh, tiến độ, tác vụ đến hạn, sự kiện, lần gửi và nhật ký. |
| Elasticsearch | Chỉ giữ bản dữ liệu hồ sơ phục vụ tra cứu và lọc segment. Mapping theo kiểu của `cdp_fields`. |
| Redis | Điều phối lượt quét lịch bằng khóa có thời hạn giữa các instance. |
| R2 Standard | Bucket riêng tư giữ CSV gốc mặc định 30 ngày, cấu hình theo môi trường. Hồ sơ và metadata đợt nhập trong MySQL vẫn được giữ khi CSV hết hạn. |
| HTTPS công khai | URL để người thử mở link theo dõi và để nhà cung cấp gọi webhook. URL ổn định cho nghiệm thu. Có thể dùng tunnel khi thử local. |

CSV đi qua các bước tải lên, lưu file, phân tích theo `cdp_fields`, xem trước, xác nhận và ghi profile. Kiểu field được dùng nhất quán cho CSV, mapping ES, bộ lọc, điều kiện và biến template. Email lưu subject, nội dung và biến. ZNS lưu mã template của nhà cung cấp, tham số, ánh xạ và trạng thái khả dụng. Nội dung đã duyệt thuộc hệ thống Zalo.

## Hồ sơ và ghi danh

- Mỗi hồ sơ đã xử lý có một dòng trong MySQL, ID nội bộ ổn định và cột JSON cho thuộc tính theo kiểu do `cdp_fields` định nghĩa. CSV bắt buộc có `external_id` duy nhất trong database của môi trường. Bỏ khoảng trắng hai đầu của mã, giữ phân biệt hoa thường và số 0 đầu. Nhập lại cùng mã thì cập nhật hồ sơ hiện có, kể cả khi email hoặc số điện thoại thay đổi.
- Sau bước xem trước và xác nhận CSV, nhập các dòng hợp lệ và báo lỗi theo dòng. Nếu một `external_id` xuất hiện nhiều lần trong tệp, báo lỗi tất cả các dòng dùng mã đó. Xác nhận lại cùng đợt bỏ qua các dòng đã ghi thành công.
- Với hồ sơ hiện có, cột vắng trong CSV giữ nguyên thuộc tính. Ô trống trong cột có mặt xóa giá trị tùy chọn. Ô trống của field bắt buộc hoặc giá trị sai kiểu làm dòng đó lỗi.
- Mỗi field có một giá trị với kiểu text, số nguyên, số thập phân, boolean, ngày hoặc ngày giờ. Segment và `CHECK_CONDITION` chỉ khớp field thiếu khi dùng toán tử kiểm tra rỗng. Khi cần đổi kiểu field đã có dữ liệu hoặc đang được tham chiếu, tạo field mới và chuyển dữ liệu hoặc tham chiếu tường minh. Segment và phiên bản hành trình hiện có tiếp tục dùng field cũ cho tới khi được thay thế.
- CSV dùng dấu chấm cho phần thập phân, `true`/`false` cho boolean và `YYYY-MM-DD` cho ngày. Ngày giờ phải có múi giờ hoặc độ lệch UTC và được chuẩn hóa về UTC khi lưu. Giá trị sai định dạng được báo theo dòng.
- `CHECK_CONDITION` và lần chuẩn bị đầu tiên của `EMAIL`/`ZNS` đọc thuộc tính hiện hành từ MySQL khi chạy node. Các lần thử lại của cùng một lượt gửi dùng người nhận và nội dung đã chuẩn bị để đối soát.
- Nếu thiếu người nhận hoặc biến bắt buộc, node gửi ghi lỗi dữ liệu và kết thúc lượt của khách đó.

### Đồng bộ Elasticsearch

- Khi ghi hồ sơ, thêm việc đồng bộ vào outbox trong cùng transaction MySQL. Worker thử lại khi đồng bộ lỗi và có thể tiếp tục sau khi ứng dụng khởi động lại. Elasticsearch dùng ID nội bộ làm ID tài liệu. Có thể dựng lại index từ MySQL.
- Worker xử lý lặp an toàn theo ID và phiên bản hồ sơ. Mốc đồng bộ chỉ tiến qua một dải thay đổi liên tục đã truy vấn được. Ghi lỗi và giữ mốc trước thay đổi lỗi cho tới khi xử lý được.
- UI có thể hiển thị trạng thái đang đồng bộ sau khi lưu hồ sơ. Scheduler đợi mọi thay đổi đã lưu tới mốc bắt đầu đánh giá có thể truy vấn được trong ES rồi lấy danh sách từ một ảnh chụp truy vấn. Ảnh chụp có thể bao gồm thay đổi sau mốc nếu đã xuất hiện trong ES lúc mở truy vấn.
- Dựng index mới từ MySQL, áp dụng các thay đổi phát sinh trong lúc dựng và chỉ chuyển truy vấn sau khi index mới đã qua kiểm tra và bắt kịp dữ liệu. Trong lúc dựng, tiếp tục truy vấn index cũ nếu còn hợp lệ. Khi chưa có index đọc hợp lệ, kỳ chưa ghi danh chờ theo quy tắc chạy bù trong [phạm vi](scope.md).

## Migration MySQL

Dùng Flyway cho migration có phiên bản. Với DB PoC, xác minh schema thực tế và đường nâng cấp trên bản sao trước khi chuyển cơ chế khởi tạo. Bảo toàn campaign, prompt, bản nháp và node hiện có. Phase 02 thiết kế schema logic tổng thể và áp dụng migration nền cần cho đường nâng cấp PoC và smoke test. Tạo bảng nghiệp vụ theo phase triển khai tương ứng.

## Nhiều instance và gửi thật

- Redis điều phối quét lịch. Dùng ràng buộc duy nhất trong MySQL theo hành trình và mốc lịch để lần quét lặp hoặc việc tiếp quản không tạo thêm lượt cho cùng kỳ.
- Worker nhận tác vụ trong transaction ngắn ở MySQL, ghi quyền xử lý có thời hạn và mã nhận việc. Có thể xem xét `FOR UPDATE SKIP LOCKED` khi thiết kế bảng hàng đợi. Gọi nhà cung cấp ngoài transaction nhận việc. Chỉ chấp nhận cập nhật của worker còn giữ đúng quyền. Khi quyền hết hạn, worker khác có thể tiếp quản tác vụ.
- Ghi lần gửi và mã nhà cung cấp để đối soát. Dùng cùng khóa chống gửi trùng cho các lần thử nếu provider hỗ trợ. Với phản hồi không rõ, đối soát trước khi gửi lại. Xử lý webhook lặp dựa trên định danh sự kiện và ghi trạng thái có bằng chứng.
- Kiểm thử với ít nhất hai instance: một kỳ chỉ tạo một lượt, có thể tiếp quản lượt quét khi instance giữ khóa dừng, worker khác khôi phục được tác vụ, và phản hồi không rõ không dẫn đến gửi lại mù.

## Tích hợp

- **DeepSeek.** Dùng API Chat Completions và Spring RestClient hiện có. Backend khai báo `tools`, nhận `tool_calls`, kiểm tra quyền và tham số, gọi service Java đã đăng ký, nối message `tool` với `tool_call_id` tương ứng và gửi tiếp lịch sử trong request mới. Giới hạn số lượt và thời gian. Tách bản đề xuất của AI khỏi bản nháp được người dùng áp dụng và phiên bản đã phát hành.
- **Email.** Dùng API gửi và webhook. Ưu tiên Resend Free nếu dùng được tên miền đã xác thực, giữ Brevo Free làm phương án dự phòng. Ứng dụng giữ sự kiện click từ link theo dõi của mình.
- **ZNS.** Chọn tích hợp trực tiếp Zalo. Cần quyền OA và ứng dụng, credential, template đã duyệt và người nhận thử đủ điều kiện. Kiểm tra hợp đồng API và cách nhận hoặc truy vấn trạng thái trước khi triển khai.

## Đối chiếu source

Các đường dẫn sau tương đối từ thư mục cha chứa các repo CDP. Đối chiếu lại source đang có khi thiết kế. Source cho biết cách triển khai trong checkout đang đọc.

- Marketing orchestration: `layer/domain/enum_constant/ActivationNodeType.java`, `layer/application/activation_node/ActivationNodeJourneyService.java`, `layer/application/service/ActivationNodeExecutionService.java` và `CampaignExecutionJob.java`. Gốc Java là `marketing-orchestration-service/src/main/java/com/vcc/bigdata/cdp/`.
- Profile và metadata: `CustomerElasticsearchRepository.java` trong segmentation, `SegmentProfileElasticsearchRepository.java`, `CdpFieldEntity.java` và `EmailTemplateEntity.java` trong marketing orchestration.
- Trong checkout CDP đã đối chiếu, `ActivationNodeExecutionService` chuyển hồ sơ từ lượt quét segment trong ES vào `ActivationNodeJourneyService`. `CHECK_CONDITION` và handler Email/ZNS lấy thuộc tính từ hồ sơ của lượt quét. CJO đọc MySQL khi chạy các node theo quy tắc ở trên.
- Tích hợp kênh: `ConnectorHandlerFactory.java` và các handler tương ứng trong marketing orchestration. Đối chiếu adapter hiện có với hợp đồng của provider đã chọn.
- Backend hiện có: `CjoDraftService.confirm()`, `DeepSeekCjoGenerator`, `src/main/resources/schema.sql` và [danh mục tài nguyên mẫu](../../src/main/resources/sample-data/journey-catalog.json).

## Còn mở

| Quyết định | Câu hỏi cần chốt |
| --- | --- |
| Thiết kế lưu trữ | Schema logic, chỉ mục, khóa duy nhất, ánh xạ kiểu và cách hiện thực mốc đã truy vấn được theo hợp đồng đã chốt. |
| Gửi Email | Xác minh quyền dùng tên miền, khả năng gửi nhiều hộp thư thử và webhook trước khi chốt Resend hoặc Brevo. |
| Gửi ZNS | Xác minh tài nguyên OA, ứng dụng, template cho các kịch bản và hợp đồng nhận phản hồi. |
| Triển khai | Nền tảng host, URL và thông số worker. Diễn tập sao lưu và khôi phục để lại cho khi chuẩn bị môi trường nghiệm thu. |
