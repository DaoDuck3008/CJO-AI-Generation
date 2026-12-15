# 03. Hồ sơ, segment và tài nguyên gửi

**Trạng thái: Đề xuất.** Phụ thuộc schema và quy tắc lưu trữ của phase 02. Đầu ra là thư viện tài nguyên có thể sử dụng trên UI và qua API.

1. Tạo khung Next.js, đăng nhập và một vai trò Vận hành. Áp dụng kiểm tra quyền ở backend và ghi nhật ký thay đổi nghiệp vụ. Dựng điều hướng Hồ sơ, Segment và Tài nguyên.
2. Quản lý CDPField theo kiểu đã chốt. Nạp hồ sơ mẫu cho cả hai kịch bản. Làm UI/API tải CSV lên, lưu file gốc trên R2, xem trước, báo lỗi theo dòng, xác nhận nhập và xem trạng thái. Quy định khóa định danh hồ sơ, xử lý bản ghi trùng và cách tiếp tục khi import dở.
3. Cấu hình bộ lọc segment theo field và kiểu. Hiển thị danh sách khớp có phân trang. Dùng cùng ngữ nghĩa bộ lọc cho preview và cho worker lấy danh sách tại đầu kỳ.
4. Quản lý template Email, metadata template ZNS, connector, credential reference, ánh xạ tham số và preview cá nhân hóa. Chốt hợp đồng kiểm tra biến dùng chung cho UI, editor, agent và worker. Gắn cảnh báo khi mẫu chưa có tài nguyên gửi thật.
5. Chuyển catalog của backend từ JSON hardcode sang các kho tài nguyên mới. Giữ seed mẫu có tên rõ ràng cho phát triển. Xác minh API catalog và đường tạo bản nháp hiện hữu trong quá trình chuyển.

**Điều kiện qua phase:** người vận hành tải lên một CSV có cả dòng hợp lệ và sai, xem lỗi và nhập theo chính sách đã chốt. Truy vấn ES thấy đúng hồ sơ và segment lọc đúng, kể cả field thiếu. Tái thử import theo chính sách hiện hành và kiểm tra trùng. Có thể tạo/chọn template hai kênh, preview biến và phát hiện biến thiếu. Kiểm tra quyền cho API quản trị và chứng minh catalog đọc dữ liệu đã lưu.
