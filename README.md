# CJO AI Agent

Backend dùng Java 21, Spring Boot và MySQL để quản lý, kiểm tra và phát hành Journey. Xem [tài liệu dự án](docs/project/README.md) để biết phạm vi UI, trợ lý và bộ thực thi hành trình.

## Chạy local

Cần JDK 21, Maven và Docker Compose. Từ gốc repo:

```powershell
docker compose up -d --wait
mvn spring-boot:run
```

| Dịch vụ | Địa chỉ local | Nơi đặt cổng |
| --- | --- | --- |
| Spring Boot | `http://127.0.0.1:8085` | `server.port` |
| Link theo dõi email | `http://127.0.0.1:8086` | `cjo.public.port` |
| MySQL | `127.0.0.1:33306` | `compose.yaml` và `spring.datasource.url` |
| Elasticsearch | `http://127.0.0.1:39200` | `compose.yaml` và `cjo.profiles.elastic-url` |
| Redis | `127.0.0.1:36379` | `compose.yaml` và `spring.data.redis.port` |

### Cấu hình

Dự án demo dùng giá trị cố định trong file, không cần đặt biến môi trường:

- `src/main/resources/application.yml`: giá trị chung, có trong Git.
- `src/main/resources/application-local.yml`: khóa API, R2, Resend và giá trị riêng của máy. Giá trị ở đây ghi đè file chung. File được Git bỏ qua và profile `local` bật sẵn.
- `compose.yaml`: MySQL, Elasticsearch và Redis. Khi đổi cổng hoặc tài khoản, sửa cả giá trị tương ứng của Spring.

`application-local.yml` nằm trong thư mục resources nên được đóng gói vào file jar. Không chia sẻ jar build từ máy có khóa thật.

MySQL dùng database `cjo_ai_agent` và user `cjo_agent`. Ba dịch vụ có volume riêng, có kiểm tra health và chỉ mở cổng trên máy local.

Flyway tạo schema và nạp seed Campaign, kết nối và mẫu gửi khi backend khởi động. Nạp hồ sơ mẫu, nhập CSV và xem hồ sơ khớp Segment cần Elasticsearch.

### Mở giao diện CJO

Cần Node.js 22 trở lên. Mở terminal khác ở gốc repo:

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

Mở `http://127.0.0.1:3000`. Frontend chuyển tiếp `/api` tới Spring Boot ở `http://127.0.0.1:8085`. Nếu đổi cổng backend, sửa `backendOrigin` trong `frontend/next.config.ts`. Để thử bản build, chạy `npm.cmd --prefix frontend run build` rồi `npm.cmd --prefix frontend run start`.

### Kiểm tra cảnh báo hydration khi phát triển UI

Nếu Next.js báo HTML phía server khác trình duyệt, xem phần diff trong thông báo. Trường hợp thẻ `html` xuất hiện class `mdl-js` là dấu hiệu có script ngoài ứng dụng sửa DOM. Source CJO hiện không tạo class này. Mở cùng trang bằng cửa sổ Guest hoặc hồ sơ trình duyệt tắt extension để đối chiếu, sau đó tắt từng extension được phép chạy trên localhost để xác định nguồn.

Root layout chấp nhận khác biệt thuộc tính trên thẻ `html` bằng `suppressHydrationWarning`. Cảnh báo ở component bên trong vẫn cần kiểm tra dữ liệu render lần đầu, thời gian, số ngẫu nhiên và cấu trúc HTML. Sau khi sửa, tải lại bằng `Ctrl+Shift+R` và xem Console trong DevTools. Tham khảo [hướng dẫn hydration của Next.js](https://nextjs.org/docs/messages/react-hydration-error).

### Chạy Journey giả lập

Runtime bật sẵn qua `cjo.runtime.enabled`, cần MySQL, Elasticsearch và Redis đang chạy. Scheduler xét các Journey ACTIVE mỗi phút để mở kỳ đến hạn. Worker chạy riêng, nhận các bước đến hạn sau mỗi 5 giây. Ví dụ WAIT đến 09:12 sẽ được xử lý trong vài giây sau 09:12 nếu worker không bận. Xem trạng thái và timeline từ **Lịch sử kỳ chạy** trong Journey.

Backend áp dụng Flyway V13 khi khởi động. Migration chuyển graph lịch sử, tiến độ và lần gửi sang schema mới rồi dọn các bảng runtime cũ. Khi cần thử trên DB khác, đổi `spring.datasource.url` trong `application-local.yml` trước khi chạy.

### Xem log

Mỗi lượt quét ghi `Scan idle` hoặc `Scan finished`, mỗi kỳ mở ghi `Run opened` với số khách khớp, ghi danh và bỏ qua. Worker chỉ ghi `Worker finished` khi có xử lý. Cột `requestId` mang mã lượt dạng `scan-…`, `work-…`, `manual-…` hoặc `recover-…`, dùng để lọc log của một lượt.

Log ghi ra console và `_local/logs/cjo.log` (UTF-8), tách file khi đạt 10 MB, giữ 14 ngày và tối đa 200 MB. Khi chạy nhiều instance trên một máy, đặt `logging.file.name` khác nhau.

### Theo dõi mở thư và bấm nút

Đặt `cjo.public.base-url` trong `application-local.yml` để gắn ảnh và nút theo dõi vào email. Để trống thì email được gửi nguyên bản. Khi thử trên máy với kết nối giả lập, dùng `http://127.0.0.1:8086`. Khi gửi thật, dùng URL HTTPS của tunnel trỏ vào cổng 8086. Không trỏ tunnel vào cổng 8085 vì API quản trị không có đăng nhập. Khi chạy nhiều instance trên một máy, đặt `cjo.public.port` khác nhau.

Để nhận trạng thái giao tin, khai báo `<URL công khai>/webhooks/resend` trên trang Webhooks của Resend, chọn các sự kiện `email.sent`, `email.delivered`, `email.delivery_delayed`, `email.bounced`, `email.complained`, `email.failed` và `email.suppressed`. Đặt secret `whsec_...` vào `resend.webhook` trong `application-local.yml`. Thiếu secret thì mọi webhook bị từ chối.

Dùng **Chèn nút theo dõi** trong trình soạn mẫu Email, hoặc tự đánh dấu tối đa một nút trong HTML, ví dụ `<a data-cjo-track href="https://...">Xác nhận lịch</a>`. Bỏ `href` để hiện trang "Đã xác nhận" của CJO.

### Nhập hồ sơ

R2 dùng cặp **Access Key ID** và **Secret Access Key** được cấp cho S3 API. Điền lần lượt vào `cjo.profiles.r2.access-key` và `cjo.profiles.r2.secret-key` trong file local. Nếu log báo `Credential access key has length ..., should be 32`, kiểm tra lại Access Key ID. Sau khi sửa credential, khởi động lại backend.

Chạy MySQL và Elasticsearch (`docker compose up -d --wait mysql elasticsearch`), khởi động Spring Boot rồi mở trang **Hồ sơ**. Tại đây có thể tạo từng hồ sơ, thêm CDPField hoặc mở **Nhập CSV** để tải tệp, xem trước và xác nhận. Dùng **Nạp hồ sơ mẫu** trong trang nhập để nạp fixture `profiles-v1`.

Cấu hình hiện tại lưu CSV gốc trên R2 (`cjo.profiles.storage: r2`), cần đủ bốn giá trị trong `cjo.profiles.r2`. Để chạy không cần R2, đặt `cjo.profiles.storage: local`, tệp được giữ trong `_local/profile-csv/`. Giữ nguyên lựa chọn kho trong lúc còn đợt nhập cần tiếp tục. Xem [hợp đồng nhập hồ sơ](docs/project/profile-search.md#hợp-đồng-api-bước-2).

### Dùng lại database cũ

Với volume từ repo `cjo-ai-poc`, dùng lại tên Compose project `cjo-ai-poc`. Sửa tên database và user trong `compose.yaml` cùng `spring.datasource` theo dữ liệu đã khởi tạo (mặc định của PoC là `cjo_ai_poc` và `cjo_poc`). Ở lần chạy đầu, đặt `spring.flyway.baseline-on-migrate: true` trong `application-local.yml` rồi bỏ đi sau khi migration xong. Chạy thử trên bản sao trước.

Chỉ bật baseline cho database cũ chưa có lịch sử Flyway. Flyway bắt đầu từ version 0 và chạy các migration theo thứ tự. V16 xóa dữ liệu trong ba bảng PoC `activation_nodes`, `activations` và `prompt_versions`. Sao lưu database cũ trước khi nâng cấp nếu cần tra cứu lại dữ liệu PoC.

## Lưu CSV trên R2

Dùng bucket R2 Standard riêng tư. Đặt `endpoint` (`https://<ACCOUNT_ID>.r2.cloudflarestorage.com`), `bucket`, `access-key` và `secret-key` trong `cjo.profiles.r2` của `application-local.yml`. Client S3 dùng region `auto`, khóa chỉ cần quyền trên bucket đó. CSV nằm ở `imports/<import_id>/original.csv` và được tạo có điều kiện để lần thử lại giữ tệp gốc. Đặt quy tắc lifecycle **Delete after 30 days** cho prefix `imports/` trong Settings của bucket. [R2 S3 API](https://developers.cloudflare.com/r2/api/s3/api/) · [R2 Object lifecycles](https://developers.cloudflare.com/r2/buckets/object-lifecycles/)

## Tạo một bản nháp

Từ trang **Campaign**, mở campaign cần dùng, chọn tạo Journey, chọn Segment và dựng graph trong editor. Lưu bản nháp, kiểm tra cấu hình rồi phát hành khi sẵn sàng.

## Kiểm tra

Chạy `mvn verify` với JDK 21. Khi kiểm thử migration hoặc runtime, dùng database thử riêng và tài nguyên gửi giả lập.
