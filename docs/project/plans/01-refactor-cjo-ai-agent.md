# 01. Refactor nền tảng CJO AI Agent

**Trạng thái: Hoàn thành refactor.** Kết quả xác minh và giới hạn kiểm thử được ghi cuối file. Phạm vi sản phẩm và kiến trúc đã chốt nằm trong [scope.md](../scope.md) và [architecture.md](../architecture.md).

## Kết quả cần đạt

Từ checkout `cjo-ai-agent`, người phát triển có thể build, khởi động, đọc danh mục tài nguyên, tạo bản nháp, xem trạng thái và xác nhận lưu hành trình. Tên package, endpoint, resource và hướng dẫn phản ánh đúng chức năng. Repo bỏ bộ đánh giá PoC cũ, giữ bằng chứng kiểm tra cần thiết cho các phần được kế thừa. Giai đoạn này dừng ở việc chuẩn hóa nền hiện có. Kế hoạch triển khai UI, agent tool calling, CJO worker và gửi thật sẽ được lập riêng.

## Kiểm kê và xử lý

| Hiện trạng | Thực hiện |
| --- | --- |
| `demo/run-evaluation.ps1` và 13 ca `demo/tests/*.json` | Bỏ bộ runner và fixture chấm kết quả DeepSeek theo cấu trúc JSON mẫu. Trước khi xóa, trích các quy tắc còn giá trị thành checklist hoặc kiểm tra xác định với đầu ra AI giả lập. Chuyển các ca thực thi thật sang tiêu chí nghiệm thu của plan worker. |
| `demo/tests/02-view.json`, `03-sent-success.json` | Bỏ khỏi bộ đánh giá cũ. Mở email nằm ngoài phạm vi tương tác đã chốt. Trạng thái giao tin thuộc kiểm tra tích hợp nhà cung cấp và cần bằng chứng từ provider. Việc dọn ca cũ không thay đổi khả năng đọc dữ liệu hành trình đã lưu. |
| `01-click`, `04-missing-false`, `05-email-to-zns`, `06-zns`, `07-ambiguous-wait`, `08-outside-catalog`, `09-missing-start`, `10-unsupported-sms`, `11–13-condition-*` | Bỏ file fixture cũ sau khi đối chiếu. Giữ các kiểm tra nghiệp vụ liên quan như graph có starter, nhánh đủ theo hợp đồng hiện tại, tham chiếu đúng tài nguyên, báo thiếu dữ liệu, giới hạn kênh và ánh xạ điều kiện. Gom ca Email/ZNS hoặc điều kiện trùng nhau thành ít ca đại diện. Tránh xóa logic validator chỉ vì file fixture bị bỏ. |
| `demo/cjo-draft-workflow.mmd` | Cập nhật theo đường gọi sau refactor và chuyển sang `docs/project/diagrams/journey-draft-flow.mmd` nếu vẫn phản ánh luồng chạy. Gỡ liên kết cũ. Bỏ `/demo/evidence/` khỏi ignore khi runner không còn. |
| `src/main/resources/demo/catalog.json` | Giữ dữ liệu cần để chạy local. Chuyển sang `src/main/resources/sample-data/journey-catalog.json`. Giữ ID seed và cấu trúc cần cho bản nháp hiện hữu. Danh mục này được thay bằng nguồn tài nguyên thật theo plan dữ liệu. |
| `prompts/v5.md`, `data.sql`, `CjoNodeCatalog` | Giữ prompt đang hỗ trợ luồng chính và seed cần cho DB mới. Kiểm tra các prompt đã lưu theo ID trước khi xét việc rút gọn phiên bản cũ. File `prompts/v6.md` đang bị Git ignore là bản cục bộ, cần giữ nguyên trong khi refactor. |

## Tên đề xuất và phạm vi tương thích

| Hiện tại | Đích đề xuất |
| --- | --- |
| Maven `com.example.cjopoc:cjo-ai-poc`, tên ứng dụng `cjo-ai-poc` | `com.example.cjoagent:cjo-ai-agent`, tên hiển thị `CJO AI Agent` |
| Package `com.example.cjopoc`, `CjoAiPocApplication` | `com.example.cjoagent`, `CjoAiAgentApplication`. Di chuyển thư mục Java cùng package và sửa import, cấu hình scan hay tên class đầy đủ nếu có. |
| `DemoResources`, `DemoResourcesPort`, `ClasspathDemoResources` | `JourneyResourceCatalog`, `JourneyResourceCatalogPort`, `ClasspathSampleJourneyCatalog`. Tên nghiệp vụ dùng cho model và port. Tên adapter thể hiện rõ nguồn dữ liệu mẫu. |
| `ReadDemoCatalogUseCase`, `ReadDemoCatalogService`, `DemoCatalogController`, `read()` | `ReadJourneyCatalogUseCase`, `ReadJourneyCatalogService`, `JourneyCatalogController`, `readCatalog()` ở entry point tương ứng. |
| `DemoSeedRepositoryPort`, `MySqlDemoSeedRepository` | `CampaignAndPromptRepositoryPort`, `MySqlCampaignAndPromptRepository`. Hai lớp hiện truy cập campaign và prompt, nên đặt tên theo trách nhiệm thực tế. Có thể tách theo aggregate trong plan dữ liệu sau. |
| `GET /api/v1/demo/catalog` | `GET /api/v1/journey-catalog`. Giữ cấu trúc phản hồi trong bước rename. Kiểm tra caller trước khi bỏ route cũ. Nếu có caller ngoài repo, cập nhật caller hoặc lên thời điểm gỡ alias tương thích. |
| `cjo_ai_poc`, `cjo_poc` trong Compose và JDBC defaults | Dùng `cjo_ai_agent`, `cjo_agent` cho cài đặt mới. Giữ các biến cấu hình hiện có để trỏ về DB cũ trong lúc chuyển. MySQL đã có volume sẽ không tự tạo DB/user mới chỉ nhờ đổi biến Compose. Chuẩn bị chuyển bằng bản sao và kiểm chứng trước khi đổi cấu hình sử dụng. |

Giữ tên `CjoDraftService`, `CjoPreviewMapper`, `CjoDraft` và các method/use case như `submit`, `generate`, `confirm` khi chúng vẫn phản ánh đúng chức năng. `confirm` hiện xác nhận và lưu bản nháp. Giữ endpoint và trạng thái của bản nháp, JSON đã lưu, ID và cột DB tương thích trong đợt dọn tên này.

## Trình tự thực hiện

1. **Lập mốc kiểm tra.** Ghi Git status, đối chiếu file ignored và tìm caller của route cũ. Xác nhận các đường chạy catalog, tạo bản nháp, xem trạng thái, xác nhận và lưu. Ghi rõ kiểm tra nào có thể chạy mà không gọi DeepSeek.
2. **Chuyển các kiểm tra có giá trị rồi dọn bộ demo.** Dùng dữ liệu đầu vào cố định hoặc adapter giả cho đường kiểm tra cần giữ. Xóa runner, fixture và hướng dẫn chấm cũ sau khi đã có cách kiểm tra thay thế. Xử lý sơ đồ và ignore theo bảng kiểm kê.
3. **Đổi tên theo một lượt nhất quán.** Cập nhật Maven, entry point, package, model/port/adapter, controller, route, resource path và caller. Soát thông báo, prompt seed, README và tài liệu liên quan. Với prompt đã lưu, bảo toàn nội dung gắn với phiên bản hiện hữu hoặc tạo phiên bản mới nếu sửa nội dung có thể ảnh hưởng đầu ra.
4. **Xử lý tên DB và cấu hình local.** Kiểm tra cả DB mới lẫn DB cũ qua biến môi trường. Trường hợp có dữ liệu cần chuyển, kiểm chứng số lượng và khả năng đọc campaign, prompt, bản nháp và node trên bản sao trước khi chuyển. Giữ volume cũ để có đường quay lại.
5. **Cập nhật điểm vào tài liệu.** README hướng dẫn khởi động và thử API bằng request mẫu độc lập với fixture đã xóa. Cập nhật link ở `AGENTS.md` và tài liệu kiến trúc nếu đường dẫn source thay đổi. Ghi kết quả xác minh và cập nhật danh mục plan.

## Tiêu chí hoàn thành

- Maven build từ checkout sạch. Spring khởi động với cấu hình local và nạp được danh mục mẫu ở đường dẫn mới. Compose và JDBC mặc định khớp cho DB mới. DB hiện hữu đã được kiểm tra qua cấu hình tương thích hoặc quy trình chuyển.
- Catalog, prompt và bản nháp hoạt động qua điểm vào bình thường. Kiểm tra bản nháp hợp lệ thành `READY_FOR_REVIEW` và xác nhận thành `CONFIRMED` có node lưu. Kiểm tra một trường hợp từ chối hợp lệ, và xác nhận lặp không tạo node trùng. Tránh phụ thuộc kết quả ngẫu nhiên của model trong kiểm tra hồi quy.
- Không còn runner, fixture chấm demo hoặc tham chiếu vận hành đến đường dẫn đã bỏ. Tên cũ chỉ xuất hiện ở hồ sơ lịch sử hoặc mục tương thích có chủ đích. Kiểm tra bằng tìm kiếm, `git diff --check` và soát link Markdown.
- Ghi rõ ca đã kiểm thử và các tích hợp chưa chạy. Đợt refactor chỉ cần chạy với dữ liệu mẫu và adapter giả hoặc cục bộ.

## Kết quả thực hiện

- Đã đổi tên backend, chuyển danh mục mẫu và sơ đồ, chuẩn hóa API đọc catalog và xóa runner cùng 13 fixture cũ. Tìm kiếm trong workspace chỉ thấy route cũ trong backend và các tài liệu mô tả nó, nên không thêm alias.
- `mvn clean verify` trên JDK 21 đã build JAR và chạy ba ca hồi quy. Các ca kiểm tra danh mục mẫu, xác nhận lặp chỉ lưu node một lần, từ chối bản nháp thiếu starter và trả lý do khi thiếu đầu vào. DeepSeek và repository được giả lập.
- Đã xác minh cấu hình Compose cho cả database mới và cách trỏ về database/volume cũ. Giữ schema, seed, prompt và nội dung catalog hiện hữu. Docker Engine chưa chạy trong lúc xác minh, nên chưa kiểm tra khởi động backend với MySQL thật hoặc thực hiện chuyển dữ liệu. README ghi cách dùng lại volume.
