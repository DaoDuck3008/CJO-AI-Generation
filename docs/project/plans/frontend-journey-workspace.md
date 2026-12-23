# Làm lại giao diện Campaign, Journey và quản lý đề xuất AI

**Trạng thái — Đang thực hiện.** [Design system](../design-system.md) · [Trợ lý](07-agent-tool-calling/05-assistant-ui.md)

## Quyết định đã chốt

- Các trang có sơ đồ dùng chung một khung. Sơ đồ phủ vùng nội dung, thông tin và thao tác nằm trên thanh nổi.
- Màu thanh cho biết đang xem gì: tím là đề xuất AI, xanh dương là bản nháp Journey, xanh lá là cấu hình đã phát hành và kỳ chạy.
- Campaign, Segment, lịch, múi giờ và số bước hiển thị bằng pill có icon ở trang đề xuất và trang Journey.
- Ưu tiên icon Lucide cho thao tác phụ, kèm nhãn khi rê chuột và tên truy cập. Thao tác chính như Phát hành, Áp dụng giữ chữ.
- Chi tiết kỳ chạy giữ dạng cuộn với số liệu, sơ đồ và bảng khách.
- Không thay đổi schema database.

## Các bước

| Bước | Nội dung | Trạng thái |
| --- | --- | --- |
| 1 | Khung chung, trang bản nháp Journey, pill ở trang đề xuất | Hoàn thành |
| 2 | Trang đã phát hành, chi tiết và lịch sử kỳ chạy | Hoàn thành |
| 3 | Danh sách và quản lý đề xuất AI, API danh sách và từ chối | Hoàn thành |
| 4 | Danh sách và chi tiết Campaign, bổ sung số liệu Journey vào API danh sách | Chưa làm |
| 5 | Chỉnh nhẹ trang tạo Journey | Chưa làm |

Sau mỗi bước, kiểm tra trên trình duyệt và để người dùng xem trước khi làm tiếp.

## Thiết kế trang quản lý đề xuất

Route `/agent/proposals`, mục **Đề xuất AI** trong nhóm Chiến dịch. Có tab Chờ áp dụng (mặc định), Đã áp dụng, Đã từ chối và Tất cả, ô tìm tên Journey, bộ lọc Campaign và loại. Nhãn **Đã cũ** cho đề xuất sửa có revision khác bản nháp hiện tại. Bấm dòng để mở trang so sánh với đề xuất sửa hoặc trang xem với đề xuất tạo mới. Từ chối có xác nhận. Áp dụng thực hiện ở trang chi tiết. Không có thao tác xóa.

## Kết quả bước 1

- `JourneyWorkspace.tsx` chứa khung chung, dùng bởi `ProposalReview.tsx` và `JourneyDetail.tsx`. `JourneyCanvas` bỏ thanh công cụ và chân trang riêng, nhận `ref` để mở bảng thêm bước.
- Trang bản nháp có tên Journey, trạng thái chạy, pill thông tin và một nút lưu. Nút Phát hành ghi rõ lý do bị khóa, gồm trường hợp Journey đang chạy. Lỗi kiểm tra và lỗi phát hành nằm ở bảng bên phải. Kết quả kiểm tra hết hiệu lực khi sơ đồ đổi.
- Sơ đồ tự canh vừa khi mở và giữ góc nhìn sau khi người dùng tự di chuyển. Drawer chi tiết bước có nút **Sửa bước** và Xóa.
- Drawer thêm hoặc sửa bước làm việc trên bản sao của sơ đồ. Chỉ nút **Thêm mới** hoặc **Chỉnh sửa** mới ghi vào sơ đồ, đóng khi còn thay đổi thì hỏi lại. Form lịch của bước bắt đầu theo cùng cách này, thay nút Áp dụng lịch riêng.
- Bước thêm từ thanh công cụ nằm ở tâm vùng đang nhìn, hoặc chỗ trống gần nhất. Bước thêm từ một nhánh nằm cạnh bước nguồn và sơ đồ tự di chuyển tới nếu chỗ đó ngoài khung nhìn.
- Thông báo toast chuyển xuống góc phải dưới trên toàn ứng dụng.

## Kết quả bước 2

- Trang đã phát hành dùng `JourneyWorkspace` với màu xanh lá. `useJourneyRuntime.tsx` gom tạm dừng, bật lại, dừng hẳn và lần quét thủ công. Nút quét thủ công có nhãn **Bắt đầu ngay** hoặc **Cho khách qua chờ** để phân biệt với **Bật lại**.
- Chi tiết kỳ chạy giữ dạng cuộn. Bốn số liệu chính và từng bước trên sơ đồ là bộ lọc của bảng khách. Tình trạng hàng đợi chỉ hiện khi khác 0.
- Lịch sử kỳ chạy có tên Journey, số khách khớp, ghi danh, bỏ qua và thanh kết quả theo kỳ.
- `runtimeDisplay.tsx` chứa nhãn trạng thái và thanh kết quả dùng chung. Breadcrumb của mọi trang con hiển thị tên Journey.

## Kết quả bước 3

- `GET /api/v1/agent/proposals` nhận `q`, `status`, `kind`, `campaignId`, `journeyId`, `page`, `pageSize`, trả `page` và `counts` theo trạng thái với cùng bộ lọc. Mỗi dòng có `stale` khi revision bản nháp khác revision gốc của đề xuất sửa.
- `POST /api/v1/agent/proposals/{id}/reject` trả 204, gọi lặp không lỗi. Đề xuất đã áp dụng trả 409 `PROPOSAL_NOT_PENDING`. Không đổi schema.
- `ProposalInbox.tsx` là trang quản lý, bộ lọc nằm trên URL. Nút từ chối có ở danh sách và hai trang chi tiết. Trang bản nháp và trang đã phát hành hiện pill số đề xuất đang chờ, bấm vào mở danh sách lọc theo Journey.
- Liên kết từ trang Campaign thuộc bước 4.
