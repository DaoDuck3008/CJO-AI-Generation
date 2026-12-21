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
| Đề xuất Journey | Card hiển thị tên Journey/Campaign, tạo mới hay chỉnh sửa, trạng thái và cảnh báo; nút xem thay đổi và áp dụng. |
| Xem thay đổi | Tóm tắt thêm/sửa/xóa node, nhánh, lịch và tài nguyên; mở graph đề xuất trên canvas có sẵn theo chế độ xem trước. Hiện revision cũ và hướng tạo đề xuất mới khi 409. |
| Sau áp dụng | Dẫn tới bản nháp Journey đã tạo/cập nhật; người dùng chỉnh tiếp và phát hành theo luồng editor. |

Trên desktop panel nằm cạnh nội dung; tablet/mobile dùng drawer phù hợp, quản lý focus, Esc, bàn phím và kích thước nội dung. Không dựng bản sao canvas. Trên trang Journey gửi `pageContext` chứa ID trang đang mở, nhưng agent phải xác minh và hỏi khi có nhiều đối tượng phù hợp.

## Tệp dự kiến

`frontend/src/components/agent/AgentPanel.tsx`, `ConversationList.tsx`, `AgentMessageList.tsx`, `ProposalCard.tsx`, `ProposalReview.tsx`; `frontend/src/lib/api/agent.ts` và kiểu Zod theo hợp đồng API. Nối panel vào admin layout/provider và tái sử dụng primitive, `JourneyCanvas` ở chế độ đọc nếu hỗ trợ, `useConfirm` cho thao tác cần xác nhận. Kiểm tra tài liệu Next.js được cài trong `node_modules` theo `frontend/AGENTS.md` trước khi sửa layout.

## Kiểm chứng

Desktop, tablet và mobile; mở/đóng bằng bàn phím, điều hướng giữ chat, reload giữa lượt, bắt đầu hội thoại mới, chọn lại lịch sử, câu hỏi thiếu thông tin, tool lỗi, proposal nhiều nhánh và 409, apply thành công. Chạy `format:check`, `typecheck`, production build; xác nhận thao tác trình duyệt và ghi rõ nếu chỉ kiểm tra HTTP.
