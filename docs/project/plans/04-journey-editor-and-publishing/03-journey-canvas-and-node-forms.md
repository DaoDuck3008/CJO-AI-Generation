# Phase 04 · Bước 3 — Canvas và biểu mẫu tám loại node

**Trạng thái — Đề xuất, triển khai sau Bước 2.** [Bản nháp và API](02-campaign-wizard-and-draft-api.md) · [Hợp đồng graph](01-graph-contract-and-storage.md) · [Quy cách giao diện](../frontend-redesign-cdp.md#quy-cách-thị-giác)

## Mục tiêu

Dựng được Journey từ bản nháp bằng kéo thả hoặc nút thêm bước. Sửa đủ tám loại node, nối cạnh, đánh dấu kết thúc và kiểm tra graph ngay trên canvas. Mở lại bản nháp giữ vị trí, cấu hình, liên kết và thứ tự nhánh. Preview đối tượng/nội dung gửi và phát hành thuộc [Bước 4](04-preview-and-publish.md).

## Frontend

### Canvas và state

- Dùng `@xyflow/react` cho lớp hiển thị tương tác. Chốt phiên bản tương thích với Next.js/React đang chạy tại lúc cài. Bọc canvas bằng client component, dùng các cổng đặt tên bằng `branchKey`. Khi thay số lượng hoặc vị trí cổng, cập nhật internals của node. Dùng chức năng pan, zoom và focus của thư viện và cung cấp thao tác thay thế bằng bàn phím. [Cổng tùy biến](https://reactflow.dev/learn/customization/handles) · [Hỗ trợ truy cập](https://reactflow.dev/learn/advanced-use/accessibility)
- Mở editor tại `src/app/(admin)/journeys/[id]/edit/page.tsx`. `JourneyEditor.tsx` đọc bản nháp theo ID và giữ một `JourneyGraph` làm nguồn dữ liệu. React Flow nhận projection từ graph. Selection, pan, zoom và lỗi giao diện là state cục bộ. Lưu tọa độ graph trên `onNodeDragStop`, đồng thời cập nhật tọa độ khi node được di chuyển bằng bàn phím. Giữ zoom/pan ngoài payload.
- Thêm `src/components/journeys/editor/JourneyCanvas.tsx`, `JourneyNodeCard.tsx`, `NodeSettingsPanel.tsx`, `GraphIssueList.tsx` và `src/lib/journeyEditorGraph.ts`. Các hàm `toFlowNodes()`, `toFlowEdges()`, `addNodeAtPort()`, `connectPort()`, `setPortTerminal()` và `removeNode()` xử lý graph thuần. Dùng `getOutputPorts()`, `getPortStatus()`, `groupGraphIssues()` từ Bước 1. Chuẩn hóa cấu hình chưa điền theo kiểu khi đọc bản nháp cũ hoặc chưa hoàn chỉnh. Dùng một chiều chuyển đổi rõ giữa payload backend và state của form.
- Cổng trống có **Thêm bước**, **Nối tới bước có sẵn** và **Kết thúc**. Khi bấm thêm, đặt node mới gần cổng nguồn và mở form ngay. Cổng đã nối có thao tác gỡ/đổi đích có chủ đích. Cổng kết thúc hiển thị **Kết thúc** và có nút bỏ trạng thái. Khi xóa node, hiện số cạnh liên quan và dọn cạnh vào/ra trong cùng thao tác. Giữ node Starter khi chuyển kiểu lịch. Kiểm tra tại UI cho thao tác nối hiển nhiên sai và để API quyết định tính hợp lệ cuối.
- Dùng `cjo3.png` làm tham chiếu cho canvas nền chấm và vị trí các cổng. Áp dụng thẻ node gọn, màu nhận diện nhóm, nhãn tại cổng. Desktop dùng panel phải với canvas vẫn thấy được. Tablet dùng drawer có hỗ trợ focus và đóng bằng Escape. Tóm tắt lỗi bấm được để focus node tương ứng. Cung cấp nút nhập thao tác nối/cắt nhánh bằng bàn phím bên cạnh kéo thả. Dùng token chung và Lucide đã có.
- **Kiểm tra** gọi `journeyGraphApi.validate(graph, "PUBLISH")`. Giữ phản hồi theo dấu của nội dung graph vừa gửi và loại kết quả đã cũ nếu người dùng sửa giữa chừng. **Lưu bản nháp** dùng API và `revision` của Bước 2. Lỗi graph gắn vào node/cổng/trường, lỗi mạng có thử lại, xung đột giữ graph local. Chuẩn bị điểm đặt nút preview/phát hành cho Bước 4; hiển thị các thao tác khi có API tương ứng.

### Drawer cấu hình

| Nhóm | Thành phần và hành vi |
| --- | --- |
| Starter | Dùng `JourneyScheduleFields` từ wizard. Sửa loại lịch, giờ, danh sách lịch và múi giờ trên cùng Starter ID. Xem 5 kỳ kế qua API lịch bên dưới. Nhận diện lịch hết hạn và các mốc trùng đã gộp. |
| Wait | `WaitNodeFields.tsx` dùng số nguyên dương + đơn vị hoặc thời điểm tuyệt đối. Dùng bộ đổi giờ của Bước 2. Ghi rõ phút/giờ theo thời lượng, ngày/tuần/tháng theo lịch Journey; mốc tuyệt đối đã qua đi tiếp khi runtime xử lý. |
| `CHECK_CONDITION` | `ConditionNodeFields.tsx` thêm/xóa/đổi tên/đổi thứ tự tối đa 10 nhánh. Dùng UUID lúc thêm, reorder chỉ đổi thứ tự mảng. Lấy CDPField và kiểu toán tử từ logic có sẵn ở `SegmentEditor.tsx` / `segments.ts`; tách cụm form điều kiện dùng chung nếu hiện còn nằm trong editor Segment. Có Tất cả/Bất kỳ ở từng nhánh. Cổng **Không khớp** cố định cuối. Xác nhận khi xóa nhánh đã có cạnh. |
| `CHECK_INTERACTION` | `InteractionNodeFields.tsx` đọc tên bước nguồn qua `interactionSources[node.id]`. Kiểm tra lại khi đổi cạnh, loại bước gửi hoặc loại sự kiện. Với nguồn Email, cho chọn click, xác nhận nghiệp vụ và kết quả gửi. Với ZNS, cho chọn kết quả gửi; chọn tiếp thành công/thất bại. Khi nguồn mơ hồ, hiện issue cạnh/node từ backend. |
| Email / ZNS | `SendNodeFields.tsx` dùng `channelApi.connections()`, `templates(channel)` và thêm tham số tùy chọn `version` vào `channelApi.template(id, version?)`. Chọn Nhà cung cấp → Kết nối → Mẫu. Đổi cấp trên xóa lựa chọn phụ thuộc đã hết hợp lệ. Hiện phiên bản đã chọn và bảng mapping từ đúng bản đó. Chỉ đổi sang bản mới khi người dùng chọn rõ. Hiện nhãn **Giả lập**, trạng thái thiếu cấu hình và đường dẫn tới trang tài nguyên tương ứng. |

## Backend

| Tệp hoặc phương thức | Việc cần làm |
| --- | --- |
| `application/service/JourneySchedulePreviewService.java` | Tạo `nextOccurrences(starter, zone, fromInclusive, limit)`. Dùng `Instant` để sắp xếp và gộp mốc trùng. Tính lịch ngày/tuần theo giờ địa phương. Với lịch tháng, lấy ngày từ mốc neo gốc và lấy ngày cuối tháng khi thiếu ngày neo. Ví dụ 31/01 → 28/02 → 31/03 trong năm thường. Tính kỳ bắt đầu từ mốc neo và `fromInclusive` để tránh quét lịch cũ dài. Giới hạn số mốc trả về và dừng trước các mốc sau `endAt`. |
| `JourneyGraphController.java` hoặc controller lịch đặt cạnh nó | Thêm `POST /api/v1/journey-graphs/schedule-preview`, nhận `{ timeZone, starter: { type, configuration }, from?, limit? }` và trả mốc ISO UTC kèm offset hiển thị. Dùng reader Bước 2 và tái sử dụng kiểm tra cấu hình Starter của validator. Dùng clock có thể cố định trong kiểm thử. Với DST khi sinh lịch, dịch mốc trong khoảng giờ bị thiếu theo độ dài chuyển giờ và chọn offset sớm hơn khi trùng giờ, giữ nguyên mốc giờ đã chọn cho các kỳ sau. Ghi cùng kỳ nếu xảy ra trùng `Instant`. |
| `JourneyGraphValidator.validate()`, `ChannelResources.template(id, version)` | Chỉ sửa hợp đồng chung nếu phát hiện sai lệch qua kiểm thử UI. Dùng kết quả validator cho nguồn tương tác và dữ liệu mẫu đã có cho mapping. Giữ các endpoint catalog hiện có và regression PoC. |

## Nghiệm thu

1. Dựng graph Starter → Email → Chờ → CHECK_INTERACTION → hai nhánh. Đổi đường nối để nguồn chuyển từ Email A sang Email B. Tạo graph CHECK_CONDITION với nhiều cổng, đổi thứ tự giữ đích, xóa nhánh đang nối, và thử trạng thái trống so với **Kết thúc**.
2. Lưu và mở lại đủ tám node. Đổi lịch từ wizard sang canvas và đọc lại cùng dữ liệu. Kiểm tra lịch tháng cuối tháng, lịch trùng, timezone khác máy, chuyển DST, giới hạn số kỳ và không còn kỳ sau hạn.
3. Chọn một template rồi cập nhật template ở màn tài nguyên. Canvas mở lại đúng bản cũ, xem được mapping và cho chủ động chọn bản mới. Thử lỗi kênh sai, mất kết nối API, hai tab lưu cùng revision và response validate cũ sau khi đã sửa graph.
4. Chạy `mvn verify`, frontend format, typecheck, build. Thử pan/zoom, focus, kéo thả, thêm/nối bằng bàn phím và drawer desktop/tablet. Bàn giao dữ liệu lịch preview, canvas và API kiểm tra cho Bước 4.
