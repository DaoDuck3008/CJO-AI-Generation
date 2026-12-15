# CJO AI Agent

Backend hiện dùng Java 21, Spring Boot, MySQL và DeepSeek để tạo, kiểm tra và xác nhận bản nháp hành trình. Xác nhận sẽ lưu các node vào MySQL. Xem [tài liệu dự án](docs/project/README.md) để biết phạm vi UI, agent và bộ thực thi hành trình.

## Chạy local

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

Flyway tạo schema và nạp seed campaign, prompt của PoC khi backend khởi động. Danh mục tài nguyên vẫn đọc [file mẫu](src/main/resources/sample-data/journey-catalog.json). Luồng bản nháp hiện chỉ cần MySQL, có thể chạy riêng bằng `docker compose up -d --wait mysql`. Seed hồ sơ khách và nhập CSV trực tiếp vào Elasticsearch bắt đầu ở [Phase 03](docs/project/plans/03-data-and-channel-resources.md).

### Mở giao diện CJO

Cần Node.js 22 trở lên. Mở terminal khác ở gốc repo:

```powershell
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run dev
```

Mở `http://127.0.0.1:3000`. Frontend chuyển tiếp `/api` tới Spring Boot ở `http://127.0.0.1:8085` theo mặc định. Nếu đổi địa chỉ hoặc cổng backend, đặt `CJO_API_ORIGIN` trước khi chạy dev hoặc build, ví dụ `$env:CJO_API_ORIGIN = 'http://127.0.0.1:8086'`. Để thử bản build, chạy `npm.cmd --prefix frontend run build` rồi `npm.cmd --prefix frontend run start`.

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

Trong một terminal khác, nạp prompt [v5](prompts/v5.md) nếu chưa có. Sau đó lấy segment từ API và gửi yêu cầu. Cổng trong ví dụ dùng giá trị mặc định.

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
$body = @{
    description = 'Lúc 8 giờ sáng ngày 15/01/2027 giờ Việt Nam, gửi mẫu giới thiệu CNTT cho nhóm thí sinh quan tâm ngành CNTT.'
    segmentIds = @($catalog.resources.segments.cntt_quan_tam.id)
    promptVersionId = $prompt.id
} | ConvertTo-Json
$job = Invoke-RestMethod -Method Post -Uri "$base/cjo-drafts" `
    -ContentType 'application/json; charset=utf-8' -Body $body
$draftUri = "$base/cjo-drafts/$($job.id)"
Invoke-RestMethod -Uri $draftUri | ConvertTo-Json -Depth 20
```

Gọi lại `GET $draftUri` khi còn `PENDING` hoặc `RUNNING`. Khi thấy `READY_FOR_REVIEW`, kiểm tra preview rồi gọi `Invoke-RestMethod -Method Post -Uri "$draftUri/confirm"`. Thành công sẽ trả `CONFIRMED`. Với `NEEDS_INPUT` hoặc `UNSUPPORTED`, đọc `preview.issue`. Với `FAILED`, xem `error` và log.

Luồng backend được mô tả trong [sơ đồ xử lý bản nháp](docs/project/diagrams/journey-draft-flow.mmd). Dừng Spring bằng `Ctrl+C` và dùng `docker compose down` với cùng tên project đã dùng lúc khởi động. Lệnh này giữ các volume dữ liệu.

## Kiểm tra

Chạy `mvn test` với JDK 21. Hồi quy bản nháp dùng phản hồi AI giả. Test lưu CSV dùng adapter trong bộ nhớ. Chạy thêm [smoke test Flyway và MySQL](docs/project/plans/02-foundation-and-storage.md#chạy-lại-smoke-test-mysql) trên database thử riêng.
