# Phase 05 · Đối chiếu CDP và cách chạy CJO

CDP gốc dùng job định kỳ trong `CampaignExecutionJob.java`, đọc hồ sơ theo batch trong `ActivationNodeExecutionService.java`, rồi đọc trạng thái mới nhất theo contact ở `ActivationNodeJourneyService.processContact()`. Node kế được tìm qua `previousId`, `previousCheck` hay `previousPathId` của node con. CJO giữ `journey_edges` với cổng nguồn, node đích và cờ kết thúc. Mỗi hồ sơ có một tiến độ chung qua Email và ZNS.

Mỗi phút, scheduler xét Journey `ACTIVE`, chọn mốc Starter gần nhất còn trong cửa sổ 3 giờ, đọc PIT từ ES và ghi danh. Khóa Redis theo Journey chọn instance mở kỳ. Worker chạy trên mọi instance và xử lý các dòng đến hạn trong MySQL. Hồ sơ đã ghi danh có thể đi tiếp kể cả khi đã rời Segment. Một lượt worker có thể tiếp tục nhiều kỳ.

An vào WAIT lúc 09:02, hạn 09:12. Lượt worker ngay sau 09:12 xử lý CHECK của An, dùng cùng `journey_run_id`. CHECK ghi cổng đã chọn trên dòng tiến độ. Nếu node kế bị thiếu, job khôi phục mỗi giờ tạo lại từ node đích đã lưu. Việc phát hành tùy thuộc trạng thái và tiến độ hiện tại. Snapshot theo kỳ giữ canvas lịch sử.

Gửi giả lập đọc snapshot người nhận và nội dung từ MySQL, ghi mỗi lần gọi vào JSON trong operation. Retry có ba khoảng tối thiểu 1 phút, 5 phút và 30 phút. Khi chưa rõ kết quả, chờ đối soát. Phase 05 bỏ hạn mức chung theo connector. Chưa bổ sung theo dõi mở Email.

## Tách scheduler và worker (23/12/2026)

Người dùng chốt chuyển từ một lượt quét chung mỗi giờ sang hai job độc lập, sau khi đối chiếu cách khóa theo campaign và activation trong `CampaignExecutionService.java` của CDP.

- **Mở kỳ.** Chỉ lấy khóa khi có kỳ cần mở. Sau khi có khóa, kiểm tra lại kỳ rồi mới đọc ES. Khóa có token và tự hết hạn sau 5 phút. Unique theo Journey và mốc lịch vẫn là lớp chống trùng cuối.
- **Nhận bước.** Truy vấn định kỳ và thủ công tách riêng. Truy vấn định kỳ đi theo `ix_status_due`, không duyệt khách còn đang chờ.
- **Lỗi ngoài dự kiến.** Dùng chung lịch retry và `failure_count`. Hết lượt thì bước chuyển `FAILED` với mã `STEP_EXECUTION_FAILED`.
- **Lần gửi UNKNOWN.** Xem lại sau mỗi phút, không gọi lại nhà cung cấp.
- **Tắt ứng dụng.** Worker định kỳ ngừng nhận bước mới. Spring chờ tối đa 60 giây cho bước đang chạy.

**Bằng chứng.** `mvn clean verify` qua. Chạy hai instance trên MySQL và Redis thử, index ES riêng, kết nối giả lập, 300 khách: mỗi Journey có một kỳ, hai worker chia việc, 299 lần gửi trên hai Journey không trùng. Đã thử ES mất kết nối rồi mở lại kỳ, bước lỗi lặp, bước kế bị thiếu, lần gửi UNKNOWN, Bắt đầu ngay, Tiếp tục và tắt ứng dụng giữa lượt worker. Với 50.000 khách đang chờ, `EXPLAIN` ước tính truy vấn nhận việc đọc 1 dòng thay vì khoảng 24.800.

**Chưa làm.** Quota gửi chung qua Redis, dọn lịch sử kỳ cũ, gom log nhiều instance. Chưa thử tải với gửi thật.
