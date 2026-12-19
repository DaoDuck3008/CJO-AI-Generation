# Phạm vi và tiêu chí nghiệm thu

## Phạm vi đã chốt

Áp dụng mức **tương đương nghiệp vụ CDP**. Đối chiếu quy trình và hành vi chính với source marketing orchestration. Nếu sản phẩm độc lập chọn quy tắc khác, ghi cụ thể khác biệt và tiêu chí nghiệm thu. Phạm vi dữ liệu bắt đầu từ hồ sơ mẫu và nhập CSV, bao gồm định nghĩa field và lọc segment. Thu thập dữ liệu và hợp nhất danh tính của toàn CDP nằm ngoài phạm vi.

- Nạp hồ sơ mẫu bằng seed hoặc tải **lên** CSV khi chưa kết nối CDP. Cả hai nguồn ghi vào Elasticsearch. CSV có bước xem trước và báo lỗi theo dòng, bắt buộc có `external_id`. Nhập lại cùng mã thì cập nhật hồ sơ hiện có. Có thể cấu hình segment theo thuộc tính và xem danh sách khớp. Chỉ gửi tới địa chỉ hoặc số điện thoại thử được cấu hình.
- Sau khi xác nhận CSV, nhập dòng hợp lệ và báo lỗi cho mọi dòng dùng chung `external_id` trong tệp hoặc có dữ liệu sai. Xác nhận lại cùng đợt bỏ qua dòng đã ghi thành công. Khi cập nhật hồ sơ, cột vắng giữ nguyên giá trị. Ô trống xóa giá trị tùy chọn hoặc báo lỗi dòng nếu field bắt buộc.
- Người vận hành có thể tạo từng hồ sơ trên trang Hồ sơ. Biểu mẫu yêu cầu `external_id` và kiểm tra kiểu, trường bắt buộc theo CDPField trước khi ghi vào Elasticsearch.
- Quản lý campaign, hành trình, lịch, kết nối gửi, template Email/ZNS và ánh xạ biến. Có kiểm tra cấu hình, xem trước và gửi thử.
- UI Next.js có canvas kéo thả, nối nhánh và chỉnh cấu hình theo node. Có giao diện quản lý dữ liệu, tài nguyên gửi, phát hành và theo dõi.
- CJO bỏ chức năng đăng nhập và quản lý tài khoản trong phạm vi dự án. Người vận hành dùng giao diện trên máy local để chỉnh sửa, phát hành, tạm dừng và dừng. Nhật ký kỹ thuật ghi hành động, đối tượng, thời gian và ID đối chiếu.
- Theo dõi theo lượt chạy, node và từng khách. Xem số liệu trên canvas, lịch sử xử lý, lý do rẽ nhánh, lần gửi, phản hồi nhà cung cấp và lỗi.

## Các node và quy tắc thực thi

| Nhóm | Node phải chạy được |
| --- | --- |
| Khởi phát | `SCHEDULED`, `RECURRING` |
| Chờ | `WAIT_DURATION`, `WAIT_UNTIL_TIME` |
| Kiểm tra | `CHECK_CONDITION`, `CHECK_INTERACTION` |
| Kênh | `EMAIL`, `ZNS` |

- Đầu mỗi kỳ, truy vấn trực tiếp segment trong Elasticsearch và chốt danh sách khách từ một ảnh chụp truy vấn hoàn chỉnh. Một khách chỉ có một lượt hoạt động trong cùng hành trình. Nếu lượt cũ còn hoạt động, ghi lý do bỏ qua lượt mới. Khi lượt cũ kết thúc, khách có thể được xét ở kỳ sau.
- `CHECK_CONDITION` đọc hồ sơ hiện hành từ Elasticsearch khi chạy node. `EMAIL` và `ZNS` đọc hồ sơ hiện hành từ Elasticsearch khi chuẩn bị lượt gửi. Nếu ES tạm lỗi, thử lại bước đọc theo quy tắc của node. Các lần thử lại của cùng lượt gửi dùng người nhận và nội dung đã chuẩn bị.
- `CHECK_CONDITION` xét tối đa 10 nhánh theo thứ tự ưu tiên và chọn nhánh đầu tiên khớp. Khi không có nhánh nào khớp, đi nhánh **Không khớp**. `CHECK_INTERACTION` có hai nhánh **Đúng/Sai**.
- Segment và `CHECK_CONDITION` chỉ khớp field thiếu với toán tử kiểm tra rỗng. Node gửi ghi lỗi và kết thúc lượt của khách nếu thiếu người nhận hoặc biến bắt buộc.
- Mỗi Journey có một cấu hình chạy đang phát hành và tối đa một bản nháp. Khi phát hành, sao chép biểu thức Segment hiện hành. Để dùng điều kiện Segment đã sửa, phát hành lại sau khi đóng ghi danh và kết thúc các lượt đang chạy. Lịch sử vận hành giữ theo lượt và lần gửi.
- Ngừng ghi danh đóng các kỳ chưa chốt và cho các lượt đã ghi danh chạy hết theo cấu hình hiện hành. Các kỳ bị bỏ qua trong thời gian chủ động ngừng ghi danh không được chạy bù khi phát hành cấu hình mới.
- Tạm dừng ngừng nhận khách mới và ngừng khởi chạy bước tiếp theo. Giữ nguyên mốc chờ. Khi tiếp tục, tác vụ đã đến hạn chạy theo quy tắc và giới hạn gửi.
- Dừng hẳn hủy các kỳ chưa bắt đầu và kết thúc những lượt còn hoạt động. Yêu cầu gửi đã chuyển ra ngoài vẫn được cập nhật khi có phản hồi.
- Sau khi hệ thống hoặc Elasticsearch sẵn sàng trở lại, chỉ chạy bù kỳ bị lỡ gần nhất còn trong cửa sổ cho phép. Cửa sổ tính từ giờ dự kiến, mặc định 3 giờ và cấu hình theo môi trường. Áp dụng cả cho kỳ chưa chốt danh sách vì truy vấn ES tạm lỗi. Ghi lý do cho các kỳ bị bỏ qua. Lượt đang chạy tiếp tục từ tiến độ đã lưu.
- Luồng chuẩn là gửi → chờ → kiểm tra tương tác ngay khi tới node → rẽ nhánh. Ghi nhận click email và sự kiện nghiệp vụ xác nhận riêng, đúng khách và lượt. Trạng thái giao tin được theo dõi riêng.
- Nút **Bỏ qua thời gian chờ** dùng cho từng khách đang ở một trong hai loại node chờ, trong lượt kiểm thử đang chạy. Đưa tác vụ của khách tới hạn ngay và ghi nhật ký. Người thử có thể tạo tương tác thật trước khi bấm nút. Node kế tiếp đọc sự kiện đã ghi nhận và chạy theo quy tắc bình thường.
- Thử lại có giới hạn với lỗi tạm thời. Với lỗi không thể thử lại hoặc hết lần thử, kết thúc lượt của khách và ghi lý do. Khách khác tiếp tục. Kết quả gửi chưa xác định cần được đối soát trước khi gửi lại.

## Vai trò agent

Agent có thể tra segment, thuộc tính và template, hỏi thông tin thiếu, gọi validator và preview, đề xuất hành trình mới hoặc thay đổi, và đọc tiến độ. UI hiển thị thay đổi trước/sau. Người dùng bấm **Áp dụng** để cập nhật bản nháp, sau đó thực hiện thao tác **Phát hành** riêng. Worker chạy cấu hình đang phát hành theo quy tắc đã định.

## Nghiệm thu

1. **Nhắc lịch bảo dưỡng.** Gửi email thật có link xác nhận. Sau thời gian chờ, khách đã xác nhận kết thúc, khách chưa xác nhận đi nhánh gửi ZNS. UI thể hiện sự kiện và lý do đi nhánh.
2. **Nhắc lịch tư vấn.** Gửi email thật có link xem lịch. Sau thời gian chờ, khách chưa có click đi nhánh ZNS. UI thể hiện click và kết quả theo từng khách. Nội dung ZNS của cả hai kịch bản phải phù hợp với template đã duyệt có thể dùng.
3. Kiểm thử riêng đủ tám node, lịch định kỳ, chạy bù, thay cấu hình sau khi ngừng ghi danh hoặc dừng hẳn, ghi danh lại, pause/resume/stop, bỏ qua chờ, lỗi gửi, webhook lặp, khôi phục sau restart và nhiều instance. Đối chiếu tin tới người thử và phản hồi của nhà cung cấp. Phân biệt tiếp nhận yêu cầu, giao tin và tương tác.

Khi nghiệm thu, người trình bày thao tác trên máy local của mình và các thành viên khác xem demo trên máy đó. Webhook và link theo dõi dùng URL HTTPS công khai riêng. Mỗi môi trường là một workspace độc lập với cấu hình và danh sách liên hệ thử riêng.
