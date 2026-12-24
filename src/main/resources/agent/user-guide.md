# Hướng dẫn sử dụng CJO

## tong-quan

CJO giúp tự động chăm sóc khách hàng theo một hành trình (Journey): chọn nhóm khách, chọn lúc bắt đầu, rồi xếp các bước như gửi tin, chờ, kiểm tra.

Thứ tự làm việc:

1. Có hồ sơ khách hàng (mục **Hồ sơ** hoặc **Nhập CSV**).
2. Tạo **Segment** để gom nhóm khách cần chăm sóc.
3. Chuẩn bị mẫu tin trong **Tài nguyên gửi**.
4. Tạo **Journey** trong một **Campaign**.
5. Sắp xếp các bước và **Lưu bản nháp**.
6. **Kiểm tra sơ đồ**, rồi **Phát hành**.
7. Theo dõi trong **Lịch sử kỳ chạy**.

Bản nháp là bản đang soạn, chưa chạy. Chỉ bản đã phát hành mới chạy và gửi tin.

Kênh gửi hiện dùng được là **Email**. **ZNS hiện chưa khả dụng**: màn hình vẫn có mẫu và bước ZNS, nhưng hệ thống chưa gửi được tin ZNS thật tới khách.

## khach-hang

- **Tổng quan**: số hồ sơ, Segment, Campaign và mẫu gửi.
- **Hồ sơ**: xem khách hàng, **Lọc theo thuộc tính**, chọn **Cột hiển thị**, tích chọn để xóa nhiều hồ sơ. Bấm mã hồ sơ để xem lịch sử hành trình. **Thêm hồ sơ** để nhập từng người, **Nhập CSV** để nhập cả danh sách (tải tệp, xem trước, rồi xác nhận). Đợt nhập có dòng lỗi thì tải được danh sách dòng lỗi.
- **Thuộc tính**: các thông tin của khách dùng để lọc. **Thêm thuộc tính** khi cần thông tin mới. Sửa được tên hiển thị, xóa được khi không còn nơi nào dùng.
- **Segment**: nhóm khách theo điều kiện. Các bước: đặt thông tin, thêm điều kiện lọc (**Thêm điều kiện**), **Xem trước** để xem ai khớp, rồi **Lưu Segment**. Trong danh sách có nút nhân bản và xóa. Segment đang được Journey chọn thì không xóa được.

## mau-tin

Vào **Tài nguyên gửi**. Cần có kết nối gửi (Email hoặc ZNS), sau đó tạo mẫu tin: đặt tên, soạn nội dung, **Thêm biến** cho phần thay theo từng khách, xem phần **Xem trước**, rồi **Lưu mẫu**. Với Email, bấm **Chèn nút theo dõi** để thêm nút như "Xác nhận lịch": nhập chữ trên nút và trang đích. Để trống trang đích thì khách thấy trang "Đã xác nhận". Mỗi email có tối đa một nút theo dõi. **Gửi thử** dùng dữ liệu của hồ sơ đang chọn, kết nối thật chỉ gửi tới địa chỉ được cho phép. Kết nối có nút **Kiểm tra cấu hình**. Mẫu xem được các phiên bản cũ.

**ZNS hiện chưa khả dụng.** Bạn có thể soạn trước mẫu ZNS, còn kết nối giả lập chỉ mô phỏng việc gửi, khách không nhận được tin. Khi cần gửi tin thật, hãy dùng Email.

## tao-journey

Cách 1, tự tạo: vào **Campaign**, bấm **Tạo Journey mới**, rồi đi qua 5 bước: chọn hoặc tạo Campaign, đặt tên Journey, chọn Segment, đặt lịch, xem lại và lưu.

Cách 2, nhờ trợ lý: mô tả điều bạn muốn, ví dụ "gửi email nhắc bảo dưỡng lúc 9 giờ sáng thứ Hai cho khách sắp đến hạn". Trợ lý soạn một đề xuất để bạn xem.

## de-xuat

Đề xuất của trợ lý chưa thay đổi gì trên Journey. Mở đề xuất để xem sơ đồ và các cảnh báo, hoặc **So sánh** với bản nháp hiện tại. Muốn tự đổi thì bấm **Chỉnh sửa**, sửa trên sơ đồ rồi bấm **Lưu** (hoặc **Hủy** để bỏ). Chỉ bấm **Lưu** mới giữ thay đổi. Ưng ý thì bấm **Áp dụng vào bản nháp**. Cũng có thể nhờ trợ lý sửa tiếp ngay trên đề xuất đó, ví dụ "đổi thời gian chờ thành 3 ngày". Nếu bạn đang sửa mà chưa lưu, khi gửi tin hệ thống hỏi **Lưu rồi gửi** hoặc **Quay lại sửa**. Xem lại mọi đề xuất ở mục **Đề xuất AI**.

Đề xuất không áp dụng được khi bản nháp đã thay đổi sau lúc đề xuất được tạo. Khi đó nhờ trợ lý soạn lại.

## sua-journey

Mở Journey ở trạng thái bản nháp:

- **Thêm bước** để thêm bước mới. Bấm vào một bước để xem, bấm **Sửa bước** để sửa. Nội dung chỉ ghi vào sơ đồ khi bấm **Thêm mới** hoặc **Chỉnh sửa** ở cuối khung. Nối bước bằng cách kéo từ điểm ra của bước này sang bước kia.
- Lịch bắt đầu chỉnh trong bước bắt đầu. **Xem các kỳ sắp tới** để kiểm tra, rồi bấm **Chỉnh sửa** (hoặc **Thêm mới** với bước vừa thêm) để ghi vào sơ đồ.
- **Kiểm tra sơ đồ** để tìm chỗ còn thiếu.
- **Lưu bản nháp**. Chưa lưu thì không phát hành được.

Journey đã phát hành muốn sửa thì cần bản nháp: mở cấu hình đã phát hành, bấm **Tạo bản nháp để sửa**. Bản đang chạy không đổi cho tới khi bạn phát hành bản mới. Segment của một Journey đã tạo hiện chưa đổi được trên màn hình sửa, hãy nhờ trợ lý đề xuất.

## cac-buoc

Tên trong ngoặc là tên hiện trên bảng **Thêm bước**.

- **Bắt đầu theo lịch** (STARTER): chạy một lần vào thời điểm đã chọn.
- **Bắt đầu định kỳ** (STARTER · RECURRING): lặp hằng ngày, hằng tuần hoặc hằng tháng.
- **Email**: gửi email theo mẫu đã chọn.
- **ZNS**: gửi tin ZNS theo mẫu đã chọn. Hiện chưa khả dụng. Với kết nối thật, bước này báo lỗi và lượt của khách dừng tại đó. Hãy dùng bước **Email**.
- **Chờ theo thời lượng** (WAIT DURATION): chờ một khoảng, ví dụ 2 ngày.
- **Chờ tới thời điểm** (WAIT UNTIL TIME): chờ đến đúng ngày giờ.
- **Kiểm tra điều kiện** (CHECK CONDITION): chia khách theo thông tin hồ sơ. Khách đi theo nhánh khớp đầu tiên, không khớp nhánh nào thì theo nhánh **Mặc định**.
- **Kiểm tra tương tác** (CHECK INTERACTION): xét khách phản hồi thế nào với tin đã gửi trước đó, rồi chia hai nhánh **Đúng** và **Sai**. Ô **Sự kiện** có ba lựa chọn: VIEWED là khách đã mở email, chỉ là tín hiệu gần đúng vì phụ thuộc ứng dụng mail có tải ảnh hay không; CLICKED là khách đã bấm nút theo dõi trong email, ví dụ nút xác nhận lịch, nên dùng cho nhánh quan trọng; SEND_RESULT là kết quả gửi tin, chọn thêm SUCCESS (thành công) hoặc FAILED (thất bại).

Để dùng CLICKED, mẫu Email cần đúng một nút theo dõi. Thêm nút bằng **Chèn nút theo dõi** khi sửa mẫu, rồi chọn phiên bản mẫu mới ở bước gửi.

Nên đặt một bước chờ trước khi kiểm tra tương tác, để khách có thời gian phản hồi.

## phat-hanh

Trên bản nháp đã lưu, bấm **Phát hành** và xác nhận. Sau khi phát hành, Journey chạy theo lịch và có thể gửi tin thật.

Không phát hành được thường do:

- Bản nháp còn thay đổi chưa lưu.
- Journey đang chạy bản cũ: mở cấu hình đã phát hành và **Dừng hẳn** trước.
- Còn khách đang chạy dở.
- Sơ đồ còn thiếu, ví dụ nhánh chưa nối, bước gửi chưa chọn mẫu.
- Không có khách nào khớp Segment.

## van-hanh

Ở màn hình cấu hình đã phát hành:

- **Tạm dừng**: ngừng ghi danh và ngừng bước mới, khách giữ nguyên tiến độ.
- **Bật lại**: cho chạy tiếp.
- **Dừng hẳn**: kết thúc các lượt đang chạy, không chạy tiếp được.
- **Bắt đầu ngay**: mở kỳ sớm, gửi các tin trước bước chờ đầu tiên rồi dừng ở bước chờ. **Cho khách qua chờ**: mỗi lần bấm cho khách qua bước chờ hiện tại và chạy tới bước chờ kế tiếp. Cả hai có thể gửi tin ngay. Chỉ hiện khi bộ thực thi đang bật.
- **Lịch sử kỳ chạy**: xem từng kỳ, bao nhiêu khách đang chạy, hoàn tất, lỗi.
