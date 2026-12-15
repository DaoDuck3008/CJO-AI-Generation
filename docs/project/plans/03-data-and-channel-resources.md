# 03. Hồ sơ, segment và tài nguyên gửi

**Trạng thái: Sẵn sàng.** [Phase 02](02-foundation-and-storage.md#kết-quả-bước-5-và-bàn-giao) đã bàn giao hạ tầng local, schema logic và quy tắc lưu trữ. Đầu ra của phase này là thư viện tài nguyên có thể sử dụng trên UI và qua API.

1. Tạo khung Next.js, đăng nhập và một vai trò Vận hành. Áp dụng kiểm tra quyền ở backend và ghi nhật ký thay đổi nghiệp vụ. Dựng điều hướng Hồ sơ, Segment và Tài nguyên.
2. Quản lý CDPField trong MySQL. Dùng chung [đường ghi hồ sơ trực tiếp vào ES](../profile-search.md#một-đường-ghi-hồ-sơ) cho seed mẫu của hai kịch bản và CSV. Làm UI/API tải CSV, lưu bản gốc trên R2, xem trước, báo lỗi theo dòng, xác nhận và xem trạng thái. Ghi metadata và kết quả dòng ở MySQL. Dùng dấu ghi trong ES để tiếp tục dòng dở.
3. Khai báo mapping ES theo kiểu field. Lưu biểu thức lọc hiện hành trong `segments` và hiển thị danh sách khớp có phân trang. Dùng chung quy tắc bộ lọc cho preview và truy vấn đầu kỳ. Phase 04 sao chép biểu thức khi phát hành hành trình.
4. Quản lý template Email, metadata template ZNS, connector, credential reference, ánh xạ tham số và preview cá nhân hóa. Chốt hợp đồng kiểm tra biến dùng chung cho UI, editor, agent và worker. Gắn cảnh báo khi mẫu chưa có tài nguyên gửi thật.
5. Chuyển catalog của backend từ JSON hardcode sang các kho tài nguyên mới. Đặt tên và phiên bản rõ cho bộ seed hồ sơ. Xác minh API catalog và đường tạo bản nháp hiện hữu trong quá trình chuyển.

## Điều kiện qua phase

- Seed và CSV ghi được hồ sơ trực tiếp vào ES. Cùng `external_id` cho một tài liệu; thử lại seed hoặc đợt CSV giữ đúng dữ liệu mới nhất. CSV xem trước, báo lỗi sai kiểu và mã trùng theo dòng, giữ thuộc tính ở cột vắng và xóa giá trị tùy chọn ở ô trống.
- Một dòng chỉ báo thành công sau khi phiên bản vừa ghi có thể được tìm thấy bằng truy vấn segment mới. Kiểm tra lọc typed, kể cả field thiếu. Dừng sau khi ES ghi và trước khi MySQL lưu kết quả rồi chạy lại để chứng minh không có thêm hồ sơ hoặc ghi đè bản mới. Mô phỏng ES tạm lỗi khi ghi hay refresh và kiểm tra có thể tiếp tục từ dòng đang chờ.
- Có thể tạo/chọn template hai kênh, preview biến và phát hiện biến thiếu. Kiểm tra quyền API quản trị và chứng minh catalog đọc dữ liệu đã lưu.
