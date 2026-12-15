# 02. Hạ tầng local và thiết kế dữ liệu

**Trạng thái: Sẵn sàng.** Tiếp sau phase 01. Đầu ra là môi trường local tái lập được, bản thiết kế lưu trữ và hợp đồng nền cho các phase sau.

## Quyết định đã chốt

- MySQL giữ mỗi hồ sơ đã xử lý theo ID ổn định cùng thuộc tính JSON. CSV bắt buộc có `external_id` và cập nhật hồ sơ theo mã này. Mỗi môi trường là một workspace. Mã duy nhất trong database sau khi bỏ khoảng trắng hai đầu và giữ nguyên hoa thường, số 0 đầu. Elasticsearch dùng ID nội bộ cho bản phục vụ truy vấn và lọc segment.
- Dùng transactional outbox trong MySQL để đồng bộ ES. Scheduler lấy một ảnh chụp truy vấn sau khi dữ liệu tới mốc bắt đầu đánh giá có thể truy vấn được. Ảnh chụp có thể chứa thay đổi mới hơn mốc.
- Giữ mốc đồng bộ trước thay đổi còn lỗi. Dựng index mới từ MySQL và chuyển truy vấn sau khi index mới đã qua kiểm tra và bắt kịp. Kỳ phải chờ ES áp dụng cửa sổ chạy bù mặc định 3 giờ kể từ giờ dự kiến, cấu hình theo môi trường.
- Nhập các dòng CSV hợp lệ và báo lỗi theo dòng. Từ chối mọi dòng trùng mã trong cùng tệp. Xác nhận lại cùng đợt bỏ qua dòng đã ghi thành công. Cột vắng giữ nguyên thuộc tính, ô trống xóa giá trị tùy chọn.
- Dùng thuộc tính đơn trị có kiểu. Field thiếu chỉ khớp toán tử kiểm tra rỗng. Đổi kiểu field đã có dữ liệu hoặc tham chiếu bằng cách tạo field mới. Node điều kiện thuộc tính và node gửi đọc dữ liệu MySQL hiện hành khi chạy lần đầu. Thiếu người nhận hoặc biến bắt buộc làm lượt của khách kết thúc với lỗi dữ liệu. Các lần thử lại lượt gửi dùng cùng người nhận và nội dung đã chuẩn bị.
- Dùng Flyway và kiểm tra đường nâng cấp trên bản sao DB PoC, bảo toàn campaign, prompt, bản nháp và node. CSV gốc ở R2 có thời hạn mặc định 30 ngày, cấu hình theo môi trường.

Xem [kiến trúc](../architecture.md) cho hợp đồng lưu trữ và thực thi đầy đủ.

Phase 02 thiết kế schema logic tổng thể và áp dụng migration nền cần cho smoke test và đường nâng cấp PoC. Tạo bảng nghiệp vụ ở phase triển khai tương ứng. Diễn tập sao lưu và khôi phục được để lại cho [giai đoạn triển khai và nghiệm thu](08-deploy-and-acceptance.md).

## Công việc

1. Chạy smoke test backend với MySQL thật trên volume thử. Kiểm tra boot/schema/seed, danh mục và xác nhận bản nháp với phản hồi AI giả. Kiểm tra schema PoC trên bản sao để xác định cách chuyển sang Flyway. Ghi điều kiện tương thích và lệnh xác minh.
2. Thiết kế outbox, mốc dữ liệu truy vấn được, đối soát và dựng lại ES từ MySQL. Viết hợp đồng cập nhật hồ sơ và ánh xạ kiểu cho CSV, MySQL và truy vấn ES theo các quy tắc đã chốt.
3. Thiết kế schema logic và các bất biến cho MySQL. Bao phủ CDPField, hồ sơ, đợt nhập, segment, template/connector, journey/version, run/enrollment, node task, attempt, event và audit. Ghi khóa duy nhất theo hành trình và kỳ lịch, một lượt hoạt động mỗi khách, idempotency và chính sách phiên bản. Cài migration nền bằng Flyway và tổ chức migration tăng dần theo từng phase.
4. Hoàn thiện cấu hình Compose local cho MySQL, Elasticsearch và Redis cùng health check, volume và README. Chuẩn bị R2 và cấu hình hết hạn CSV theo môi trường. Dùng storage adapter thử cho kiểm tra tự động. Định nghĩa cách đặt secret và log có ID đối chiếu.
5. Song song, xác minh tài nguyên gửi. Kiểm tra quyền tên miền và nhiều người nhận thử trên Resend hoặc phương án Brevo. Ghi tình trạng quyền OA/app, mẫu ZNS ứng với hai kịch bản, cách nhận trạng thái và đầu mối xử lý. Khảo sát host HTTPS cho nghiệm thu.

Backend hiện khởi tạo bằng `schema.sql` và `data.sql` mỗi khi khởi động. Khi chuyển sang Flyway, kiểm tra các thay đổi đã nằm trong `CjoDraftUsageMigration`, gồm bổ sung cột usage và ZNS, chuyển trạng thái bản nháp đã xác nhận và điền lại dữ liệu usage. So sánh dữ liệu trước và sau trên bản sao DB PoC.

**Điều kiện qua phase:** Có bằng chứng DB mới khởi tạo được, nâng cấp an toàn trên bản sao DB PoC, khởi động lại không làm thay đổi dữ liệu đã migrate và Compose khởi động được. Có schema logic và thiết kế đồng bộ, dựng lại index ES từ MySQL cho Phase 03. Tài nguyên gửi hoặc host còn thiếu có việc cần xác minh, với trạng thái ghi riêng ở các phase sử dụng.

## Ca kiểm tra cần chuyển tiếp

- Phase 03: Nhập lại cùng `external_id` sau khi đổi email hoặc số điện thoại. Xác minh hồ sơ vẫn dùng cùng ID nội bộ và kết quả segment phản ánh dữ liệu đã cập nhật sau khi đồng bộ.
- Phase 03: Nhập tệp có dòng sai kiểu, mã trùng và dòng hợp lệ. Xác nhận lại sau khi dừng giữa đợt. Kiểm tra dòng đã ghi chỉ được áp dụng một lần, cột vắng giữ giá trị và ô trống xóa giá trị tùy chọn.
- Phase 03: Dừng worker sau khi lưu MySQL và trước khi ES cập nhật. Sau khi khởi động lại, xác minh outbox được xử lý, bản cũ không ghi đè bản mới và mốc đồng bộ dừng trước thay đổi còn lỗi. Dựng index mới trong lúc có cập nhật và kiểm tra các thay đổi có mặt sau khi chuyển truy vấn.
- Phase 05: Lưu hồ sơ trước mốc đánh giá kỳ trong khi ES còn chậm. Xác minh scheduler đợi dữ liệu xuất hiện trong kết quả truy vấn rồi mới chốt danh sách. Sửa thuộc tính sau khi ghi danh để kiểm tra node tiếp theo đọc giá trị mới. Khi thử lại lượt gửi, xác minh người nhận và nội dung đã chuẩn bị được giữ nguyên.
- Phase 05: Cho nhiều kỳ chờ ES. Khi ES sẵn sàng, kiểm tra chỉ kỳ gần nhất trong cửa sổ chạy bù được chạy và các kỳ bị bỏ qua có lý do.
