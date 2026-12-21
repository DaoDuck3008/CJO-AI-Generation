# 03. Hồ sơ, segment và tài nguyên gửi

**Trạng thái: Hoàn thành.** [Phase 02](02-foundation-and-storage.md#kết-quả-bước-5-và-bàn-giao) đã bàn giao hạ tầng local, schema logic và quy tắc lưu trữ. Đầu ra của phase này là thư viện tài nguyên có thể sử dụng trên UI và qua API.

## Hướng UI và frontend đã chốt

- Giao diện quản trị dùng xanh dương, xám và trắng. Sidebar xanh đậm có thể thu gọn, header cao 56 px, vùng nội dung có padding 12–20 px, bảng có hàng gọn và bo góc nhỏ 2–6 px. Tham khảo cách bố trí admin trong repo Interview_Practice_Website theo yêu cầu ngày 16/12/2026. Canvas hành trình thuộc Phase 04.
- Hỗ trợ các luồng chính trên desktop và tablet. Dùng sidebar **Hồ sơ**, **Segment** và **Tài nguyên gửi**. Trên tablet, thu sidebar thành thanh biểu tượng có thể mở rộng để xem tên mục. Khi mở ứng dụng, vào trang Hồ sơ. Nhãn và hướng dẫn dùng tiếng Việt, giữ các thuật ngữ như Segment, Email, ZNS và CSV.
- Mở chi tiết hồ sơ trong panel bên phải, giữ vị trí hiện tại trong bảng. Luồng nhập CSV dùng trang riêng với ba bước tải tệp, xem trước và xác nhận. Sau xác nhận, hiển thị trạng thái và kết quả từng dòng của đợt nhập.
- Màn tạo và sửa Segment bố trí điều kiện và kết quả thành hai cột trên desktop, xếp dọc trên tablet. Nút **Xem kết quả** chạy thử bộ lọc. Nhóm **Tài nguyên gửi** có ba tab **Email**, **ZNS** và **Kết nối**.
- Đặt app Next.js dùng App Router và TypeScript tại `frontend/`. Spring Boot ở gốc repo. Bên trong frontend, dùng `src/app` cho route và layout, route group `(admin)` cho layout quản trị, `src/components` nhóm component theo nghiệp vụ và `src/lib/api` cho phần gọi API. Component đặt tên PascalCase. Các tiện ích và nhãn trạng thái dùng chung nằm trong `src/lib`. Prettier chuẩn hóa căn lề hai khoảng trắng, dấu nháy kép, dấu chấm phẩy và ngắt dòng ở độ dài 80 ký tự. Trình duyệt gọi `/api` cùng origin với frontend và chuyển tiếp tới Spring Boot.
- CSV tự ghép tiêu đề cột với mã thuộc tính. Bước xem trước liệt kê rõ các cột không nhận diện sẽ bị bỏ qua và cho phép xác nhận nhập phần hợp lệ còn lại. Cột `external_id` vẫn bắt buộc. Bản đầu của Segment dùng một danh sách điều kiện với chế độ **Tất cả** hoặc **Bất kỳ**.
- Template Email có ô chỉnh HTML trực tiếp và vùng xem trước cách ly khỏi trang quản trị. Preview Email và ZNS dùng hồ sơ mẫu đã seed và chỉ rõ biến thiếu.
- Trang Hồ sơ có nút **Thêm hồ sơ** để nhập từng khách. Biểu mẫu dùng định nghĩa thuộc tính từ CDPField, yêu cầu `external_id` và hiển thị lỗi ngay tại trường tương ứng.
- CJO bỏ chức năng đăng nhập và quản lý tài khoản. UI và API quản trị chạy local trên máy người trình bày. Khi nghiệm thu, các thành viên khác xem demo trên máy đó. Xem [Phase 08](08-deploy-and-acceptance.md).
- Nhật ký kỹ thuật ghi hành động, đối tượng, thời gian và ID đối chiếu để tra lỗi. Màn hình nhật ký riêng nằm ngoài phạm vi Phase 03.

## Công việc

1. Tạo khung Next.js và điều hướng Hồ sơ, Segment, Tài nguyên gửi. Cấu hình `/api` cùng origin và ghi nhật ký thay đổi nghiệp vụ trong bản local.
2. Quản lý CDPField trong MySQL. Dùng chung [đường ghi hồ sơ trực tiếp vào ES](../profile-search.md#một-đường-ghi-hồ-sơ) cho seed mẫu của hai kịch bản, tạo từng hồ sơ và CSV. Làm biểu mẫu tạo hồ sơ và UI/API tải CSV, lưu bản gốc trên R2, xem trước, báo lỗi theo dòng, xác nhận và xem trạng thái. Ghi metadata và kết quả dòng ở MySQL. Dùng dấu ghi trong ES để tiếp tục dòng dở.
3. Dùng mapping và codec kiểu field của Bước 2 khi chuyển biểu thức Segment sang truy vấn ES. Lưu biểu thức lọc hiện hành trong `segments` và hiển thị danh sách khớp có phân trang. Dùng chung quy tắc bộ lọc cho preview và truy vấn đầu kỳ. Phase 04 sao chép biểu thức khi phát hành hành trình.
4. Quản lý template Email, metadata template ZNS, connector, credential reference, ánh xạ tham số và preview cá nhân hóa. Chốt hợp đồng kiểm tra biến dùng chung cho UI, editor, agent và worker. Gắn cảnh báo khi mẫu chưa có tài nguyên gửi thật.
5. Chuyển catalog của backend từ JSON hardcode sang các kho tài nguyên mới. Đặt tên và phiên bản rõ cho bộ seed hồ sơ. Xác minh API catalog và đường tạo bản nháp hiện hữu trong quá trình chuyển.

## Kết quả Bước 1

- Khung Next.js mở tại trang Hồ sơ, có điều hướng Segment và Tài nguyên gửi. Sidebar trên tablet có thể mở rộng từ thanh biểu tượng. Tài nguyên gửi có tab Email, ZNS và Kết nối.
- Frontend bind loopback, chuyển tiếp `/api` tới Spring Boot qua Next.js rewrite và dùng client `fetch` chung cho các màn sẽ nối API. Cách chạy ở [README](../../../README.md#mở-giao-diện-cjo).
- Nhật ký Spring ghi thao tác tạo, sửa, xóa phiên bản prompt và yêu cầu xác nhận bản nháp hoàn tất, gồm thời gian của dòng log, hành động, loại đối tượng, ID đối tượng và ID sự kiện. Tạo bản nháp dùng log sẵn có với ID bản nháp. Khi bổ sung API ghi tài nguyên, ghi log sau khi thao tác nghiệp vụ hoàn tất.
- Kiểm tra đạt: production build và TypeScript, chuyển hướng từ trang gốc, ba route, mở và thu sidebar ở viewport 820 px, chuyển tab Email/ZNS/Kết nối. Catalog qua `/api` cho kết quả giống khi gọi trực tiếp Spring Boot. Tạo, sửa và xóa prompt qua proxy trả về đúng kết quả và có đủ log trên MySQL thử. Hồi quy `JourneyDraftFlowTest` và `OriginalCsvStorageTest` đạt 5 ca.
- Bước 2 nối UI hồ sơ với CDPField và Elasticsearch, bổ sung seed, tạo từng hồ sơ và nhập CSV.

## Kết quả Bước 2

- Flyway V4 tạo CDPField, đợt nạp và kết quả từng dòng trong MySQL. Elasticsearch giữ hồ sơ và mapping theo ID field. Trang Hồ sơ có danh sách phân trang, panel chi tiết, biểu mẫu tạo thủ công và màn thêm thuộc tính.
- Luồng CSV có tệp ví dụ, xem trước, xác nhận, lịch sử đợt nhập và kết quả từng dòng. Fixture `profiles-v1` có hồ sơ mẫu cho bảo dưỡng, tư vấn và một hồ sơ thiếu liên hệ. Gọi lại seed cùng phiên bản mở đợt cũ. Worker dùng dấu thao tác trong ES để hoàn tất dòng dở.
- Kho local dùng cho demo và kiểm thử. Adapter R2 dùng cấu hình bucket riêng. Quy tắc hết hạn 30 ngày cấu hình ở bucket. Xem [cách chạy local](../../../README.md#nhập-hồ-sơ) và [hợp đồng API](../profile-search.md#hợp-đồng-api-bước-2).
- Kiểm tra đạt: production build, TypeScript và 11 ca Maven trên MySQL thử có fixture PoC. Kiểm tra trình duyệt tạo hồ sơ, mở panel chi tiết, tải CSV ví dụ và xác nhận. Smoke test qua Next.js kiểm tra mã trùng, kiểu số 64 bit, field bắt buộc, cột lạ, thuộc tính giữ nguyên hoặc bị xóa và seed lặp.
- Mô phỏng MySQL chưa ghi kết quả sau khi ES đã ghi. Worker đối soát được cả khi tệp gốc vắng, giữ nguyên số phiên bản ghi ES. Xác nhận lại đợt cũ giữ giá trị do đợt mới ghi. Khi dừng Elasticsearch, đợt còn chờ và tự hoàn tất sau khi Elasticsearch trở lại. Truy vấn ES với `0` và `false` tìm được đúng một hồ sơ vừa nạp.
- Kiểm thử kho CSV qua adapter thư mục local. Kiểm tra tải lên và đọc lại bằng bucket R2 thật khi cấu hình R2 có sẵn. Bước 3 bổ sung biểu thức và màn xem kết quả Segment dùng bộ kiểu đã kiểm tra.

## Refactor frontend ngày 16/12/2026

- Tổ chức theo hướng admin của repo Interview_Practice_Website. Route group `(admin)` dùng AdminShell, AdminHeader và AdminSidebar. Component theo nghiệp vụ trong `src/components`, API trong `src/lib/api`. Nhãn trạng thái được dùng chung qua `src/lib/profiles.ts`.
- Giao diện chuyển sang xanh dương, xám và trắng, giảm padding và bán kính bo góc. Thanh công cụ Hồ sơ nằm cùng hàng với tiêu đề khi đủ chiều rộng. Các bảng nằm trong panel riêng, phân trang hiển thị số trang hiện tại. Sidebar thu gọn được trên desktop và tablet.
- Thêm Prettier và hướng dẫn ở [README frontend](../../../frontend/README.md). `format:check`, `typecheck` và production build đạt. Kiểm tra trình duyệt với dữ liệu hiện có đạt cho điều hướng, panel chi tiết, mở biểu mẫu, thuộc tính, đợt CSV và tab tài nguyên. Kiểm tra viewport 820 px với sidebar mở/thu và màn kết quả nhập không tràn ngang toàn trang.

## Tạo, sửa và xóa hồ sơ thủ công

- `/profiles/new` hiển thị Họ tên và Email, tự sinh mã hồ sơ và cho thêm từng thuộc tính từ danh mục. Trên desktop, bộ chọn thuộc tính, kiểu dữ liệu và ô giá trị nằm cùng hàng.
- `/profiles/[id]` có biểu mẫu chỉnh sửa riêng, tải hồ sơ hiện tại và gửi phần thay đổi qua `PATCH /api/v1/profiles/{id}`. Trang danh sách có thao tác sửa và xóa vĩnh viễn. Hộp thoại xác nhận xuất hiện trước khi gọi `DELETE /api/v1/profiles/{id}`.
- Đã chạy kiểm tra định dạng, TypeScript, production build và bốn ca nghiệp vụ với adapter giả lập cho cập nhật từng phần, lỗi thuộc tính, xung đột khi xóa và mất khóa ghi. Chưa xác minh giao diện trên trình duyệt hoặc thao tác xóa trên Elasticsearch thật.

## Kết quả Bước 3

Đợt thiết kế lại frontend dùng wizard tên, điều kiện và xem trước khi lưu. Giữ một kho hồ sơ Elasticsearch và một danh sách điều kiện với chế độ ALL hoặc ANY. Xem [kế hoạch giao diện theo tham chiếu CDP](frontend-redesign-cdp.md).

- Flyway V6 tạo bảng `segments` với tên và biểu thức theo ID CDPField. Trang **Segment** hỗ trợ tạo, mở và sửa bộ lọc hiện hành. Trên desktop, điều kiện và kết quả nằm cạnh nhau. Trên tablet, kết quả nằm bên dưới.
- **Xem kết quả** chạy bộ lọc đang chỉnh trực tiếp trên Elasticsearch và phân trang theo ID hồ sơ. API dùng codec của hồ sơ để kiểm tra toán hạng và trả lỗi tại điều kiện tương ứng. Xem [hợp đồng API Segment](../profile-search.md#hợp-đồng-api-bước-3).
- Phase 04 sao chép biểu thức vào cấu hình chạy khi phát hành. Phase 05 dùng biểu thức đó để chốt ghi danh đầu kỳ.
- `mvn verify` chạy thành công với MySQL 8.4 và Elasticsearch 8.19 thử nghiệm. `SegmentSmokeTest` kiểm tra lưu và sửa biểu thức, khớp tất cả hoặc bất kỳ, giá trị thiếu, `false`, `0` và phân trang. Frontend đạt Prettier, TypeScript và production build.

## Kết quả Bước 4

- Migration V5 lưu kết nối, mẫu và các phiên bản bất biến. Seed lặp tạo hai kết nối và bốn mẫu cho bảo dưỡng và tư vấn, giữ chỉnh sửa dựa trên định danh seed riêng.
- Ba tab Tài nguyên gửi đã nối API. API xem trước nhận cấu hình đang chỉnh và mã hồ sơ mẫu. Nạp hồ sơ bằng **Hồ sơ → Nhập CSV → Nạp hồ sơ mẫu** trước khi xem nội dung. Màn Email cách ly HTML và màn ZNS thể hiện dữ liệu giả lập.
- Email, ZNS và Kết nối có URL riêng cho danh sách, tạo mới, chi tiết và chỉnh sửa. Danh sách tìm kiếm, lọc, sắp xếp và phân trang trên dữ liệu API hiện có. Mẫu Email dùng CodeMirror và Prettier, với iframe cách ly để xem trước khi soạn hoặc điền bằng hồ sơ mẫu.
- API danh sách, tạo và sửa mẫu nằm ở `/api/v1/message-templates`. Dùng `GET /api/v1/message-templates/{id}?version=1` để đọc một phiên bản cũ và `POST /api/v1/message-templates/preview` để xem trước. API kết nối nằm ở `/api/v1/channel-connectors` và trả tên biến môi trường tham chiếu.
- Kiểm tra kết nối và gửi thử thuộc Phase 06. Bước 5 chuyển catalog sang kho tài nguyên đã lưu.

## Kết quả Bước 5

- `GET /api/v1/journey-catalog` đọc Segment, CDPField, kết nối và mẫu hiện hành từ MySQL. Kết nối thiếu cấu hình vẫn hiện theo trạng thái, mẫu gắn với kết nối đó được loại khỏi tập mẫu AI có thể chọn. Kết nối giả lập phục vụ bản nháp demo. Catalog không trả tên biến tham chiếu hoặc giá trị secret.
- `POST /api/v1/cjo-drafts` nhận `segmentIds` là ID của Segment đã lưu. Catalog dùng khóa `segment_<id>` cho AI, mã mẫu riêng theo kênh và mã CDPField. AI chỉ thấy Segment đã chọn. Bản nháp lưu `connectorId`, `templateId` và `templateVersion` trong cấu hình node. ZNS lưu thêm mã mẫu nhà cung cấp và dùng ánh xạ theo phiên bản đã chọn.
- Các bản nháp PoC vẫn đọc và lưu được dữ liệu UUID cũ qua hợp đồng tương thích. Bản nháp mới dùng ID số và cấu hình JSON hiện có của node. Hồ sơ tiếp tục nằm trong Elasticsearch. Bước này dùng seed `profiles-v1` cho bảo dưỡng và tư vấn, giữ cơ chế nạp lặp theo phiên bản.
- `mvn clean verify` đạt trên MySQL thử nghiệm với AI giả. Kiểm tra tạo Segment, sửa mẫu Email bảo dưỡng, đọc phiên bản mới từ catalog, sinh và xác nhận bản nháp hai lần mà không chèn trùng node. Mẫu ZNS tư vấn dùng đúng ánh xạ đã lưu. Hồi quy kiểm tra mẫu sai kênh và đọc lại payload UUID PoC.

## Chi tiết triển khai và kiểm thử

- Chốt hợp đồng API và migration cho từng nhóm tính năng trước khi nối giao diện. Ghi rõ payload, cách phân trang, mã lỗi, kết quả từng dòng CSV, kiểu cột, ràng buộc và chỉ mục.
- Chuẩn bị seed có phiên bản cho cả hai kịch bản bảo dưỡng và tư vấn. Có hồ sơ khớp Segment, hồ sơ thiếu biến để kiểm tra preview và tệp CSV có cả dòng hợp lệ lẫn dòng lỗi.
- Dùng adapter lưu trữ giả để kiểm tra luồng CSV. Khi có bucket R2 thật, xác minh tải lên và đọc lại tệp gốc bằng cấu hình của dự án.
- Ưu tiên kiểm tra việc tiếp tục đợt CSV sau khi tiến trình dừng giữa lúc ES ghi hồ sơ và MySQL ghi kết quả. Đối chiếu số hồ sơ theo `external_id` và khả năng tìm thấy hồ sơ trong Segment trước khi báo thành công.

## Điều kiện qua phase

- Seed và CSV ghi được hồ sơ trực tiếp vào ES. Cùng `external_id` cho một tài liệu; thử lại seed hoặc đợt CSV giữ đúng dữ liệu mới nhất. CSV xem trước, báo lỗi sai kiểu và mã trùng theo dòng, giữ thuộc tính ở cột vắng và xóa giá trị tùy chọn ở ô trống.
- Một dòng chỉ báo thành công sau khi phiên bản vừa ghi có thể được tìm thấy bằng truy vấn segment mới. Kiểm tra lọc typed, kể cả field thiếu. Dừng sau khi ES ghi và trước khi MySQL lưu kết quả rồi chạy lại để chứng minh không có thêm hồ sơ hoặc ghi đè bản mới. Mô phỏng ES tạm lỗi khi ghi hay refresh và kiểm tra có thể tiếp tục từ dòng đang chờ.
- CSV có cột không nhận diện hiển thị rõ cột bị bỏ qua ở bước xem trước. Người vận hành có thể xác nhận phần hợp lệ khi có ánh xạ `external_id`.
- Người vận hành tạo được từng hồ sơ bằng biểu mẫu và tìm thấy hồ sơ mới trong Segment. Kiểm tra mã trùng, thiếu thuộc tính bắt buộc và sai kiểu dữ liệu.
- Có thể chỉnh HTML template Email, xem trước template Email và ZNS bằng hồ sơ mẫu và phát hiện biến thiếu. Xác minh UI quản trị chạy local, `/api` chuyển tiếp tới Spring Boot và catalog đọc dữ liệu đã lưu.
