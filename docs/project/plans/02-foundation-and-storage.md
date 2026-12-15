# 02. Hạ tầng local và thiết kế dữ liệu

**Trạng thái: Hoàn thành ngày 15/12/2026.** Môi trường local, migration nền và thiết kế lưu trữ đã được xác minh. Phase 03 nhận hợp đồng dữ liệu để triển khai.

## Quyết định đã chốt

- Elasticsearch là kho chính của hồ sơ và phục vụ lọc segment. CSV và seed ghi trực tiếp vào ES khi chưa kết nối CDP. MySQL giữ định nghĩa field, metadata và kết quả nạp từng dòng cùng dữ liệu vận hành. Mỗi môi trường là một workspace. ID hồ sơ lấy từ mã `external_id` đã bỏ khoảng trắng hai đầu, giữ nguyên hoa thường và số 0 đầu.
- Dòng nạp dùng dấu ghi trong hồ sơ ES để tiếp tục an toàn nếu MySQL chưa lưu kết quả. Dòng thành công có phiên bản đã truy vấn được sau refresh. Scheduler truy vấn trực tiếp ES khi kỳ đến hạn. Kỳ chưa ghi danh do ES tạm lỗi áp dụng cửa sổ chạy bù mặc định 3 giờ kể từ giờ dự kiến, cấu hình theo môi trường.
- Nhập các dòng CSV hợp lệ và báo lỗi theo dòng. Từ chối mọi dòng trùng mã trong cùng tệp. Xác nhận lại cùng đợt bỏ qua dòng đã ghi thành công. Cột vắng giữ nguyên thuộc tính, ô trống xóa giá trị tùy chọn.
- Dùng thuộc tính đơn trị có kiểu. Field thiếu chỉ khớp toán tử kiểm tra rỗng. Đổi kiểu field đã có dữ liệu hoặc tham chiếu bằng cách tạo field mới. Node điều kiện và bước chuẩn bị gửi đọc hồ sơ hiện hành từ ES, thử lại khi ES tạm lỗi. Thiếu người nhận hoặc biến bắt buộc làm lượt của khách kết thúc với lỗi dữ liệu. Các lần thử lại lượt gửi dùng cùng người nhận và nội dung đã chuẩn bị.
- Dùng Flyway và kiểm tra đường nâng cấp trên bản sao DB PoC, bảo toàn campaign, prompt, bản nháp và node. CSV gốc ở R2 có thời hạn mặc định 30 ngày, cấu hình theo môi trường.

Xem [kiến trúc](../architecture.md) cho hợp đồng lưu trữ và thực thi đầy đủ.

Phase 02 thiết kế schema logic tổng thể và áp dụng migration nền cần cho smoke test và đường nâng cấp PoC. Tạo bảng nghiệp vụ ở phase triển khai tương ứng. Diễn tập sao lưu và khôi phục được để lại cho [giai đoạn triển khai và nghiệm thu](08-deploy-and-acceptance.md).

## Công việc

1. Chạy smoke test backend với MySQL thật trên volume thử. Kiểm tra boot/schema/seed, danh mục và xác nhận bản nháp với phản hồi AI giả. Kiểm tra schema PoC trên bản sao để xác định cách chuyển sang Flyway. Ghi điều kiện tương thích và lệnh xác minh.
2. Hoàn thành [thiết kế nạp và đọc hồ sơ trực tiếp từ ES](../profile-search.md) cho Phase 03 và 05, gồm phục hồi dòng nhập và thời điểm có thể lọc.
3. Thiết kế [schema logic và các bất biến MySQL](../mysql-schema.md) từ hồ sơ tới runtime. Áp dụng migration Flyway nền và tổ chức migration tăng dần theo từng phase.
4. Chuẩn bị [Compose local](../../../compose.yaml) cho MySQL, Elasticsearch và Redis cùng health check và volume. Ghi [cấu hình R2, secret và đối chiếu log](../../../README.md#cấu-hình-theo-môi-trường). Kiểm thử hợp đồng tệp CSV bằng adapter trong bộ nhớ.
5. Khảo sát tài nguyên gửi, quyền tài khoản và host HTTPS. Ghi các điều kiện còn thiếu và đầu mối theo vai trò trong [Phase 06](06-live-channels-and-events.md#bàn-giao-tài-nguyên-từ-phase-02) và [Phase 08](08-deploy-and-acceptance.md#khảo-sát-host-https-từ-phase-02).

Backend dùng Flyway để khởi tạo và nâng cấp. V1 tạo schema PoC, V2 mang theo việc bổ sung cột usage và ZNS, chuyển trạng thái bản nháp đã xác nhận và điền lại dữ liệu usage, V3 nạp seed. Kiểm tra dữ liệu trước và sau trên bản sao DB PoC.

**Điều kiện qua phase:** Có bằng chứng DB mới khởi tạo được, nâng cấp an toàn trên bản sao DB PoC, khởi động lại không làm thay đổi dữ liệu đã migrate và Compose khởi động được. Có schema logic và hợp đồng ghi, đọc hồ sơ ES cho Phase 03 và 05. Tài nguyên gửi hoặc host còn thiếu có việc cần xác minh, với trạng thái ghi riêng ở các phase sử dụng.

## Kết quả bước 1

Đã chạy [smoke test](../../../src/test/java/com/example/cjoagent/MySqlSmokeTest.java) với Java 21 và MySQL 8.4.13. Ba ca hồi quy hiện có cũng đạt.

| Môi trường thử | Kết quả |
| --- | --- |
| Volume MySQL mới | Spring tạo bốn bảng và nạp dữ liệu mẫu. API đọc danh mục, tạo bản nháp từ phản hồi AI giả và xác nhận hai lần. MySQL giữ đúng hai node `SCHEDULED` và `EMAIL` đã nối với nhau. |
| Schema từ commit `ea1e485` | Cơ chế khởi tạo hiện có bổ sung năm cột usage và cột ZNS, điền usage cũ và chuyển đúng bản nháp đã có node sang `CONFIRMED`. Bản nháp chưa có node vẫn là `DRAFT`. Kiểm tra lại sau lần boot thứ hai vẫn đạt. |
| Bản sao volume PoC hiện có | Schema đã đủ cột nên boot không cần thêm cột hoặc điền lại usage. Luồng tạo và xác nhận bản nháp đạt. Số lượng và checksum các trường của bản ghi cũ khớp với bản sao trước khi thử, gồm 3 campaign, 7 prompt, 19 bản nháp và 12 node. Volume gốc được gắn chỉ đọc khi sao chép. |

Ba trường hợp này được dùng lại để kiểm tra đường Flyway. Giữ smoke test và fixture schema lịch sử trong repo để có thể lặp lại kiểm tra migration trong các phase sau.

## Kết quả bước 2

Đã cập nhật [hợp đồng](../profile-search.md) theo quyết định dùng ES làm kho chính. V1–V3 trong working tree chỉ tạo và nâng cấp bảng PoC. Smoke test xác nhận schema nền gồm các bảng PoC và lịch sử Flyway. Thiết kế hồ sơ cũ chưa được áp dụng bằng migration nên việc đổi nguồn dữ liệu chỉ cần cập nhật thiết kế, kế hoạch và tiêu chí kiểm thử. Adapter ghi hồ sơ, nhập CSV và seed thuộc Phase 03.

Đã chạy lại hồi quy, smoke test trên DB MySQL trống và fixture PoC đã qua Flyway. Kiểm chứng trực tiếp trên index ES local rằng GET thấy dấu ghi trước tìm kiếm, refresh làm tài liệu xuất hiện trong truy vấn, ghi với `refresh=wait_for` có thể tìm ngay sau phản hồi và yêu cầu ghi với phiên bản cũ bị từ chối. Kiểm thử trọn luồng đợt nhập và runtime được ghi ở Phase 03 và 05.

## Kết quả bước 3

Đã ghi [schema logic MySQL](../mysql-schema.md) và chuyển khởi tạo PoC sang V1–V3. Với DB trống, Flyway chạy đủ ba migration và luồng API smoke test đạt. Với schema lịch sử, Flyway từ chối DB chưa có lịch sử khi chưa bật baseline. Sau khi bật, ứng dụng giữ campaign, prompt và node cũ, chuyển đúng trạng thái bản nháp và điền usage. Tắt baseline và khởi động lại cho kết quả không còn migration chờ. Bản sao PoC hiện có chạy đủ ba migration, đạt luồng xác nhận bản nháp và giữ nguyên checksum các trường trong bốn bảng PoC. File JAR đóng gói đủ ba migration. Fixture lịch sử nằm trong tài nguyên test.

## Kết quả bước 4

Compose đã khởi động cả ba dịch vụ trong project thử với cổng loopback riêng. MySQL ở trạng thái healthy, Elasticsearch một node phản hồi `green`, Redis phản hồi `PONG`. Test adapter CSV đạt khi ghi và đọc đúng byte gốc, khi gửi lặp và khi ghi lỗi. Quy tắc lifecycle R2 theo môi trường có trong [README](../../../README.md#cấu-hình-theo-môi-trường). Adapter S3 và việc kiểm tra bucket thật đi cùng luồng nhập ở Phase 03.

## Kết quả bước 5 và bàn giao

| Điều kiện qua Phase 02 | Bằng chứng khi đóng phase |
| --- | --- |
| Flyway chạy được trên DB mới và tương thích với DB cũ | Lần kiểm tra cuối chạy `mvn -B -o test` với JDK 21 trên MySQL 8.4.13 và DB trống. Flyway áp dụng V1–V3, có 6 ca đạt và 1 ca dành cho fixture lịch sử được bỏ qua. Chạy riêng `mvn -B -o '-Dtest=MySqlSmokeTest' test` trên fixture PoC đã migrate có 2 ca đạt. Flyway xác nhận schema ở V3, không còn migration chờ. Bằng chứng bảo toàn checksum trên bản sao PoC thật nằm ở kết quả bước 3. |
| Stack local tái lập được | `docker compose -p cjo-phase02-closeout up -d --wait` cho cả MySQL, ES và Redis healthy. Elasticsearch trả `green` và Redis trả `PONG`. |
| Hợp đồng dữ liệu đủ để bắt đầu Phase 03 | [Schema logic MySQL](../mysql-schema.md) và [hợp đồng hồ sơ ES](../profile-search.md) đã chốt phạm vi, luồng ghi và ca chấp nhận. Phase 03 tiếp nhận triển khai seed, CSV, adapter R2/ES và segment. |
| Điều kiện bên ngoài được ghi cùng đầu việc | [Phase 06](06-live-channels-and-events.md#bàn-giao-tài-nguyên-từ-phase-02) có trạng thái từng provider, hai mẫu Zalo cần xác minh, quyền cần có và đầu mối theo vai trò. [Phase 08](08-deploy-and-acceptance.md#khảo-sát-host-https-từ-phase-02) có phương án HTTPS và việc cần xác minh. |

Flyway vẫn cảnh báo phiên bản thư viện hiện tại chưa được nhà cung cấp kiểm chứng với MySQL 8.4. Các lần kiểm thử local trên MySQL 8.4.13 đều đạt. Tài khoản gửi, mẫu duyệt và URL công khai vẫn cần bằng chứng tại các phase sử dụng.

## Chạy lại smoke test MySQL

Dùng JDK 21 và project Compose riêng. Test chỉ khởi động khi `CJO_DB_NAME` có tiền tố `cjo_phase02_` và luôn kết nối qua địa chỉ local. Bộ sinh bản nháp trong test trả dữ liệu mẫu.

```powershell
$env:CJO_DB_NAME = 'cjo_phase02_smoke'
$env:CJO_DB_PORT = '33316'
$env:CJO_DB_USERNAME = 'cjo_phase02'
$env:CJO_DB_PASSWORD = 'phase02-local-test'
$smokeProject = "cjo-phase02-smoke-$([DateTimeOffset]::UtcNow.ToUnixTimeSeconds())"
docker compose -p $smokeProject up -d --wait mysql
mvn '-Dtest=MySqlSmokeTest' test
```

Để tái hiện schema lịch sử, dùng volume thử trống riêng ở cổng `33317`. Bước nạp dữ liệu chạy một lần trước khi khởi động Spring.

```powershell
$env:CJO_DB_NAME = 'cjo_phase02_legacy'
$env:CJO_DB_PORT = '33317'
$legacyProject = "cjo-phase02-legacy-$([DateTimeOffset]::UtcNow.ToUnixTimeSeconds())"
docker compose -p $legacyProject up -d --wait mysql
$legacySchema = git show ea1e485:src/main/resources/schema.sql
if ($LASTEXITCODE -ne 0) { throw 'Thiếu schema lịch sử trong Git' }
$legacyRows = Get-Content -Raw -Encoding UTF8 src/test/resources/mysql/legacy-poc-data.sql
($legacySchema -join [Environment]::NewLine) + [Environment]::NewLine + $legacyRows |
    docker compose -p $legacyProject exec -T -e "MYSQL_PWD=$env:CJO_DB_PASSWORD" mysql mysql --default-character-set=utf8mb4 -u $env:CJO_DB_USERNAME $env:CJO_DB_NAME
if ($LASTEXITCODE -ne 0) { throw 'Nạp schema hoặc fixture thất bại' }
$env:CJO_DB_BASELINE_EXISTING = 'true'
try {
    mvn '-Dtest=MySqlSmokeTest' test
} finally {
    Remove-Item Env:CJO_DB_BASELINE_EXISTING
}
mvn '-Dtest=MySqlSmokeTest#migratesHistoricalPocSchemaAndPreservesLegacyRows' test
```

Dùng `docker compose -p $smokeProject down` và `docker compose -p $legacyProject down` sau khi thu kết quả để dọn container và network của hai project thử.

## Ca kiểm tra cần chuyển tiếp

- Phase 03: Seed rồi nhập CSV cùng `external_id` với email hoặc số điện thoại mới. Xác minh ES vẫn có một hồ sơ cho mã đó và truy vấn segment mới thấy dữ liệu sau refresh.
- Phase 03: Nhập tệp có dòng sai kiểu, mã trùng và dòng hợp lệ. Xác nhận lại sau khi dừng giữa đợt. Kiểm tra dòng đã ghi chỉ được áp dụng một lần, cột vắng giữ giá trị và ô trống xóa giá trị tùy chọn.
- Phase 03: Dừng sau khi ES ghi và trước khi MySQL lưu kết quả. Khởi động lại và hoàn tất dòng theo dấu ghi. Kiểm tra ES tạm lỗi, refresh chưa xong, nhập lại cùng đợt và xác nhận đợt cũ sau một đợt mới.
- Phase 05: Sửa thuộc tính trong ES sau ghi danh để kiểm tra node tiếp theo đọc giá trị mới. Mô phỏng lỗi ES tạm thời ở node. Khi thử lại lượt gửi, xác minh người nhận và nội dung đã chuẩn bị được giữ nguyên.
- Phase 05: Cho nhiều kỳ chờ ES. Khi ES sẵn sàng, kiểm tra chỉ kỳ gần nhất trong cửa sổ chạy bù được chạy và các kỳ bị bỏ qua có lý do.
