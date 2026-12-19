# Phase 04 · Bước 5 — Nghiệm thu và bàn giao runtime

**Trạng thái — Đã nghiệm thu API, còn nghiệm thu thao tác UI.** [Plan Phase 04](../04-journey-editor-and-publishing.md) · [Plan Phase 05](../05-journey-runtime.md) · [Kế hoạch nghiệm thu tổng thể](../08-deploy-and-acceptance.md)

## Mục tiêu và dữ liệu thử

Chứng minh người vận hành có thể tự dựng, lưu, mở lại, xem trước và phát hành Journey. Dùng database MySQL riêng, Elasticsearch riêng, dữ liệu seed và kết nối Email/ZNS giả lập. Chốt hợp đồng đọc cấu hình để engine Phase 05 có thể thực thi cùng graph đã xác minh.

## Backend

- Mở rộng smoke test đã có theo hợp đồng còn thiếu. Dùng `JourneyGraphMySqlSmokeTest` cho Flyway và round-trip graph. Tổ chức ca mới trong `JourneyDraftFlowTest` cho legacy và thêm `JourneyEditorFlowSmokeTest` hoặc các smoke Bước 2/4 cho Journey, preview và publish. Kiểm tra transaction rollback, xung đột revision và đường ghi/đọc bằng API thật với DB thử. Dùng fixture PoC để xác nhận luồng cũ và các bản template ghim từ Phase 03.
- Chạy `mvn verify` với JDK 21. Bật opt-in của từng smoke trong database thử riêng và ghi rõ ca đã thực sự chạy. Chạy lại Segment trên ES thử để đối chiếu biểu thức dùng chung với `CHECK_CONDITION`. Với lỗi ES dùng adapter giả hoặc cấu hình trỏ endpoint test để tạo lỗi có chủ đích. Thu HTTP status, error code và `requestId` cho ca thất bại.
- So response API bản nháp và bản đang phát hành với payload do UI tạo. Xác nhận Node ID, branch key, múi giờ, thứ tự, `NOT_MATCHING`, trạng thái kết thúc, snapshot Segment và template version. Chuẩn bị ví dụ JSON tối giản hoặc fixture kiểm thử khi Phase 05 cần tiêu thụ.

## Frontend và ma trận thao tác

Chạy `npm.cmd --prefix frontend run format:check`, `npm.cmd --prefix frontend run typecheck` và `npm.cmd --prefix frontend run build`. Kiểm tra desktop và tablet, thử thao tác quan trọng bằng bàn phím. Ghi bước tái hiện, URL, ID Journey, revision/dấu phát hành và kết quả thật cho mỗi ca.

| Ca | Thiết lập và kết quả cần thấy |
| --- | --- |
| Bảo dưỡng | Tạo Campaign/Journey qua wizard. Chọn nhiều Segment, đặt lịch một lần và dựng Email → Wait Duration → CHECK_INTERACTION xác nhận nghiệp vụ → Đúng kết thúc, Sai gửi ZNS. Dùng `demo-maintenance-001` để xem preview. Xác nhận Email là nguồn, mẫu và mapping đúng bản đã ghim. |
| Tư vấn | Dùng lịch lặp, Email → Wait Until Time → CHECK_INTERACTION click → Đúng kết thúc, Sai gửi ZNS. Xem mẫu bằng `demo-consulting-001`, rồi bằng `demo-missing-contact-001` để thấy biến thiếu. Kiểm tra các tab preview và nhãn **Giả lập**. |
| Đủ tám node | Dùng graph bổ sung với CHECK_CONDITION ít nhất ba nhánh điều kiện và **Không khớp**. Kéo thả, đổi thứ tự, đổi tên, thử xóa nhánh có cạnh, lưu rồi mở lại. Kiểm tra tháng thiếu ngày neo, lịch trùng và múi giờ khác máy tính. |
| Xung đột và lỗi khi chỉnh | Hai tab cùng revision; tab sau giữ graph chưa lưu khi nhận 409. Thử chu trình, node rời, thiếu nhánh, nguồn gửi mơ hồ, kết nối sai kênh, template version vắng, Segment không có hồ sơ và ES tạm lỗi. Kiểm tra thông báo ở đúng node, cổng hoặc panel. |
| Phát hành lại | Phát hành một cấu hình, sửa bản nháp và Segment/mẫu, kiểm tra cấu hình đang chạy giữ dữ liệu cũ. Thử điều kiện chặn bằng ca backend giả lập đang ghi danh hoặc còn lượt cũ. Thay cấu hình hợp lệ và reload màn chỉ đọc; kiểm tra có đúng một cấu hình hiện hành. |

## Bàn giao Phase 05 và điều kiện đóng phase

- **Cấu hình để chạy:** Journey ID, dấu phát hành, graph `PUBLISHED`, múi giờ và lịch Starter, bản sao biểu thức Segment, ID/version mẫu, ID kết nối. Scheduler lấy hợp các Segment từ ES theo `profile_id`; chốt từ kết quả truy vấn hoàn chỉnh và xác minh dấu phát hành trước khi ghi danh.
- **Hành vi graph:** Nhánh nhiều điều kiện theo thứ tự đầu tiên khớp, `NOT_MATCHING` đứng cuối. `CHECK_INTERACTION` dùng ID bước gửi nguồn cố định ở lúc phát hành, rồi tra event MySQL theo đúng khách, lượt và lần gửi. `Kết thúc` dừng tiến bước. Bàn giao thời lượng Wait và quy tắc lịch trong preview để Phase 05 tái sử dụng hoặc có kiểm thử đối chiếu.
- **Đồng thời:** Dùng cùng khóa Journey khi chốt ghi danh và thay cấu hình. Phase 05 thêm kiểm tra trạng thái ghi danh, kết thúc lượt cũ, quyền thực thi và ngăn callback cũ mở lại tiến trình. Phần chạy thật và thử nhiều instance được nghiệm thu ở Phase 05–06.
- **Đóng Phase 04** khi hai Journey demo dựng lại được qua UI, cả tám node có bằng chứng, preview và publish đúng dữ liệu, lỗi chặn phát hành giữ được bản nháp, và hồi quy PoC đạt. Ghi kết quả xác minh ngay dưới đây rồi cập nhật trạng thái [danh mục](../README.md). Nếu còn ca không chạy được, ghi rõ môi trường, lỗi và phạm vi chưa xác minh.

**Kết quả nghiệm thu.** Chưa thực hiện.

### Bằng chứng thực tế

- Dùng MySQL và Elasticsearch thử riêng, fixture tạo qua HTTP và kết nối giả lập. Hai graph thử dùng Email hoặc ZNS, đi từ Starter tới bước gửi và CHECK_INTERACTION. API lưu đúng nhánh kết thúc và bước gửi nguồn. Phát hành lại sinh dấu mới, GET đọc đúng cấu hình hiện hành.
- Đã kiểm tra hợp đối tượng, cursor không lặp hồ sơ, revision cũ, đối tượng rỗng, Elasticsearch trả 503 khi dừng và bản nháp còn nguyên. Kiểm tra lịch tháng giữ ngày neo qua tháng ngắn và chuyển offset DST.
- Maven verify với JDK 21, frontend typecheck, format check và production build đã chạy. Không thêm test cố định vào repo. Môi trường hiện không có công cụ thao tác trình duyệt, nên các ca wizard và canvas trực tiếp, bàn phím/tablet và ma trận demo đủ tám node vẫn cần nghiệm thu trước khi đóng phase.
- Phase 05 đọc graph PUBLISHED qua GET /api/v1/journeys/{id}/published hoặc adapter lưu graph. Kết quả có publicationId, publishedAt, metadata.timeZone, metadata.segmentSnapshots và ID nguồn tương tác trên node. Ghi danh và thay cấu hình cần phối hợp qua khóa dòng Journey.
