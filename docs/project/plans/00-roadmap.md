# Roadmap CJO AI Agent

Mục tiêu bàn giao là ứng dụng Next.js và Spring Boot có dữ liệu mẫu, canvas, agent, lịch chạy, worker, giám sát theo từng khách và gửi Email/ZNS thật cho người thử. Tương đương nghiệp vụ CDP theo [phạm vi đã chốt](../scope.md). Hạ tầng mục tiêu và lựa chọn còn mở nằm trong [architecture.md](../architecture.md).

Phase 01 đã refactor backend và kiểm tra hồi quy với adapter giả. Phase 02 đã xác minh MySQL thật với Flyway, Compose local và bàn giao hợp đồng hồ sơ Elasticsearch cho Phase 03. Backend hiện hỗ trợ xác nhận và lưu node của bản nháp. Phát hành cấu hình chạy thuộc Phase 04. [Bằng chứng đóng Phase 02](02-foundation-and-storage.md#kết-quả-bước-5-và-bàn-giao)

| Phase | Điều kiện bắt đầu / phụ thuộc | Đầu ra để chuyển phase |
| --- | --- | --- |
| [02. Hạ tầng local và thiết kế dữ liệu](02-foundation-and-storage.md) | Backend đã refactor | Chạy được stack lưu trữ local, đã chốt quyết định dữ liệu và xác minh cách triển khai migration |
| [03. Hồ sơ, segment và tài nguyên gửi](03-data-and-channel-resources.md) | Quyết định lưu trữ và hợp đồng dữ liệu phase 02 | Nạp seed hoặc CSV vào ES, lọc segment và tra template qua UI/API |
| [04. Journey editor và phát hành](04-journey-editor-and-publishing.md) | Catalog và tài nguyên có hợp đồng ổn định từ phase 03 | Có thể tạo hành trình bằng tay, kiểm tra, preview và phát hành một cấu hình chạy hiện hành |
| [05. Bộ thực thi và theo dõi](05-journey-runtime.md) | Graph và ngữ nghĩa phát hành phase 04 | Cả tám node và quy tắc vận hành chạy được với adapter giả, có lịch sử và phục hồi |
| [06. Gửi Email/ZNS và nhận sự kiện thật](06-live-channels-and-events.md) | Hợp đồng worker, tài khoản gửi và template. Kiểm tra tài nguyên nhà cung cấp bắt đầu từ phase 02 | Hai kênh gửi thật qua worker, có webhook/đối soát và nhánh dựa trên sự kiện thật |
| [07. Agent dùng công cụ](07-agent-tool-calling.md) | Catalog từ phase 03, editor/validator từ phase 04. Tiến độ thật cần phase 05 | Agent tra cứu và đề xuất, UI hiện diff, người dùng áp dụng và phát hành riêng |
| [08. Triển khai và nghiệm thu](08-deploy-and-acceptance.md) | Hoàn thành các phase chức năng | Demo do một người thao tác trên máy local, HTTPS cho webhook và link theo dõi, hai kịch bản thật và bộ bằng chứng đủ tiêu chí |

Thiết kế và tích hợp agent có thể bắt đầu sau phase 04 khi API đã ổn định. Đọc tiến độ chỉ hoàn tất khi có phase 05. Quyền email và OA/template Zalo được theo dõi trong [Phase 06](06-live-channels-and-events.md#bàn-giao-tài-nguyên-từ-phase-02). Host và URL công khai được theo dõi trong [Phase 08](08-deploy-and-acceptance.md#khảo-sát-host-https-từ-phase-02). Việc xác minh tài nguyên bên ngoài có thể diễn ra song song với Phase 03–05. Adapter giả cho phép kiểm tra engine sớm.

Mỗi phase ghi lại các ca pass/fail, lệnh đã chạy, khác biệt so với source CDP, giới hạn môi trường và đầu việc chuyển tiếp. Cập nhật trạng thái ở [danh mục](README.md) và ghi quyết định đã xác nhận vào tài liệu scope hoặc architecture. Tiến độ được tính theo đầu ra đã kiểm tra. Ngày hoàn thành dự kiến phụ thuộc quyền gửi, template đã duyệt và môi trường triển khai.

**Điều kiện kết thúc dự án:** người vận hành mở giao diện quản trị theo phạm vi truy cập đã chốt, nhập dữ liệu mẫu, dựng hoặc áp dụng đề xuất AI trên canvas, phát hành, thấy cả hai kịch bản chạy với Email/ZNS thật và xem lại lý do đi nhánh của từng khách. Các ca chế độ lịch, phục hồi, nhiều instance, báo lỗi, tạm dừng/dừng và bỏ qua chờ phải có bằng chứng riêng. Xem [checklist nghiệm thu](08-deploy-and-acceptance.md).
