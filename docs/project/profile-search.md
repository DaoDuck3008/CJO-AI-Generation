# Hợp đồng hồ sơ trong Elasticsearch

Thiết kế của [Phase 02](plans/02-foundation-and-storage.md). Phase 03 triển khai seed, nhập CSV và truy vấn hồ sơ. Phase 05 dùng cùng hợp đồng đọc cho segment, điều kiện và chuẩn bị gửi. Elasticsearch giữ hồ sơ hiện hành. MySQL giữ `cdp_fields`, thông tin đợt nạp và kết quả từng dòng. R2 giữ CSV gốc theo thời hạn cấu hình.

## Một đường ghi hồ sơ

- Biểu mẫu **Thêm hồ sơ** yêu cầu họ tên và email, sinh UUID làm `external_id` cho lần tạo và giữ mã khi thử lại từ cùng biểu mẫu. Thuộc tính bổ sung được chọn từ CDPField và dùng cùng quy tắc kiểu, trường bắt buộc và khả năng tìm kiếm như đường ghi hiện có. Nếu mã đã thuộc về hồ sơ hiện có, báo trùng mã và giữ dữ liệu hồ sơ đó. R2 chỉ lưu tệp CSV gốc.
- Trang **Chỉnh sửa hồ sơ** gửi các thuộc tính thay đổi, giữ nguyên `external_id`. Bỏ một thuộc tính tùy chọn sẽ xóa giá trị của thuộc tính đó. Hồ sơ cũ từ CSV hoặc seed có thể để trống email khi chỉnh sửa. Xóa vĩnh viễn loại bỏ tài liệu ES và giữ dữ liệu lịch sử đã ghi ở MySQL hoặc tệp CSV gốc. Sửa và xóa dùng cùng khóa với đợt nhập hồ sơ và điều kiện phiên bản của ES, rồi đợi refresh trước khi báo thành công.

- CSV và seed là hai nguồn nạp hồ sơ mẫu khi CJO chưa kết nối CDP. Chúng đi qua cùng module nạp hồ sơ. Nguồn CSV cung cấp tệp bất biến trong R2 và bước xem trước/xác nhận. Nguồn seed cung cấp fixture có phiên bản, được nạp tường minh và ghi nhận theo phiên bản để chạy lại an toàn. Seed dùng cùng quy tắc kiểu và cập nhật; dữ liệu seed giữ trong fixture.
- Module nạp nhận đợt đã xác nhận cùng các dòng có định danh ổn định, trả kết quả từng dòng và tự xử lý lỗi tạm thời hoặc lần ghi chưa rõ kết quả. Nó giữ logic hợp nhất thuộc tính, dấu lần ghi và phục hồi bên trong. Module đọc cung cấp tra hồ sơ hiện hành theo ID và duyệt hồ sơ khớp biểu thức segment. Adapter ES xử lý ghi có điều kiện, làm mới khả năng tìm kiếm và phân trang. Adapter thử thực hiện cùng hợp đồng. UI, seed và scheduler dùng các thao tác nghiệp vụ tương ứng.
- Mỗi môi trường có một workspace và một index hồ sơ đang phục vụ. `external_id` là chuỗi bắt buộc sau khi bỏ khoảng trắng hai đầu, giữ nguyên hoa thường và số 0 đầu. Tạo `profile_id` bằng SHA-256 của byte UTF-8 của chuỗi đó, biểu diễn dưới dạng hex chữ thường, và dùng làm ES `_id`. Tài liệu lưu thêm `profile_id` kiểu `keyword` để sắp xếp, `external_id` gốc đã chuẩn hóa, các thuộc tính theo ID bất biến của field và dấu lần ghi gần nhất. Địa chỉ nhận và biến dùng để chuẩn bị gửi thuộc hồ sơ ES. Khi đọc hoặc cập nhật theo mã nhập, kiểm tra `external_id` trong tài liệu vẫn khớp mã đã chuẩn hóa. [Elastic về trường _id](https://www.elastic.co/guide/en/elasticsearch/reference/8.19/mapping-id-field.html)
- Xem trước CSV kiểm tra cột, kiểu và dòng trùng mã sau chuẩn hóa. Mọi dòng có mã trùng trong cùng tệp đều lỗi. Khi xử lý dòng đã xác nhận, áp dụng phần thay đổi lên hồ sơ hiện hành trong ES rồi kiểm tra thuộc tính bắt buộc trên kết quả. Cột vắng giữ giá trị hiện có. Ô trống hoặc chỉ chứa khoảng trắng xóa khóa của field tùy chọn. Ô trống của field bắt buộc hoặc giá trị sai kiểu làm dòng lỗi. Nếu định nghĩa field liên quan đổi trước khi xác nhận, yêu cầu xem trước lại.
- Màn xem trước CSV tự ghép tiêu đề cột với mã thuộc tính và liệt kê các cột không nhận diện sẽ bị bỏ qua. Người vận hành có thể xác nhận nhập phần hợp lệ còn lại. `external_id` vẫn bắt buộc.
- CSV gốc và fixture đúng phiên bản là dữ liệu để tiếp tục đợt. MySQL giữ khóa tệp hoặc phiên bản fixture, checksum, ánh xạ cột, mã hồ sơ, trạng thái và lỗi từng dòng. Bước xác nhận lại bỏ qua dòng đã hoàn tất. Dòng đã ghi trên ES được đối soát theo dấu lần ghi trước khi đọc lại dữ liệu nguồn. Nếu nguồn hết hạn và dòng chưa được ghi, báo lỗi nguồn hết hạn khi đã xác định được kết quả lần ghi.

## Ghi lại sau sự cố và thời điểm tra cứu được

1. Mỗi dòng có mã thao tác cố định từ `(import_id, row_number)` và kèm `profile_id`. Lưu trạng thái đang xử lý trước khi gọi ES. Bản đầu xử lý tuần tự một dòng ghi tại một thời điểm trong workspace, dùng cùng quy tắc cho seed và CSV. Worker lấy `GET_LOCK` theo workspace trên một kết nối MySQL riêng và ghi tiến độ trên kết nối đó. Ưu tiên tiếp tục đợt đang xử lý và dòng chưa rõ kết quả khi tiếp quản. Giữ transaction MySQL ngắn và giải phóng khóa khi worker dừng hoặc chờ lần thử kế tiếp. [MySQL về khóa theo phiên kết nối](https://dev.mysql.com/doc/refman/8.4/en/locking-functions.html)
2. Dùng GET thời gian thực để đọc tài liệu hiện hành. Khi tài liệu đã có dấu của dòng đang xử lý, xác nhận khả năng tìm kiếm rồi cập nhật kết quả MySQL. Nếu chưa có dấu, áp dụng phần thay đổi lên bản hiện hành và ghi toàn bộ tài liệu cùng dấu trong một lần ghi ES. Tạo tài liệu mới có điều kiện; cập nhật tài liệu hiện có với `if_seq_no` và `if_primary_term`. Khi xung đột hoặc mất phản hồi, đọc lại tiến độ và tài liệu trước một lần thử có điều kiện mới. Worker mất khóa dừng gửi yêu cầu mới. Điều kiện ghi của ES ngăn yêu cầu cũ còn trên đường truyền ghi đè phiên bản mới hơn. [Elastic về GET thời gian thực](https://www.elastic.co/guide/en/elasticsearch/reference/8.19/docs-get.html) · [Elastic về ghi có điều kiện](https://www.elastic.co/guide/en/elasticsearch/reference/8.19/optimistic-concurrency-control.html)
3. Ghi với `refresh=wait_for`. Một dòng được coi là có thể lọc khi ES đã refresh phiên bản vừa ghi và truy vấn segment mới có thể thấy nó. Khi phục hồi từ dấu ghi, GET chỉ xác nhận tài liệu đã được lưu. Dùng refresh thành công và truy vấn kiểm tra đúng ID, đúng dấu ghi để xác nhận khả năng lọc. Sau đó mới đánh dấu dòng thành công trong MySQL. Nếu ES đã ghi xong và MySQL chưa lưu kết quả, lần tiếp quản hoàn tất kết quả của dòng đó trước khi xử lý các dòng sau. [Elastic về khả năng tìm kiếm sau refresh](https://www.elastic.co/guide/en/elasticsearch/reference/8.19/docs-refresh.html)
4. Timeout, ES chưa sẵn sàng và phản hồi chưa rõ kết quả được ghi nhận là lỗi tạm thời. Giữ dòng đủ thông tin để thử lại, áp dụng khoảng lùi và ghi lỗi khi cần vận hành xử lý. Dòng chưa rõ kết quả tiếp tục giữ thứ tự ghi; các đợt mới đợi dòng đó được đối soát. Lỗi kiểm tra dữ liệu xác định được báo theo dòng, các dòng hợp lệ khác vẫn được xử lý. Tái xác nhận đợt cũ đã hoàn tất bỏ qua các dòng thành công, kể cả sau khi đợt mới đã đổi cùng hồ sơ.

Ví dụ, dòng 4 đổi số điện thoại rồi tiến trình dừng ngay sau khi ES ghi. Lần chạy lại thấy tài liệu mang dấu của dòng 4, xác nhận tìm kiếm được và hoàn tất kết quả MySQL. Dòng 5 hoặc đợt sau chỉ có thể ghi khi dòng 4 đã được đối soát. Mỗi hồ sơ có một dấu ghi hiện hành, đủ cho quy tắc xử lý tuần tự này.

## Kiểu dữ liệu và quy tắc lọc

| Kiểu logic | Định dạng đầu vào | Biểu diễn trong ES |
| --- | --- | --- |
| Text | Chuỗi, giữ nội dung khi ô có giá trị. | `keyword`, khớp chính xác và phân biệt hoa thường. Báo lỗi nếu giá trị vượt 32.766 byte UTF-8. [Giới hạn keyword](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/keyword) |
| Số nguyên | Số nguyên có dấu trong miền 64 bit. | `long`. |
| Số thập phân | Dấu chấm thập phân, đề xuất tối đa 18 chữ số với tối đa 6 chữ số phần lẻ. | `long` chứa giá trị nhân với `10^6`. Áp dụng cùng phép đổi chính xác khi ghi và lọc, báo lỗi nếu phải làm tròn hoặc bị tràn. |
| Boolean | `true` hoặc `false`. | `boolean`. |
| Ngày | `YYYY-MM-DD` hợp lệ. | `long` chứa số ngày từ `1970-01-01`. |
| Ngày giờ | ISO 8601 có múi giờ hoặc offset, đề xuất tối đa độ chính xác mili giây. Giờ địa phương có nhiều offset hợp lệ cần offset tường minh. | `long` chứa epoch mili giây UTC. |

- Dùng cùng codec theo `cdp_fields` để chuẩn hóa CSV, seed và toán hạng. Codec đọc dữ liệu ES về kiểu logic trước khi chạy điều kiện hoặc điền biến gửi. Giữ giá trị chính xác ở nơi client không biểu diễn được số nguyên 64 bit hoặc số thập phân.
- Giữ các toán tử bằng, khác, trong tập theo kiểu, và khoảng cho số, ngày, ngày giờ. Field thiếu chỉ khớp toán tử kiểm tra rỗng. Ví dụ `city != 'Hà Nội'` yêu cầu `city` có mặt. `false` và `0` đều có mặt. ES dùng `exists` để kiểm tra hiện diện. [Elastic về exists](https://www.elastic.co/docs/reference/query-languages/query-dsl/query-dsl-exists-query)
- Biểu thức Segment bản đầu có một danh sách điều kiện với một chế độ khớp chung là **Tất cả** hoặc **Bất kỳ**.
- Khai báo mapping theo ID field với `dynamic: strict`, hoàn tất mapping field mới trước khi chấp nhận ghi. Khi đổi kiểu field đã có dữ liệu hoặc đang được tham chiếu, tạo field mới và giữ mapping cũ cho tới khi đối tượng sử dụng được thay thế. [Elastic về dynamic mapping](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/dynamic)

## Hợp đồng API Bước 3

Các đường dẫn tính từ `/api/v1/segments`. Biểu thức gồm `mode` (`ALL` hoặc `ANY`) và từ 1 đến 30 `conditions`. Mỗi điều kiện có `fieldId`, `operator` và mảng chuỗi `values`. Toán tử `EMPTY` và `NOT_EMPTY` dùng mảng rỗng, `IN` nhận từ 1 đến 100 giá trị và các toán tử còn lại nhận một giá trị.

| API | Hợp đồng |
| --- | --- |
| `GET /`, `GET /{id}` | Đọc danh sách và biểu thức hiện hành. |
| `POST /`, `PUT /{id}` | Nhận `{ name, expression }`, kiểm tra theo CDPField và trả Segment đã lưu. |
| `POST /preview` | Nhận trực tiếp biểu thức, cùng query param `after` và `limit` (1–100, mặc định 25). Trả `items` và `nextCursor` từ truy vấn ES. |

Lỗi ở điều kiện dùng `field` dạng `conditions.0` cho điều kiện đầu tiên. Preview dùng dữ liệu có thể truy vấn tại thời điểm mỗi trang được tải. Khi ES tạm lỗi hoặc trả kết quả không hoàn chỉnh, API trả 503 để giao diện cho thử lại.

## Hợp đồng API Bước 2

Các đường dẫn dưới đây tính từ `/api/v1/profiles`. Lỗi dùng Problem Details, kèm `field` khi có thể gắn lỗi với ô nhập.

| API | Hợp đồng |
| --- | --- |
| `GET /`, `GET /{id}` | Danh sách trả `items` và `nextCursor`, nhận `after` và `limit` từ 1 đến 100. Có thể tìm bằng `q` theo mã, họ tên, email hoặc điện thoại và lọc bằng `contact`. Chi tiết đọc từ ES theo ID SHA-256 của external_id. |
| `GET /fields`, `POST /fields` | Liệt kê hoặc thêm CDPField bằng `code`, `label`, `type`, `required`. Thêm field bắt buộc khi kho hồ sơ trống. Kiểu được giữ ổn định theo ID. |
| `POST /` | Tạo từng hồ sơ bằng `externalId` và `attributes` ánh xạ mã field sang chuỗi. Mã đã tồn tại trả lỗi tại `external_id`. |
| `PATCH /{id}` | Nhận `{ attributes }` với các giá trị theo mã CDPField. Ô trống xóa giá trị tùy chọn. Trả hồ sơ đã cập nhật. |
| `DELETE /{id}` | Xóa tài liệu hồ sơ khỏi ES và trả HTTP 204. |
| `POST /imports`, `GET /imports/example` | Nhận multipart `file`, tối đa 5 MiB, 10.000 dòng dữ liệu, UTF-8. Trả đợt `PREVIEW` và cột nhận diện hoặc bị bỏ qua. Dòng đánh số theo record CSV, tiêu đề là dòng 1. |
| `GET /imports`, `GET /imports/{id}`, `GET /imports/{id}/rows?after=0` | Danh sách 30 đợt gần nhất, trạng thái và kết quả từng dòng. Kết quả phân trang theo số dòng. Bản xem trước đọc và giải mã giá trị từ tệp gốc. |
| `POST /imports/{id}/confirm`, `POST /imports/seed` | Xác nhận hoặc yêu cầu nạp fixture `profiles-v1`. Worker ghi tuần tự theo thời điểm xác nhận. API trả đợt để giao diện theo dõi. Gọi lại cùng phiên bản seed dùng lại đợt đã tạo. |

Danh sách có `q`, `contact` hoặc `sort` dùng cursor theo mã hồ sơ. Giữ nguyên bộ lọc và thứ tự khi dùng `nextCursor`. `contact` nhận `ALL`, `HAS_EMAIL`, `HAS_PHONE` hoặc `NO_CONTACT`. `sort` nhận `EXTERNAL_ASC` hoặc `EXTERNAL_DESC`. Yêu cầu danh sách theo hợp đồng cũ tiếp tục dùng cursor theo ID SHA-256.

Giá trị số nguyên và số thập phân được trả về dưới dạng chuỗi để giữ độ chính xác trên trình duyệt. Khi ES hoặc kho nguồn tạm lỗi, đợt đứng đầu đợi 5 giây trước khi thử tiếp. Tạo thủ công và thêm CDPField tạm chờ nếu còn đợt đã xác nhận. Worker dùng thứ tự đó để một thao tác đến sau không thay dấu ghi của dòng chưa đối soát.

## Scheduler chốt danh sách segment

- Khi kỳ đến hạn, dùng bản sao điều kiện Segment của cấu hình hành trình đang phát hành để truy vấn hồ sơ hiện hành trong ES và lấy snapshot tìm kiếm tại lúc mở PIT. Duyệt hết trang bằng `search_after` theo `profile_id` ổn định, dùng PIT ID mới nhất được trả về. Giữ tập ID trong bộ nhớ lần quét, chỉ chốt ghi danh sau khi nhận đủ kết quả và xác minh Journey vẫn mở ghi danh với cùng dấu phát hành. [Elastic về PIT và phân trang](https://www.elastic.co/docs/reference/elasticsearch/rest-apis/paginate-search-results)
- Timeout, index hồ sơ chưa sẵn sàng, shard lỗi và PIT hết hạn là lỗi tạm thời của kỳ chưa ghi danh. Bỏ kết quả dở, chờ thử lại từ một truy vấn mới và áp dụng [cửa sổ chạy bù](scope.md#các-node-và-quy-tắc-thực-thi). Kết quả rỗng chỉ hợp lệ khi đã hoàn tất truy vấn thành công. Redis tiếp tục điều phối lượt quét và MySQL bảo vệ duy nhất theo hành trình và kỳ.
- `CHECK_CONDITION` và lần chuẩn bị gửi đọc hồ sơ hiện hành từ ES theo ID. Lỗi truy cập ES đi theo retry lỗi tạm thời của node, giữ nguyên tiến độ và không quyết định nhánh hay chuẩn bị lượt gửi trong lần lỗi. Hồ sơ thực sự vắng được ghi là lỗi dữ liệu. Retry cùng lượt gửi dùng người nhận và nội dung đã chuẩn bị từ lần đầu. Xem [phạm vi thực thi](scope.md#các-node-và-quy-tắc-thực-thi).

## Ca kiểm tra bàn giao

| Phase | Ca cần có bằng chứng |
| --- | --- |
| 03 | Seed và CSV đều ghi trực tiếp ES. Dùng cùng mã cập nhật đúng một hồ sơ. `001` khác `1`, `Abc` khác `abc`. Kiểm tra xem trước, mã trùng sau chuẩn hóa, dòng sai kiểu, cột vắng và ô trống. |
| 03 | Sau khi một dòng báo thành công, truy vấn segment mới thấy dữ liệu vừa ghi. Kiểm tra field thiếu, `false`, `0`, biên số và hai offset biểu diễn cùng một thời điểm. |
| 03 | Dừng sau khi ES ghi và trước khi MySQL lưu kết quả. Tiếp quản hoàn tất dòng theo dấu ghi, kể cả khi lần ghi đầu chưa refresh hoặc đã mất phản hồi. Gửi lại đợt cũ sau một đợt mới và xác minh giá trị mới vẫn được giữ. |
| 03 | ES tạm lỗi khi ghi hoặc khi xác nhận refresh. Xác minh dòng giữ trạng thái có thể phục hồi và việc thử tiếp giữ nguyên ID; đợt sau chỉ chạy khi dòng chưa rõ kết quả được đối soát. |
| 05 | Lỗi ES ở đầu kỳ hoặc giữa các trang PIT không tạo ghi danh dở. Khi ES trở lại, chỉ kỳ gần nhất còn hạn được chạy bù. |
| 05 | Thay đổi hồ sơ trong ES sau ghi danh và kiểm tra node đọc giá trị hiện hành. Mô phỏng ES tạm lỗi tại node rồi phục hồi. Retry gửi giữ nguyên người nhận và nội dung đã chuẩn bị. |
