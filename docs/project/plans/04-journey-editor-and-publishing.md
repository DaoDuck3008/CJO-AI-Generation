# 04. Journey Editor và phát hành

**Trạng thái — Đang thực hiện.** Bước 1 đã hoàn thành, Bước 2 đã triển khai và có bằng chứng kiểm tra API/route. Phase 03 đã bàn giao catalog MySQL, hồ sơ Elasticsearch, Segment và tài nguyên gửi có phiên bản. Phase 04 bàn giao editor để người vận hành dựng Journey bằng tay, lưu và mở lại bản nháp, xem trước rồi phát hành một cấu hình chạy hiện hành cho mỗi Journey. Scheduler, ghi danh và điều khiển lượt chạy thuộc Phase 05. Gửi thật thuộc Phase 06. Áp dụng bản nháp AI vào editor thuộc Phase 07.

## Quyết định đã chốt

| Chủ đề | Quyết định |
| --- | --- |
| Campaign và Journey | Mỗi lần chạy wizard cấu hình một Journey. Người vận hành đi qua **Campaign → Journey → Segment → Lịch → Xem lại** rồi mở canvas. Wizard và node Starter chỉnh cùng một cấu hình lịch. |
| Segment | Chọn một hoặc nhiều Segment. Hồ sơ khớp ít nhất một Segment được tính một lần theo `profile_id`. Mỗi Segment giữ chế độ Tất cả/Bất kỳ bên trong biểu thức. Khi phát hành, lưu bản sao biểu thức của từng Segment. |
| Bản nháp và cấu hình chạy | Mỗi Journey có tối đa một bản nháp và một cấu hình chạy hiện hành. Lưu thủ công và so khớp `revision` để phát hiện hai tab ghi đè hoặc đề xuất AI đã cũ. **Chỉnh sửa** mở bản nháp đang có hoặc tạo từ cấu hình đã phát hành. Phát hành thay cấu hình hiện hành, bỏ lịch sử phiên bản Journey và rollback. |
| Thay cấu hình đang chạy | Với Journey đã phát hành, chọn **Ngừng ghi danh** để các lượt hiện có chạy hết, hoặc **Dừng hẳn** để kết thúc chúng. Chỉ thay cấu hình khi ghi danh đã đóng, các lượt đang chạy đã kết thúc và tác vụ cũ đã hoàn tất hoặc bị thu hồi quyền thực thi. **Tạm dừng** giữ nguyên nghĩa dừng tiến bước và không thay thế **Ngừng ghi danh**. |
| Định kỳ và múi giờ | `RECURRING` có một hoặc nhiều lịch lặp theo ngày, tuần hoặc tháng. Các lịch trùng thời điểm tạo một kỳ. Múi giờ mặc định `Asia/Ho_Chi_Minh` và có thể đổi theo Journey. Lưu múi giờ cùng cấu hình lịch và lưu mốc tuyệt đối dưới dạng UTC. |
| Nhánh | `CHECK_CONDITION` hỗ trợ tối đa 10 nhánh điều kiện có tên và thứ tự ưu tiên, cùng một nhánh **Không khớp**. Xét theo thứ tự và chọn nhánh đầu tiên khớp. `CHECK_INTERACTION` có hai nhánh **Đúng/Sai**. Trước khi phát hành, mỗi nhánh phải nối tới một node hoặc được đánh dấu **Kết thúc**. Bản nháp cho phép nhánh chưa được nối hoặc đánh dấu kết thúc. |
| Nguồn tương tác | `CHECK_INTERACTION` lần ngược các cạnh đi vào để xác định bước Email/ZNS gần nhất trên đường dẫn tới nó. Drawer hiển thị bước gửi đó và các loại sự kiện tương thích. Cấu hình chạy lưu ID bước gửi đã xác định. |
| Mẫu gửi | Chọn **Nhà cung cấp → Kết nối → Mẫu**. Node lưu ID kết nối, ID mẫu và phiên bản đã chọn. Người dùng chủ động chọn bản mới và xem trước trước khi phát hành. |
| Điều kiện phát hành | Chặn khi graph hoặc tài nguyên không hợp lệ, khi Elasticsearch lỗi ở kiểm tra đối tượng hoặc khi không có hồ sơ khớp. Journey dùng kết nối giả lập vẫn được phát hành và có nhãn **Giả lập**. |

Dùng [catalog Phase 03](03-data-and-channel-resources.md#kết-quả-bước-5), [schema logic MySQL](../mysql-schema.md#phase-04--editor-và-phát-hành) và [quy cách giao diện](frontend-redesign-cdp.md#quy-cách-thị-giác). Source CDP đối chiếu phần đa Segment ở `ActivationService`, `ActivationNodeExecutionService` và `SegmentProfileElasticsearchRepository`, phần lịch và bước chờ ở `ActivationNode` và `ActivationNodeJourneyService`, phần giới hạn nhánh và thứ tự xét ở `ActivationNodeService` và `ActivationNodeJourneyService`. CJO dùng một tập hồ sơ duy nhất theo `profile_id` và lưu chỉ định **Kết thúc** tường minh cho nhánh.

## Các bước triển khai

### Bước 1 — Graph, hợp đồng node và lưu trữ

[Plan thực thi Bước 1](04-journey-editor-and-publishing/01-graph-contract-and-storage.md) tách riêng backend và frontend, chỉ rõ tệp, phương thức, hợp đồng API và tiêu chí kiểm thử.

- Tạo schema Flyway cho `journeys`, `journey_nodes` và `journey_edges`. Phân biệt graph bản nháp và graph đang phát hành bằng loại graph trong cùng Journey. Hai đầu cạnh thuộc cùng graph. Lưu cấu hình lịch, đầu vào và vị trí node theo graph. Bảo toàn campaign, activation và node PoC.
- Dùng ID ổn định cho node và tham chiếu giữa bản nháp và cấu hình chạy. Dùng `NEXT` cho bước kế thông thường và `TRUE`/`FALSE` cho `CHECK_INTERACTION`. Với `CHECK_CONDITION`, mỗi nhánh điều kiện lưu ID ổn định, tên, thứ tự và biểu thức. Cạnh tham chiếu ID nhánh. Nhánh mặc định dùng `NOT_MATCHING`. Đổi tên hoặc đổi thứ tự giữ nguyên liên kết. Nhánh kết thúc có đánh dấu riêng để validator phân biệt với nhánh chưa cấu hình.
- Cung cấp validator backend dùng chung cho kiểm tra và phát hành. Cho phép lưu graph chưa hoàn chỉnh có cấu trúc hợp lệ. Khi phát hành, kiểm tra chính xác một Starter, các node đi tới được từ gốc, không có chu trình, node thường có tối đa một bước kế, `CHECK_CONDITION` có từ 1 đến 10 nhánh điều kiện hợp lệ và một nhánh mặc định, `CHECK_INTERACTION` có nguồn gửi và loại sự kiện phù hợp. Mỗi nhánh chỉ có một đích hoặc được đánh dấu **Kết thúc**.

**Đầu ra.** Migration, hợp đồng graph và validator cho tám loại node. Nghiệm thu bằng dữ liệu PoC còn nguyên sau nâng cấp và các ca graph hợp lệ, chu trình, node rời, nhiều gốc và nhánh thiếu.

### Bước 2 — Campaign, wizard và API bản nháp

[Plan thực thi Bước 2](04-journey-editor-and-publishing/02-campaign-wizard-and-draft-api.md)

- Thêm màn quản lý Campaign/Journey và wizard dùng mẫu giao diện đã chốt. Bước chọn Segment hỗ trợ nhiều mục. Bước lịch khởi tạo hoặc cập nhật Starter cùng cấu hình mà canvas sẽ đọc.
- Cung cấp API danh sách, chi tiết Journey, tạo bản nháp, lưu theo `revision` và mở bản nháp từ cấu hình đã phát hành. Khi revision cũ, trả xung đột và giữ dữ liệu người dùng đang chỉnh để đối chiếu. Khi mở chỉnh sửa lần nữa, dùng lại bản nháp đang có.

**Đầu ra.** Luồng **Tạo → Lưu bản nháp → Mở lại → Mở canvas**. Nghiệm thu bằng hai tab lưu cùng revision và giữ duy nhất một bản nháp.

### Bước 3 — Canvas và biểu mẫu tám loại node

[Plan thực thi Bước 3](04-journey-editor-and-publishing/03-journey-canvas-and-node-forms.md)

| Nhóm | Hành vi và cấu hình |
| --- | --- |
| `SCHEDULED`, `RECURRING` | `SCHEDULED` có một thời điểm bắt đầu. `RECURRING` có một hoặc nhiều mốc bắt đầu, tần suất ngày/tuần/tháng và mốc kết thúc chung nếu cần. Lịch tháng dùng ngày cuối tháng khi tháng thiếu ngày neo. Xem trước các kỳ theo múi giờ đã chọn và gộp các mốc trùng nhau. |
| `WAIT_DURATION`, `WAIT_UNTIL_TIME` | Thời lượng phải dương. Phút và giờ tính theo thời lượng thực. Ngày, tuần và tháng tính theo lịch của Journey. Với mốc tuyệt đối, khách tới sau mốc thì đi tiếp ngay theo hợp đồng bàn giao cho runtime. |
| `CHECK_CONDITION` | Thêm, đặt tên và sắp xếp các nhánh điều kiện. Mỗi nhánh dùng CDPField và toán tử theo kiểu, hỗ trợ Tất cả/Bất kỳ và quy tắc xử lý thuộc tính vắng của Segment Phase 03. **Không khớp** luôn có sẵn và được xét sau cùng. |
| `CHECK_INTERACTION` | Hiện tên bước gửi nguồn. Cho chọn loại sự kiện tương thích với kênh của bước đó. Phân biệt click Email, xác nhận nghiệp vụ và kết quả gửi. |
| `EMAIL`, `ZNS` | Chọn nhà cung cấp, kết nối và mẫu theo thứ tự. Đổi lựa chọn cấp trên thì xóa lựa chọn phụ thuộc không còn hợp lệ. Lưu phiên bản mẫu đã chọn và hiển thị ánh xạ biến của phiên bản đó. |

Canvas có kéo thả, nối nhánh, drawer cấu hình và lỗi tại node hoặc cạnh liên quan. Hiện tên nhánh điều kiện và **Không khớp** trên cổng ra của `CHECK_CONDITION`, cùng nhãn **Đúng/Sai** trên `CHECK_INTERACTION`. Dùng biểu mẫu theo nhóm node và giữ bố cục khi mở lại.

Với luồng **Email nhắc lịch → Chờ → CHECK_INTERACTION**, bước nguồn là **Email nhắc lịch**. Với **Email A → Email B → Chờ → CHECK_INTERACTION**, bước nguồn là **Email B**. “Gần nhất” tính theo các cạnh của graph, theo chiều ngược từ node kiểm tra. Khi đổi đường nối, editor xác định lại nguồn. Nếu có đường đi tới node mà chưa qua bước gửi, hoặc các đường đi xác định các bước gửi khác nhau, báo lỗi tại node và chặn phát hành.

**Đầu ra.** Canvas dựng bằng tay và chỉnh được cả tám loại node. Nghiệm thu bằng graph gửi → chờ → kiểm tra → phân nhánh và một nhánh đánh dấu **Kết thúc**.

### Bước 4 — Xem trước và phát hành cấu hình chạy

[Plan thực thi Bước 4](04-journey-editor-and-publishing/04-preview-and-publish.md)

- Xem trước danh sách hồ sơ hợp nhất không trùng, các mốc lịch và nội dung từ đúng phiên bản mẫu mà node đã chọn. Nếu preview Segment lỗi, báo lỗi có thể thử lại để người dùng biết lý do chưa phát hành.
- Khi phát hành, kiểm tra lại graph, revision, kết nối–kênh–mẫu và tập hồ sơ khớp với chính biểu thức chuẩn bị lưu snapshot. Thực hiện truy vấn ES ngoài giao dịch ghi. Trong giao dịch ngắn, khóa Journey và xác minh lại revision bản nháp, dấu phát hành hiện tại, biểu thức Segment và điều kiện thay cấu hình. Ghi đè cấu hình chạy bằng graph, lịch, bản sao biểu thức Segment, tham chiếu mẫu và ID bước gửi nguồn của mỗi `CHECK_INTERACTION`. Đóng bản nháp đã phát hành và ghi nhật ký cùng giao dịch. Giữ dấu chỉnh sửa duy nhất qua các lần mở bản nháp để đề xuất AI cũ không áp dụng được nhầm. Khi dữ liệu thay đổi giữa hai bước hoặc còn lượt đang chạy, báo xung đột và giữ bản nháp. Phase 05 nối điều kiện này vào hàng đợi và ghi danh thực tế.
- Thêm API và màn chỉ đọc cho cấu hình đang phát hành. Tách rõ **Lưu bản nháp** và **Phát hành**. Hiện nhãn giả lập khi cấu hình dùng kết nối demo. Khi phát hành bị chặn, hiển thị trạng thái ghi danh và lý do. Các điều khiển runtime thuộc Phase 05.

**Đầu ra.** Xem trước, phát hành và đọc cấu hình hiện hành. Nghiệm thu bằng việc sửa bản nháp, Segment và mẫu sau lần phát hành đầu. Cấu hình chạy giữ biểu thức và phiên bản mẫu đã chọn tới lần phát hành tiếp theo. Lần phát hành bị chặn giữ nguyên cấu hình chạy. Lần phát hành thành công thay cấu hình trong một giao dịch.

### Bước 5 — Nghiệm thu và bàn giao

[Plan thực thi Bước 5](04-journey-editor-and-publishing/05-acceptance-and-runtime-handoff.md)

- Thử hai Journey dựng tay cho **bảo dưỡng** và **tư vấn**. Dùng graph nhỏ bổ sung để bao phủ các loại node còn lại. Kiểm tra Segment trùng hồ sơ, lịch trùng mốc, cuối tháng, nhánh kết thúc, tham chiếu sai kênh, xung đột revision, Segment rỗng và lỗi ES.
- Thử `CHECK_CONDITION` có nhiều nhánh cùng khớp, đổi thứ tự, không có nhánh khớp, vượt giới hạn và cạnh tham chiếu nhánh đã xóa. Kiểm tra cấu hình và thứ tự còn nguyên khi mở lại bản nháp hoặc đọc cấu hình đang phát hành. Bàn giao ca chọn nhánh đầu tiên khớp và nhánh mặc định cho kiểm thử runtime.
- Thử `CHECK_INTERACTION` với một bước chờ xen giữa, hai bước gửi liên tiếp và trường hợp thiếu hoặc mơ hồ nguồn. Kiểm tra drawer cập nhật khi đổi đường nối và cấu hình đang chạy giữ ID nguồn cho tới lần phát hành thành công.
- Chạy kiểm thử backend cho validator, API và giao dịch phát hành với MySQL/Elasticsearch thử nghiệm. Chạy frontend `format:check`, `typecheck` và production build. Kiểm tra wizard, canvas và drawer trên desktop, tablet và bằng bàn phím.
- Bàn giao hợp đồng đọc và thay cấu hình chạy, quy tắc hợp nhất Segment, kỳ lịch, thứ tự xét nhánh, **Không khớp**, **Kết thúc** và ID bước gửi nguồn cho [Phase 05](05-journey-runtime.md). Khi vào `CHECK_INTERACTION`, runtime kiểm tra sự kiện đã ghi cho đúng khách, lượt hành trình và lượt gửi của bước nguồn, rồi đi **Đúng** hoặc **Sai**. Plan thực thi được liên kết tại từng bước khi đã soạn.

**Điều kiện qua Phase 04.** Người vận hành dựng, lưu, mở lại, xem trước và phát hành được Journey. Graph lỗi, tập hồ sơ rỗng và lỗi ES đều chặn phát hành với lý do rõ ràng. Hai tab lưu cùng revision chỉ có một lần thành công. Mỗi Journey chỉ có một cấu hình đang phát hành. Phase 05 kiểm thử thay cấu hình sau khi chạy hết hoặc dừng hẳn.
