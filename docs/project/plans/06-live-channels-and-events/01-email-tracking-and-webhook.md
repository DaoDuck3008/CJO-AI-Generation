# 06.1. Theo dõi mở thư, bấm nút và trạng thái giao Email

**Trạng thái: Đang thực hiện.** Cụ thể hóa bước 3 và 4 của [Phase 06](../06-live-channels-and-events.md) cho kênh Email. Người dùng đã chốt hai loại sự kiện `VIEWED` và `CLICKED` ngày 22/12/2026. Bước 1–6 đã triển khai, còn nghiệm thu với email thật (bước 7), xem [kết quả](#kết-quả-triển-khai).

## Mục tiêu

Với email gửi thật, khi khách mở thư hoặc bấm nút theo dõi thì `journey_events` có sự kiện đúng khách, lượt và lần gửi, để `CHECK_INTERACTION` rẽ đúng nhánh. Trạng thái giao tin từ Resend hiện trên tiến độ khách và dùng để đối soát lần gửi chưa rõ kết quả.

**Ngoài phạm vi:** webhook Zalo, đo thời gian đọc thư, nhiều nút theo dõi trong một email, thống kê theo link.

## Hiện trạng trước khi triển khai

- `MySqlJourneySendRepository.signal` đã tra `journey_events` theo `enrollment_id`, `operation_id` và `event_type`. Phần này giữ nguyên.
- Source đang dùng hai loại sự kiện cũ `EMAIL_CLICKED` và `BUSINESS_CONFIRMED`.
- Đường ghi duy nhất là `test-events`, ghi `source='SIMULATION'` và từ chối lần gửi Resend. Vì vậy hai loại sự kiện này luôn đi nhánh **Sai** với email thật.
- `journey_events` có unique `(source, source_event_id)`, dùng lại được cho nguồn thật.
- Mẫu Email seed chỉ có chữ "Xem lịch hẹn", chưa có link.
- API quản trị không có đăng nhập và chạy chung cổng 8085. Mở tunnel vào cổng này sẽ công khai toàn bộ API.

## Loại sự kiện

| Loại          | Ý nghĩa                   | Khi nào ghi                                           |
| ------------- | ------------------------- | ----------------------------------------------------- |
| `VIEWED`      | Email đã được mở          | Khi ảnh theo dõi 1×1 được tải, hoặc khi khách bấm nút |
| `CLICKED`     | Khách đã bấm nút theo dõi | Khi link của nút được mở                              |
| `SEND_RESULT` | Kết quả gửi               | Đọc từ trạng thái lần gửi, giữ như hiện tại           |

- `VIEWED` ghi ngay khi ảnh được tải. Email không chạy JavaScript nên không đo được khách đã mở thư bao lâu.
- Bấm nút ghi cả `VIEWED` và `CLICKED`, vì ứng dụng mail có thể chặn ảnh.
- Ý nghĩa nghiệp vụ của `CLICKED` do nút trong mẫu quyết định. Với nút **Xác nhận lịch**, `CLICKED` nghĩa là khách đã xác nhận.

## Quyết định áp dụng

| Vấn đề                   | Cách làm                                                                                           | Lý do                                                                                               |
| ------------------------ | -------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| Đánh dấu nút             | Thuộc tính `data-cjo-track` trên thẻ `<a>`. Các link khác giữ nguyên                               | Bấm link phụ như chính sách bảo hành không bị tính là `CLICKED`                                     |
| Số nút theo dõi          | Tối đa một nút mỗi email                                                                           | `CLICKED` luôn có một ý nghĩa rõ ràng                                                               |
| Trang đích               | Tùy chọn, lấy từ `href`. Có thì chuyển khách tới đó, không có thì hiện trang "Đã xác nhận" của CJO | Một nút vừa ghi sự kiện vừa đưa khách sang trang khác được                                          |
| Nguồn sự kiện            | Ảnh và link do CJO phát. Tắt theo dõi mở và click của Resend                                       | Theo [kiến trúc](../../architecture.md#tích-hợp). Tránh ghi trùng và không cần subdomain của Resend |
| Định danh                | Token ngẫu nhiên 128 bit lưu trong `tracking_links`                                                | URL đích nằm ở server nên không thành open redirect. URL không chứa thông tin khách                 |
| Tách API công khai       | Cổng riêng, mặc định 8086, chỉ phục vụ `/o/**`, `/t/**` và `/webhooks/**`. Tunnel trỏ vào cổng này | API quản trị không lộ ngay cả khi cấu hình tunnel sai                                               |
| Ghép webhook với lần gửi | Gắn tag `operation_id` vào email. Resend trả lại trong `data.tags`                                 | Ghép được khi webhook đến trước phản hồi API hoặc khi phản hồi bị mất                               |

## Luồng xử lý

1. **Chuẩn bị gửi.** Worker điền biến, tạo token, chèn ảnh theo dõi và thay link của nút. Trong cùng transaction, lưu `send_operations` và tối đa hai dòng `tracking_links`. Xong mới gọi Resend, vì khách có thể bấm ngay khi nhận thư. Gửi lại dùng đúng nội dung và token đã lưu.
2. **Nhận sự kiện.** Trong lúc khách ở node chờ, ảnh, nút và webhook ghi độc lập vào `journey_events`.
3. **Kiểm tra.** Khi tới `CHECK_INTERACTION`, worker đọc `journey_events` một lần theo lần gửi của bước nguồn. Có sự kiện thì đi **Đúng**, không có thì đi **Sai**.

Sự kiện đến sau khi node kiểm tra đã chạy, hoặc sau khi Journey dừng, vẫn được lưu nhưng không đổi nhánh hay mở lại lượt. Webhook không quyết định nhánh `VIEWED` hay `CLICKED`.

| Nguồn                | `source` | `source_event_id`      | `event_type`                                                                          |
| -------------------- | -------- | ---------------------- | ------------------------------------------------------------------------------------- |
| Tải ảnh hoặc bấm nút | `LINK`   | `view:<id operation>`  | `VIEWED`                                                                              |
| Bấm nút              | `LINK`   | `click:<id operation>` | `CLICKED`                                                                             |
| Webhook Resend       | `RESEND` | `svix-id`              | `DELIVERED`, `BOUNCED`, `DELIVERY_DELAYED`, `COMPLAINED`, `SUPPRESSED`, `SEND_FAILED` |

Mỗi lần gửi chỉ lưu lần mở và lần bấm đầu tiên, đủ cho `CHECK_INTERACTION`.

## Các bước

### 1. Đổi loại sự kiện

- Đổi `EventType` ở backend và frontend thành `VIEWED`, `CLICKED`, `SEND_RESULT`. `VIEWED` và `CLICKED` yêu cầu bước nguồn là Email.
- Migration đổi `EMAIL_CLICKED` và `BUSINESS_CONFIRMED` thành `CLICKED` trong `journey_nodes.configuration`, `journey_runs.graph_snapshot`, `proposal_payload` của đề xuất AI và `journey_events.event_type`.
- Cập nhật `test-events`, lựa chọn trên node, nhãn tiến độ, so sánh đề xuất, `journey-contract.md` và `user-guide.md`.

**Đạt khi:** Journey, kỳ chạy và đề xuất cũ vẫn mở được. Hai nhánh chạy đúng với `VIEWED` và `CLICKED` giả lập.

### 2. Lưu link và ghi sự kiện

- Migration tạo `tracking_links`: `id`, `token` (unique, `ascii_bin`), `operation_id` (FK), `kind` (`VIEW`/`CLICK`), `target_url` (cho phép null), `created_at`. Unique `(operation_id, kind)`.
- Thêm danh sách link vào `Prepared`. `reserve` ghi link cùng transaction tạo operation.
- Thêm hàm ghi sự kiện thật vào repository: tra `enrollment_id` từ operation, `INSERT ... ON DUPLICATE KEY UPDATE id=id`, nêu tên cột trong câu insert. Giữ `testEvent` riêng cho lần gửi giả lập.

**Đạt khi:** ghi lặp cùng mã sự kiện chỉ có một dòng và `signal` trả khớp với lần gửi Resend.

### 3. Gắn theo dõi vào email

- Thêm `EmailTracking`, dùng jsoup (dependency mới) trên HTML đã điền biến. Thay `href` của thẻ có `data-cjo-track`, bỏ thuộc tính này và chèn ảnh vào cuối thân thư.
- Gọi trong `JourneyNodeExecutionService.send` trước `payloads.encode`. Gửi thử mẫu không có lượt khách nên không gắn theo dõi.
- Thêm cấu hình `cjo.public.base-url`. Lần gửi giả lập cũng được gắn khi có URL này, để thử luồng mà không cần gửi thật.
- Khi lưu mẫu, báo lỗi nếu có hơn một nút theo dõi hoặc trang đích không phải `http`/`https`. Kiểm tra lại URL sau khi điền biến.
- Khi phát hành, báo lỗi tại node nếu kiểm tra `CLICKED` mà mẫu nguồn không có nút theo dõi, hoặc kiểm tra `VIEWED`/`CLICKED` với kết nối gửi thật mà thiếu URL công khai.

**Đạt khi:** chỉ nút được đánh dấu bị đổi link, gửi lại không đổi nội dung và Journey thiếu nút bị chặn phát hành với thông báo rõ.

### 4. Endpoint công khai

- Mở thêm connector Tomcat tại `127.0.0.1:${CJO_PUBLIC_PORT:8086}`. Filter trả 404 cho mọi đường dẫn khác trên cổng này, gồm `/api/**` và `/actuator/**`.
- `GET /o/{token}`: ghi `VIEWED` rồi trả ảnh trong suốt 1×1. Token sai vẫn trả ảnh và không ghi gì.
- `GET /t/{token}`: ghi `VIEWED` và `CLICKED`, sau đó trả 302 tới `target_url` hoặc trang "Đã xác nhận" nếu không có trang đích. Token sai trả trang 404 chung.
- Spring tự ánh xạ `HEAD` vào `GET`, nên xử lý `HEAD` riêng và không ghi sự kiện.
- Đặt `Cache-Control: no-store` và `Referrer-Policy: no-referrer`. Không ghi token đầy đủ, IP hay user agent vào log.

**Đạt khi:** bấm nút tới đúng trang đích hoặc trang xác nhận, bấm lại vẫn chạy và cổng 8086 từ chối `/api/v1/journeys`.

### 5. Webhook Resend

- `POST /webhooks/resend`, đọc raw body và giới hạn kích thước. Secret lấy từ biến môi trường `RESEND_WEBHOOK_SECRET` hoặc `resend.webhook` trong file cấu hình local. Khi thiếu secret, từ chối mọi request.
- Xác thực chữ ký theo Svix: HMAC-SHA256 trên `id.timestamp.body`, khóa là phần base64 sau `whsec_`, so khớp hằng thời gian với từng chữ ký `v1`. Chấp nhận lệch giờ tối đa 5 phút, đây là mức CJO tự chọn vì tài liệu không nêu con số.
- `ResendEmailSender` thêm tag `operation_id` bằng `idempotencyKey`, vốn trùng ID operation.
- Trả 401 khi chữ ký sai, 5xx khi lưu lỗi để Resend gửi lại, 2xx cho sự kiện trùng, không hỗ trợ hoặc không thuộc môi trường này.
- **Đối soát:** khi operation ở `UNKNOWN` hoặc `IN_FLIGHT`, `email.sent` hoặc `email.delivered` chuyển thành `ACCEPTED` kèm ID Resend. `email.failed` chuyển thành `FAILED`. Các trường hợp khác chỉ ghi sự kiện, không đổi trạng thái operation.

**Đạt khi:** vector mẫu của Svix qua bước kiểm chữ ký, body bị sửa bị từ chối, webhook lặp hoặc sai thứ tự không đổi kết quả đã chốt.

### 6. Giao diện, mẫu và hướng dẫn

- Trình soạn mẫu Email có thao tác **Chèn nút theo dõi** với chữ trên nút và trang đích không bắt buộc. Người soạn không cần tự gõ `data-cjo-track`.
- Tiến độ khách hiện nguồn và nhãn cho các sự kiện mới. API timeline trả thêm `source`.
- Tạo phiên bản mẫu mới có nút **Xác nhận lịch** cho bảo dưỡng và **Xem lịch** cho tư vấn. Không sửa phiên bản đã ghim.
- Hướng dẫn ghi rõ `VIEWED` chỉ là tín hiệu gần đúng.
- Cập nhật [schema MySQL](../../mysql-schema.md) và [kiến trúc](../../architecture.md) theo phần đã triển khai.

### 7. Nghiệm thu

1. Chạy `mvn clean verify`, cùng typecheck và build frontend.
2. Với DB thử và kết nối giả lập: tải ảnh, bấm nút có và không có trang đích, bỏ qua chờ rồi kiểm tra cả hai nhánh.
3. Mở tunnel vào cổng 8086. Từ ngoài máy, kiểm tra nút hoạt động và API quản trị trả 404.

Mục 4 cần API key, webhook secret, URL công khai và sự cho phép của người dùng.

## Kết quả triển khai

**Đã có (bước 1–4, 22/12/2026):**

- V25 đổi tên sự kiện trong dữ liệu cũ, V26 tạo `tracking_links`.
- `EmailTracking` gắn ảnh và nút. `JourneyGraphValidator` báo `TRACKING_BUTTON_REQUIRED` và `TRACKING_URL_REQUIRED`: cảnh báo ở bản nháp, chặn khi phát hành.
- `EmailTrackingController` nhận `/o/{token}` và `/t/{token}`. `PublicEndpointConfiguration` mở cổng công khai và chỉ cho hai đường dẫn này đi qua.
- `track` khóa dòng `send_operations` trước khi ghi, vì nhiều request mở cùng link đồng thời từng gây deadlock trong lần thử đầu.
- Cấu hình: `CJO_PUBLIC_BASE_URL` (trống thì không gắn theo dõi) và `CJO_PUBLIC_PORT` (mặc định 8086).

**Đã kiểm chứng:** `mvn clean verify` và typecheck frontend đạt. Chạy app trên MySQL, Redis và chỉ mục ES thử riêng, qua HTTP: hai nhánh của `CLICKED` và `VIEWED`, nút có và không có trang đích, 8 request bấm đồng thời, `HEAD`, bấm muộn, token lạ, cổng công khai từ chối API quản trị và V25 trên dữ liệu mang tên cũ. Lần gửi Resend được thử bằng cách đổi chế độ của một lần gửi giả lập trong DB, không gọi Resend.

**Bước 6 (22/12/2026):**

- `TrackedButtonForm` trong trình soạn mẫu Email chèn nút tại con trỏ. Khi email đã có nút, thao tác chèn được thay bằng nhãn "Đã có nút theo dõi".
- API timeline trả `source`, tiến độ khách hiện nguồn sự kiện.
- `R__seed_tracking_buttons.sql` thêm phiên bản 2 có nút cho hai mẫu Email demo còn ở phiên bản 1 và chưa sửa. Nút **Xem lịch** dùng tạm `https://example.com/`.
- Đã thử trên trình duyệt: chèn nút, báo lỗi trang đích và nội dung xem trước, không lưu mẫu. Đã thử seed trên DB mới, chạy lặp và mẫu đã sửa. Kịch bản bước 1–4 chạy lại đạt.

**Bước 5 (23/12/2026):**

- `ResendWebhook` kiểm chữ ký và phân loại sự kiện, `ResendWebhookController` nhận `POST /webhooks/resend` trên cổng công khai, tối đa 256 KB. `recordDelivery` ghi sự kiện và đối soát trong một transaction, có khóa dòng `send_operations`.
- Mã trả về: 204 khi xong hoặc bỏ qua, 401 khi chữ ký sai hay thiếu secret, 400 khi body đã ký không phải JSON, 413 khi quá lớn, 503 khi chưa lưu được.
- `email.sent` chỉ dùng để đối soát, không tạo dòng trong `journey_events`. `email.failed` lưu thành `SEND_FAILED`.
- `ResendEmailSender` gắn tag `operation_id`. Tài liệu Resend cho phép chữ cái ASCII, số, `_`, `-` và tối đa 256 ký tự, nên UUID hợp lệ.
- Tiến độ khách có nhãn cho các trạng thái giao tin mới.
- Đã thử: `mvn clean verify`, typecheck frontend, vector mẫu của Svix, request tự ký qua HTTP trên DB thử (body bị sửa, lệch giờ, lặp và đồng thời, sai thứ tự, lần gửi lạ, DB tắt) và tag gửi tới máy chủ Resend giả. Kịch bản bước 1–4 chạy lại đạt.

**Chưa kiểm chứng:** build frontend (bỏ qua vì chạy quá lâu), nhãn nguồn và nhãn giao tin trên màn tiến độ khách, webhook do Resend gọi, email thật, tunnel và gửi lại sau lỗi tạm thời.

**Lưu ý khi dùng:**

- Phiên bản 1 của mẫu demo không có nút. Journey ghim phiên bản này và kiểm tra `CLICKED` cần chọn phiên bản 2 trước khi phát hành lại. Journey đang phát hành vẫn chạy.
- Khi MySQL tắt, webhook trả 503 sau khoảng 30 giây do thời gian chờ kết nối, sát hạn 30 giây của Resend. Dù hết hạn hay nhận 503, Resend đều gửi lại.
- Thao tác chạy sớm đi qua cả node chờ lẫn node kiểm tra trong một lượt, nên không có thời gian để bấm nút. Để thử nút, cho kỳ chạy theo lịch, bấm khi khách đang ở node chờ rồi dùng thao tác tiếp tục.

## Thứ tự và phụ thuộc

Bước 1 → 2 → 3 → 4 là phần tối thiểu để `VIEWED` và `CLICKED` chạy thật. Bước 5 làm sau, dùng hàm ghi sự kiện của bước 2 và cổng của bước 4. Trước khi triển khai tag Resend, để các lần gửi đang chờ thử lại chạy xong, vì đổi payload dưới cùng `Idempotency-Key` có thể bị Resend từ chối.

## Giới hạn đã biết

- **`VIEWED` chỉ gần đúng.** Ứng dụng mail chặn ảnh thì ghi thiếu. Dịch vụ tự tải ảnh thì ghi thừa. Nên dùng `CLICKED` cho nhánh quan trọng.
- **`CLICKED` có thể bị ghi giả** khi bộ quét thư tự mở link. Với nút xác nhận, khách có thể không nhận được ZNS nhắc lịch.
- Mọi lượt bấm đi qua CJO, nên khi backend hoặc tunnel tắt thì nút không tới được trang đích.
- URL của Quick Tunnel đổi sau mỗi lần chạy, nên link trong email cũ sẽ hỏng. Nghiệm thu cần URL ổn định.

## Còn mở

| Câu hỏi                                                                                                                                                      | Mặc định nếu chưa chốt                                                                     |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| Có thêm trang trung gian tự gửi `POST` trước khi ghi `CLICKED` để giảm bấm giả từ bộ quét thư không? Khách vẫn bấm một lần nhưng thấy trang trắng thoáng qua | Chưa thêm, ghi ngay khi mở link                                                            |
| `SEND_RESULT` có tính theo giao tin không? Hiện `SUCCESS` luôn đúng và `FAILED` luôn sai khi tới node, vì gửi lỗi đã kết thúc lượt                           | Giữ nguyên trong plan này                                                                  |
| Nút **Xem lịch** của kịch bản tư vấn trỏ tới trang nào?                                                                                                      | Người soạn mẫu nhập URL có sẵn                                                             |
| URL công khai dùng tên miền nào?                                                                                                                             | Quick Tunnel khi phát triển, chốt URL ổn định ở [Phase 08](../08-deploy-and-acceptance.md) |

## Nguồn đối chiếu

Đọc ngày 22/12/2026: [loại sự kiện](https://resend.com/docs/webhooks/event-types) · [payload](https://resend.com/docs/webhooks/emails/delivered) · [gửi lại webhook](https://resend.com/docs/webhooks/retries-and-replays) · [xác thực](https://resend.com/docs/webhooks/verify-webhooks-requests) · [thuật toán ký Svix](https://docs.svix.com/receiving/verifying-payloads/how-manual) · [theo dõi mở và click của Resend](https://resend.com/docs/dashboard/domains/tracking).

Tài liệu đã đọc không nêu bảo đảm thứ tự sự kiện, nên thiết kế không phụ thuộc thứ tự. Đọc ngày 23/12/2026: [giới hạn của tag](https://resend.com/docs/api-reference/emails/send-email) · [`Idempotency-Key`](https://resend.com/docs/dashboard/emails/idempotency-keys), Resend trả 409 khi payload đổi dưới cùng khóa.
