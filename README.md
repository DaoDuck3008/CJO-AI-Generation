# CJO AI POC

Phase 1 dựng nền Java 21, Spring Boot 3.5.9 và MySQL cho demo tạo bản nháp CJO. Bốn bảng gồm `campaigns`, `prompt_versions`, `activations` và `activation_nodes`. Các mối liên kết CJO dùng UUID dạng chuỗi để tiện đọc trực tiếp bằng SQL và đối chiếu JSON. SQL seed giữ nguyên prompt đã lưu khi khởi động lại. Thêm phiên bản prompt mới bằng một dòng mới có version riêng.

## Chạy local

Cần JDK 21, Maven và Docker Desktop. Chạy trong thư mục repo.

```powershell
docker compose up -d --wait mysql
mvn spring-boot:run
```

Mở PowerShell khác để kiểm tra seed qua ứng dụng.

```powershell
Invoke-RestMethod http://127.0.0.1:8085/api/v1/demo/catalog | ConvertTo-Json -Depth 8
```

API trả campaign và metadata của prompt version đọc từ MySQL, cùng danh mục tài nguyên giả đọc từ `src/main/resources/demo/catalog.json`. MySQL lắng nghe ở cổng local `33306`, Spring ở `8085`. Có thể đổi bằng `CJO_DB_PORT` hoặc `CJO_SERVER_PORT`. Khi dùng MySQL local khác, khai báo `CJO_DB_URL`, `CJO_DB_USERNAME` và `CJO_DB_PASSWORD` trỏ tới schema riêng cho POC.

## Thử luồng bản nháp

Phase 2 dùng adapter giả lập từ `src/main/resources/demo/mock-generation.json`. Mỗi mô tả mẫu trả một kết quả theo cấu trúc nội bộ của AI. Backend dùng danh mục tài nguyên để dựng `preview.activationRequest` và `preview.nodeRequests` theo hợp đồng CDP. Chế độ giả lập so khớp toàn bộ nội dung `input.description` trong bộ ca kiểm thử.

| API | Kết quả |
| --- | --- |
| `POST /api/v1/cjo-drafts` | Nhận `description`, tùy chọn `campaignId` và `promptVersionId`. Mặc định dùng campaign seed và phiên bản prompt mới nhất. Trả HTTP 202 kèm `id` và header `Location`. |
| `GET /api/v1/cjo-drafts/{id}` | Đọc tiến trình, preview hoặc lỗi. Khi thấy `READY_FOR_REVIEW`, có thể lấy preview để đối chiếu. |
| `POST /api/v1/cjo-drafts/{id}/confirm` | Lưu node trong một transaction và chuyển sang `DRAFT`. Gửi lại với cùng ID trả bản đã lưu. Ca chưa sẵn sàng trả HTTP 409. |

Chạy ví dụ sau từ thư mục repo sau khi ứng dụng đã khởi động.

```powershell
$api = 'http://127.0.0.1:8085/api/v1/cjo-drafts'
$case = Get-Content -Raw -Encoding utf8 demo/cases/01-click.json | ConvertFrom-Json
$job = Invoke-RestMethod -Method Post -Uri $api -ContentType 'application/json; charset=utf-8' -Body ($case.input | ConvertTo-Json -Compress)
$uri = "$api/$($job.id)"
$draft = Invoke-RestMethod -Uri $uri
$draft | ConvertTo-Json -Depth 16
```

Nếu trạng thái đang là `PENDING` hoặc `RUNNING`, gọi lại GET. Sau khi đối chiếu preview, xác nhận bằng lệnh dưới đây.

```powershell
Invoke-RestMethod -Method Post -Uri "$uri/confirm" | ConvertTo-Json -Depth 16
```

Worker chạy trong tiến trình Spring với một luồng và hàng đợi tối đa tám yêu cầu chờ. Yêu cầu và preview được lưu trong MySQL. Khi ứng dụng dừng đột ngột, tác vụ còn trong bộ nhớ cần được gửi lại.

Chạy `mvn test` để kiểm tra luồng HTTP, mapper và rollback trên H2. Thử nghiệm local với Docker Compose dùng MySQL như cấu hình ở trên.

## Chạy DeepSeek thật

Trong terminal chạy Spring, chọn chế độ DeepSeek và nhập key bằng PowerShell 7. Khi chuyển chế độ, khởi động lại Spring.

```powershell
$env:CJO_GENERATION_PROVIDER = 'deepseek'
$env:DEEPSEEK_API_KEY = Read-Host 'DeepSeek API key' -MaskInput
mvn spring-boot:run
```

Model mặc định là `deepseek-flash`, với giới hạn 2.000 token đầu ra mỗi yêu cầu. Có thể đặt `DEEPSEEK_MODEL` và `DEEPSEEK_MAX_TOKENS` trước khi chạy. Provider mặc định khi không chọn là `fixture`. Chế độ DeepSeek đọc prompt `v2` theo mặc định và chỉ gửi mô tả cùng alias tài nguyên. Mỗi yêu cầu gọi model một lần. API đọc bản nháp trả tên model và số token tại `preview.usage`. `GET /api/v1/demo/catalog` liệt kê ID các phiên bản prompt để có thể thử lại `v1` bằng trường `promptVersionId`.

### Theo dõi token theo bản nháp

Bảng `activations` lưu model, số token đầu vào, đầu ra và tổng ở các cột riêng. Cột `generation_usage` giữ toàn bộ object usage DeepSeek trả về để tra chi tiết khi cần. Worker ghi cả usage của kết quả không dùng được nếu nhà cung cấp vẫn trả thông tin token. Những lần gọi không nhận được số liệu và các ca giả lập giữ giá trị `NULL`.

Khi khởi động, ứng dụng bổ sung các cột còn thiếu và lấy lại usage của bản nháp cũ từ `generated_payload` nếu có. Có thể truy vấn trực tiếp trong MySQL.

```sql
SELECT id, status, generation_model, prompt_tokens,
       completion_tokens, total_tokens, generation_usage
FROM activations
WHERE generation_model IS NOT NULL
ORDER BY created_at DESC;
```

Từ terminal khác, chạy một ca trước rồi chạy cả bộ khi đã kiểm tra kết quả.

```powershell
pwsh -File demo/run-evaluation.ps1 -CaseId 01-click
pwsh -File demo/run-evaluation.ps1
```

Mỗi lần chạy ghi chi tiết từng ca và `summary.csv` vào `demo/evidence`. Cột `Model` giúp nhận biết kết quả từ DeepSeek. `STRUCTURE_MATCH` nghĩa là node, cấu hình, template và đường đi khớp mẫu. Script đối chiếu graph theo quan hệ cha–con và giữ nguyên khác biệt ở tên hiển thị trong JSON để bạn xem lại. `REVIEW_REASON` nghĩa là trạng thái ca âm tính khớp và cần đọc lý do để xác nhận đúng nghiệp vụ. Script dừng ở bước xem preview, nên bạn có thể đối chiếu trước khi gọi endpoint `confirm`.

## Năm ca đánh giá đầu ra AI

| File trong `demo/cases` | Đầu vào | Kỳ vọng |
| --- | --- | --- |
| `01-click.json` | Chờ 24 giờ rồi kiểm tra bấm liên kết | `GENERATED`, hai nhánh email đúng mẫu |
| `02-view.json` | Chờ 2 ngày rồi kiểm tra tải pixel | `GENERATED`, action `VIEW` và đúng hai nhánh |
| `03-sent-success.json` | Kiểm tra gửi thành công ngay sau email | `GENERATED`, action `SENT` kèm status `SUCCESS` |
| `04-missing-false.json` | Chỉ mô tả hành động cho nhánh đã bấm | `NEEDS_INPUT`, chỉ ra hành động còn thiếu |
| `05-unsupported-channel.json` | Yêu cầu ZNS trên một nhánh | `UNSUPPORTED`, chỉ ra kênh ngoài phạm vi |

Lấy `input.description` làm câu thử. Dùng `expected` để đối chiếu kết quả model và kết quả mapper. Với ca thành công, so `category/type`, thời gian bắt đầu, khoảng chờ, action/status, template, người gửi, node cha và giá trị `previousCheck`. Chấp nhận tên hiển thị khác nếu ý nghĩa giống nhau. Ghi riêng những chỗ model tự suy diễn hoặc dùng tài nguyên ngoài danh mục.

`activationRequest` và `nodeRequests[].body` là JSON tham chiếu từ hợp đồng `CreateActivationRequest` và `CreateActivationNodeRequest` của CDP. `referenceId` minh họa ID trả về sau từng bước tạo node để đối chiếu quan hệ cha–con. Các UUID và địa chỉ gửi trong fixture là dữ liệu giả. Mapper sẽ lấy connector, credential và người gửi từ danh mục local. `segmentKey` đặt riêng vì DTO tạo activation không có field này.

Dùng cùng bộ ca cho adapter giả lập và DeepSeek để so sánh theo một chuẩn.
