# Context dự án CJO

Repo `cjo-ai-agent` phát triển từ bản `cjo-ai-poc` thành ứng dụng CJO có giao diện, có AI hỗ trợ và có bộ thực thi gửi Email/ZNS thật. Khi chưa kết nối CDP, seed và CSV nạp hồ sơ mẫu vào Elasticsearch. Luồng nghiệp vụ lấy source CDP làm mốc đối chiếu.

| Đọc | Nội dung |
| --- | --- |
| [Phạm vi và nghiệm thu](scope.md) | Tính năng, ngữ nghĩa vận hành, UI, vai trò agent và kịch bản nghiệm thu |
| [Kiến trúc và quyết định kỹ thuật](architecture.md) | Phân vai dữ liệu, hạ tầng, tích hợp, các mốc đối chiếu source và quyết định còn mở |
| [Kế hoạch](plans/README.md) | Danh mục các bản plan và quy ước cập nhật khi triển khai |

Backend hiện gọi DeepSeek để sinh bản nháp, kiểm tra cấu trúc rồi xác nhận lưu node vào MySQL. Catalog lấy Segment, thuộc tính và tài nguyên gửi từ MySQL. Tài liệu trong thư mục này ghi **đích triển khai** và **các quyết định đã trao đổi**. Đọc [README của dự án](../../README.md) và source để xác định chức năng đang chạy.

Đặt tài liệu dùng chung và kế hoạch trong Git để người và AI ở các checkout khác có cùng bối cảnh. Thông tin cục bộ có thể đặt trong `_local/` (Git bỏ qua). Không lưu token, secret hay danh sách người nhận thật trong tài liệu.
