# Chuẩn hóa cách trình bày backend

**Trạng thái — Hoàn thành.** Áp dụng trên nhánh `chore/backend-style-and-skill` tạo từ `profile`.

## Kết quả triển khai

- `pom.xml` cấu hình Spotless 3.1.0 với Google Java Format 1.33.0, style AOSP, import có thứ tự và loại import thừa. Kiểm tra format chạy trong phase Maven validate, bao phủ Java source và test.
- Đã chuẩn hóa xuống dòng, căn lề và import. Bổ sung dấu ngoặc cho 100 thân điều kiện/vòng lặp trước đây viết gọn. Phần thay đổi này được xác định bằng cú pháp Java để giữ đúng phạm vi câu lệnh.
- Lombok sinh getter fluent cho `JourneyRequestException`, giữ tên accessor mà các caller đang dùng. `CjoDraft.Preview` dùng builder trong `withUsage()` để các trường nhiều tham số đọc được theo tên. Các constructor có logic khởi tạo tiếp tục mô tả xử lý tường minh.
- Thêm [skill backend](../skills/cjo-backend/SKILL.md), được dẫn từ `AGENTS.md`. Skill bao gồm format, Lombok, comment tiếng Việt, hợp đồng lỗi, request ID, log, transaction, dữ liệu hồ sơ, revision, migration, kiểm thử và cập nhật kết quả theo bước.

## Kiểm chứng và phạm vi

- `mvn spotless:apply` và `mvn verify` chạy với JDK 21. Bộ test đạt 19 ca, 7 ca smoke opt-in bỏ qua do lượt này không bật hạ tầng thử. Bản jar được đóng gói thành công.
- Kiểm tra `git diff --check`. Lượt này không phát sinh ca test tạm. Bộ test có sẵn được format cùng source.
- Đây là thay đổi cách trình bày và loại mã lặp với Lombok. API và UI vẫn được xác minh bởi các bộ hồi quy hiện có; lượt này chưa chạy lại smoke MySQL/Elasticsearch hay thao tác trình duyệt.

## Lệnh sử dụng về sau

Chạy `mvn spotless:apply` sau khi sửa Java, dùng `mvn spotless:check` để kiểm tra riêng format, sau đó chạy `mvn verify` và smoke phù hợp với chức năng vừa thay đổi.

## Cập nhật quản lý test

Không lưu lại các file test smoke không phục vụ code chính
