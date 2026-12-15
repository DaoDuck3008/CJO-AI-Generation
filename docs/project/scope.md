# Phạm vi và tiêu chí nghiệm thu

## Phạm vi đã chốt

Áp dụng mức **tương đương nghiệp vụ CDP**. Đối chiếu quy trình và hành vi chính với source marketing orchestration. Nếu sản phẩm độc lập chọn quy tắc khác, ghi cụ thể khác biệt và tiêu chí nghiệm thu. Phạm vi dữ liệu bắt đầu từ hồ sơ mẫu và nhập CSV, bao gồm định nghĩa field và lọc segment. Thu thập dữ liệu và hợp nhất danh tính của toàn CDP nằm ngoài phạm vi.

- Quản lý hồ sơ mẫu, tải **lên** CSV để nhập hàng loạt, xem trước và báo lỗi theo dòng. Có thể cấu hình segment theo thuộc tính và xem danh sách khớp. Chỉ gửi tới địa chỉ hoặc số điện thoại thử được cấu hình.
- Quản lý campaign, hành trình, lịch, phiên bản, kết nối gửi, template Email/ZNS và ánh xạ biến. Có kiểm tra cấu hình, xem trước và gửi thử.
- UI Next.js có canvas kéo thả, nối nhánh và chỉnh cấu hình theo node. Có giao diện quản lý dữ liệu, tài nguyên gửi, phát hành và theo dõi.
- Một vai trò Vận hành. Người đã đăng nhập có quyền chỉnh sửa, phát hành, tạm dừng và dừng. Ghi nhật ký người thực hiện và thời gian.
- Theo dõi theo lượt chạy, node và từng khách. Xem số liệu trên canvas, lịch sử xử lý, lý do rẽ nhánh, lần gửi, phản hồi nhà cung cấp và lỗi.

## Các node và quy tắc thực thi

| Nhóm | Node phải chạy được |
| --- | --- |
| Khởi phát | `SCHEDULED`, `RECURRING` |
| Chờ | `WAIT_DURATION`, `WAIT_UNTIL_TIME` |
| Kiểm tra | `CHECK_CONDITION`, `CHECK_INTERACTION` |
| Kênh | `EMAIL`, `ZNS` |

- Đầu mỗi kỳ, đánh giá segment và chốt danh sách khách cho lượt đó. Một khách chỉ có một lượt hoạt động trong cùng hành trình, xuyên phiên bản. Nếu lượt cũ còn hoạt động, ghi lý do bỏ qua lượt mới. Khi lượt cũ kết thúc, khách có thể được xét ở kỳ sau.
- Phát hành phiên bản mới áp dụng cho lượt mới. Lượt đang chạy hoàn tất theo phiên bản cũ.
- Tạm dừng ngừng nhận khách mới và ngừng khởi chạy bước tiếp theo. Giữ nguyên mốc chờ. Khi tiếp tục, tác vụ đã đến hạn chạy theo quy tắc và giới hạn gửi.
- Dừng hẳn hủy các kỳ chưa bắt đầu và kết thúc những lượt còn hoạt động. Yêu cầu gửi đã chuyển ra ngoài vẫn được cập nhật khi có phản hồi.
- Khi hệ thống quay lại, chạy bù tối đa kỳ bị lỡ gần nhất nếu còn trong khoảng cho phép. Ghi nhận kỳ quá hạn. Ngưỡng chạy bù cụ thể còn mở. Lượt đang chạy tiếp tục từ tiến độ đã lưu.
- Luồng chuẩn là gửi → chờ → kiểm tra tương tác ngay khi tới node → rẽ nhánh. Ghi nhận click email và sự kiện nghiệp vụ xác nhận riêng, đúng khách và lượt. Trạng thái giao tin được theo dõi riêng.
- Nút **Bỏ qua thời gian chờ** dùng cho từng khách đang ở một trong hai loại node chờ, trong lượt kiểm thử đang chạy. Đưa tác vụ của khách tới hạn ngay và ghi nhật ký. Người thử có thể tạo tương tác thật trước khi bấm nút. Node kế tiếp đọc sự kiện đã ghi nhận và chạy theo quy tắc bình thường.
- Thử lại có giới hạn với lỗi tạm thời. Với lỗi không thể thử lại hoặc hết lần thử, kết thúc lượt của khách và ghi lý do. Khách khác tiếp tục. Kết quả gửi chưa xác định cần được đối soát trước khi gửi lại.

## Vai trò agent

Agent có thể tra segment, thuộc tính và template, hỏi thông tin thiếu, gọi validator và preview, đề xuất hành trình mới hoặc thay đổi, và đọc tiến độ. UI hiển thị thay đổi trước/sau. Người dùng bấm **Áp dụng** để cập nhật bản nháp, sau đó thực hiện thao tác **Phát hành** riêng. Worker chạy phiên bản phát hành theo quy tắc đã định.

## Nghiệm thu

1. **Nhắc lịch bảo dưỡng.** Gửi email thật có link xác nhận. Sau thời gian chờ, khách đã xác nhận kết thúc, khách chưa xác nhận đi nhánh gửi ZNS. UI thể hiện sự kiện và lý do đi nhánh.
2. **Nhắc lịch tư vấn.** Gửi email thật có link xem lịch. Sau thời gian chờ, khách chưa có click đi nhánh ZNS. UI thể hiện click và kết quả theo từng khách. Nội dung ZNS của cả hai kịch bản phải phù hợp với template đã duyệt có thể dùng.
3. Kiểm thử riêng đủ tám node, lịch định kỳ, chạy bù, phiên bản, ghi danh lại, pause/resume/stop, bỏ qua chờ, lỗi gửi, webhook lặp, khôi phục sau restart và nhiều instance. Đối chiếu tin tới người thử và phản hồi của nhà cung cấp. Phân biệt tiếp nhận yêu cầu, giao tin và tương tác.

Có cấu hình chạy local để phát triển và môi trường dùng chung để nghiệm thu. Tách cấu hình và danh sách liên hệ thử theo môi trường.
