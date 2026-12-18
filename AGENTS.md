# Hướng dẫn làm việc với CJO

Trước khi phân tích, lập kế hoạch hoặc sửa mã trong repo này, đọc [điểm vào tài liệu dự án](docs/project/README.md), [phạm vi và tiêu chí nghiệm thu](docs/project/scope.md), [kiến trúc và các quyết định kỹ thuật](docs/project/architecture.md) và [danh mục kế hoạch](docs/project/plans/README.md). Đọc kế hoạch đang thực thi nếu danh mục có liên kết.

- Dùng tài liệu dự án để xác định yêu cầu. Dùng source và kết quả kiểm thử để xác định phần đã triển khai. README gốc hướng dẫn chạy backend hiện có.
- Khi lập kế hoạch, thiết kế, sửa hoặc review giao diện frontend CJO, đọc và áp dụng [skill thiết kế frontend](docs/project/skills/cjo-frontend-design/SKILL.md).
- Khi triển khai, refactor hoặc review backend CJO, đọc và áp dụng [skill backend](docs/project/skills/cjo-backend/SKILL.md).
- Tôn trọng các quyết định đã chốt và giữ rõ các mục còn mở. Ghi quyết định nghiệp vụ hoặc kiến trúc mới vào tài liệu tương ứng khi người dùng đã chốt.
- Lưu các bản kế hoạch được giao vào `docs/project/plans/` và cập nhật danh mục. Thực hiện theo phạm vi người dùng giao cho từng lượt làm việc.
- Khi đối chiếu với source CDP ở thư mục cha, áp dụng hướng dẫn đọc hiểu của workspace và dẫn chứng từ source. Các repo CDP tham chiếu có thể vắng mặt nếu chỉ clone repo này.
- Chạy kiểm thử thông thường bằng dữ liệu mẫu và adapter thử. Gửi Email/ZNS thật chỉ trong đợt nghiệm thu có địa chỉ hoặc số nhận thử được cấu hình và được người dùng cho phép.
