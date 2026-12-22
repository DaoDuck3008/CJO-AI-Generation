# Phase 07 · Bước 5 — Giao diện trợ lý chung

**Trạng thái — Đã triển khai.** [Tổng quan](../07-agent-tool-calling.md) · [Skill giao diện](../../skills/cjo-frontend-design/SKILL.md) · [Design system](../../design-system.md)
Từ 22/12/2026 đề xuất sửa được bằng tay và bằng trợ lý, `apply` phải gửi `{revision}`. Xem [bước 7](07-proposal-editing.md).

## Mục tiêu

Người dùng mở trợ lý từ shell quản trị, trò chuyện xuyên các trang, xem và áp dụng đề xuất Journey. Hộp chat tiếp tục hiển thị khi điều hướng; một hội thoại có thể nhắc nhiều Journey. Các lựa chọn giao diện bên dưới là phương án triển khai ban đầu.

## Các giao diện và trạng thái

| Thành phần dự kiến | Nội dung và hành vi |
| --- | --- |
| Nút mở trợ lý trong admin shell | Nút có nhãn truy cập, mở/đóng panel; không che thao tác quan trọng. |
| Panel hội thoại | Tin user/assistant, ô nhập và nút gửi; hiển thị đang xử lý, lỗi và thử lại. Khôi phục phiên/lượt sau reload từ API. |
| Chọn hội thoại | Danh sách phiên gần đây, tạo phiên mới và mở lại; tiêu đề có thể là nội dung rút gọn. Chưa tự động xóa lịch sử. |
| Đề xuất Journey | Card trong chat hiển thị tên Journey/Campaign, tạo mới hay chỉnh sửa, trạng thái và cảnh báo. Card dẫn đến trang xem bản AI tạo và trang so sánh qua ID proposal. |
| Trang bản AI tạo | Trang riêng mở trực tiếp qua URL, hiển thị graph AI đề xuất ở chế độ chỉ đọc, thông tin Campaign/Journey, Segment, lịch, trạng thái proposal và issues. Có thao tác xem so sánh và áp dụng khi proposal còn hợp lệ. |
| Trang so sánh | Trang riêng mở trực tiếp qua URL. Với UPDATE, hiển thị bản nháp gốc tại revision đề xuất và bản AI tạo, cùng danh sách node, nhánh, lịch và tài nguyên thêm/sửa/xóa. Với CREATE, trình bày graph AI tạo và cho biết Journey sẽ được tạo mới. |
| Sau áp dụng | Dẫn tới bản nháp Journey đã tạo/cập nhật; người dùng chỉnh tiếp và phát hành theo luồng editor. |

Panel nổi trên nội dung ở mọi kích thước màn hình, trượt từ phải và làm tối nền, quản lý focus, Esc, bàn phím và kích thước nội dung. Không dựng bản sao canvas. Trên trang Journey gửi `pageContext` chứa ID trang đang mở, nhưng agent phải xác minh và hỏi khi có nhiều đối tượng phù hợp.

## Hai trang proposal

Đề xuất URL `/agent/proposals/{id}` cho trang bản AI tạo và `/agent/proposals/{id}/compare` cho trang so sánh. Hai trang có breadcrumb, nút quay về cuộc hội thoại hoặc Journey khi có ngữ cảnh, liên kết qua lại và CTA **Áp dụng vào bản nháp**. Khi mở URL trực tiếp, API lấy proposal theo ID và giao diện vẫn hoạt động nếu chưa mở panel chat.

- Trang bản AI tạo đọc `GET /api/v1/agent/proposals/{id}`, hiển thị canvas graph đề xuất cùng chi tiết node khi chọn, các issue theo node/nhánh và trạng thái `PENDING`, `APPLIED` hoặc `REJECTED`. Khi đã áp dụng, dẫn đến bản nháp đã tạo hoặc cập nhật.
- Trang so sánh đọc `GET /api/v1/agent/proposals/{id}/diff`. Với UPDATE, hai phía dùng `before` là snapshot gốc và `after` là graph AI, kèm revision gốc. Danh sách thay đổi bám theo `nodes`, `edges` và `metadataChanged` trong API. Trên desktop ưu tiên hai canvas cạnh nhau khi đủ không gian; trên màn hình hẹp cho chuyển giữa hai bản và giữ danh sách thay đổi dễ đọc.
- Nếu `stale = true` hoặc apply trả 409, giữ hai snapshot để người dùng đối chiếu, ghi rõ bản nháp hiện tại đã thay đổi và hướng người dùng tạo lại đề xuất. Không cho áp dụng proposal cũ. Các lỗi tải, validate và apply hiển thị lý do, request ID nếu có, cùng thao tác thử lại phù hợp.
- CTA apply gọi `POST /api/v1/agent/proposals/{id}/apply`, khóa thao tác trong lúc chờ và sau thành công chuyển hoặc cung cấp liên kết đến Journey ID trả về. Người dùng phát hành riêng trên editor. Tái sử dụng `JourneyCanvas` và các helper graph hiện có cho cả hai trang.

Card trong chat cần nhận được ID proposal từ kết quả tool qua API hội thoại. Khi triển khai, kiểm tra hợp đồng message hiện tại và bổ sung trường hoặc endpoint đọc proposal gắn với conversation nếu cần để render card ổn định. Giữ nội dung tool thô ngoài phần tin nhắn thông thường và bảo đảm sau reload vẫn mở được proposal.

## Tệp triển khai

- `frontend/src/components/agent/AgentPanel.tsx` chứa khung panel, lịch sử hội thoại và chế độ mở rộng. `AgentConversation.tsx` chứa luồng tin, card đề xuất và ô soạn tin. `AgentMarkdown.tsx` hiển thị Markdown bằng `react-markdown` và `remark-gfm`. `AdminShell.tsx` và `AdminHeader.tsx` nối panel vào các trang quản trị.
- `frontend/src/components/agent/ProposalReview.tsx` dùng chung cho hai trang `frontend/src/app/(admin)/agent/proposals/[id]/page.tsx` và `compare/page.tsx`. Hai trang dùng lại `JourneyCanvas` và hộp thoại xác nhận hiện có.
- `frontend/src/lib/api/agent.ts` chứa hàm gọi API và hợp đồng dữ liệu Zod. Backend tạo URL trong `ProposalTools.java` và truy vấn danh sách đề xuất theo hội thoại qua `AgentProposalRepositoryPort`.

## Kiểm chứng

Desktop, tablet và mobile; mở/đóng bằng bàn phím, điều hướng giữ chat, reload giữa lượt, bắt đầu hội thoại mới, chọn lại lịch sử, câu hỏi thiếu thông tin, tool lỗi, proposal nhiều nhánh và 409, apply thành công. Kiểm tra mở trực tiếp và reload từng URL proposal, CREATE và UPDATE, hiển thị đúng snapshot gốc khi revision thay đổi, đề xuất đã áp dụng, chuyển giữa hai trang và điều hướng về draft. Chạy `format:check`, `typecheck`, production build; xác nhận thao tác trình duyệt và ghi rõ nếu chỉ kiểm tra HTTP.

## Triển khai

- Hộp chat mở từ header quản trị và giữ hội thoại đang chọn khi điều hướng. Polling mỗi 1,5 giây trong lúc xử lý. Frontend lưu hạn chờ 10 phút của lượt trong phiên trình duyệt để khôi phục sau reload. Khi quá hạn hoặc lượt thất bại, nút **Thử lại lượt này** dùng cùng request ID.
- `propose_journey` trả `proposalUrl` và `comparisonUrl` từ `cjo.frontend-url` trong `application.yml`, hiện đặt cố định là `http://127.0.0.1:3000`. System prompt yêu cầu chuyển hai URL thành liên kết trong câu trả lời. API `GET /api/v1/agent/conversations/{id}/proposals` cung cấp card từ proposal đã lưu.
- Hai route proposal chạy qua `ProposalReview`. Sơ đồ chỉ đọc phủ kín vùng nội dung, thông tin và thao tác nằm trên thanh nổi. Trang so sánh gộp hai bản vào một sơ đồ, gắn nhãn Mới, Đã sửa, Đã xóa và có danh sách thay đổi bên phải; chọn một mục sẽ đưa sơ đồ tới bước đó. Có thể chuyển sang xem riêng Bản gốc hoặc Bản AI. `journeyDiff.ts` diễn giải cấu hình thành tên tài nguyên và giá trị trước, sau. Bước chỉ đổi vị trí được đếm riêng. Đề xuất CREATE không hiện liên kết So sánh trong giao diện. Nút áp dụng chỉ ghi vào bản nháp và dẫn đến Journey đã áp dụng.

## Kết quả kiểm chứng

- Smoke test trên MySQL tạm chạy toàn bộ migration, gọi `propose_journey`, xác nhận hai URL và đọc lại proposal qua API hội thoại. `mvn verify` đã qua.
- Chrome với API giả lập đã kiểm tra chat, polling, mở hai link, tải lại, timeout và thử lại trên desktop và mobile. Các ca so sánh CREATE, UPDATE, proposal cũ, phản hồi 409 và áp dụng thành công đều qua.
- `typecheck`, Prettier trên các tệp frontend thay đổi và production build với Webpack đều qua. Turbopack bị sandbox Windows chặn khi tạo junction. `format:check` toàn frontend vẫn báo lỗi ở các tệp ngoài phạm vi thay đổi.
- Nghiệm thu đầu cuối với DeepSeek thật thuộc bước 06.

## Cải thiện giao diện chat

- Câu trả lời của trợ lý hiển thị trên toàn chiều rộng, có tiêu đề, danh sách, bảng, khối mã và nút sao chép. HTML thô hiển thị dạng chữ, ảnh chỉ hiện mô tả thay thế. Liên kết proposal mở trong ứng dụng, liên kết khác mở tab mới.
- Có thể gõ ngay khi chưa có hội thoại. Hội thoại được tạo cùng tin đầu tiên và lấy tin đó làm tiêu đề, tối đa 80 ký tự. Tin vừa gửi hiện ngay. Khi gửi lỗi, nội dung trở lại ô soạn và lần gửi lại dùng cùng request ID.
- Panel là `dialog` dạng modal, giữ nguyên bố cục trang phía sau. Mở và đóng có hiệu ứng trượt, tắt hiệu ứng khi hệ điều hành yêu cầu giảm chuyển động. Bấm vùng tối, nhấn Esc hoặc mở liên kết trong ứng dụng sẽ đóng panel. Từ 640px trở lên, kéo mép trái hoặc dùng phím mũi tên để đổi độ rộng từ 380px tới gần hết màn hình. Trình duyệt nhớ độ rộng đã chọn, bấm đúp để về 520px.
- Câu trả lời vừa nhận hiện dần khoảng 200 ký tự mỗi giây, câu dài tự tăng tốc để xong trong 3 giây. Markdown được phân tích trọn vẹn trước khi cắt phần hiển thị; bảng, khối mã và liên kết hiện nguyên khối. Bấm vào câu trả lời hoặc gửi tin mới sẽ hiện hết. Hội thoại cũ và chế độ giảm chuyển động hiện đủ ngay. Card đề xuất và nút sao chép xuất hiện sau khi chữ chạy xong.
- Card đề xuất nằm dưới câu trả lời đầu tiên có `createdAt` từ thời điểm lưu proposal trở đi. Đề xuất chưa có câu trả lời nằm cuối luồng.
- Kiểm chứng bằng Chrome với API giả lập, 46 điểm kiểm tra trên desktop 1600px và mobile 390px đều qua, gồm Markdown, gửi lỗi, thử lại, lịch sử, điều hướng, giữ focus, trượt đóng mở, đổi độ rộng và hiện chữ dần. Prettier trên tệp thay đổi, `typecheck` và production build với Webpack đều qua. Chưa kiểm tra với DeepSeek thật.
