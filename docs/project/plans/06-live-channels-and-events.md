# 06. Gửi Email/ZNS và nhận sự kiện thật

**Trạng thái — Đang thực hiện.** Đã thêm sender Resend, đã có webhook Resend, còn nghiệm thu giao tin thật. Hợp đồng sender/attempt/event từ phase 05, resource từ phase 03. Có thể làm kết nối và kiểm thử hợp đồng song song. Nghiệm thu thật phụ thuộc quyền gửi, template và người thử được phép nhận.

1. Chốt Email provider theo tài nguyên thực tế. Ưu tiên Resend nếu tên miền xác thực và thử được nhiều hộp thư. Dùng Brevo dự phòng. Tích hợp gửi email có biến và phản hồi trạng thái. Lưu ID provider và đối chiếu với attempt nội bộ.
2. Tích hợp Zalo trực tiếp theo hợp đồng đã kiểm tra. Dùng template đã duyệt, kiểm tra tham số và số thử trước khi gửi. Lưu ID tin nhắn và lấy trạng thái bằng webhook hoặc truy vấn theo khả năng tài khoản/provider.
3. Xây HTTPS endpoint nhận webhook, xác thực theo cơ chế provider, kiểm tra sự kiện trùng hoặc đến sai thứ tự. Phân biệt tiếp nhận, giao tin, lỗi và tương tác. Khi chưa rõ đã gửi hay chưa, đối soát trước khi gửi lại. Dùng idempotency key nếu provider hỗ trợ.
4. Thêm ảnh theo dõi mở thư (`VIEWED`) và một nút theo dõi mỗi email (`CLICKED`). Nút có trang đích tùy chọn. Liên kết tới đúng khách, lượt và tin nhắn. Khi kiểm thử, thao tác **Bỏ qua thời gian chờ** chạy node tiếp theo sau khi sự kiện đã xuất hiện.
5. Nối màn hình tài nguyên với preview, gửi thử và trạng thái thực tế. Khi nghiệm thu thật, chọn Segment chỉ chứa hồ sơ nhận thử được phép. Dùng secret và cấu hình riêng cho local/host. Ghi lại tên mẫu có thể dùng và cách vận hành mà không ghi credential.

## Các bước triển khai

| Plan | Trạng thái |
| --- | --- |
| [06.1. Theo dõi mở thư, bấm nút và trạng thái giao Email](06-live-channels-and-events/01-email-tracking-and-webhook.md) | Đang thực hiện, xong bước 1–4 và 6 |

## Chạy Email Resend

Kết nối dùng kênh EMAIL, nhà cung cấp `RESEND` và tắt **Giả lập**. Điền tên biến môi trường `RESEND_API_KEY`. Có thể dùng `RESEND_API_KEY_TEAM_A` cho kết nối khác, cùng adapter. Với tên mặc định, adapter cũng đọc được thuộc tính Spring `resend.api-key`. Các kết nối giả lập vẫn dùng adapter cũ.

Đặt `CJO_RUNTIME_ENABLED=true` và `CJO_RESEND_ENABLED=true` trên backend. Đặt `RESEND_FROM` là địa chỉ gửi hợp lệ. Node Email lấy địa chỉ nhận từ trường email của hồ sơ trong Journey. Key lấy từ môi trường và không lưu trong DB. Với địa chỉ gửi mặc định của Resend, chỉ dùng hộp thư thử phù hợp với tài khoản. [Điều kiện sender thử](https://resend.com/docs/knowledge-base/403-error-resend-dev-domain)

Node Email render subject và HTML từ phiên bản mẫu đã ghim. Operation giữ người nhận, nội dung, địa chỉ gửi, chế độ và tên biến key. Adapter gửi `POST /emails` với cùng `Idempotency-Key` khi thử lại. Lịch sử attempt ghi ID thật Resend trả về. ACCEPTED nghĩa Resend đã tiếp nhận. HTTP 429 đi theo retry có giới hạn. Timeout, HTTP 408, 409, 5xx và phản hồi thành công thiếu ID chờ đối soát, chưa gửi lại. Webhook giao tin và luồng đối soát thật vẫn thuộc bước sau. [API gửi](https://resend.com/docs/api-reference/emails/send-email)

## Bàn giao tài nguyên từ Phase 02

Tài liệu công khai đã được đối chiếu ngày 15/12/2026. Kiểm tra repo và tên biến cấu hình cục bộ chưa tìm thấy bằng chứng tài khoản nhà cung cấp, quyền DNS/OA hay danh sách nhận thử cho môi trường nghiệm thu. Việc xác minh tài khoản và gửi thật thuộc Phase 06, với người nhận thử đã được cấu hình và được phép.

| Hạng mục | Kết quả khảo sát | Việc cần xác minh ở Phase 06 |
| --- | --- | --- |
| Resend | Ưu tiên khi có tên miền gửi do dự án được phép quản lý. Sender mặc định `resend.dev` chỉ gửi thử đến địa chỉ gắn với tài khoản. Gửi đến các hộp thư khác cần sender thuộc domain đã xác thực. [Điều kiện sender thử](https://resend.com/docs/knowledge-base/403-error-resend-dev-domain) · [Domain xác thực](https://resend.com/docs/dashboard/domains/introduction) | Người phụ trách DNS và tài khoản email xác nhận domain, sender và quyền API. Dùng danh sách nhận thử được phép để kiểm tra ít nhất hai hộp thư, ghi ID gửi và đối chiếu `email.delivered` hoặc lỗi qua webhook. [Sự kiện webhook](https://resend.com/docs/webhooks/event-types) |
| Brevo | Phương án dự phòng có API transactional và webhook giao tin, lỗi gửi. Điều kiện sender và domain vẫn cần được kiểm tra trên tài khoản dự án. [Xác thực domain](https://help.brevo.com/hc/en-us/articles/12163873383186-Authenticate-your-domain-with-Brevo-Brevo-code-DKIM-DMARC) · [Webhook transactional](https://developers.brevo.com/docs/transactional-webhooks) | Người phụ trách email kiểm tra sender được chấp nhận, quyền API và khả năng gửi tới danh sách thử. Nếu chọn Brevo, lưu `messageId` để ghép với webhook và lần gửi nội bộ. [API transactional](https://developers.brevo.com/docs/send-a-transactional-email) |
| Zalo ZNS | Tài liệu hiện hành gọi dịch vụ là **ZBS Template Message**. Gửi qua SĐT cần AppID được OA cấp quyền tương ứng. Development mode nhận SĐT của quản trị viên ứng dụng hoặc OA, có liên kết Zalo. [Nhóm quyền ZBS](https://docs.zaloplatforms.com/docs/ZBS/bat-dau/gioi-thieu-ve-cac-nhom-quyen-thuoc-zbs-template-message) · [Development mode](https://docs.zaloplatforms.com/docs/ZBS/gui-tin-template-qua-sdt/api-gui-tin-qua-sdt/api-gui-tin-su-dung-development-mode) | Quản trị viên OA/AppID xác nhận quyền gửi qua SĐT, quyền nhận webhook, hai mẫu được duyệt và người thử có vai trò phù hợp. Kiểm tra hạn mức theo tài khoản trước ca thật. |

### Mẫu Zalo cần đối chiếu

| Kịch bản | Mục đích của ZNS | Bằng chứng dùng được |
| --- | --- | --- |
| Nhắc bảo dưỡng | Gửi nhắc lịch cho khách chưa xác nhận sau bước chờ. | Mẫu được duyệt cho mục đích nhắc bảo dưỡng. Ghi mã mẫu và ánh xạ từng tham số bắt buộc theo mẫu thực tế. |
| Nhắc tư vấn | Gửi nhắc lịch cho khách chưa click link xem lịch sau bước chờ. | Mẫu được duyệt cho mục đích nhắc tư vấn. Ghi mã mẫu và ánh xạ từng tham số bắt buộc theo mẫu thực tế. |

Trạng thái của cả hai mẫu là **chưa xác minh trên tài khoản**. Đầu mối cần có là quản trị viên OA/AppID và người phụ trách duyệt nội dung. Tài liệu của Zalo có hướng dẫn tạo mẫu và theo dõi trạng thái xét duyệt. [Hướng dẫn mẫu ZBS](https://zalo.solutions/business-message/guidelines/huong-dan-tao-mau-thong-bao-zns)

Để đối soát ZBS, lưu `msg_id` khi Zalo tiếp nhận và dùng `tracking_id` làm mã đối chiếu nội bộ. Webhook nhận tin cung cấp `delivery_time` khi tin tới thiết bị. API truy vấn trạng thái là đường đối soát theo mã tin nhắn khi chưa có webhook. Chỉ dùng `tracking_id` để đối chiếu. [API gửi qua SĐT](https://docs.zaloplatforms.com/docs/ZBS/gui-tin-template-qua-sdt/api-gui-tin-qua-sdt/api-gui-tin) · [Webhook nhận tin](https://docs.zaloplatforms.com/docs/ZBS/gui-tin-template-qua-sdt/webhook-gui-tin-qua-sdt/su-kien-nguoi-dung-nhan-tin-qua-sdt) · [API trạng thái](https://docs.zaloplatforms.com/docs/ZBS/gui-tin-template-qua-sdt/api-truy-xuat-thong-tin-gui-tin-qua-sdt/api-lay-thong-tin-trang-thai-gui-tin-qua-sdt)

**Điều kiện qua phase:** có ca qua worker nhận email ở hộp thư thật và nhận ZNS trên thiết bị thật, cùng bản ghi tương ứng trong UI. Xác minh `VIEWED` và `CLICKED` được dùng đúng khi rẽ nhánh, gồm nút có và không có trang đích. Kiểm tra Callback lặp/không hợp lệ và ca phản hồi gửi chưa rõ bằng dữ liệu thử. Bằng chứng thật được ghi khi có quyền gửi, xác nhận trên thiết bị và đối chiếu phản hồi provider.

**Bằng chứng Resend.** Ba ca HTTP giả lập kiểm tra hai cấu hình key trên cùng adapter, payload, idempotency, 429, 403 và 503. Một smoke test worker trên MySQL và ES thử kiểm tra lưu ID nhà cung cấp trong lịch sử. Frontend typecheck và production build qua. Chưa gửi email thật.

Sender dùng người nhận từ hồ sơ. Khi gửi lỗi, log ghi mã lỗi và các ID Journey, kỳ, bước, lần thử. Lỗi tạm thời chờ thử lại ghi WARN. Thất bại cuối cùng và kết quả chưa rõ ghi ERROR. Địa chỉ nhận, nội dung thư và API key không xuất hiện trong các log này.
