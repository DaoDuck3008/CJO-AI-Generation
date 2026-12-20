# CJO AI Agent

Backend hiện dùng Java 21, Spring Boot, MySQL và DeepSeek để tạo, kiểm tra và xác nhận bản nháp hành trình. Xác nhận sẽ lưu các node vào MySQL. Xem [tài liệu dự án](docs/project/README.md) để biết phạm vi UI, agent và bộ thực thi hành trình.

## Chạy local

Cấu hình riêng của máy đặt trong `application-local.yml` ở gốc repo, đã được Git bỏ qua. Chỉnh MySQL, Elasticsearch, kho CSV/R2 và DeepSeek trong file này, rồi chạy từ gốc repo với profile `local`:

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

Trong IDE, đặt working directory là gốc repo và active profile là `local`. File ở gốc repo được Spring Boot đọc khi chạy và được giữ ngoài bản jar. Compose đọc cấu hình từ `.env`, vì vậy giá trị MySQL trong hai cấu hình cần khớp nhau.

Cần JDK 21, Maven, Docker Compose, PowerShell 7 và API key DeepSeek. Từ thư mục repo:

```powershell
docker compose up -d --wait
$env:DEEPSEEK_API_KEY = Read-Host 'DeepSeek API key' -MaskInput
mvn spring-boot:run
```

| Dịch vụ | Địa chỉ local | Cấu hình cổng |
| --- | --- | --- |
| Spring Boot | `http://127.0.0.1:8085` | `CJO_SERVER_PORT` |
| MySQL | `127.0.0.1:33306` | `CJO_DB_PORT` |
| Elasticsearch | `http://127.0.0.1:39200` | `CJO_ES_PORT` |
| Redis | `127.0.0.1:36379` | `CJO_REDIS_PORT` |

MySQL mặc định dùng database `cjo_ai_agent` và user `cjo_agent`. Đặt cùng `CJO_DB_NAME`, `CJO_DB_USERNAME` và `CJO_DB_PASSWORD` cho Compose và Spring, hoặc ghi đè JDBC bằng `CJO_DB_URL` khi Spring kết nối tới một instance khác. Compose gắn volume và kiểm tra health cho cả ba dịch vụ. Elasticsearch và Redis trong cấu hình này chỉ bind cổng host trên loopback và dành cho local. Có thể đổi JVM heap của ES qua `CJO_ES_JAVA_OPTS`.

Flyway tạo schema và nạp seed campaign, prompt, kết nối và mẫu gửi khi backend khởi động. Danh mục tạo bản nháp đọc Segment, CDPField, kết nối và phiên bản mẫu hiện hành từ MySQL. Luồng catalog và bản nháp có thể chạy với riêng MySQL. Nạp hồ sơ mẫu, nhập CSV và xem hồ sơ khớp Segment cần Elasticsearch.

### Mở giao diện CJO

Cần Node.js 22 trở lên. Mở terminal khác ở gốc repo:

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

Mở `http://127.0.0.1:3000`. Frontend chuyển tiếp `/api` tới Spring Boot ở `http://127.0.0.1:8085` theo mặc định. Nếu đổi địa chỉ hoặc cổng backend, đặt `CJO_API_ORIGIN` trước khi chạy dev hoặc build, ví dụ `$env:CJO_API_ORIGIN = 'http://127.0.0.1:8086'`. Để thử bản build, chạy `npm.cmd --prefix frontend run build` rồi `npm.cmd --prefix frontend run start`.

### Kiểm tra cảnh báo hydration khi phát triển UI

Nếu Next.js báo HTML phía server khác trình duyệt, xem phần diff trong thông báo. Trường hợp thẻ `html` xuất hiện class `mdl-js` là dấu hiệu có script ngoài ứng dụng sửa DOM. Source CJO hiện không tạo class này. Mở cùng trang bằng cửa sổ Guest hoặc hồ sơ trình duyệt tắt extension để đối chiếu, sau đó tắt từng extension được phép chạy trên localhost để xác định nguồn.

Root layout chấp nhận khác biệt thuộc tính trên thẻ `html` bằng `suppressHydrationWarning`. Cảnh báo ở component bên trong vẫn cần kiểm tra dữ liệu render lần đầu, thời gian, số ngẫu nhiên và cấu trúc HTML. Sau khi sửa, tải lại bằng `Ctrl+Shift+R` và xem Console trong DevTools. Tham khảo [hướng dẫn hydration của Next.js](https://nextjs.org/docs/messages/react-hydration-error).

### Chạy Journey giả lập

Đặt `$env:CJO_RUNTIME_ENABLED='true'` trước khi khởi động backend với MySQL, Elasticsearch và Redis. Runtime mặc định xét các Journey ACTIVE đầu mỗi giờ. Worker xử lý các bước đến hạn trong cùng lượt quét. Ví dụ WAIT đến 09:12 sẽ được xử lý trong lượt 10:00. Xem trạng thái và timeline từ **Lịch sử kỳ chạy** trong Journey.

Backend áp dụng Flyway V13 khi khởi động. Migration chuyển graph lịch sử, tiến độ và lần gửi sang schema mới rồi dọn các bảng runtime cũ. Dùng `SPRING_DATASOURCE_URL` để trỏ rõ tới DB thử khi kiểm tra với profile local.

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

Chỉ bật `CJO_DB_BASELINE_EXISTING` trong lần chuyển DB PoC đã xác minh. Flyway ghi baseline ở version 0, áp dụng lần lượt V1 tạo bảng còn thiếu, V2 nâng cấp dữ liệu lịch sử và V3 nạp seed. Lần khởi động sau dùng lịch sử Flyway đã ghi. MySQL chỉ dùng các biến khởi tạo khi volume còn trống. Khi cần đổi tên database, sao lưu và khôi phục vào database mới rồi kiểm tra trước khi chuyển JDBC. [Thiết lập baseline của Flyway](https://documentation.red-gate.com/flyway/reference/configuration/flyway-namespace/flyway-baseline-on-migrate-setting)

## Cấu hình theo môi trường

Đặt mật khẩu MySQL và khóa DeepSeek trong biến tiến trình hoặc secret store của môi trường. Compose có thể đọc giá trị local từ `.env` đã bị Git bỏ qua. Spring chạy trên host nhận biến từ tiến trình gọi Maven. Đặt cùng giá trị MySQL ở hai nơi. Log backend hiện có ID bản nháp và campaign để đối chiếu. Log scheduler và worker sẽ bổ sung ID lượt, task và lần gửi ở các phase tương ứng.

Khi nối nhập CSV ở Phase 03, dùng bucket R2 Standard riêng tư và riêng theo môi trường. Dự kiến truyền tên bucket qua `CJO_R2_BUCKET` và endpoint `https://<ACCOUNT_ID>.r2.cloudflarestorage.com` qua `CJO_R2_ENDPOINT`. Client S3 dùng region `auto` và lấy `CJO_R2_ACCESS_KEY_ID` cùng `CJO_R2_SECRET_ACCESS_KEY` từ secret store với quyền giới hạn trên bucket đó. Cổng lưu trữ dùng khóa `imports/<import_id>/original.csv` và tạo object có điều kiện để việc thử lại giữ tệp gốc. Đặt quy tắc lifecycle **Delete after 30 days** cho prefix `imports/` trong Settings của bucket. Chỉnh số ngày ở cấu hình lifecycle của từng môi trường. [R2 S3 API](https://developers.cloudflare.com/r2/api/s3/api/) · [R2 Object lifecycles](https://developers.cloudflare.com/r2/buckets/object-lifecycles/)

## Tạo một bản nháp

Tạo Segment **Khách bảo dưỡng** trên UI với điều kiện `scenario = maintenance`. Có thể nạp `profiles-v1` để xem trước hồ sơ khớp. Trong một terminal khác, nạp prompt [v5](prompts/v5.md) nếu chưa có, rồi dùng ID của Segment vừa tạo. Cổng trong ví dụ dùng giá trị mặc định.

```powershell
$base = 'http://127.0.0.1:8085/api/v1'
$promptUri = "$base/prompt-versions"
$prompt = Invoke-RestMethod -Uri $promptUri |
    Where-Object { $_.version -eq 'v5' } | Select-Object -First 1
if ($null -eq $prompt) {
    $promptBody = @{
        version = 'v5'
        content = Get-Content -LiteralPath 'prompts/v5.md' -Raw -Encoding utf8
    } | ConvertTo-Json
    $prompt = Invoke-RestMethod -Method Post -Uri $promptUri `
        -ContentType 'application/json; charset=utf-8' -Body $promptBody
}

$catalog = Invoke-RestMethod -Uri "$base/journey-catalog"
$segmentId = $catalog.resources.segments.PSObject.Properties.Value |
    Where-Object { $_.description -eq 'Khách bảo dưỡng' } |
    Select-Object -ExpandProperty id -First 1
if ($null -eq $segmentId) { throw 'Chưa có Segment Khách bảo dưỡng trong catalog.' }
$body = @{
    description = 'Lúc 8 giờ sáng ngày 15/01/2027 giờ Việt Nam, gửi Email bằng mẫu demo-maintenance cho nhóm Khách bảo dưỡng.'
    segmentIds = @($segmentId)
    promptVersionId = $prompt.id
} | ConvertTo-Json
$job = Invoke-RestMethod -Method Post -Uri "$base/cjo-drafts" `
    -ContentType 'application/json; charset=utf-8' -Body $body
$draftUri = "$base/cjo-drafts/$($job.id)"
Invoke-RestMethod -Uri $draftUri | ConvertTo-Json -Depth 20
```

Gọi lại `GET $draftUri` khi còn `PENDING` hoặc `RUNNING`. Khi thấy `READY_FOR_REVIEW`, kiểm tra preview rồi gọi `Invoke-RestMethod -Method Post -Uri "$draftUri/confirm"`. Thành công sẽ trả `CONFIRMED`. Với `NEEDS_INPUT` hoặc `UNSUPPORTED`, đọc `preview.issue`. Với `FAILED`, xem `error` và log.

Bản nháp mới lưu `connectorId`, `templateId` và `templateVersion` trong `configuration.email` hoặc `configuration.zns`. Các khóa cũ trong bản nháp PoC vẫn đọc được. Kiểm tra cấu hình gửi thật và gửi thử thuộc Phase 06.

Luồng backend được mô tả trong [sơ đồ xử lý bản nháp](docs/project/diagrams/journey-draft-flow.mmd). Dừng Spring bằng `Ctrl+C` và dùng `docker compose down` với cùng tên project đã dùng lúc khởi động. Lệnh này giữ các volume dữ liệu.

## Kiểm tra

Chạy `mvn test` với JDK 21. Hồi quy bản nháp dùng phản hồi AI giả. Test lưu CSV dùng adapter trong bộ nhớ. Chạy thêm [smoke test Flyway và MySQL](docs/project/plans/02-foundation-and-storage.md#chạy-lại-smoke-test-mysql) trên database thử riêng.
