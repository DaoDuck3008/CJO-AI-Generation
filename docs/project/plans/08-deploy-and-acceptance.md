# 08. Triển khai và nghiệm thu

**Trạng thái: Đề xuất.** Phụ thuộc phase 02–07 đã đạt đầu ra. Chuẩn bị nền tảng host, DNS/HTTPS và tài khoản từ phase 02. Hoàn thành sau khi có bằng chứng các kịch bản thật và hồ sơ bàn giao.

1. Chuẩn bị môi trường nghiệm thu cho buổi demo trên máy local của người trình bày. Cấu hình UI, API/worker, MySQL, ES, Redis, R2, webhook và danh sách nhận thử riêng. Ghi cách cài từ checkout sạch và chạy local. Kiểm tra health, cấu hình bí mật, log tác vụ và cảnh báo backlog. Khi chốt phương án sao lưu và khôi phục, bao phủ kho hồ sơ ES cùng dữ liệu vận hành và metadata trong MySQL.
2. Chuẩn bị hồ sơ mẫu, phạm vi truy cập quản trị, segment, template và người nhận được phép. Dùng các template ZNS đã duyệt đúng mục đích. Bật cấu hình gửi thật chỉ ở đợt nghiệm thu được phép. Giữ bộ kiểm thử tự động chạy được với adapter giả.
3. Chạy kịch bản **bảo dưỡng**. Tạo đề xuất AI, áp dụng trên canvas và phát hành. Một người thử xác nhận từ email, một người chưa xác nhận. Kiểm tra hai nhánh và quan sát ZNS thật ở nhánh phù hợp.
4. Chạy kịch bản **tư vấn**. Gửi email xem lịch, thực hiện click ở một hồ sơ và bỏ qua chờ khi cần để kiểm tra nhanh. Hồ sơ chưa click đi nhánh ZNS. Xác minh agent đọc kết quả và UI thể hiện đầy đủ từng bước.
5. Tổng hợp bằng chứng đã kiểm thử theo ma trận dưới đây. Ghi dấu phát hành, môi trường, ID lượt, kết quả kỳ vọng/trực tiếp, giới hạn và cách chạy lại. Che thông tin liên hệ và secret trong bằng chứng chia sẻ.

## Khảo sát host HTTPS từ Phase 02

| Phương án | Điều kiện sử dụng |
| --- | --- |
| Host Docker hoặc VM được nhóm cấp, có reverse proxy HTTPS | Dùng DNS và TLS của nhóm, giữ MySQL, ES và Redis trên mạng riêng, và có volume bền cho dịch vụ dữ liệu. Phù hợp khi đã có hạ tầng dùng chung và người vận hành. |
| Host Docker hoặc VM với Cloudflare Named Tunnel | Cần tài khoản, domain trên Cloudflare và host chạy `cloudflared` ổn định. Mở hostname công khai cho link theo dõi và webhook. [Điều kiện Cloudflare Tunnel](https://developers.cloudflare.com/tunnel/get-started/) |
| Cloudflare Quick Tunnel | Hostname thay đổi và chỉ tồn tại khi tunnel chạy. Dùng để khảo sát webhook trong phiên thử ngắn. [Quick Tunnel và Named Tunnel](https://developers.cloudflare.com/tunnel/concepts/) |

**Phạm vi đã chốt.** Người trình bày là người duy nhất thao tác trên máy local. Các thành viên khác xem demo từ máy đó. UI và API quản trị chỉ phục vụ máy local. URL HTTPS công khai chỉ phục vụ webhook và link theo dõi. Phương án HTTPS còn mở theo quyền DNS thực tế. Khi cấu hình URL cho Phase 06, xác minh endpoint từ bên ngoài, giữ URL ổn định qua restart và kiểm tra nhà cung cấp có thể gọi webhook. [OWASP về endpoint quản trị](https://cheatsheetseries.owasp.org/cheatsheets/REST_Security_Cheat_Sheet.html#management-endpoints) · [Phase 06](06-live-channels-and-events.md#bàn-giao-tài-nguyên-từ-phase-02)

| Nhóm nghiệm thu | Bằng chứng tối thiểu |
| --- | --- |
| Dữ liệu và UI | CSV tải lên, báo lỗi, segment đúng, nhật ký thao tác, canvas chỉnh tay và áp dụng diff AI |
| Hành trình và lịch | Đủ 8 node, 2 kiểu starter và 2 kiểu chờ, hai kiểu kiểm tra, chốt segment đầu kỳ, chạy bù và quy tắc vào lại |
| Phát hành và điều khiển | Chặn thay graph khi còn lượt hoạt động. Ngừng ghi danh và chạy hết hoặc dừng hẳn trước khi thay graph. Kiểm tra pause/resume, bỏ qua chờ từng khách, restart và hai instance. |
| Gửi và phản hồi | Email/ZNS tới người thử, trạng thái đối chiếu được, `VIEWED` và `CLICKED` đúng khách, webhook lặp và retry có giới hạn |
| Vận hành | Theo dõi lượt/node/khách, nhìn thấy lỗi và lý do đi nhánh, hướng dẫn chạy local/host, sao lưu và thử khôi phục |

**Điều kiện bàn giao:** chạy được cả hai kịch bản trong buổi demo local, có bằng chứng gửi thật và từng nhánh, tất cả tiêu chí bắt buộc được kiểm tra. Việc chưa đủ quyền hoặc template phải ghi là chưa nghiệm thu. Hồ sơ bàn giao ghi URL công khai phục vụ webhook và theo dõi, commit/tag được nghiệm thu, hướng dẫn chạy local và nơi xem bằng chứng.
