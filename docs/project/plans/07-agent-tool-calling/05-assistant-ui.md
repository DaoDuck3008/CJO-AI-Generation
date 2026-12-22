# Phase 07 · Bước 5 — Giao diện trợ lý chung

**Trạng thái — Đề xuất.** [Tổng quan](../07-agent-tool-calling.md) · [Skill giao diện](../../skills/cjo-frontend-design/SKILL.md) · [Design system](../../design-system.md)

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

Trên desktop panel nằm cạnh nội dung; tablet/mobile dùng drawer phù hợp, quản lý focus, Esc, bàn phím và kích thước nội dung. Không dựng bản sao canvas. Trên trang Journey gửi `pageContext` chứa ID trang đang mở, nhưng agent phải xác minh và hỏi khi có nhiều đối tượng phù hợp.

## Hai trang proposal

Đề xuất URL `/agent/proposals/{id}` cho trang bản AI tạo và `/agent/proposals/{id}/compare` cho trang so sánh. Hai trang có breadcrumb, nút quay về cuộc hội thoại hoặc Journey khi có ngữ cảnh, liên kết qua lại và CTA **Áp dụng vào bản nháp**. Khi mở URL trực tiếp, API lấy proposal theo ID và giao diện vẫn hoạt động nếu chưa mở panel chat.

- Trang bản AI tạo đọc `GET /api/v1/agent/proposals/{id}`, hiển thị canvas graph đề xuất cùng chi tiết node khi chọn, các issue theo node/nhánh và trạng thái `PENDING`, `APPLIED` hoặc `REJECTED`. Khi đã áp dụng, dẫn đến bản nháp đã tạo hoặc cập nhật.
- Trang so sánh đọc `GET /api/v1/agent/proposals/{id}/diff`. Với UPDATE, hai phía dùng `before` là snapshot gốc và `after` là graph AI, kèm revision gốc. Danh sách thay đổi bám theo `nodes`, `edges` và `metadataChanged` trong API. Trên desktop ưu tiên hai canvas cạnh nhau khi đủ không gian; trên màn hình hẹp cho chuyển giữa hai bản và giữ danh sách thay đổi dễ đọc.
- Nếu `stale = true` hoặc apply trả 409, giữ hai snapshot để người dùng đối chiếu, ghi rõ bản nháp hiện tại đã thay đổi và hướng người dùng tạo lại đề xuất. Không cho áp dụng proposal cũ. Các lỗi tải, validate và apply hiển thị lý do, request ID nếu có, cùng thao tác thử lại phù hợp.
- CTA apply gọi `POST /api/v1/agent/proposals/{id}/apply`, khóa thao tác trong lúc chờ và sau thành công chuyển hoặc cung cấp liên kết đến Journey ID trả về. Người dùng phát hành riêng trên editor. Tái sử dụng `JourneyCanvas` và các helper graph hiện có cho cả hai trang.

Card trong chat cần nhận được ID proposal từ kết quả tool qua API hội thoại. Khi triển khai, kiểm tra hợp đồng message hiện tại và bổ sung trường hoặc endpoint đọc proposal gắn với conversation nếu cần để render card ổn định. Giữ nội dung tool thô ngoài phần tin nhắn thông thường và bảo đảm sau reload vẫn mở được proposal.

## Tệp dự kiến

`frontend/src/components/agent/AgentPanel.tsx`, `ConversationList.tsx`, `AgentMessageList.tsx`, `ProposalCard.tsx`, `ProposalReview.tsx`, `ProposalComparison.tsx`; route dự kiến `frontend/src/app/(admin)/agent/proposals/[id]/page.tsx` và `compare/page.tsx`; `frontend/src/lib/api/agent.ts` và kiểu Zod theo hợp đồng API. Nối panel vào admin layout/provider và tái sử dụng primitive, `JourneyCanvas` ở chế độ đọc nếu hỗ trợ, `useConfirm` cho thao tác cần xác nhận. Kiểm tra tài liệu Next.js được cài trong `node_modules` theo `frontend/AGENTS.md` trước khi sửa layout.

## Kiểm chứng

Desktop, tablet và mobile; mở/đóng bằng bàn phím, điều hướng giữ chat, reload giữa lượt, bắt đầu hội thoại mới, chọn lại lịch sử, câu hỏi thiếu thông tin, tool lỗi, proposal nhiều nhánh và 409, apply thành công. Kiểm tra mở trực tiếp và reload từng URL proposal, CREATE và UPDATE, hiển thị đúng snapshot gốc khi revision thay đổi, đề xuất đã áp dụng, chuyển giữa hai trang và điều hướng về draft. Chạy `format:check`, `typecheck`, production build; xác nhận thao tác trình duyệt và ghi rõ nếu chỉ kiểm tra HTTP.
