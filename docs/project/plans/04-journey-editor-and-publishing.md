# 04. Journey editor và phát hành

**Trạng thái: Đề xuất.** Phụ thuộc catalog và resource ID ở phase 03. Đầu ra là một hành trình có thể cấu hình bằng tay và phát hành từ UI.

Bước 5 của Phase 03 cung cấp catalog từ MySQL. Editor dùng ID số của Segment, CDPField và kết nối, cùng cặp ID mẫu và phiên bản; có thể tham khảo cấu hình Email/ZNS được lưu trong bản nháp mới. Xem [hợp đồng bàn giao catalog](03-data-and-channel-resources.md#kết-quả-bước-5).

Wizard tạo Campaign cấu hình một hành trình CJO mỗi lần. Người vận hành khai báo Segment và lịch, xem lại và mở canvas để hoàn tất graph trước khi phát hành. Drawer Email/ZNS cho chọn nhà cung cấp, kết nối đã cấu hình và mẫu theo thứ tự. Xem [kế hoạch giao diện theo tham chiếu CDP](frontend-redesign-cdp.md).

1. Chốt mô hình graph và schema cấu hình cho tám loại node. Đối chiếu source CDP theo nhóm starter, chờ, kiểm tra và kênh. Mở rộng validator hiện tại khi cần để biểu diễn đủ cả tám loại, nhất là `RECURRING` và `WAIT_UNTIL_TIME`. Giữ quy tắc nhánh và kiểm tra tài nguyên tập trung phía backend. Ghi cách xử lý graph cũ.
2. Xây management campaign/journey và canvas Next.js. Hỗ trợ kéo thả, nối nhánh, chỉnh cấu hình, hiển thị lỗi ngay ở phần liên quan và lưu bố cục. Chỉnh trên cùng graph schema mà agent sẽ dùng sau này.
3. Thêm preview segment, thời gian và template đã render. Tách bản nháp, xác nhận/lưu và phát hành. Khi phát hành, đóng băng graph, sao chép biểu thức segment hiện hành vào `journey_versions` và xác định cách tham chiếu phiên bản template/ánh xạ. Dùng khóa phiên bản bản nháp để tránh ghi đè khi hai người cùng chỉnh.
4. Định nghĩa API điều khiển cho phase runtime theo quy tắc [scope](../scope.md). Phân biệt màn hình khai báo lịch/phát hành và bằng chứng lịch chạy, vì phần thực thi được triển khai ở phase 05.

**Điều kiện qua phase:** người vận hành tạo, sửa, lưu, mở lại và phát hành từ canvas. Graph mẫu biểu diễn được tám loại node, validator từ chối cấu hình sai và UI nêu lý do. Sau khi chỉnh graph và điều kiện segment, V1 giữ cấu hình đã phát hành và V2 ghi cấu hình mới khi phát hành. Một bản nháp có xung đột chỉnh sửa được báo thay vì mất thay đổi. API/documentation sẵn cho cả worker và agent.
