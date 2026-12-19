# Phase 05 · Đối chiếu CDP và cách chạy CJO

**Trạng thái — Đã chốt cách thực thi.** Xem [Phase 05](../05-journey-runtime.md), [hợp đồng hồ sơ](../../profile-search.md), [schema logic](../../mysql-schema.md) và [bàn giao Phase 04](../04-journey-editor-and-publishing/05-acceptance-and-runtime-handoff.md).

## Source CDP gốc

Đối chiếu checkout marketing orchestration ở commit `a6f4c30`. Các đường dẫn Java dưới đây tương đối từ `marketing-orchestration-service/src/main/java/com/vcc/bigdata/cdp/`. Tài liệu workspace dùng để giải thích ý nghĩa nghiệp vụ gồm **Architecture Marketing Orchestration Service** (mục Campaign Execution và Tracking), **API kênh chạy – Activations CJO**, **MySQL Campaigns & Activations** và tài liệu giới hạn gửi Marketing Orchestration.

| Hành vi quan sát được | Áp dụng vào CJO độc lập |
| --- | --- |
| `layer/infrastructure/adapter/inbound/schedule_job/CampaignExecutionJob.java:27` và `layer/application/service/CampaignExecutionService.java:91,128,161,336`. Trigger thủ công và định kỳ cùng gọi use case quét campaign. Campaign và activation được khóa qua distributed lock. Activation nhiều connector đi vào runtime CJO. | Giữ scheduler và khóa phân tán để điều phối lượt quét. Dùng cursor và khóa duy nhất MySQL để đảm bảo cùng một Journey và mốc lịch chỉ có một kỳ. |
| `layer/application/service/ActivationNodeExecutionService.java:65,107–136`. Nạp node và tài nguyên, scroll theo Segment ID, gọi xử lý từng hồ sơ ngay trong batch, dừng khi activation inactive và ghi mốc recurring. | Lấy hợp các biểu thức đã chụp lúc publish. Duyệt hết PIT, chốt danh sách, rồi tạo tiến độ từng khách. Hành vi khi chỉ đọc được một phần được định nghĩa theo hợp đồng CJO. |
| `layer/application/activation_node/ActivationNodeJourneyService.java:92,122,133,168,245,297`. Tách contact email/phone, tìm trạng thái mới nhất theo contact, dispatch theo loại node và đặt trạng thái chờ xử lý cho node kế. | Một hồ sơ có một tiến độ theo Journey. Email và ZNS là các bước trên cùng tiến độ. MySQL lưu bước đến hạn để tiếp tục sau restart và để một khách đi qua cả hai kênh. |
| Cùng service, `executeWait` ở dòng 405 và `executeChannel` ở dòng 465. Wait kiểm tra trạng thái và giờ đến hạn. Channel tra trạng thái trước, kiểm tra loại contact rồi gọi connector. | Lưu hạn chờ một lần. Theo dõi yêu cầu gửi logic, các lần thử và sự kiện. Worker đọc hồ sơ hiện hành lúc kiểm tra điều kiện hoặc chuẩn bị gửi, dùng lại dữ liệu đã chuẩn bị cho retry. |

## Scheduler và worker

Scheduler mở kỳ theo lịch Journey và chốt danh sách hồ sơ từ Elasticsearch. Worker quét các tác vụ đến hạn trong MySQL độc lập với nhịp mở kỳ. Khi vào node chờ, ghi hạn vào due_at và trả quyền xử lý để worker nhận việc khác. Khi đến hạn, worker nhận task chờ, ghi hoàn tất và tạo task kế trong một giao dịch. Sau restart, worker đọc lại các hạn đã lưu. Khách đã ghi danh tiếp tục theo Journey đã phát hành kể cả khi hồ sơ rời Segment.

## Ví dụ một lượt chạy

1. 09:00 theo múi giờ Journey, scheduler thấy một kỳ đến hạn. Hai Segment có chung hồ sơ A. PIT trả đầy đủ A, B và C, mỗi ID chỉ tính một lần. C đang ở lượt cũ nên kỳ mới ghi lý do bỏ qua C.
2. Worker nhận bước của A và B. Mỗi khách đi Starter → Email giả lập → chờ. MySQL giữ hạn chờ và ID yêu cầu Email riêng cho A và B.
3. A có click gắn với yêu cầu Email của lượt này. Khi hết chờ, CHECK_INTERACTION của A đi **Đúng** và kết thúc. B đi **Sai** và tạo yêu cầu ZNS giả lập. Click từ lượt cũ hoặc trạng thái giao tin của B không làm B đi **Đúng**.
4. Nếu worker khởi động lại sau bước Email, worker tiếp tục từ hạn chờ đã lưu. Báo cáo kỳ hiện 3 hồ sơ khớp, 2 khách ghi danh và 1 khách được bỏ qua. Lịch sử từng khách hiện lý do đi nhánh và kết quả giả lập.

## Quyết định đã chốt

- **Retry.** Đọc ES tại node và kết quả gửi được xác định là lỗi tạm thời thử lại tối đa 3 lần sau lần đầu, tại các khoảng 10 giây, 30 giây và 2 phút tính từ lần lỗi. Đưa các giá trị vào cấu hình. Kỳ chưa chốt dùng cơ chế chạy bù riêng. Yêu cầu gửi chưa rõ kết quả chuyển sang đối soát.
- **Hạn mức gửi.** Phase 05 có hạn mức chung theo connector qua hai instance, mặc định giả lập 1 yêu cầu/giây/connector. Khi chạm hạn mức, dời tác vụ tới thời điểm được cấp lượt và giữ nguyên số lần thử. Phase 06 đặt hạn mức thật theo hợp đồng nhà cung cấp. Tài liệu CDP về giới hạn gửi là tham chiếu cho việc áp dụng theo connector, còn mức giả lập đã chốt dùng cho môi trường demo.
