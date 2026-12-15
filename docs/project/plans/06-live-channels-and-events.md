# 06. Gửi Email/ZNS và nhận sự kiện thật

**Trạng thái: Đề xuất.** Hợp đồng sender/attempt/event từ phase 05, resource từ phase 03. Có thể làm kết nối và kiểm thử hợp đồng song song. Nghiệm thu thật phụ thuộc quyền gửi, template và người thử được phép nhận.

1. Chốt Email provider theo tài nguyên thực tế. Ưu tiên Resend nếu tên miền xác thực và thử được nhiều hộp thư. Dùng Brevo dự phòng. Tích hợp gửi email có biến và phản hồi trạng thái. Lưu ID provider và đối chiếu với attempt nội bộ.
2. Tích hợp Zalo trực tiếp theo hợp đồng đã kiểm tra. Dùng template đã duyệt, kiểm tra tham số và số thử trước khi gửi. Lưu ID tin nhắn và lấy trạng thái bằng webhook hoặc truy vấn theo khả năng tài khoản/provider.
3. Xây HTTPS endpoint nhận webhook, xác thực theo cơ chế provider, kiểm tra sự kiện trùng hoặc đến sai thứ tự. Phân biệt tiếp nhận, giao tin, lỗi và tương tác. Khi chưa rõ đã gửi hay chưa, đối soát trước khi gửi lại. Dùng idempotency key nếu provider hỗ trợ.
4. Thêm link theo dõi click và hành động xác nhận lịch. Liên kết tới đúng khách, lượt và tin nhắn. Ghi nhận click riêng với xác nhận đã lưu. Khi kiểm thử, thao tác **Bỏ qua thời gian chờ** chạy node tiếp theo sau khi sự kiện đã xuất hiện.
5. Nối màn hình tài nguyên với preview, gửi thử và trạng thái thực tế. Kiểm tra danh sách người nhận được phép tại lúc tạo gửi. Dùng secret và cấu hình riêng cho local/host. Ghi lại tên mẫu có thể dùng và cách vận hành mà không ghi credential.

**Điều kiện qua phase:** có ca qua worker nhận email ở hộp thư thật và nhận ZNS trên thiết bị thật, cùng bản ghi tương ứng trong UI. Xác minh một sự kiện click và một xác nhận nghiệp vụ được dùng đúng khi rẽ nhánh. Kiểm tra Callback lặp/không hợp lệ và ca phản hồi gửi chưa rõ bằng dữ liệu thử. Bằng chứng thật được ghi khi có quyền gửi, xác nhận trên thiết bị và đối chiếu phản hồi provider.
