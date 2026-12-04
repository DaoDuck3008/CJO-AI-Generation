# CJO AI POC

Phase 1 dựng nền Java 21, Spring Boot 3.5.9 và MySQL cho demo tạo bản nháp CJO. Bốn bảng gồm `campaigns`, `prompt_versions`, `activations` và `activation_nodes`. Các mối liên kết CJO dùng UUID dạng chuỗi để tiện đọc trực tiếp bằng SQL và đối chiếu JSON. SQL seed giữ nguyên prompt đã lưu khi khởi động lại. Thêm phiên bản prompt mới bằng một dòng mới có version riêng.

## Chạy local

Cần JDK 21, Maven và Docker Desktop. Chạy trong thư mục repo.

```powershell
docker compose up -d --wait mysql
$env:DEEPSEEK_API_KEY = Read-Host 'DeepSeek API key' -MaskInput
mvn clean spring-boot:run
```

Nhập key trong cùng terminal PowerShell 7 chạy Spring. Khi nâng cấp từ bản giả lập, dừng tiến trình Spring cũ và chạy lại lệnh để nạp cấu hình mới.

Mở PowerShell khác để kiểm tra seed qua ứng dụng.

```powershell
Invoke-RestMethod http://127.0.0.1:8085/api/v1/demo/catalog | ConvertTo-Json -Depth 8
```

API trả campaign và metadata của prompt version đọc từ MySQL, cùng danh mục tài nguyên giả đọc từ `src/main/resources/demo/catalog.json`. MySQL lắng nghe ở cổng local `33306`, Spring ở `8085`. Có thể đổi bằng `CJO_DB_PORT` hoặc `CJO_SERVER_PORT`. Khi dùng MySQL local khác, khai báo `CJO_DB_URL`, `CJO_DB_USERNAME` và `CJO_DB_PASSWORD` trỏ tới schema riêng cho POC.

## Thử luồng bản nháp

Backend gửi mô tả hành trình và danh mục tài nguyên tương ứng cho DeepSeek. Có thể nhập mô tả mới trong Postman hoặc dùng các JSON trong `demo/cases` làm đầu vào mẫu. Backend dùng kết quả đã kiểm tra để dựng `preview.activationRequest` và `preview.nodeRequests` theo hợp đồng CDP.

| API | Kết quả |
| --- | --- |
| `POST /api/v1/cjo-drafts` | Bắt buộc có `description` và `segmentIds`. Các trường tùy chọn gồm `campaignId`, `promptVersionId`. Mặc định dùng campaign seed và phiên bản prompt mới nhất. Trả HTTP 202 kèm `id` và header `Location`. |
| `GET /api/v1/cjo-drafts/{id}` | Đọc tiến trình, preview hoặc lỗi. Khi thấy `READY_FOR_REVIEW`, có thể lấy preview để đối chiếu. |
| `POST /api/v1/cjo-drafts/{id}/confirm` | Lưu node trong một transaction và chuyển sang `CONFIRMED`. Gửi lại với cùng ID trả bản đã lưu. Ca chưa sẵn sàng trả HTTP 409. |

`segmentIds` bắt buộc có từ 1 đến 20 UUID của segment. Lấy ID từ `resources.segments` trong `GET /api/v1/demo/catalog`. `campaignId` nếu có cũng phải là UUID. Dán nguyên UUID 36 ký tự, gồm 12 ký tự ở cụm cuối. Nếu thiếu `segmentIds`, danh sách rỗng, UUID sai định dạng hoặc ID không khả dụng, API trả HTTP 400 trước khi tạo bản nháp hoặc gọi AI. Trong Postman, sao chép nguyên object `input` từ file ca demo làm body để giữ đúng cả campaign và segment.

DeepSeek nhận alias và mô tả của các segment đã chọn. Backend kiểm tra `segmentKey` trong kết quả theo cùng danh sách đã gửi. Khi mô tả không nhắc đến segment, model trả `useAllSegments: true` và backend dùng toàn bộ tập đã chọn. Danh sách ID được trả tại `preview.segmentIds`. Adapter local lọc dữ liệu seed. Khi nối production, adapter có thể triển khai `readForSegments` bằng truy vấn theo ID và phạm vi workspace.

Chạy ví dụ sau từ thư mục repo sau khi ứng dụng đã khởi động.

```powershell
$api = 'http://127.0.0.1:8085/api/v1/cjo-drafts'
$case = Get-Content -Raw -Encoding utf8 demo/cases/01-click.json | ConvertFrom-Json
$job = Invoke-RestMethod -Method Post -Uri $api -ContentType 'application/json; charset=utf-8' -Body ($case.input | ConvertTo-Json -Compress)
$uri = "$api/$($job.id)"
$draft = Invoke-RestMethod -Uri $uri
$draft | ConvertTo-Json -Depth 16
```

Nếu trạng thái đang là `PENDING` hoặc `RUNNING`, gọi lại GET. Sau khi đối chiếu preview, xác nhận bằng lệnh dưới đây. `CONFIRMED` nghĩa là người dùng đã chấp nhận hành trình và backend đã lưu các node. Khi khởi động, ứng dụng đổi các bản `DRAFT` cũ có preview và node đã lưu sang `CONFIRMED`.

```powershell
Invoke-RestMethod -Method Post -Uri "$uri/confirm" | ConvertTo-Json -Depth 16
```

Console Spring ghi log theo `draftId` từ lúc lưu yêu cầu, đưa vào hàng đợi, bắt đầu xử lý cho đến khi có kết quả hoặc lỗi. Log có thời gian chờ, thời gian xử lý và tổng token khi nhà cung cấp trả số liệu. Chi tiết lỗi của draft xem qua `GET /api/v1/cjo-drafts/{id}`.

Worker chạy trong tiến trình Spring với một luồng và hàng đợi tối đa tám yêu cầu chờ. Yêu cầu và preview được lưu trong MySQL. Khi ứng dụng dừng đột ngột, tác vụ còn trong bộ nhớ cần được gửi lại.

Chạy `mvn test` để kiểm tra luồng HTTP, mapper và rollback trên H2. Thử nghiệm local với Docker Compose dùng MySQL như cấu hình ở trên.

## Cấu hình DeepSeek

Có thể đặt `DEEPSEEK_MODEL` và `DEEPSEEK_MAX_TOKENS` trước khi chạy. Giới hạn mặc định là 2.000 token đầu ra mỗi yêu cầu. DeepSeek dùng phiên bản prompt được chọn trong DB. Từ prompt v4, system message ghép quy tắc tĩnh của prompt với node type, action theo kênh và alias CDP field khả dụng. User message chứa mô tả hành trình, segment, template và mô tả tài nguyên. Mỗi yêu cầu gọi model một lần. API đọc bản nháp trả tên model và số token tại `preview.usage`. `GET /api/v1/demo/catalog` liệt kê ID các phiên bản prompt để có thể thử lại `v1` bằng trường `promptVersionId`.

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

## Quản lý phiên bản prompt

Chạy `prompts/import-v5.sql` trên MySQL local để nạp `prompts/v5.md`. Khi thấy `MATCHES_V5_MD`, dùng `prompt_version_id` cho các ca mới. Script bảo toàn nội dung của bản v5 đã có và báo `EXISTING_CONTENT_DIFFERS` nếu khác. Prompt v5 hỗ trợ `CHECK_CONDITION` và hành trình có cả Email lẫn ZNS. Các prompt đến v4 vẫn dùng phạm vi trước đây.

`prompts/v3.md` là bản soạn local. Khi khởi động, `data.sql` tạo `v3` nếu phiên bản chưa tồn tại trong MySQL. Sau khi một draft đã dùng phiên bản, API chặn sửa nội dung hoặc xóa phiên bản đó để giữ lịch sử. Các phiên bản được seed sẽ xuất hiện lại ở lần khởi động tiếp theo nếu xóa khi chưa sử dụng.

| Method | URL | Body và kết quả |
| --- | --- | --- |
| GET | /api/v1/prompt-versions | Danh sách prompt, gồm nội dung và ID |
| GET | /api/v1/prompt-versions/{id} | Chi tiết một prompt |
| POST | /api/v1/prompt-versions | `{"version":"v4","content":"Nội dung prompt"}` → 201 |
| PUT | /api/v1/prompt-versions/{id} | `{"content":"Nội dung đã sửa"}` → 200 |
| DELETE | /api/v1/prompt-versions/{id} | Xóa phiên bản chưa sử dụng → 204 |

Dùng `promptVersionId` trong `POST /api/v1/cjo-drafts` để chọn phiên bản cụ thể. Khi bỏ qua ID, ứng dụng chọn phiên bản được tạo gần nhất. API quản lý prompt phục vụ môi trường local.

## Phạm vi kênh

`GET /api/v1/demo/catalog` trả `generationContract` cùng danh mục tài nguyên. Với v5, các node hỗ trợ gồm `SCHEDULED`, `WAIT_DURATION`, `CHECK_INTERACTION`, `CHECK_CONDITION`, `EMAIL` và `ZNS`. Một hành trình có thể nối tiếp hoặc rẽ nhánh giữa Email và ZNS trên cùng hồ sơ. `CHECK_INTERACTION` dùng kênh gửi gần nhất ở phía trước trên cùng nhánh. `CHECK_CONDITION` dùng `conditionGroups` với hai nhánh `true/false`, hỗ trợ `EQUAL` với giá trị chuỗi. Backend ánh xạ `fieldKey` sang `cdpFieldId` khi dựng preview. Bộ dữ liệu ZNS local dùng connector mẫu `SMART_GIFT_ZNS` và hai biến mẫu. Backend đổi alias field thành `cdpFieldId` và lưu `zns_template_id` khi xác nhận. DeepSeek nhận quy tắc sinh node cùng danh mục tài nguyên để tạo preview. Demo dừng ở bước xác nhận bản nháp, với dữ liệu connector được seed để kiểm thử cấu trúc.

## Các ca đánh giá đầu ra AI

Bộ demo gồm ba campaign. Ngoài tuyển sinh ngành Công nghệ thông tin, ca `02-view` dùng campaign Ưu đãi khách hàng thân thiết và ca `06-zns` dùng campaign Xác nhận lịch bảo dưỡng. Mô tả dùng ngày giờ tự nhiên theo giờ Việt Nam. JSON preview vẫn lưu giờ bắt đầu theo ISO-8601. Mỗi ca gửi `input.campaignId` và `input.segmentIds` từ seed tương ứng.

| File trong `demo/cases` | Đầu vào | Kỳ vọng |
| --- | --- | --- |
| `01-click.json` | Chờ 24 giờ rồi kiểm tra bấm liên kết | `GENERATED`, hai nhánh email đúng mẫu |
| `02-view.json` | Gửi ưu đãi thành viên, chờ 2 ngày rồi kiểm tra lượt mở email | `GENERATED`, action `VIEW` và đúng hai nhánh |
| `03-sent-success.json` | Kiểm tra kết quả gửi, kiểm tra lượt bấm và xử lý nhắc hoặc gửi lại | `GENERATED`, 11 node với hai CHECK và ba bước chờ |
| `04-missing-false.json` | Chỉ mô tả hành động cho nhánh đã bấm | `NEEDS_INPUT`, chỉ ra hành động còn thiếu |
| `05-email-to-zns.json` | Kiểm tra mở Email, chuyển một nhánh sang ZNS, kiểm tra kết quả gửi ZNS rồi gửi Email | `GENERATED`, action theo đúng kênh gần nhất |
| `06-zns.json` | Gửi ZNS xác nhận lịch bảo dưỡng | `GENERATED`, đúng template và hai mapping |
| `07-ambiguous-wait.json` | Người dùng viết “đợi một lúc” trước khi gửi email nhắc | `NEEDS_INPUT`, hỏi thời lượng chờ |
| `08-outside-catalog.json` | Người dùng nhớ tên một mẫu thư mời tham quan chưa có trong catalog | `UNSUPPORTED`, nêu rõ mẫu chưa có |
| `09-missing-start.json` | Gửi email ưu đãi thành viên, thiếu thời điểm bắt đầu | `NEEDS_INPUT`, yêu cầu bổ sung thời điểm |
| `10-unsupported-sms.json` | Yêu cầu dùng SMS để xác nhận lịch bảo dưỡng | `UNSUPPORTED`, chỉ ra giới hạn kênh |
| `11-condition-email.json` | Rẽ nhánh theo hạng thành viên rồi gửi hai mẫu Email | `GENERATED`, đúng field, giá trị so sánh và hai nhánh |
| `12-condition-zns.json` | Gửi ZNS ngay cho hạng Gold, còn lại gửi sau 2 giờ | `GENERATED`, đúng mapping và thời gian chờ |
| `13-condition-mixed.json` | Hạng Gold nhận Email, các hạng còn lại nhận ZNS | `GENERATED`, đúng cấu hình của cả hai kênh |

Lấy `input.description` làm câu thử. Dùng `expected` để đối chiếu kết quả model và kết quả mapper. Với ca thành công, so `category/type`, thời gian bắt đầu, khoảng chờ, action/status, template, người gửi, node cha và giá trị `previousCheck`. Chấp nhận tên hiển thị khác nếu ý nghĩa giống nhau. Ghi riêng những chỗ model tự suy diễn hoặc dùng tài nguyên ngoài danh mục.

`activationRequest` và `nodeRequests[].body` là JSON tham chiếu từ hợp đồng `CreateActivationRequest` và `CreateActivationNodeRequest` của CDP. `referenceId` minh họa ID trả về sau từng bước tạo node để đối chiếu quan hệ cha–con. Các UUID và địa chỉ gửi trong fixture là dữ liệu giả. Mapper sẽ lấy connector, credential và người gửi từ danh mục local. `segmentKey` đặt riêng vì DTO tạo activation không có field này.

Bộ test tự động dùng các phản hồi giả lập trong `src/test/resources/demo/mock-generation.json`. Khi ứng dụng chạy, script đánh giá gửi đầu vào của các ca qua API và so sánh preview DeepSeek với JSON kỳ vọng.
