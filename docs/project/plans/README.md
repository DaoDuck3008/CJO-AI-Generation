# Kế hoạch triển khai

Quy tắc và kết quả [chuẩn hóa backend](backend-code-style.md) đã được ghi lại cùng [skill backend](../skills/cjo-backend/SKILL.md).

Cấu trúc thư mục backend hiện hành được ghi tại [sắp xếp package backend](backend-package-structure.md).

Đọc [roadmap tới nghiệm thu](00-roadmap.md), [phạm vi](../scope.md) và [kiến trúc](../architecture.md) trước khi chọn phase. Phase tiếp theo là **04**, xây Journey Editor và luồng phát hành dựa trên catalog của Phase 03.

| Kế hoạch                                                                                                                                           | Trạng thái     |
| -------------------------------------------------------------------------------------------------------------------------------------------------- | -------------- |
| [01. Refactor nền tảng CJO AI Agent](01-refactor-cjo-ai-agent.md)                                                                                  | Hoàn thành     |
| [02. Hạ tầng local và thiết kế dữ liệu](02-foundation-and-storage.md)                                                                              | Hoàn thành     |
| [03. Hồ sơ, segment và tài nguyên gửi](03-data-and-channel-resources.md)                                                                           | Hoàn thành     |
| [04. Journey editor và phát hành](04-journey-editor-and-publishing.md) · [Plan từng bước](04-journey-editor-and-publishing.md#các-bước-triển-khai) | Đang thực hiện |
| [05. Bộ thực thi và theo dõi](05-journey-runtime.md) · [Plan từng bước](05-journey-runtime.md#các-bước-triển-khai)                                 | Đang thực hiện |
| [06. Gửi Email/ZNS và nhận sự kiện thật](06-live-channels-and-events.md) · [Plan từng bước](06-live-channels-and-events.md#các-bước-triển-khai)                      | Đang thực hiện |
| [07. Agent dùng công cụ](07-agent-tool-calling.md) · [Plan từng bước](07-agent-tool-calling.md#các-bước-triển-khai)                                | Đang thực hiện |
| [08. Triển khai và nghiệm thu](08-deploy-and-acceptance.md)                                                                                        | Đề xuất        |

Khi thêm plan, lưu tại đây theo tên `NN-chu-de.md` và cập nhật bảng bằng liên kết. Dùng các trạng thái **Đề xuất**, **Sẵn sàng**, **Đang thực hiện**, **Hoàn thành** hoặc **Được thay thế**. Nếu có bản thay thế, liên kết từ bản cũ sang bản mới. Với phase có plan từng bước, giữ file tổng quan ở đây và đặt các file từng bước trong thư mục cùng tên với file tổng quan. Liên kết chúng từ mục triển khai của phase.

Kế hoạch xuyên phase [Làm lại giao diện Campaign, Journey và quản lý đề xuất AI](frontend-journey-workspace.md) đang ở trạng thái **Đang thực hiện**.

Kế hoạch xuyên phase [Thiết kế lại frontend CJO theo tham chiếu CDP](frontend-redesign-cdp.md) đang ở trạng thái **Đang thực hiện**.

Kế hoạch [Cải thiện các màn quản trị còn lại](admin-screens-improvements.md) đang ở trạng thái **Đang thực hiện**.

Mỗi plan cần ghi mục tiêu, phạm vi, quyết định đang áp dụng, phụ thuộc còn mở, các bước. Sau mỗi bước, cập nhật cùng file phần kết quả triển khai và phần chưa triển khai. Khi người dùng đổi một quyết định chung, cập nhật cả tài liệu phạm vi hoặc kiến trúc tương ứng.
