# Sắp xếp package backend

**Trạng thái — Hoàn thành.** Thực hiện trên nhánh `refactor/package-structure` tạo từ `main`.

## Quyết định

Giữ khung `layer/domain`, `layer/application`, `layer/infrastructure` như các service CDP. Mỗi thư mục chỉ chứa một loại file. `application/service` để phẳng, không chia theo nghiệp vụ.

## Kết quả triển khai

| Thư mục | Nội dung |
| --- | --- |
| `application/service` | 20 lớp `@Service`, gồm ba service của trợ lý chuyển từ `application/agent` |
| `application/validation` | `JourneyGraphValidator`, `ProfileConditionValidator` |
| `application/exception` | `AgentRequestException`, `JourneyRequestException` |
| `application/support` | `JourneyGraphJsonReader`, `ProfileCsv`, `EmailTracking`, `SendPayloads`, `JourneyEmailSettings`, `ResourceUsage` |
| `adapter/inbound/web/controller` | 13 controller |
| `adapter/inbound/web/dto` | 25 request, 8 response tách từ các controller |
| `adapter/inbound/web/handler`, `filter`, `support` | `ApiExceptionHandler`; `RequestIdFilter`; `JourneyGraphRequestReader`, `PageParameters`, `LocalOperationLog` |

Tên đã đổi:

| Trước | Sau |
| --- | --- |
| `ChannelResources` | `ChannelResourceService` |
| `ResendWebhook` | `ResendWebhookService` |
| `ProfileIndex` | `ProfileIndexPort` |
| `ProfileImports` | `ProfileImportRepositoryPort` |
| `OriginalCsvStorage` | `OriginalCsvStoragePort` |

API, logic nghiệp vụ, cấu hình và migration giữ nguyên.

## Kiểm chứng

- `mvn clean verify` đạt trên bản sao của source. Repo không có test tự động.
- Chạy song song bản trước và sau trên MySQL tạm và index Elasticsearch riêng, tắt runtime và gửi Email. So sánh 84 lời gọi API: mã trạng thái và nội dung khớp, ngoài thứ tự phần tử trong `fieldErrors`.
- Chưa kiểm tra bằng trình duyệt, scheduler/worker, gửi Email thật và lượt chat gọi DeepSeek.

## Chưa xử lý

- Bảy lớp ở `application/service` và `application/support` còn gọi `JdbcTemplate` trực tiếp thay vì qua port.
- Record kết quả vẫn khai báo bên trong service.
