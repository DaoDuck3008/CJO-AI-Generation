# Frontend CJO

Next.js App Router và TypeScript. Từ gốc repo, chạy `npm.cmd --prefix frontend run dev` rồi mở `http://127.0.0.1:3000`. Frontend chuyển tiếp `/api` sang Spring Boot theo `CJO_API_ORIGIN`, mặc định `http://127.0.0.1:8085`.

**Tự cập nhật khi lưu code.** Giữ `npm.cmd --prefix frontend run dev` chạy trong lúc sửa frontend. Next.js dùng Fast Refresh để trình duyệt nhận thay đổi khi lưu file. Lệnh `npm.cmd --prefix frontend run start` phục vụ bản production đã build và chỉ nhận code mới sau khi build lại. Nếu đang chạy `start` trên cổng 3000, dừng bằng `Ctrl+C` rồi chạy `dev`.

## Cấu trúc

```text
src/
  app/
    (admin)/              # Layout quản trị và route giữ nguyên URL
  components/
    admin/                # Shell, sidebar, header, trang, panel và phân trang
    profiles/             # Danh sách, biểu mẫu, thuộc tính và nhập CSV
    channel-resources/    # Tab Email, ZNS và kết nối
    providers/            # React Query
    ui/                   # Thông báo và style của control dùng chung
  lib/
    api/                  # HTTP client và API theo nghiệp vụ
    profiles.ts           # Nhãn trạng thái đợt nhập
```

Route nhận params và khai báo metadata. Component nghiệp vụ xử lý tương tác và gọi API qua React Query. HTTP client dùng `fetch`, gửi JSON hoặc `FormData` và chuẩn hóa lỗi API. Chức năng hồ sơ, CSV và cách phân trang cursor dùng hợp đồng backend hiện có.

## Giao diện và format

Màu dùng chung khai báo trong `src/app/globals.css`. Dùng `primary` cho thao tác chính, `foreground` cho chữ, `muted` cho chữ phụ, `line` cho viền và `canvas` cho nền xám. Panel dùng `rounded-md`, control dùng `rounded-sm`. Khoảng cách thường dùng 12–16 px.

Prettier dùng căn lề hai khoảng trắng, nháy kép, chấm phẩy, trailing comma và độ dài dòng 80 ký tự để JSX nhiều thuộc tính tự xuống dòng.

```powershell
npm.cmd --prefix frontend run format
npm.cmd --prefix frontend run format:check
npm.cmd --prefix frontend run typecheck
npm.cmd --prefix frontend run build
```
