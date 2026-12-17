# Thiết kế lại frontend CJO theo tham chiếu CDP

**Trạng thái: Đang thực hiện.** Phạm vi của tài liệu là kiến trúc giao diện, luồng vận hành và các thay đổi dữ liệu cần cân nhắc. Việc triển khai theo Phase 03–06. Các quyết định về phạm vi được ghi ở cuối.

## Đọc bộ ảnh theo nhóm

| Ảnh trong `images/` | Mẫu tương tác dùng cho CJO |
| --- | --- |
| `image4.png`–`image6.png` | Sidebar tối, vùng làm việc xám nhạt, tiêu đề và hành động chính trên cùng, danh sách Campaign có thẻ rộng, tìm kiếm và lọc trạng thái. Thẻ chọn loại chỉ dùng khi người vận hành thật sự có lựa chọn. |
| `image.png`, `image1.png`–`image3.png` | Các bước tạo Segment, form trong panel trắng, mỗi điều kiện có trường/toán tử/giá trị, xem lại trước khi lưu. Master Pool, RFM và nhiều nhóm lọc trong ảnh là năng lực riêng của CDP. |
| `image7.png`–`image14.png` | Luồng Email Marketing tách Segment, Output Connector, Credential, Template, lịch và xác nhận. Dùng để hiểu thứ tự chọn tài nguyên. |
| `image15.png`–`image19.png` | Luồng Campaign có kênh CJO. Dùng stepper và màn xem lại, từ đó mở màn cấu hình hành trình. |
| `cjo1.png`–`cjo7.png` | Canvas toàn vùng, nền chấm, node nhỏ, đường nối rõ hướng, drawer chọn hoặc cấu hình bước, nút thêm bước gần đầu ra của node. |

Các ảnh trong checkout local là tài liệu tham khảo bố cục và hành vi. Thiết kế CJO dùng thương hiệu, token và thành phần riêng. Ảnh có tên tổ chức, tài khoản và chỉ số demo nên chỉ tham chiếu theo tên tệp. Tiêu đề, trạng thái và số liệu trong UI lấy theo dữ liệu CJO.

## Hệ thống giao diện

- Shell dùng điều hướng trái tối, vùng nội dung sáng, breadcrumb gọn. Chia cụm **Đối tượng** (Hồ sơ, Thuộc tính, Nhập CSV, Segment), **Chiến dịch** (Campaign, Journey, lịch sử lượt chạy khi có API) và **Tài nguyên gửi** (Email, ZNS, Kết nối). Chỉ đưa mục hoạt động được vào sidebar. Khi điểm vào đổi URL, giữ redirect cho đường dẫn đang dùng.
- Khai báo CSS token theo vai trò cho canvas, panel, viền, chữ, hành động, focus, trạng thái và node. Đề xuất xanh dương cho primary, xanh lục cho hoàn tất/nhánh đúng, đỏ cho lỗi/nhánh sai, hổ phách cho chờ và tím cho kiểm tra. Hành động và nhánh có nhãn, không phụ thuộc màu. Dùng viền nhẹ, khoảng cách có nhịp, bán kính vừa và bóng ưu tiên overlay.
- Campaign dùng thẻ rộng nếu dữ liệu cần hiển thị theo cụm. Hồ sơ, lịch sử nhập, template và kết nối dùng bảng gọn. Toolbar đặt tìm kiếm, lọc, sắp xếp và thao tác tạo gần nhau. Giữ lọc khi quay lại danh sách nếu luồng cần so sánh nhiều bản ghi. Hiển thị loading, rỗng, lỗi và thử lại đúng vùng.
- Wizard có tên bước, bước hiện tại, bước đã hoàn tất, quay lại và kiểm tra trước khi lưu. Dùng hành động đúng ngữ nghĩa như **Lưu bản nháp**, **Phát hành**. Desktop có thể dùng hai cột khi chỉnh và xem; tablet xếp dọc, bảng được cuộn trong vùng của bảng, drawer có thể chiếm hết chiều rộng.
- Dùng Tailwind/token hiện có. Giữ `lucide-react` làm bộ icon chung vì sidebar và các điều khiển hiện đã dùng nó. Dùng chọn lọc shadcn/ui cho Sheet, Dialog, Dropdown Menu hoặc Tooltip khi cần hành vi focus và bàn phím. shadcn/ui cung cấp component, Lucide cung cấp biểu tượng. Tránh trộn bộ icon và không di chuyển toàn bộ UI primitive trong một lần.
- Giữ CodeMirror, Prettier và iframe cách ly của Email. Kiểm tra HTML/CSS trực tiếp và preview với hồ sơ mẫu. JavaScript trong mẫu email bị chặn khi preview.

### Quy cách thị giác

Các giá trị dưới đây là chuẩn triển khai đề xuất cho CJO, đối chiếu với Campaign Manager (`image4.png`), wizard (`image19.png`) và canvas (`cjo3.png`). Đặt chúng trong token dùng chung ở `frontend/src/app/globals.css` khi làm shell.

| Vai trò | Mặc định | Áp dụng |
| --- | --- | --- |
| Sidebar | Nền `#111827`, chữ mặc định `#CBD5E1`, hover `#1F2937` | Mục đang mở dùng nền `#1D4ED8`, chữ và icon trắng. Sidebar rộng 240 px desktop, thu còn 64 px khi thu gọn. |
| Nền và panel | Canvas `#F4F5F7`, panel `#FFFFFF`, đầu bảng/nền phụ `#F8FAFC` | Trắng cho form, thẻ và drawer. Dùng nền phụ cho nhóm dữ liệu hoặc đầu bảng. |
| Chữ | Chính `#0F172A`, phụ `#475569` | Tiêu đề trang 24/32 px, đậm 700. Tiêu đề phần 16/24 px, 600. Nội dung và form 14/20 px. Metadata 12/16 px. Dùng font sans hiện có, kiểm tra dấu tiếng Việt. |
| Hành động | Primary `#1D4ED8`, hover `#1E40AF`, nền lựa chọn `#EFF6FF` | Nút chính chữ trắng. Nút phụ nền trắng có viền. Nút hủy hoặc quay lại dùng kiểu phụ. Focus dùng outline `#2563EB` 2 px, cách phần tử 2 px. |
| Viền | Viền panel `#E2E8F0`, viền phân cách `#E2E8F0`, viền ô nhập `#8492A6` | 1 px. Panel có một viền ngoài, bảng kẻ ngang, bỏ lưới dọc ở bảng quản trị thông thường. Mục được chọn dùng viền xanh và nền xanh nhạt. Ô lỗi dùng viền đỏ và lỗi ngay bên dưới. |
| Bo góc | 6 px cho input, nút và thẻ nhỏ. 10 px cho panel, thẻ Campaign và node. 12 px cho dialog. | Dạng viên thuốc dành cho badge trạng thái và chip bộ lọc. Drawer áp mép viewport dùng viền dọc 1 px ở cạnh trong. |
| Khoảng cách | 4, 8, 12, 16, 24, 32 px | Lề vùng nội dung 24 px desktop, 16 px tablet. Panel padding 16 px, panel wizard hoặc thẻ Campaign 24 px khi rộng. Form gap 12–16 px. Nút và input thông thường cao 36–40 px, dòng bảng thường 44–48 px. |
| Bóng và focus | Panel tĩnh mặc định không bóng. Dialog và drawer dùng `0 8px 24px rgb(15 23 42 / 12%)`, lớp phủ `rgb(15 23 42 / 40%)`. | Dùng nền hoặc viền cho hover thẻ. Giữ focus thấy rõ trên cả sidebar tối và form sáng. |

Badge dùng nền nhạt và chữ đậm có nhãn. Dùng các cặp theo vai trò dưới đây; khi node được chọn, ưu tiên outline bổ sung để dễ phân biệt với màu loại node.

| Vai trò | Nền | Chữ hoặc viền nhấn | Ứng dụng |
| --- | --- | --- | --- |
| Thông tin, kênh gửi | `#EFF6FF` | `#1D4ED8` | Email/ZNS node, thông tin phụ |
| Thành công, bước đã xong | `#DCFCE7` | `#166534` | Starter, nhánh Đúng, đã hoàn tất |
| Chờ, thiếu cấu hình | `#FEF3C7` | `#92400E` | Wait, dữ liệu cần bổ sung |
| Lỗi | `#FEE2E2` | `#991B1B` | Lỗi form, nhánh Sai có thêm nhãn riêng |
| Kiểm tra | `#F3E8FF` | `#6B21A8` | Node Check |
| Trung tính | `#F1F5F9` | `#334155` | Bản nháp, trạng thái chưa cấu hình nghiệp vụ |

Stepper dùng nút tròn cho trạng thái và nhãn bên dưới hoặc bên cạnh. Bước đang làm dùng xanh dương, bước đã xong có dấu tích xanh lục, bước chưa tới dùng xám. Canvas dùng nền `#F8FAFC`, chấm `#CBD5E1` cách nhau khoảng 20 px và cạnh mặc định `#64748B`. Nhánh **Đúng** dùng xanh lục, nhánh **Sai** dùng đỏ và luôn có nhãn. Node có nền trắng và nhấn màu nhóm ở icon, badge hoặc viền. Drawer cấu hình rộng khoảng 420–480 px, co theo viewport trên tablet và giữ vùng nút lưu ở cuối. Icon Lucide dùng 16 px trong bảng/nút, 18–20 px trong sidebar và node; cùng độ dày nét 2.

Khi nghiệm thu, kiểm tra tương phản chữ và focus theo WCAG AA, tập trung vào chữ phụ, badge, viền điều khiển và lựa chọn trên sidebar. Thử ít nhất một wizard, một bảng và một template có preview trước khi nhân rộng token.

## Phạm vi triển khai theo nhóm

| Đợt | Phần việc | Kiểm tra qua luồng |
| --- | --- | --- |
| Nền giao diện | Chốt token, shell, breadcrumb, toolbar/table/card, trạng thái và bước wizard. Lấy trang Tài nguyên gửi làm màn đối chiếu đầu tiên vì đã có list/create/detail/edit. | Điều hướng URL trực tiếp, focus và quay lại. Kiểm tra 1440, 1024 và khoảng 820 px. |
| Phần hiện có của Phase 03 | Áp dụng shell vào Hồ sơ, Thuộc tính và CSV. Chuyển Segment sang mô hình danh sách → tạo/sửa → xem trước. Đồng nhất Email, ZNS và Kết nối, giữ nội dung chi tiết riêng theo kênh. | Tìm kiếm/phân trang, nhập CSV lỗi một phần, hồ sơ tạo tay, Segment trả đúng bản ghi, mẫu đủ/thiếu biến, lỗi dịch vụ và retry. |
| Phase 04 | Campaign quản lý hành trình, wizard cấu hình và review. Canvas có nút thêm cạnh node, drawer nhóm Starter/Wait/Check/Channel, nhánh có nhãn theo loại CHECK trong [plan Phase 04](04-journey-editor-and-publishing.md), kiểm tra và phát hành riêng. | Tạo và mở lại draft, đi qua cả tám loại node, lỗi hiển thị đúng node. Preview và publish dùng đúng Segment và phiên bản mẫu. |
| Phase 05–06 | Thêm trạng thái lượt chạy, số liệu có API, lịch sử theo node/người nhận và các thao tác vận hành. Tích hợp trạng thái và preview mẫu ZNS thật theo OA khi có adapter. | Đối chiếu trạng thái với dữ liệu runtime. Kiểm thử với adapter và hồ sơ giả trước các đợt gửi thử được phép. |

Mỗi đợt chạy `format:check`, `typecheck` và production build. Nghiệm thu trong trình duyệt theo ba kích thước, thao tác bằng bàn phím và các trạng thái lỗi. Màn có API mới cần kèm kiểm thử hợp đồng.

### Tiến độ nền giao diện

- Đã áp dụng token màu, viền, bo góc, focus và chiều rộng sidebar. Shell có nhóm Đối tượng và Kênh gửi, liên kết Thuộc tính và Nhập CSV tới các trang hiện có.
- Tài nguyên gửi đã dùng CTA ở đầu trang, bộ lọc và tìm kiếm trong toolbar, tab theo kênh, badge trạng thái kết nối và các panel form/preview theo token chung. Luồng xem trước hiện tại được giữ qua API cũ.
- Prettier, TypeScript và production build đạt. Smoke test HTTP đạt cho các trang Tài nguyên gửi và các điểm vào Thuộc tính, Nhập CSV, Segment. Kiểm tra trực quan và bàn phím còn chờ do công cụ trình duyệt local chưa kết nối được.

### Tiến độ nhóm Đối tượng

- Trang Tài nguyên gửi đưa chọn hồ sơ mẫu, thao tác điền và kết quả ánh xạ ra panel bên dưới vùng preview trên các trang Email/ZNS. Khung HTML và iframe Email đều cao 384 px.
- Hồ sơ áp dụng drawer theo token mới. Thuộc tính lọc theo tên, mã và kiểu dữ liệu. Luồng CSV hiển thị thanh bước từ tải tệp qua xem trước tới kết quả, dựa trên trạng thái đợt nhập hiện có.
- Hồ sơ và Thuộc tính có trang tạo mới riêng. Hồ sơ tìm kiếm và lọc trên Elasticsearch, dùng cursor theo mã hồ sơ để phân trang theo thứ tự A–Z hoặc Z–A. Thuộc tính lọc theo kiểu, trạng thái bắt buộc và sắp xếp theo tên hoặc mã trước khi phân trang. Các bảng danh sách dùng chung thanh phân trang, bao gồm lịch sử của 30 đợt nhập gần nhất và bảng kết quả nhập.
- Segment có danh sách theo tên và phân trang, trang tạo và trang sửa riêng. Wizard giữ dữ liệu khi quay lại, dùng preview Elasticsearch hiện có với chế độ ALL/ANY và phân trang theo cursor. Lưu thành công quay về danh sách.
- Bản production đạt kiểm tra định dạng và TypeScript. Các URL mới trả HTTP 200. Preview Email/ZNS bằng hồ sơ mẫu và preview Segment có cursor chạy qua proxy local. Chưa xác minh thao tác trong trình duyệt ở lượt này.

## Đối chiếu nghiệp vụ và schema

| Phần | CDP và hiện trạng | Đề xuất cho CJO |
| --- | --- | --- |
| Tìm hồ sơ | API Customer tìm theo Master Pool và thuộc tính có kiểu, có cột hiển thị và sắp xếp. API Hồ sơ của CJO hiện đọc danh sách theo cursor ổn định. | Nếu màn Hồ sơ có tìm kiếm theo thuộc tính, triển khai tìm/lọc toàn chỉ mục trực tiếp trên ES và cursor có khóa phân xử ổn định. Dùng metadata CDPField hiện có. |
| Campaign và Activation | API Campaign ghi thông tin Campaign và cấu hình Activation theo từng bước. API Activations CJO mô tả graph thuộc Activation có một starter. Repo có `campaigns`, `activations`/node của PoC và thiết kế `journeys`, `journey_nodes` và `journey_edges` của Phase 04. | Dùng cách gom thông tin của wizard, mỗi luồng tạo cấu hình một Journey CJO theo mặc định. Dùng quan hệ Campaign → Journey hiện có trong thiết kế. Chỉ mở loại Activation mới nếu có luồng vận hành riêng. Chốt rõ lịch trên wizard và cấu hình starter cùng dùng một hợp đồng lập lịch trước khi triển khai. |
| Hồ sơ và Segment | API Segments có thông tin cơ bản, cấu hình rule, preview/tính toán rồi Active, với Master Pool trong luồng dữ liệu. CJO có ES làm kho chính và `segments.expression` với danh sách điều kiện ALL/ANY. | Dùng wizard thông tin → điều kiện → xem trước/lưu. Giữ một nguồn hồ sơ và biểu thức hiện hành. Nếu cần nhiều nhóm, mở rộng hợp đồng JSON có đọc được dữ liệu cũ và dùng chung evaluator cho preview và đầu kỳ. Nếu bổ sung Master Pool, thiết kế định danh pool, field theo pool và phạm vi truy vấn trước. |
| Connector và Credential | API CDP phân biệt danh mục loại connector và các credential theo workspace. CJO `channel_connectors` gộp provider, tên kết nối, trạng thái cấu hình và `secret_ref`. | Tiếp tục dùng bảng đó cho phạm vi hiện tại. Trong drawer, provider là bước lọc, kết nối đã cấu hình là bản ghi được lưu theo ID. Tạo bảng credential riêng khi có yêu cầu luân chuyển độc lập, cấp phát hoặc dùng chung credential. |
| Email và ZNS | API Email Templates quản lý nội dung Email và CDP field độc lập với cấu hình nhà cung cấp. API ZNS lấy mẫu theo OA, có trạng thái duyệt và quy tắc tham số. CJO V5 buộc mọi `template_versions.connector_id` tham chiếu kết nối cùng kênh. | Giữ hợp đồng hiện tại cho redesign. Khi có nhu cầu tái dùng cùng mẫu Email qua nhiều kết nối, thiết kế chuyển tham chiếu kết nối sang cấu hình node cho Email, giữ liên kết template–OA cho ZNS. Migration khi cần phải bảo toàn phiên bản, FK và tham chiếu node cũ. |
| Cấu hình chạy và runtime | CJO sao chép biểu thức Segment vào cấu hình đang phát hành và giữ định danh phiên bản tài nguyên. DB vận hành thuộc Phase 05. | Giữ `template_versions`, bản sao biểu thức Segment trong cấu hình chạy và quy tắc retry hiện có. Màn Campaign và các số liệu tổng hợp dùng truy vấn đọc khi dữ liệu runtime có sẵn. |

### Nguồn API CDP 2026

Tài liệu dưới đây nằm trong bản export local tại `D:/Downloads/CDP 2026 documents`. Tham chiếu mô tả hợp đồng thiết kế. Chưa xác minh API CDP đang chạy.

- **API Chiến dịch – Campaigns**, mục 1.1–1.8, và **API kênh chạy – Activations CJO**, mục 1–2 và mô tả node Email/Zalo OA. Các mục làm rõ nơi cấu hình Campaign, định danh Activation và các tham chiếu kênh trong node.
- **API Segments**, mục 1.1–1.4 và 3.4, mô tả tạo, rule, preview, Active và truy vấn danh sách hồ sơ của Segment.
- **API Customer**, mục tìm kiếm và đọc chi tiết, mô tả truy vấn hồ sơ theo field và tham số sắp xếp. **API Activation Logs & Activation Node Logs**, phần danh sách, là tham chiếu cho việc đọc lịch sử ở Phase 05.
- **API Connectors**, mục danh sách, và **API Credentials**, phần tạo và truy vấn theo connector, mô tả hai loại đối tượng có trách nhiệm riêng.
- **API Email Templates**, phần tạo/sửa, và **API ZNS Templates**, phần danh sách, tra chi tiết, quy tắc tham số và trạng thái, làm rõ phạm vi gắn mẫu với nhà cung cấp.

Tài liệu thư viện [shadcn/ui Sheet](https://ui.shadcn.com/docs/components/radix/sheet) · [Lucide React](https://lucide.dev/guide/react).

## Quyết định đã chốt

- Q1 · Tạo Campaign theo wizard gồm thông tin Campaign, cấu hình một hành trình CJO, chọn Segment, khai báo lịch và xem lại. Giữ quan hệ Campaign → Journey trong thiết kế hiện tại. Từ màn xem lại có thể mở canvas để hoàn tất graph trước khi phát hành.
- Q2 · Tạo và sửa Segment theo wizard gồm tên, điều kiện, xem trước và lưu. CJO dùng một kho hồ sơ ES và một danh sách điều kiện với chế độ ALL hoặc ANY.
- Q3 · Drawer Email/ZNS cho chọn Nhà cung cấp → Kết nối đã cấu hình → Mẫu. Nhà cung cấp là bộ lọc, kết nối và mẫu lấy từ API hiện có. Chọn đổi nhà cung cấp hoặc kết nối thì xóa lựa chọn phụ thuộc không còn phù hợp. Lưu ID kết nối và tham chiếu phiên bản mẫu theo hợp đồng node của Phase 04.

Đợt redesign dùng schema Phase 03 hiện hành. Nội dung ở bảng đối chiếu đánh dấu các hướng chỉ áp dụng khi có nhu cầu mở rộng nghiệp vụ riêng.
