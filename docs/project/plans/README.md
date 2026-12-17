# Kế hoạch triển khai

Đọc [roadmap tới nghiệm thu](00-roadmap.md), [phạm vi](../scope.md) và [kiến trúc](../architecture.md) trước khi chọn phase. Phase tiếp theo là **03**, triển khai hồ sơ, segment và tài nguyên gửi trên hợp đồng lưu trữ đã chốt.

| Kế hoạch | Trạng thái |
| --- | --- |
| [01. Refactor nền tảng CJO AI Agent](01-refactor-cjo-ai-agent.md) | Hoàn thành |
| [02. Hạ tầng local và thiết kế dữ liệu](02-foundation-and-storage.md) | Hoàn thành |
| [03. Hồ sơ, segment và tài nguyên gửi](03-data-and-channel-resources.md) | Đang thực hiện |
| [04. Journey editor và phát hành](04-journey-editor-and-publishing.md) | Đề xuất |
| [05. Bộ thực thi và theo dõi](05-journey-runtime.md) | Đề xuất |
| [06. Gửi Email/ZNS và nhận sự kiện thật](06-live-channels-and-events.md) | Đề xuất |
| [07. Agent dùng công cụ](07-agent-tool-calling.md) | Đề xuất |
| [08. Triển khai và nghiệm thu](08-deploy-and-acceptance.md) | Đề xuất |

Khi thêm plan, lưu tại đây theo tên `NN-chu-de.md` và cập nhật bảng bằng liên kết. Dùng các trạng thái **Đề xuất**, **Sẵn sàng**, **Đang thực hiện**, **Hoàn thành** hoặc **Được thay thế**. Nếu có bản thay thế, liên kết từ bản cũ sang bản mới.

Kế hoạch xuyên phase [Thiết kế lại frontend CJO theo tham chiếu CDP](frontend-redesign-cdp.md) đang ở trạng thái **Đang thực hiện**.

Mỗi plan cần ghi mục tiêu, phạm vi, quyết định đang áp dụng, phụ thuộc còn mở, các bước, tiêu chí nghiệm thu và bằng chứng kiểm thử. Trong quá trình làm, cập nhật tiến độ ở cùng file để phiên AI khác biết phần nào có thể tiếp tục. Khi người dùng đổi một quyết định chung, cập nhật cả tài liệu phạm vi hoặc kiến trúc tương ứng.
