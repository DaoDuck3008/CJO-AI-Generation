# Phase 05 · Bước 4 — Điều khiển Journey và phát hành lại

**Trạng thái — Đề xuất.** [Phase 05](../05-journey-runtime.md) · [Phạm vi](../../scope.md)

## Mục tiêu và điểm nối với repo

Nối các thao tác vận hành vào cùng khóa Journey của JourneyPublicationService. Dùng API và audit hiện có làm điểm nối.

## Backend và thứ tự triển khai

| Thao tác | Thay đổi |
| --- | --- |
| Ngừng ghi danh | Đóng kỳ chưa chốt, chặn kỳ mới. Enrollment đã chốt tiếp tục. Các kỳ bị đóng có lý do và được bỏ qua khi phát hành cấu hình mới. |
| Tạm dừng/Tiếp tục | Dừng ghi danh và khởi chạy node kế. Bảo toàn hạn chờ. Khi tiếp tục, xử lý việc đến hạn theo hạn mức gửi và quy tắc kỳ bị lỡ. Giữ cổng ghi danh đã đóng nếu tạm dừng khi đang chạy hết lượt. |
| Dừng hẳn | Đóng kỳ chưa chốt, kết thúc lượt hoạt động, hủy task và thu hồi quyền. Callback đến muộn cập nhật lần gửi đã tồn tại. |
| Bỏ qua thời gian chờ | Chỉ áp dụng đúng khách đã ghi danh trong lượt kiểm thử đang chạy và ở một trong hai node chờ. Đổi hạn task sang hiện tại và ghi audit, sau đó chạy quy tắc graph bình thường. |
| Phát hành lại | Kiểm tra đã đóng ghi danh hoặc dừng hẳn và hết lượt hoạt động. Tạo dấu publish mới, khởi tạo cursor mới từ lúc publish và giữ lịch sử theo dấu cũ. |

1. Hoàn thiện cổng runtime với cùng khóa dòng Journey mà `JourneyPublicationService` dùng. Giữ revision của bản nháp và lỗi 409 hiện có, bổ sung lý do xung đột và audit trong transaction. API trả trạng thái và hành động hiện khả dụng để UI dùng chung quy tắc.
2. Khóa và kiểm tra lại điều kiện thao tác khi bắt đầu node, chốt PIT hoặc commit tiến độ. Dùng ID task và trạng thái hiện tại cho bỏ qua chờ để thao tác đến muộn không ảnh hưởng node khác. Ghi rõ ranh giới giao dịch bắt đầu gửi: thao tác dừng có hiệu lực với lần gửi chưa được cấp quyền bắt đầu, phản hồi của lần đã bắt đầu vẫn lưu lịch sử.
3. Giữ thông tin graph/nhãn phục vụ lịch sử theo publication ID trước khi thay graph hiện hành. Kỳ và enrollment cũ chỉ đọc từ dữ liệu lịch sử tương ứng.

## Frontend

Dùng trạng thái và hành động khả dụng từ API trên màn published. Hiển thị tác động lên lượt đang chạy trong hộp thoại xác nhận. Bước 5 nối thao tác bỏ qua chờ từ danh sách khách.

## Nghiệm thu

Tạo barrier cho các cuộc đua chốt PIT/publish, stop/commit worker và bỏ qua chờ/chuyển node. Thử đóng ghi danh còn khách cũ, publish nhận 409, publish sau khi khách kết thúc, dừng rồi publish, pause qua hạn và resume, callback cũ sau publish mới và bỏ qua riêng cả hai loại chờ.

## Schema và tệp backend

Đề xuất `V12__journey_runtime_controls.sql` thêm `journeys.enrollment_state` (`OPEN`/`CLOSED`), `execution_state` (`RUNNING`/`PAUSED`/`STOPPED`) và `runtime_revision`. Hai trạng thái độc lập để tiếp tục sau pause vẫn giữ được cổng ghi danh đã đóng. Ghi audit vào bảng hiện có.

- **Thêm** `domain/model/JourneyRuntimeState.java`, `application/service/JourneyRuntimeControlService.java` và `infrastructure/adapter/inbound/web/controller/JourneyRuntimeController.java`.
- **Sửa** `Journey.java`, `JourneyRepositoryPort.java`, `MySqlJourneyRepository.java`, `JourneyPublicationService.java`, `JourneySchedulerService.java`, `JourneyEnrollmentService.java`, `JourneyWorkerService.java` và `JourneySendService.java`. Thực hiện kiểm tra cổng ngay trong vùng khóa của thao tác tương ứng.

## Hợp đồng API

Tiền tố `/api/v1/journeys/{id}`.

| Route | Request và kết quả |
| --- | --- |
| `GET /runtime` | Trả `publicationId`, `runtimeRevision`, hai trạng thái và `availableActions`. |
| `POST /runtime/actions` | Body gồm `action` nhận `CLOSE_ENROLLMENT`, `PAUSE`, `RESUME`, `STOP`, cùng `publicationId` và `expectedRuntimeRevision`. Trả trạng thái cập nhật. |
| `POST /runs/{runId}/enrollments/{enrollmentId}/skip-wait` | Body gồm `taskId`; trả task và hạn mới. Kiểm tra scope giả lập, đúng task chờ hiện hành và Journey đang cho phép chạy. |
| `POST /publish` hiện có | Chặn phát hành thay thế nếu chưa đóng ghi danh hoặc còn lượt hoạt động. Trả 409 kèm lý do và giữ bản nháp. |

Dùng 404 cho tài nguyên vắng hoặc thuộc Journey khác, 409 khi revision hoặc trạng thái không hợp lệ, 422 khi dữ liệu nhập sai theo quy ước API. Thêm `frontend/src/lib/api/journeyRuntime.ts` và `components/journeys/JourneyRuntimeActions.tsx`. Gắn vào `JourneyPublication.tsx` và dùng `ConfirmDialog.tsx` hiện có.

## Bàn giao

Bước 5 nhận trạng thái và hành động khả dụng từ API. Ghi response, mã lỗi và ID dùng trong các ca tranh chấp.

## Kết quả triển khai

Chưa triển khai. Sau bước này, ghi tệp hoặc trang đã bàn giao, thao tác đã kiểm chứng, bằng chứng và phạm vi chưa xác minh.
