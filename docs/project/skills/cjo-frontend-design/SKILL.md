---
name: cjo-frontend-design
description: Plan, design, implement, and review frontend UI in cjo-ai-agent using conventions derived from the CDP reference screenshots. Use for admin navigation, lists, wizards, audience and messaging screens, and the journey canvas.
---

# Giao diện CJO

Đọc [Design System CJO](../../design-system.md), [kế hoạch redesign](../../plans/frontend-redesign-cdp.md) và plan phase của màn đang làm. Nếu có thư mục `images/` ở root, mở ảnh theo nhóm được ghi trong plan. Dùng mô tả trong plan khi checkout thiếu ảnh. Lấy bố cục và hành vi làm tham chiếu. Dùng tên, màu token và nội dung riêng của ứng dụng CJO.

## Chọn mẫu màn hình

- **Danh sách quản trị.** Dùng shell có sidebar tối và vùng nội dung xám nhạt. Đặt tiêu đề, CTA, toolbar và kết quả theo thứ tự. Dùng bảng cho bản ghi cần so theo cột. Dùng thẻ rộng cho Campaign khi có nhiều cụm metadata. Chỉ hiển thị KPI có API và định nghĩa nghiệp vụ tương ứng.
- **Form và wizard.** Dùng panel trắng và nhóm field theo mục đích. Khi đang làm wizard, thể hiện bước hiện tại và bước đã hoàn tất, giữ dữ liệu khi quay lại, đặt lỗi ngay chỗ nhập. Đặt **Lưu bản nháp** riêng với **Phát hành**. Giữ đường dẫn chi tiết và chỉnh sửa mở trực tiếp được.
- **Journey.** Ưu tiên canvas nền chấm và drawer bên phải cho chọn hoặc sửa node. Gắn nhãn **Đúng/Sai** tại cổng nhánh của `CHECK_INTERACTION`. Với `CHECK_CONDITION`, giữ card gọn và hiển thị tên nhánh trên đường dẫn. Luôn có nhánh **Mặc định** cuối. Đặt dấu cộng ở đầu cuối của nhánh chưa nối. Dùng màu nhóm Starter, Wait, Check, Channel để hỗ trợ nhận diện. Giữ tiêu điểm khi mở/đóng drawer và hỗ trợ xem lỗi theo node.
- **Tài nguyên gửi.** Giữ danh sách, tạo mới, chi tiết và chỉnh sửa riêng. Email có editor và preview cạnh nhau khi đủ rộng. Giữ iframe cách ly và luồng điền biến bằng hồ sơ mẫu. ZNS hiển thị trạng thái mô phỏng hay trạng thái mẫu thật theo dữ liệu API. Kết nối chỉ hiển thị tên biến tham chiếu và trạng thái cấu hình.

## Ràng buộc khi triển khai

- Áp dụng bảng màu, viền, bo góc, cỡ chữ, khoảng cách và trạng thái trong [Quy cách thị giác](../../plans/frontend-redesign-cdp.md#quy-cách-thị-giác). Đặt các giá trị trong token CSS chung. Dùng lại Tailwind và primitive hiện có. Dùng `lucide-react` cho icon nhất quán, với tên truy cập cho nút chỉ có icon. Bổ sung thành phần shadcn/ui có chọn lọc khi cần quản lý focus, bàn phím hay overlay.
- Dùng `useConfirm()` từ `ConfirmDialog.tsx` cho thao tác cần người dùng xác nhận. Không dùng `window.confirm()` hoặc `confirm()` mặc định của trình duyệt. Modal có icon Lucide lớn ở giữa và thông điệp nêu rõ tác động bên dưới. Chọn `success` cho thao tác xác nhận tích cực như phát hành, `alert` khi cần lưu ý và `error` khi xác nhận xóa. Hủy, nhấn Esc hoặc bấm bên ngoài đều hủy thao tác.
- Vận dụng tối đa khả năng của icon Lucide thay thế cho mô tả chữ thoogn thường. Ví dụ cho thao tác lặp như thêm, xóa và đổi thứ tự trong drawer thành các Icon mà màu sắc để thay vì ghi chữ dài. Nút chỉ có icon cần `aria-label` và nhãn khi rê chuột.
- Đọc hợp đồng backend trước khi thiết kế tương tác. Với danh sách phân trang từ server, truy vấn tìm/lọc/sắp xếp toàn tập ở API khi chức năng cần phạm vi toàn bộ dữ liệu. Giữ `ProblemDetail`, lỗi tại field/dòng, mã tra cứu và toast theo hành động người dùng.
- Dùng ảnh để xác định luồng trình bày. Tra plan đang thực thi và schema logic để quyết định các thực thể, trạng thái và ranh giới ghi dữ liệu. Giữ quy tắc publish, preview và runtime của CJO. Đưa các tính năng ngoài phạm vi vào đề xuất riêng.
- Kiểm tra màn ở desktop và tablet, bằng bàn phím và với dữ liệu dài. Kiểm tra trạng thái loading, rỗng, lỗi, thử lại và hồi quy các hành động đang có. Chạy `format:check`, `typecheck` và production build khi sửa frontend.
