# CJO AI Agent

Backend hiện dùng Java 21, Spring Boot, MySQL và DeepSeek để tạo, kiểm tra và xác nhận bản nháp hành trình. Xác nhận sẽ lưu các node vào MySQL. Xem [tài liệu dự án](docs/project/README.md) để biết phạm vi UI, agent và bộ thực thi hành trình.

## Chạy local

Cần JDK 21, Maven, Docker Compose, PowerShell 7 và API key DeepSeek. Từ thư mục repo:

```powershell
docker compose up -d --wait mysql
$env:DEEPSEEK_API_KEY = Read-Host 'DeepSeek API key' -MaskInput
mvn spring-boot:run
```

API mặc định ở `http://127.0.0.1:8085`. MySQL dùng cổng `33306`, database `cjo_ai_agent` và user `cjo_agent`. Có thể đặt `CJO_SERVER_PORT`, `CJO_DB_PORT`, `CJO_DB_NAME`, `CJO_DB_USERNAME`, `CJO_DB_PASSWORD` hoặc ghi đè JDBC bằng `CJO_DB_URL`. Đặt cùng cấu hình MySQL cho Compose và Spring. Spring khởi tạo schema và dữ liệu ban đầu. Danh mục hiện đọc từ [file tài nguyên mẫu](src/main/resources/sample-data/journey-catalog.json).

### Dùng lại database cũ

Nếu đã có volume từ repo tên `cjo-ai-poc`, tiếp tục dùng tên Compose project cũ và thông tin database đã khởi tạo. Ví dụ sau áp dụng khi trước đây dùng các giá trị mặc định. Dùng đúng tên project, cổng và mật khẩu thực tế nếu đã tùy chỉnh. Chỉ chạy một MySQL container trên cùng cổng host.

```powershell
$env:CJO_DB_NAME = 'cjo_ai_poc'
$env:CJO_DB_USERNAME = 'cjo_poc'
docker compose -p cjo-ai-poc up -d --wait mysql
mvn spring-boot:run
```

Cấu hình Compose mới tạo database và user mới trên volume trống. Khi cần đổi cả tên database của một volume đang có dữ liệu, sao lưu và khôi phục vào database mới rồi kiểm tra trước khi chuyển JDBC. Đổi biến môi trường không đổi tên database đã khởi tạo.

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

Luồng backend được mô tả trong [sơ đồ xử lý bản nháp](docs/project/diagrams/journey-draft-flow.mmd). Dừng Spring bằng `Ctrl+C` và dùng `docker compose down` với cùng tên project đã dùng lúc khởi động. Volume MySQL được giữ lại.

## Kiểm tra

Chạy `mvn test` với JDK 21. Kiểm tra hồi quy dùng phản hồi AI cố định và bộ lưu trữ trong bộ nhớ, không cần API key, Docker hay MySQL.
