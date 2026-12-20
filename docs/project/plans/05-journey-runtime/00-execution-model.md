# Phase 05 · Đối chiếu CDP và cách chạy CJO

CDP gốc dùng job định kỳ trong `CampaignExecutionJob.java`, đọc hồ sơ theo batch trong `ActivationNodeExecutionService.java`, rồi đọc trạng thái mới nhất theo contact ở `ActivationNodeJourneyService.processContact()`. Node kế được tìm qua `previousId`, `previousCheck` hay `previousPathId` của node con. CJO giữ `journey_edges` với cổng nguồn, node đích và cờ kết thúc. Mỗi hồ sơ có một tiến độ chung qua Email và ZNS.

Mỗi giờ, Redis điều phối một lượt quét. Scheduler xét Journey `ACTIVE`, chọn mốc Starter gần nhất còn trong cửa sổ 3 giờ, đọc PIT từ ES và ghi danh. Worker sau đó xử lý các dòng đến hạn trong MySQL. Hồ sơ đã ghi danh có thể đi tiếp kể cả khi đã rời Segment. Một lần quét có thể tiếp tục nhiều kỳ.

An vào WAIT lúc 09:02, hạn 09:12. Lần quét 10:00 mới xử lý CHECK của An, dùng cùng `journey_run_id`. CHECK ghi cổng đã chọn trên dòng tiến độ. Nếu node kế bị thiếu, lượt quét phục hồi từ node đích đã lưu. Việc phát hành tùy thuộc trạng thái và tiến độ hiện tại. Snapshot theo kỳ giữ canvas lịch sử.

Gửi giả lập đọc snapshot người nhận và nội dung từ MySQL, ghi mỗi lần gọi vào JSON trong operation. Retry có ba khoảng tối thiểu 10 giây, 30 giây, 2 phút và chỉ thực hiện ở lượt quét đủ điều kiện. Khi chưa rõ kết quả, chờ đối soát. Phase 05 bỏ hạn mức chung theo connector. Chưa bổ sung theo dõi mở Email.
