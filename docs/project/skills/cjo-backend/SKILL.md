---
name: cjo-backend
description: Implement, refactor, or review Spring Boot backend in cjo-ai-agent using its Java formatting, API error contract, storage boundaries, transaction rules, and phase plans.
---

# Backend CJO

Đọc [điểm vào dự án](../../README.md), [phạm vi](../../scope.md), [kiến trúc](../../architecture.md), [schema](../../mysql-schema.md) và plan đang thực thi trong [danh mục](../../plans/README.md). Đối chiếu source và migration để xác định phần đã triển khai. Ghi quyết định mới đã được người dùng chốt vào tài liệu sở hữu.

## Java và Lombok

- Dùng JDK 21. Chạy `mvn spotless:apply` khi sửa Java. Cấu hình Maven dùng Google Java Format AOSP, căn lề 4 khoảng trắng, sắp import và bỏ import thừa. `mvn verify` kiểm tra format ở phase validate.
- Viết khối có dấu ngoặc cho if, else và vòng lặp. Giữ mỗi câu lệnh trên dòng riêng. Để formatter quyết định xuống dòng tham số, stream, lambda và chuỗi gọi method. Tách biểu thức khi người đọc cần theo dõi nhiều điều kiện hoặc nhiều bước xử lý.
- Dùng `@RequiredArgsConstructor` cho constructor chỉ gán dependency final. Constructor dựng client, chuẩn hóa cấu hình hoặc có annotation tham số giữ phần khởi tạo tường minh. Dùng `@Slf4j` tại lớp ghi log.
- Dùng record cho dữ liệu bất biến. `@Builder` phù hợp với đối tượng nhiều trường khiến constructor khó đọc. Chỉ thêm khi có caller sử dụng. Getter Lombok phải giữ tương thích chữ ký accessor và JSON đang dùng. JPA entity dùng getter và constructor protected khi cần; chọn equals, hashCode và toString dựa trên quan hệ và danh tính entity.
- Viết Javadoc tiếng Việt cho method controller, service và các thao tác persistence chính. Giải thích đầu vào, kết quả hoặc bất biến giao dịch cần hiểu. Comment trong thân method giải thích lý do của khóa, retry, đối soát và chuyển múi giờ. Đặt tên có nghĩa và dùng lại helper hiện có.

## Ranh giới và hợp đồng API

- Theo cấu trúc `layer/domain`, `layer/application` và `layer/infrastructure`. Controller giải mã request và response; service điều phối nghiệp vụ; outbound port và adapter thực hiện I/O. Dùng lại cấu trúc và phương thức hiện có trước khi thêm abstraction hoặc thư viện.
- Mỗi thư mục chỉ chứa đúng loại file của nó. Trong `application`: `service` cho lớp `@Service` tên `*Service`, `validation` cho validator, `exception` cho exception dùng chung, `support` cho helper, `port/outbound` cho interface tên `*Port`, `agent/tool` cho công cụ của trợ lý. Trong `adapter/inbound/web`: `controller`, `dto/request`, `dto/response`, `handler`, `filter`, `support`.
- Khai báo request/response của controller thành record riêng tên `*Request`/`*Response` trong `dto`. Record kết quả của service có thể khai báo trong service sở hữu nó.
- Giữ tương thích API nghiệp vụ và dữ liệu Journey khi thay mô hình editor. Khi đổi DTO, kiểm tra client, Jackson, enum và các payload đã lưu.
- Lỗi HTTP dùng `ApiExceptionHandler` và `application/problem+json`, gồm code, detail, instance và requestId. Giữ field hoặc fieldErrors cho lỗi nhập liệu. `RequestIdFilter` đặt X-Request-Id và MDC. Graph validation trả issues có nodeId, branchKey, path để UI gắn đúng chỗ. Theo hợp đồng cụ thể của endpoint trong plan khi chọn status.
- Lỗi kỹ thuật 5xx ghi exception đầy đủ ở nơi xử lý cuối. Lỗi 4xx dự kiến ghi tóm tắt. Tác vụ nền ghi ID đợt nhập, draft, Journey hoặc lần gửi phù hợp. Giữ secret và dữ liệu liên hệ thô ngoài log. Profile local dùng màu console.
- Danh sách có tìm kiếm, lọc và sắp xếp trước phân trang, sort theo allowlist và có ID để phân định thứ tự. Tôn trọng hợp đồng cursor hoặc page mà frontend đang dùng.

## Dữ liệu và giao dịch

- Elasticsearch là kho chính của hồ sơ; MySQL giữ field, import metadata, Segment, template, Journey và dữ liệu vận hành. R2 giữ CSV gốc. Đọc [hợp đồng hồ sơ](../../profile-search.md) trước khi sửa đường ghi, import hoặc lọc.
- Migration Flyway mới tiếp nối migration hiện có. Giữ nguyên migration đã áp dụng và bảo toàn dữ liệu nghiệp vụ. Nếu chạy thử thay đổi schema thì dùng DB thử riêng.
- Khóa dòng Journey trước thao tác sửa graph và tăng draft_revision trong cùng transaction. Revision dùng chống ghi đè. Mỗi Journey có một bản nháp và một cấu hình đang phát hành. Thay cấu hình chạy theo điều kiện đóng ghi danh và kết thúc các lượt đã chốt trong plan.
- Ghi graph, revision và audit nhất quán trong một transaction. Phản hồi 409 giữ khả năng đối chiếu dữ liệu. Dùng ràng buộc FK/unique để bảo vệ quan hệ và thao tác lặp khi nhiều instance.
- Giữ transaction MySQL ngắn khi gọi ES hoặc provider; xác minh lại trạng thái/dấu phát hành sau I/O theo hợp đồng thao tác. Retry gửi dùng cùng người nhận và nội dung đã chuẩn bị. Kết quả provider chưa rõ phải đối soát trước gửi lại.
- Lưu thời điểm tuyệt đối UTC và múi giờ IANA của Journey. CHECK_CONDITION dùng kiểu/toán tử chung với Segment và chọn nhánh đầu tiên khớp. CHECK_INTERACTION gắn đúng bước gửi nguồn và ngữ cảnh lần gửi theo plan runtime.

## Kiểm chứng và bàn giao

- Bắt buộc: chạy `mvn verify` một lần ở cuối khi có sửa backend. Lệnh này đã kiểm tra format.
- Kiểm thử khác do agent tự quyết định theo thay đổi. Ghi rõ bước nào đã chạy. Nếu có chạy thử, dùng adapter mẫu và DB thử riêng; gửi thật cần người nhận thử được cấu hình và người dùng cho phép.
- Theo quyết định của người dùng, `src/test` chỉ giữ `.gitkeep` trong Git. Nếu tạo ca kiểm thử tạm thì xóa sau khi chạy xong.
- Sau mỗi bước, cập nhật plan với tệp/chức năng đã triển khai, API hoặc trang liên quan, kiểm chứng thực tế, giới hạn còn lại và phần bàn giao. Phân biệt kiểm tra HTTP với thao tác trình duyệt. Dọn tài nguyên thử do lượt làm việc tạo.

## Tham chiếu format

Quy tắc format lấy từ cấu hình `marketing-orchestration-service/pom.xml` trong workspace CDP. Cấu hình thực thi được quản lý tại `pom.xml` của CJO. [Spotless Maven](https://github.com/diffplug/spotless/tree/main/plugin-maven) và [Lombok constructors](https://projectlombok.org/features/constructor) mô tả các công cụ được dùng.
