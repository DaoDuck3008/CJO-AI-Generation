# CJO AI POC

Ứng dụng demo dùng **Java 21, Spring Boot, MySQL và DeepSeek** để chuyển mô tả bằng tiếng Việt thành bản nháp hành trình khách hàng. Bạn có thể xem trước các node, đối chiếu JSON và xác nhận để lưu hành trình trong MySQL. Phạm vi demo kết thúc ở bước xác nhận bản nháp.

## 1. Khởi động

Cần JDK 21, Maven, Docker Compose, PowerShell 7 và API key DeepSeek. Chạy các lệnh sau từ thư mục repo.

```powershell
docker compose up -d --wait mysql
$env:DEEPSEEK_API_KEY = Read-Host 'DeepSeek API key' -MaskInput
mvn spring-boot:run
```

Ứng dụng chạy tại `http://127.0.0.1:8085`. MySQL nghe ở cổng `33306` và dùng cơ sở dữ liệu `cjo_ai_poc`. Spring khởi tạo schema và dữ liệu mẫu khi chạy.

| Biến môi trường | Giá trị mặc định hoặc mục đích |
| --- | --- |
| `DEEPSEEK_API_KEY` | Bắt buộc. Nhập trong terminal dùng để chạy Spring. |
| `DEEPSEEK_MODEL` | `deepseek-v4-pro` |
| `DEEPSEEK_MAX_TOKENS` | `2000` token đầu ra mỗi yêu cầu |
| `CJO_SERVER_PORT` | `8085` |
| `CJO_DB_PORT` | `33306` |
| `CJO_DB_PASSWORD` | `cjo-local-dev` cho MySQL demo |

## 2. Nạp prompt v5

Mở terminal PowerShell thứ hai trong thư mục repo. Dùng API để nạp [prompt v5](prompts/v5.md) hoặc lấy ID nếu phiên bản này đã có. v5 hỗ trợ `CHECK_CONDITION` và hành trình kết hợp Email với ZNS.

```powershell
$base = 'http://127.0.0.1:8085/api/v1'
$promptUri = "$base/prompt-versions"
$prompt = Invoke-RestMethod -Uri $promptUri |
    Where-Object { $_.version -eq 'v5' } | Select-Object -First 1

if ($null -eq $prompt) {
    $body = @{
        version = 'v5'
        content = Get-Content -LiteralPath 'prompts/v5.md' -Raw -Encoding utf8
    } | ConvertTo-Json
    $prompt = Invoke-RestMethod -Method Post -Uri $promptUri `
        -ContentType 'application/json; charset=utf-8' -Body $body
}
$prompt | Select-Object id, version
```

## 3. Tạo và xác nhận một hành trình

1. Gọi `GET /api/v1/demo/catalog` để xem campaign, segment, mẫu Email/ZNS và thuộc tính CDP có sẵn.
2. Gọi `POST /api/v1/cjo-drafts` với `description` và từ 1 đến 20 UUID trong `segmentIds`. Có thể gửi thêm `campaignId` và `promptVersionId`. Request hợp lệ được đưa vào xử lý nền và trả HTTP `202` cùng ID bản nháp.
3. Dùng `GET /api/v1/cjo-drafts/{id}` để đọc trạng thái. Khi thấy `READY_FOR_REVIEW`, kiểm tra `preview.activationRequest`, `preview.nodeRequests` và `preview.segmentIds`.
4. Gọi `POST /api/v1/cjo-drafts/{id}/confirm` khi đã kiểm tra bản nháp. Backend lưu các node và trả `CONFIRMED`.

Ví dụ chạy ca `01-click` bằng PowerShell. Trong Postman, bạn có thể lấy object `input` từ cùng file JSON và thêm `promptVersionId` nhận ở bước 2.

```powershell
$case = Get-Content -LiteralPath 'demo/tests/01-click.json' -Raw -Encoding utf8 | ConvertFrom-Json
$case.input | Add-Member -NotePropertyName promptVersionId -NotePropertyValue $prompt.id -Force
$body = $case.input | ConvertTo-Json -Depth 12
$job = Invoke-RestMethod -Method Post -Uri "$base/cjo-drafts" `
    -ContentType 'application/json; charset=utf-8' -Body $body
$draftUri = "$base/cjo-drafts/$($job.id)"
Invoke-RestMethod -Uri $draftUri | ConvertTo-Json -Depth 20
```

Trong khi trạng thái còn `PENDING` hoặc `RUNNING`, gọi lại `GET`. Sau khi duyệt preview, xác nhận bằng lệnh sau.

```powershell
Invoke-RestMethod -Method Post -Uri "$draftUri/confirm"
```

| Trạng thái | Ý nghĩa |
| --- | --- |
| `READY_FOR_REVIEW` | Bản nháp qua kiểm tra và có preview để đối chiếu. |
| `NEEDS_INPUT` | Cần bổ sung dữ liệu hoặc làm rõ mô tả. Xem `preview.issue`. |
| `UNSUPPORTED` | Nghiệp vụ hoặc tài nguyên nằm ngoài phạm vi demo. Xem `preview.issue`. |
| `FAILED` | Có lỗi xử lý hoặc kết quả AI bị validator từ chối. Xem `error`. |
| `CONFIRMED` | Các node được lưu trong MySQL. |

## 4. Chạy các ca demo

[`demo/tests`](demo/tests) chứa 13 ca kiểm thử với `input` và `expected`. Có thể chạy một ca để kiểm tra kết nối hoặc bỏ `-CaseId` để chạy cả bộ. Mỗi ca gửi một yêu cầu tới DeepSeek.

```powershell
pwsh -File demo/run-evaluation.ps1 -CaseId 01-click -PromptVersionId $prompt.id
pwsh -File demo/run-evaluation.ps1 -PromptVersionId $prompt.id
```

Script ghi JSON từng ca và `summary.csv` vào `demo/evidence`. `STRUCTURE_MATCH` cho biết cấu trúc và cấu hình node khớp mẫu. `REVIEW_REASON` cho biết trạng thái khớp và lý do cần được đọc đối chiếu với yêu cầu. Có thể xem số token trong `preview.usage` khi DeepSeek trả số liệu.

## 5. Dừng demo

Dừng Spring bằng `Ctrl+C`, sau đó chạy `docker compose down`. Docker giữ dữ liệu trong volume MySQL để dùng lại lần sau.

Muốn xem các bước xác thực và gọi AI, mở [sơ đồ xử lý bản nháp](demo/cjo-draft-workflow.mmd).
