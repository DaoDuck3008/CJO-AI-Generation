# CJO AI POC

Phase 1 dựng nền Java 21, Spring Boot 3.5.9 và MySQL cho demo tạo bản nháp CJO. Bốn bảng gồm `campaigns`, `prompt_versions`, `activations` và `activation_nodes`. Các mối liên kết CJO dùng UUID dạng chuỗi để tiện đọc trực tiếp bằng SQL và đối chiếu JSON. SQL seed giữ nguyên prompt đã lưu khi khởi động lại. Thêm phiên bản prompt mới bằng một dòng mới có version riêng.

## Chạy local

Cần JDK 21, Maven và Docker Desktop. Chạy trong thư mục repo.

```powershell
docker compose up -d --wait mysql
mvn spring-boot:run
```

Mở PowerShell khác để kiểm tra seed qua ứng dụng.

```powershell
Invoke-RestMethod http://127.0.0.1:8085/api/v1/demo/catalog | ConvertTo-Json -Depth 8
```

API trả campaign và metadata của prompt version đọc từ MySQL, cùng danh mục tài nguyên giả đọc từ `src/main/resources/demo/catalog.json`. MySQL lắng nghe ở cổng local `33306`, Spring ở `8085`. Có thể đổi bằng `CJO_DB_PORT` hoặc `CJO_SERVER_PORT`. Khi dùng MySQL local khác, khai báo `CJO_DB_URL`, `CJO_DB_USERNAME` và `CJO_DB_PASSWORD` trỏ tới schema riêng cho POC.

## Năm ca đánh giá đầu ra AI

| File trong `demo/cases` | Đầu vào | Kỳ vọng |
| --- | --- | --- |
| `01-click.json` | Chờ 24 giờ rồi kiểm tra bấm liên kết | `GENERATED`, hai nhánh email đúng mẫu |
| `02-view.json` | Chờ 2 ngày rồi kiểm tra tải pixel | `GENERATED`, action `VIEW` và đúng hai nhánh |
| `03-sent-success.json` | Kiểm tra gửi thành công ngay sau email | `GENERATED`, action `SENT` kèm status `SUCCESS` |
| `04-missing-false.json` | Chỉ mô tả hành động cho nhánh đã bấm | `NEEDS_INPUT`, chỉ ra hành động còn thiếu |
| `05-unsupported-channel.json` | Yêu cầu ZNS trên một nhánh | `UNSUPPORTED`, chỉ ra kênh ngoài phạm vi |

Lấy `input.description` làm câu thử. Dùng `expected` để đối chiếu kết quả model và kết quả mapper khi hai phần này được triển khai. Với ca thành công, so `category/type`, thời gian bắt đầu, khoảng chờ, action/status, template, người gửi, node cha và giá trị `previousCheck`. Chấp nhận tên hiển thị khác nếu ý nghĩa giống nhau. Ghi riêng những chỗ model tự suy diễn hoặc dùng tài nguyên ngoài danh mục.

`activationRequest` và `nodeRequests[].body` là JSON tham chiếu từ hợp đồng `CreateActivationRequest` và `CreateActivationNodeRequest` của CDP. `referenceId` minh họa ID trả về sau từng bước tạo node để đối chiếu quan hệ cha–con. Các UUID và địa chỉ gửi trong fixture là dữ liệu giả. Mapper sẽ lấy connector, credential và người gửi từ danh mục local. `segmentKey` đặt riêng vì DTO tạo activation không có field này.

Các fixture dành cho đối chiếu thủ công trên local. Phase 1 cung cấp schema, seed, API đọc danh mục và mẫu kỳ vọng. Kết quả model, worker và thao tác xác nhận thuộc các phase sau.
