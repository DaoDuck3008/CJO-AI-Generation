# CJO AI Agent

Backend dùng Java 21, Spring Boot và MySQL để quản lý, kiểm tra và phát hành Journey. Xem [tài liệu dự án](docs/project/README.md) để biết phạm vi UI, trợ lý và bộ thực thi hành trình.

## Chạy local

Cấu hình riêng của máy đặt trong `application-local.yml` ở gốc repo, đã được Git bỏ qua. Chỉnh MySQL, Elasticsearch, kho CSV/R2 trong file này, rồi chạy từ gốc repo với profile `local`:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

Trong IDE, đặt working directory là gốc repo và active profile là `local`. File ở gốc repo được Spring Boot đọc khi chạy và được giữ ngoài bản jar. Compose đọc cấu hình từ `.env`, vì vậy giá trị MySQL trong hai cấu hình cần khớp nhau.

Cần JDK 21, Maven, Docker Compose và PowerShell 7. Từ thư mục repo:

```powershell
docker compose up -d --wait
mvn spring-boot:run
```

| Dịch vụ | Địa chỉ local | Cấu hình cổng |
| --- | --- | --- |
| Spring Boot | `http://127.0.0.1:8085` | `CJO_SERVER_PORT` |
| Link theo dõi email | `http://127.0.0.1:8086` | `CJO_PUBLIC_PORT` |
| MySQL | `127.0.0.1:33306` | `CJO_DB_PORT` |
| Elasticsearch | `http://127.0.0.1:39200` | `CJO_ES_PORT` |
| Redis | `127.0.0.1:36379` | `CJO_REDIS_PORT` |

MySQL mặc định dùng database `cjo_ai_agent` và user `cjo_agent`. Đặt cùng `CJO_DB_NAME`, `CJO_DB_USERNAME` và `CJO_DB_PASSWORD` cho Compose và Spring, hoặc ghi đè JDBC bằng `CJO_DB_URL` khi Spring kết nối tới một instance khác. Compose gắn volume và kiểm tra health cho cả ba dịch vụ. Elasticsearch và Redis trong cấu hình này chỉ bind cổng host trên loopback và dành cho local. Có thể đổi JVM heap của ES qua `CJO_ES_JAVA_OPTS`.

Flyway tạo schema và nạp seed Campaign, kết nối và mẫu gửi khi backend khởi động. Nạp hồ sơ mẫu, nhập CSV và xem hồ sơ khớp Segment cần Elasticsearch.

### Mở giao diện CJO

Cần Node.js 22 trở lên. Mở terminal khác ở gốc repo:

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

Mở `http://127.0.0.1:3000`. Frontend chuyển tiếp `/api` tới Spring Boot ở `http://127.0.0.1:8085` theo mặc định. Nếu đổi địa chỉ hoặc cổng backend, đặt `CJO_API_ORIGIN` trước khi chạy dev hoặc build, ví dụ `$env:CJO_API_ORIGIN = 'http://127.0.0.1:8087'`. Để thử bản build, chạy `npm.cmd --prefix frontend run build` rồi `npm.cmd --prefix frontend run start`.

### Kiểm tra cảnh báo hydration khi phát triển UI

Nếu Next.js báo HTML phía server khác trình duyệt, xem phần diff trong thông báo. Trường hợp thẻ `html` xuất hiện class `mdl-js` là dấu hiệu có script ngoài ứng dụng sửa DOM. Source CJO hiện không tạo class này. Mở cùng trang bằng cửa sổ Guest hoặc hồ sơ trình duyệt tắt extension để đối chiếu, sau đó tắt từng extension được phép chạy trên localhost để xác định nguồn.

Root layout chấp nhận khác biệt thuộc tính trên thẻ `html` bằng `suppressHydrationWarning`. Cảnh báo ở component bên trong vẫn cần kiểm tra dữ liệu render lần đầu, thời gian, số ngẫu nhiên và cấu trúc HTML. Sau khi sửa, tải lại bằng `Ctrl+Shift+R` và xem Console trong DevTools. Tham khảo [hướng dẫn hydration của Next.js](https://nextjs.org/docs/messages/react-hydration-error).

### Chạy Journey giả lập

Đặt `$env:CJO_RUNTIME_ENABLED='true'` trước khi khởi động backend với MySQL, Elasticsearch và Redis. Runtime mặc định xét các Journey ACTIVE đầu mỗi giờ. Worker xử lý các bước đến hạn trong cùng lượt quét. Ví dụ WAIT đến 09:12 sẽ được xử lý trong lượt 10:00. Xem trạng thái và timeline từ **Lịch sử kỳ chạy** trong Journey.

Backend áp dụng Flyway V13 khi khởi động. Migration chuyển graph lịch sử, tiến độ và lần gửi sang schema mới rồi dọn các bảng runtime cũ. Dùng `SPRING_DATASOURCE_URL` để trỏ rõ tới DB thử khi kiểm tra với profile local.

### Xem log

Log ghi ra console và `_local/logs/cjo.log` (UTF-8), tách file khi đạt 10 MB, giữ 14 ngày và tối đa 200 MB. Khi chạy nhiều instance trên một máy, đặt `LOGGING_FILE_NAME` khác nhau.

### Theo dõi mở thư và bấm nút

Đặt `CJO_PUBLIC_BASE_URL` để gắn ảnh và nút theo dõi vào email. Để trống thì email được gửi nguyên bản. Khi thử trên máy với kết nối giả lập, dùng `http://127.0.0.1:8086`. Khi gửi thật, dùng URL HTTPS của tunnel trỏ vào cổng 8086. Không trỏ tunnel vào cổng 8085 vì API quản trị không có đăng nhập. Khi chạy nhiều instance trên một máy, đặt `CJO_PUBLIC_PORT` khác nhau.

Để nhận trạng thái giao tin, khai báo `<URL công khai>/webhooks/resend` trên trang Webhooks của Resend, chọn các sự kiện `email.sent`, `email.delivered`, `email.delivery_delayed`, `email.bounced`, `email.complained`, `email.failed` và `email.suppressed`. Đặt secret `whsec_...` vào `RESEND_WEBHOOK_SECRET` hoặc `resend.webhook` trong `application-local.yml`. Thiếu secret thì mọi webhook bị từ chối.

Dùng **Chèn nút theo dõi** trong trình soạn mẫu Email, hoặc tự đánh dấu tối đa một nút trong HTML, ví dụ `<a data-cjo-track href="https://...">Xác nhận lịch</a>`. Bỏ `href` để hiện trang "Đã xác nhận" của CJO.

### Nhập hồ sơ

R2 dùng cặp **Access Key ID** và **Secret Access Key** được cấp cho S3 API. Điền lần lượt vào `cjo.profiles.r2.access-key` và `cjo.profiles.r2.secret-key` trong file local. Nếu log báo `Credential access key has length ..., should be 32`, kiểm tra lại Access Key ID. Sau khi sửa credential, khởi động lại backend.

Để kiểm tra ghi, đọc và chống ghi đè một CSV mẫu trên bucket thật bằng cấu hình `application-local.yml`, đặt `$env:CJO_R2_SMOKE='true'` rồi chạy `mvn "-Dtest=R2OriginalCsvStorageSmokeTest" test`. Ca thử thành công để lại một object mẫu dưới `imports/<id>/original.csv` và in khóa object ra terminal.

Chạy MySQL và Elasticsearch (`docker compose up -d --wait mysql elasticsearch`), khởi động Spring Boot rồi mở trang **Hồ sơ**. Tại đây có thể tạo từng hồ sơ, thêm CDPField hoặc mở **Nhập CSV** để tải tệp, xem trước và xác nhận. Dùng **Nạp hồ sơ mẫu** trong trang nhập để nạp fixture `profiles-v1`.

Mặc định backend giữ CSV gốc trong `_local/profile-csv/` để chạy demo trên máy local. Có thể đổi thư mục bằng `CJO_CSV_LOCAL_DIR`. Để dùng R2, đặt `CJO_CSV_STORAGE=r2`, `CJO_R2_ENDPOINT`, `CJO_R2_BUCKET`, `CJO_R2_ACCESS_KEY_ID` và `CJO_R2_SECRET_ACCESS_KEY` trong môi trường chạy Spring Boot. Cấu hình quy tắc hết hạn 30 ngày theo tiền tố `imports/` trên bucket riêng tư trước khi dùng. Giữ nguyên lựa chọn kho trong lúc còn đợt cần tiếp tục. Xem [hợp đồng nhập hồ sơ](docs/project/profile-search.md#hợp-đồng-api-bước-2).

### Dùng lại database cũ

Với volume từ repo `cjo-ai-poc`, dùng lại tên Compose project và thông tin database đã khởi tạo. Trước lần chuyển sang Flyway, xác minh tên database và chạy thử trên bản sao. Ví dụ dưới đây dùng tên mặc định của PoC. Cấu hình cổng và mật khẩu theo dữ liệu thực tế.

```powershell
$env:CJO_DB_NAME = 'cjo_ai_poc'
$env:CJO_DB_USERNAME = 'cjo_poc'
docker compose -p cjo-ai-poc up -d --wait mysql
$env:CJO_DB_BASELINE_EXISTING = 'true'
try {
    mvn spring-boot:run
} finally {
    Remove-Item Env:CJO_DB_BASELINE_EXISTING
}
```

Chỉ bật `CJO_DB_BASELINE_EXISTING` cho database cũ chưa có lịch sử Flyway. Flyway bắt đầu từ version 0 và chạy các migration theo thứ tự. V16 xóa dữ liệu trong ba bảng PoC `activation_nodes`, `activations` và `prompt_versions`. Sao lưu database cũ trước khi nâng cấp nếu cần tra cứu lại dữ liệu PoC.

## Cấu hình theo môi trường

Đặt mật khẩu MySQL trong biến tiến trình hoặc secret store của môi trường. Compose có thể đọc giá trị local từ `.env` đã bị Git bỏ qua. Spring chạy trên host nhận biến từ tiến trình gọi Maven. Đặt cùng giá trị MySQL ở hai nơi. Log backend hiện có ID bản nháp và campaign để đối chiếu. Log scheduler và worker sẽ bổ sung ID lượt, task và lần gửi ở các phase tương ứng.

Khi nối nhập CSV ở Phase 03, dùng bucket R2 Standard riêng tư và riêng theo môi trường. Dự kiến truyền tên bucket qua `CJO_R2_BUCKET` và endpoint `https://<ACCOUNT_ID>.r2.cloudflarestorage.com` qua `CJO_R2_ENDPOINT`. Client S3 dùng region `auto` và lấy `CJO_R2_ACCESS_KEY_ID` cùng `CJO_R2_SECRET_ACCESS_KEY` từ secret store với quyền giới hạn trên bucket đó. Cổng lưu trữ dùng khóa `imports/<import_id>/original.csv` và tạo object có điều kiện để việc thử lại giữ tệp gốc. Đặt quy tắc lifecycle **Delete after 30 days** cho prefix `imports/` trong Settings của bucket. Chỉnh số ngày ở cấu hình lifecycle của từng môi trường. [R2 S3 API](https://developers.cloudflare.com/r2/api/s3/api/) · [R2 Object lifecycles](https://developers.cloudflare.com/r2/buckets/object-lifecycles/)

## Tạo một bản nháp

Từ trang **Campaign**, mở campaign cần dùng, chọn tạo Journey, chọn Segment và dựng graph trong editor. Lưu bản nháp, kiểm tra cấu hình rồi phát hành khi sẵn sàng.

## Kiểm tra

Chạy `mvn verify` với JDK 21. Khi kiểm thử migration hoặc runtime, dùng database thử riêng và tài nguyên gửi giả lập.
