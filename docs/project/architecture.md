# Kiến trúc và quyết định kỹ thuật

## Hạ tầng

Phương án hiện tại gồm **Next.js + Spring Boot API/worker + MySQL + Elasticsearch + Redis + Cloudflare R2 + HTTPS công khai**. Tận dụng Spring Boot và MySQL. Mỗi môi trường là một workspace độc lập. Xác định cấu hình chạy local, migration MySQL, mapping Elasticsearch, secret theo môi trường, health check, nhật ký và chỉ số tác vụ quá hạn khi triển khai các phase tương ứng. Kafka là phương án mở rộng nếu xuất hiện nhu cầu luồng sự kiện nhiều bên sử dụng hoặc cần phát lại độc lập.

| Thành phần | Trách nhiệm |
| --- | --- |
| MySQL | Lưu định nghĩa `cdp_fields`, metadata và kết quả từng dòng của đợt nạp, định nghĩa segment, template và phiên bản mẫu, connector, campaign, graph, danh sách ghi danh, tiến độ, tác vụ đến hạn, sự kiện, lần gửi và nhật ký. |
| Elasticsearch | Kho chính của hồ sơ, đồng thời phục vụ tra cứu và lọc segment. Mapping theo kiểu của `cdp_fields`. |
| Redis | Khóa có thời hạn theo từng Journey khi mở kỳ, để một instance đọc ES cho mỗi kỳ. |
| R2 Standard | Bucket riêng tư giữ CSV gốc mặc định 30 ngày, cấu hình theo môi trường. Hồ sơ trong Elasticsearch và metadata đợt nạp trong MySQL vẫn được giữ khi CSV hết hạn. |
| HTTPS công khai | URL để người thử mở link theo dõi và để nhà cung cấp gọi webhook. URL ổn định cho nghiệm thu. Có thể dùng tunnel khi thử local. |

Frontend gọi `/api` trên cùng origin và chuyển tiếp tới Spring Boot. CJO bỏ đăng nhập và quản lý tài khoản. UI và API quản trị chỉ truy cập được trên máy local của người trình bày. Khi nghiệm thu, các thành viên khác xem demo trên máy đó. Webhook và link theo dõi dùng URL HTTPS riêng. Xem [hướng UI và frontend](plans/03-data-and-channel-resources.md#hướng-ui-và-frontend-đã-chốt) và [kế hoạch nghiệm thu](plans/08-deploy-and-acceptance.md).

CSV, seed và biểu mẫu tạo từng hồ sơ dùng chung đường ghi trực tiếp vào ES. CSV đi qua bước tải lên, lưu tệp, phân tích theo `cdp_fields`, xem trước và xác nhận. Kiểu field được dùng nhất quán khi nhập, lọc, kiểm tra điều kiện và điền biến template. Email lưu subject, nội dung và biến. ZNS lưu mã template của nhà cung cấp, tham số, ánh xạ và trạng thái khả dụng. Nội dung đã duyệt thuộc hệ thống Zalo.

## Hồ sơ và ghi danh

- Mỗi hồ sơ có một tài liệu ES. ID tài liệu được xác định từ `external_id` sau khi bỏ khoảng trắng hai đầu, giữ phân biệt hoa thường và số 0 đầu. Nhập lại cùng mã thì cập nhật cùng hồ sơ, kể cả khi email hoặc số điện thoại thay đổi.
- Sau bước xem trước và xác nhận CSV, nhập các dòng hợp lệ và báo lỗi theo dòng. Nếu một `external_id` xuất hiện nhiều lần trong tệp, báo lỗi tất cả các dòng dùng mã đó. Xác nhận lại cùng đợt bỏ qua các dòng đã ghi thành công.
- Với hồ sơ hiện có, cột vắng trong CSV giữ nguyên thuộc tính. Ô trống trong cột có mặt xóa giá trị tùy chọn. Ô trống của field bắt buộc hoặc giá trị sai kiểu làm dòng đó lỗi.
- Mỗi field có một giá trị với kiểu text, số nguyên, số thập phân, boolean, ngày hoặc ngày giờ. Segment và `CHECK_CONDITION` chỉ khớp field thiếu khi dùng toán tử kiểm tra rỗng. Khi cần đổi kiểu field đã có dữ liệu hoặc đang được tham chiếu, tạo field mới và chuyển dữ liệu hoặc tham chiếu tường minh. Segment và cấu hình hành trình đang phát hành tiếp tục dùng field cũ cho tới khi được thay thế.
- CSV dùng dấu chấm cho phần thập phân, `true`/`false` cho boolean và `YYYY-MM-DD` cho ngày. Ngày giờ phải có múi giờ hoặc độ lệch UTC và được chuẩn hóa về UTC khi lưu. Giá trị sai định dạng được báo theo dòng.
- `CHECK_CONDITION` và lần chuẩn bị đầu tiên của `EMAIL`/`ZNS` đọc thuộc tính hiện hành từ ES khi chạy node. Các lần thử lại của cùng một lượt gửi dùng người nhận và nội dung đã chuẩn bị để đối soát. Lỗi ES tạm thời được thử lại theo quy tắc của node.
- Nếu thiếu người nhận hoặc biến bắt buộc, node gửi ghi lỗi dữ liệu và kết thúc lượt của khách đó.

### Ghi và đọc Elasticsearch

- Ghi hồ sơ cùng dấu thao tác của dòng nạp trong ES. Sau khi xác nhận hồ sơ tìm kiếm được, ghi kết quả thành công ở MySQL. Worker tiếp quản dùng dấu đó để hoàn tất dòng còn dở. Chi tiết cách ghi, ánh xạ kiểu và điều kiện thấy dữ liệu nằm trong [hợp đồng hồ sơ](profile-search.md).
- `segments` giữ biểu thức lọc hiện hành. Khi phát hành hành trình, lưu một bản sao biểu thức cùng cấu hình đang phát hành. Đầu kỳ, dùng biểu thức đó để truy vấn hồ sơ hiện hành trong ES và chốt ghi danh từ kết quả hoàn chỉnh. Nếu ES tạm lỗi hoặc kết quả bị gián đoạn, kỳ chưa ghi danh dùng quy tắc chạy bù trong [phạm vi](scope.md).

## Migration MySQL

Dùng Flyway cho migration có phiên bản. Với DB PoC, xác minh schema thực tế và đường nâng cấp trên bản sao trước khi chuyển cơ chế khởi tạo. Bảo toàn Campaign và Journey nghiệp vụ. V16 loại bỏ dữ liệu sinh PoC theo quyết định Phase 07. Phase 02 thiết kế schema logic tổng thể và áp dụng migration nền cần cho đường nâng cấp PoC và smoke test. Tạo bảng nghiệp vụ theo phase triển khai tương ứng.

Xem [schema logic MySQL](mysql-schema.md) cho quan hệ, khóa và bất biến theo từng phase. Các migration nền nằm trong `db/migration` và thay cơ chế SQL init cùng migration khi boot trước đây.

## Nhiều instance và gửi thật

- Phát hành thay cấu hình chạy trong cùng transaction kiểm tra trạng thái Journey và các lượt đang hoạt động. Dùng cùng khóa Journey khi chốt ghi danh và thay cấu hình. Kiểm tra dấu phát hành hiện hành sau truy vấn ES để từ chối kết quả từ cấu hình vừa bị thay.

- Mọi instance cùng quét lịch. Instance giữ khóa Redis của Journey sẽ mở kỳ, rồi nhả khóa khi xong. Dùng ràng buộc duy nhất trong MySQL theo hành trình và mốc lịch để lần quét lặp hoặc việc tiếp quản không tạo thêm lượt cho cùng kỳ.
- Worker nhận tác vụ trong transaction ngắn ở MySQL, ghi quyền xử lý có thời hạn và mã nhận việc. Dùng `FOR UPDATE SKIP LOCKED` trên các dòng tiến độ đến hạn. Gọi nhà cung cấp ngoài transaction nhận việc. Chỉ chấp nhận cập nhật của worker còn giữ đúng quyền. Khi quyền hết hạn, worker khác có thể tiếp quản tác vụ.
- Ghi lần gửi và mã nhà cung cấp để đối soát. Dùng cùng khóa chống gửi trùng cho các lần thử nếu provider hỗ trợ. Với phản hồi không rõ, đối soát trước khi gửi lại. Xử lý webhook lặp dựa trên định danh sự kiện và ghi trạng thái có bằng chứng.
- Kiểm thử với ít nhất hai instance: một kỳ chỉ tạo một lượt, có thể tiếp quản lượt quét khi instance giữ khóa dừng, worker khác khôi phục được tác vụ, và phản hồi không rõ không dẫn đến gửi lại mù.

- Scheduler chạy mỗi phút, xét kỳ Starter và chốt danh sách từ ES. Worker là job riêng, chạy trên mọi instance và đọc bước đến hạn từ MySQL. Hạn chờ và nhánh lưu chung trên dòng tiến độ. Mỗi kỳ giữ bản sao graph. Retry lưu trực tiếp trong operation. Xem [mô hình thực thi Phase 05](plans/05-journey-runtime/00-execution-model.md).

## Tích hợp

- **DeepSeek.** Trợ lý dùng chung toàn hệ thống và có thể làm việc với nhiều Journey trong một cuộc hội thoại. Dùng API Chat Completions và Spring RestClient. Backend khai báo `tools`, nhận `tool_calls`, kiểm tra quyền và tham số, gọi service Java đã đăng ký, nối message `tool` với `tool_call_id` tương ứng và gửi tiếp lịch sử trong request mới. Giới hạn số lượt và thời gian. Tách bản đề xuất của AI khỏi bản nháp được người dùng áp dụng và cấu hình đang phát hành.
- **Email.** Dùng API gửi và webhook. Ưu tiên Resend Free nếu dùng được tên miền đã xác thực, giữ Brevo Free làm phương án dự phòng. Ứng dụng ghi sự kiện mở thư và bấm nút từ ảnh và link theo dõi của mình. Webhook Resend xác thực bằng chữ ký Svix, cập nhật trạng thái giao tin và đối soát lần gửi chưa rõ kết quả. Các đường dẫn công khai chạy ở cổng riêng (mặc định 8086), API quản trị không phục vụ trên cổng này.
- **ZNS.** Chọn tích hợp trực tiếp Zalo. Cần quyền OA và ứng dụng, credential, template đã duyệt và người nhận thử đủ điều kiện. Kiểm tra hợp đồng API và cách nhận hoặc truy vấn trạng thái trước khi triển khai.

## Đối chiếu source

Các đường dẫn sau tương đối từ thư mục cha chứa các repo CDP. Đối chiếu lại source đang có khi thiết kế. Source cho biết cách triển khai trong checkout đang đọc.

- Marketing orchestration: `layer/domain/enum_constant/ActivationNodeType.java`, `layer/application/activation_node/ActivationNodeJourneyService.java`, `layer/application/service/ActivationNodeExecutionService.java` và `CampaignExecutionJob.java`. Gốc Java là `marketing-orchestration-service/src/main/java/com/vcc/bigdata/cdp/`.
- Profile và metadata: `CustomerElasticsearchRepository.java` trong segmentation, `SegmentProfileElasticsearchRepository.java`, `CdpFieldEntity.java` và `EmailTemplateEntity.java` trong marketing orchestration.
- Trong checkout CDP đã đối chiếu, `ActivationNodeExecutionService` chuyển hồ sơ từ lượt quét segment trong ES vào `ActivationNodeJourneyService`. CJO chốt ghi danh từ lượt quét ES, sau đó tra lại hồ sơ hiện hành khi đánh giá điều kiện hoặc chuẩn bị gửi.
- Tích hợp kênh: `ConnectorHandlerFactory.java` và các handler tương ứng trong marketing orchestration. Đối chiếu adapter hiện có với hợp đồng của provider đã chọn.
- Backend trợ lý dùng các bảng từ V15. V16 dọn schema sinh bản nháp PoC. Hợp đồng graph lấy từ Journey editor và validator hiện hành.

## Còn mở

| Quyết định | Câu hỏi cần chốt |
| --- | --- |
| Triển khai lưu trữ | Phase 03–05 sẽ thêm bảng và chỉ mục theo [schema logic](mysql-schema.md). Phase 03 kiểm chứng đường ghi trực tiếp vào ES, phục hồi kết quả dòng và khả năng lọc sau refresh theo [hợp đồng](profile-search.md). |
| Gửi Email | Xác minh quyền dùng tên miền, khả năng gửi nhiều hộp thư thử và webhook trước khi chốt Resend hoặc Brevo. |
| Gửi ZNS | Xác minh tài nguyên OA, ứng dụng, template cho các kịch bản và hợp đồng nhận phản hồi. |
| Triển khai | Nền tảng host, URL và thông số worker. Chốt phương án sao lưu và khôi phục kho hồ sơ ES khi chuẩn bị môi trường nghiệm thu. |
