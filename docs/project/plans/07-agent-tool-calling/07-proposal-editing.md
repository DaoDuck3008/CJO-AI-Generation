# Phase 07 · Bước 7 — Chỉnh sửa đề xuất và hỗ trợ người dùng

**Trạng thái — Đang thực hiện.** Lập ngày 22/12/2026. Ba đợt đã triển khai, còn thử trên trình duyệt và model thật; mục 5 chưa làm. [Tổng quan](../07-agent-tool-calling.md)

## Mục tiêu

Người dùng chỉnh được đề xuất AI ngay trên trang đề xuất, bằng tay hoặc nhờ AI sửa tiếp, trước khi áp dụng vào bản nháp. Trợ lý hỗ trợ mở bản nháp, kiểm tra sẵn sàng phát hành và giải thích quy trình bằng lời người không chuyên hiểu được.

## Phạm vi

- Sửa tay bước, đường nối, vị trí, lịch và múi giờ của đề xuất `PENDING`.
- AI đọc và sửa đúng đề xuất đã có trong hội thoại.
- Ngoài phạm vi: đổi Segment và tên Journey bằng tay (trình sửa bản nháp hiện chưa có ô chọn Segment, có thể nhờ AI đổi), lịch sử nhiều phiên bản, nhiều người cùng sửa trực tiếp.

## Quyết định đang áp dụng

- Chỉ lưu khi người dùng bấm **Lưu**.
- Gửi tin khi hội thoại có đề xuất chưa lưu thì giao diện hỏi **Lưu rồi gửi** hoặc **Quay lại sửa** (phương án A). Không có tool AI lưu hộ.
- Đề xuất vẫn tách khỏi bản nháp. Chỉ **Áp dụng** mới ghi vào Journey.
- Đề xuất có số phiên bản. Lưu, sửa bằng AI và áp dụng đều phải khớp phiên bản.
- `baseGraph` và `baseRevision` giữ nguyên để trang so sánh đúng. Đề xuất đã cũ so với bản nháp thì không cho sửa.

## Các bước

### 1. Backend: phiên bản và lưu đề xuất

- Migration `V22`: thêm `agent_proposals.revision BIGINT NOT NULL DEFAULT 1`.
- `AgentProposal`, `AgentProposalRepositoryPort`, `MySqlAgentProposalRepository`: thêm `revision` và thao tác cập nhật graph, issues khi đề xuất còn `PENDING`.
- `AgentProposalService.update(id, revision, graph)`: khóa đề xuất, kiểm tra trạng thái, phiên bản và độ cũ, validate `DRAFT`, cập nhật `graph`, `issues` và tăng `revision`.
- `PUT /api/v1/agent/proposals/{id}` nhận `{revision, graph}`. Lỗi: 409 lệch phiên bản hoặc không còn `PENDING`, 422 graph lỗi kèm issues.
- `POST /{id}/apply` nhận `{revision}`, lệch thì trả 409. Đề xuất đã áp dụng vẫn trả kết quả cũ. Frontend phải đổi cùng lượt.

### 2. Frontend: sửa và lưu

- Kho bản đang sửa dùng chung cho trang đề xuất và khung chat, đặt ở `AdminShell`, lưu kèm `sessionStorage`. Mỗi mục gồm `proposalId`, `conversationId`, `revision` gốc và graph. Chuyển trang không mất bản sửa. Đóng tab thì cảnh báo bằng `beforeunload`.
- Tách xử lý lịch từ `JourneyDetail.tsx` thành phần dùng chung. Lịch đang nhập chưa đưa vào sơ đồ cũng tính là chưa lưu.
- `ProposalReview.tsx`: nút **Chỉnh sửa**, **Lưu**, **Hủy**; truyền `onChange` cho `JourneyCanvas`; khóa **Áp dụng** khi còn bản chưa lưu; hiện issues sau khi lưu.
- Khi server có phiên bản mới hơn (AI hoặc tab khác đã sửa), giữ bản đang sửa, báo xung đột và cho chọn bỏ bản của mình để lấy bản mới.
- `agent.ts`: thêm `revision` vào schema, hàm `update`, sửa `apply`. Graph gửi lên dùng cùng định dạng backend đọc được.

### 3. Frontend: chặn khi gửi tin

- `AgentConversation.tsx`: trước khi gửi hoặc **Thử lại lượt này**, tìm bản chưa lưu của hội thoại hiện tại.
- Hộp thoại dùng `useConfirm()`, nêu tên đề xuất, có **Lưu rồi gửi** và **Quay lại sửa**. Nếu có nhiều đề xuất thì lưu lần lượt.
- Lưu thất bại thì không gửi, giữ nội dung đang soạn và dẫn tới đề xuất bị lỗi.
- Khi lượt chat xong, tải lại chi tiết và diff của đề xuất.

### 4. Agent: đọc và sửa đề xuất

- `get_proposal(proposalId)`: trả graph, `revision`, trạng thái và issues.
- `update_proposal(proposalId, revision, graph)`: gọi cùng `AgentProposalService.update`, kiểm tra quyền của lượt chat. Gọi lại với graph trùng bản đang lưu thì trả thành công, không tăng phiên bản.
- Cả hai tool chỉ truy cập đề xuất thuộc hội thoại hiện tại.
- Gửi thêm `pageContext.proposalId` khi người dùng đang mở trang đề xuất, để AI biết "đề xuất này" là đề xuất nào. Cần lưu cùng lượt chat trong `V22`.
- `system-prompt.txt`: muốn sửa đề xuất thì gọi `get_proposal` rồi `update_proposal`; chỉ gọi `propose_journey` khi cần đề xuất mới.
- Kiểm tra graph lớn với giới hạn kết quả tool 24.000 ký tự. Nếu vượt, rút gọn kết quả hoặc nâng giới hạn riêng cho `get_proposal`.

### 4b. Agent: mở bản nháp và kiểm tra sẵn sàng phát hành

- `open_journey_draft(journeyId)`: dùng lại nghiệp vụ của `POST /api/v1/journeys/{id}/draft/open`. AI hỏi người dùng trước khi mở. Cấu hình đang phát hành không đổi. Sửa câu trong `system-prompt.txt` đang yêu cầu người dùng tự mở bản nháp.
- `check_publish_readiness(journeyId)`: chỉ đọc. Kiểm tra bản nháp đã lưu gồm lỗi sơ đồ chế độ `PUBLISH`, Segment khớp ít nhất một hồ sơ, Journey đang `DRAFT` hoặc `INACTIVE` và không còn khách đang chạy. Trả danh sách lý do và link tới màn hình phát hành.
- Dùng chung phần kiểm tra với `JourneyPublicationService.publish` để hai nơi không lệch nhau. Kết quả chỉ đúng tại thời điểm kiểm tra, lúc phát hành vẫn kiểm tra lại.
- AI không có tool phát hành.
- Nghiệm thu: mở bản nháp lặp không tạo bản thứ hai; mỗi điều kiện trượt trả đúng lý do; hai tool không làm đổi cấu hình đang phát hành.

### 4c. Agent: hướng dẫn người dùng không chuyên

- `system-prompt.txt`: nêu người đọc là người vận hành, không biết lập trình. Hợp đồng Journey chỉ dùng nội bộ. Không nhắc tên trường, mã enum, ID, JSON, API, code hay cơ sở dữ liệu, trừ khi người dùng hỏi. Dùng đúng tên bước và tên nút trên giao diện. Trả lời theo việc cần làm, ngắn trước, đi sâu khi được hỏi.
- Đổi kết quả tool và mã issue thành lời thường trước khi trả lời.
- Viết `src/main/resources/agent/user-guide.md`: chuẩn bị Segment và mẫu Email, tạo Journey, xem và sửa đề xuất, áp dụng, lưu nháp, phát hành, theo dõi, ý nghĩa từng loại bước và các lý do không phát hành được. Đối chiếu tên nút và bước với source frontend khi viết.
- Tool `get_user_guide`: chỉ đọc, trả nội dung hướng dẫn. Câu hỏi về cách dùng thì gọi tool này, không dựa vào `get_journey_contract`. Tài liệu dài thì cho đọc theo chủ đề để không vượt giới hạn kết quả tool.
- Giao diện đổi tên nút hoặc quy trình thì cập nhật hướng dẫn cùng lượt.
- Nghiệm thu bằng câu hỏi thật, ví dụ "Làm sao gửi email nhắc bảo dưỡng?", "Gửi email rồi xem khách có bấm link không?", "Sao tôi không phát hành được?". Câu trả lời không có mã kỹ thuật, chỉ đúng bước và nút đang có. Hỏi thẳng về kỹ thuật thì vẫn trả lời được.

### 5. Khôi phục bản AI (tùy chọn, chưa chốt)

Lưu `payload.aiGraph` là bản AI ghi gần nhất. Nút khôi phục nạp bản này vào trình sửa, người dùng vẫn phải bấm **Lưu**.

### 6. Tài liệu và kiểm chứng

Cập nhật [bước 4](04-proposals-and-apply.md), [bước 5](05-assistant-ui.md) (trang đề xuất không còn chỉ đọc), [schema](../../mysql-schema.md).

## Phụ thuộc còn mở

- Có làm bước 5 không.
- Working tree đang có thay đổi chưa commit ở `ProposalReview.tsx`, `AgentConversation.tsx`, `AdminShell.tsx`, `JourneyCanvas.tsx`. Nên commit trước khi triển khai.

## Tiêu chí nghiệm thu

- Sửa rồi rời trang và quay lại vẫn còn; database chưa đổi cho tới khi bấm **Lưu**.
- Gửi tin khi còn bản chưa lưu luôn hiện hộp thoại, kể cả khi đang ở trang khác.
- Sau **Lưu rồi gửi**, AI sửa trên đúng bản người dùng vừa lưu và không tạo đề xuất mới.
- Hai nơi lưu cùng phiên bản: một bên nhận 409, không mất dữ liệu.
- Áp dụng phiên bản cũ bị từ chối; áp dụng lặp trả cùng kết quả.
- Đề xuất đã áp dụng, đã cũ hoặc thuộc hội thoại khác không sửa được.
- `format:check` và `mvn verify` đạt ở cuối. Kiểm thử khác do agent tự quyết định.

## Kết quả triển khai

### Đợt 1 — 22/12/2026

- `JourneyPublicationService.readiness` gom các lý do chặn phát hành, dùng chung điều kiện và thông báo với `publish`.
- `JourneyTools` thêm `check_publish_readiness` và `open_journey_draft`. `AgentToolRegistry` truyền ngữ cảnh lượt chat cho tool ghi bản nháp.
- `GuideTools` thêm `get_user_guide`, đọc `agent/user-guide.md` theo chủ đề.
- `system-prompt.txt` thêm quy tắc trả lời người không chuyên, hỏi trước khi mở bản nháp, không tự phát hành.
- Kiểm chứng: `mvn spotless:apply` và `mvn verify` đạt. Repo không có test nên chưa chạy thử ba tool và chưa hỏi thử model thật.
- Còn lại: ô **Sự kiện** và bảng **Thêm bước** trên giao diện vẫn hiện tên tiếng Anh dạng mã. Hướng dẫn đang ghi theo đúng tên đó, đổi giao diện thì sửa cùng `user-guide.md`.

### Đợt 2 — 22/12/2026

- Migration `V22` thêm `agent_proposals.revision`. `PUT /api/v1/agent/proposals/{id}` lưu graph theo phiên bản; `POST /{id}/apply` bắt buộc gửi `{revision}`.
- `useStarterSchedule` dùng chung cho `JourneyDetail` và trang đề xuất.
- `ProposalReview` có Chỉnh sửa, Lưu, Hủy, báo khi đề xuất đã đổi ở nơi khác và khóa Áp dụng khi còn bản đang sửa. `lib/proposalDrafts.ts` giữ bản chưa lưu trong `sessionStorage`, lưu kèm `conversationId` cho đợt 3.
- `user-guide.md` bổ sung cách chỉnh sửa đề xuất.
- Kiểm chứng: `mvn clean verify` và `typecheck` đạt (lần build không `clean` trước đó bỏ sót lỗi biên dịch ở `AgentProposalController`, đã sửa); các file đã sửa đạt Prettier. `format:check` toàn frontend còn báo 21 file không thuộc thay đổi này. Chưa chạy migration trên DB và chưa thao tác trên trình duyệt.

### Đợt 3 — 22/12/2026

- `get_proposal` và `update_proposal`, chỉ trong hội thoại đã tạo đề xuất. Gửi lại đúng graph đang lưu thì không tăng phiên bản. Kết quả `get_proposal` có giới hạn riêng 65.536 ký tự.
- `pageContext.proposalId` và migration `V23`.
- Khung chat hỏi **Lưu rồi gửi** hoặc **Quay lại sửa** trước khi gửi và thử lại, giữ tin đang soạn. Lưu lỗi thì không gửi.
- Bản đang sửa nhưng chưa đổi gì tự theo phiên bản mới khi trợ lý sửa.
- Kiểm chứng: `mvn clean verify` và `typecheck` đạt, các file đã sửa đạt Prettier. Chưa chạy migration trên DB, chưa thử trên trình duyệt và với model thật.
