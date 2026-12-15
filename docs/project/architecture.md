# Kiến trúc và quyết định kỹ thuật

## Hạ tầng

Phương án hiện tại gồm **Next.js + Spring Boot API/worker + MySQL + Elasticsearch + Redis + Cloudflare R2 + HTTPS công khai**. Tận dụng Spring Boot, MySQL và tích hợp DeepSeek của PoC. Xác định cấu hình chạy local, migration MySQL, mapping Elasticsearch, secret theo môi trường, health check, nhật ký, chỉ số tác vụ quá hạn và sao lưu khi lập plan. Kafka là phương án mở rộng nếu xuất hiện nhu cầu luồng sự kiện nhiều bên sử dụng hoặc cần phát lại độc lập.

| Thành phần | Trách nhiệm |
| --- | --- |
| MySQL | Metadata `cdp_fields`, segment, template, connector, campaign, phiên bản và graph hành trình. Lưu đợt nhập, danh sách ghi danh, tiến độ, tác vụ đến hạn, sự kiện, lần gửi và nhật ký. |
| Elasticsearch | Phương án sơ bộ cho hồ sơ có thuộc tính linh hoạt và truy vấn segment. Mapping theo kiểu của `cdp_fields`. |
| Redis | Điều phối lượt quét lịch bằng khóa có thời hạn giữa các instance. |
| R2 Standard | Bucket riêng tư giữ CSV gốc. MySQL ghi khóa object và thông tin đợt nhập. Kiểm tra dung lượng và thời hạn lưu khi triển khai. |
| HTTPS công khai | URL để người thử mở link theo dõi và để nhà cung cấp gọi webhook. URL ổn định cho nghiệm thu. Có thể dùng tunnel khi thử local. |

CSV đi qua các bước tải lên, lưu file, phân tích theo `cdp_fields`, xem trước, xác nhận và ghi profile. Kiểu field được dùng nhất quán cho CSV, mapping ES, bộ lọc, điều kiện và biến template. Email lưu subject, nội dung và biến. ZNS lưu mã template của nhà cung cấp, tham số, ánh xạ và trạng thái khả dụng. Nội dung đã duyệt thuộc hệ thống Zalo.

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
- Tích hợp kênh: `ConnectorHandlerFactory.java` và các handler tương ứng trong marketing orchestration. Đối chiếu adapter hiện có với hợp đồng của provider đã chọn.
- Backend hiện có: `CjoDraftService.confirm()`, `DeepSeekCjoGenerator`, `src/main/resources/schema.sql` và [danh mục tài nguyên mẫu](../../src/main/resources/sample-data/journey-catalog.json).

## Còn mở

| Quyết định | Câu hỏi cần chốt |
| --- | --- |
| DB và nguồn dữ liệu chính | ES giữ profile gốc hay chỉ giữ bản phục vụ truy vấn? Nếu dùng bản truy vấn, nguồn gốc, đồng bộ và cách dựng lại là gì? |
| Dữ liệu khi chạy node | Đọc thuộc tính mới nhất hay bản chụp lúc vào hành trình? Danh sách khách đã được chốt riêng ở đầu lượt. |
| Thiết kế DB | Schema chính thức, quy tắc kiểu và field thiếu, mapping, chỉ mục, khóa duy nhất, lưu trữ và khôi phục. |
| Gửi Email | Xác minh quyền dùng tên miền, khả năng gửi nhiều hộp thư thử và webhook trước khi chốt Resend hoặc Brevo. |
| Gửi ZNS | Xác minh tài nguyên OA, ứng dụng, template cho các kịch bản và hợp đồng nhận phản hồi. |
| Triển khai | Nền tảng host, URL, thông số worker, thời hạn giữ CSV và ngưỡng chạy bù. Ba giờ từng được dùng để minh họa. |
