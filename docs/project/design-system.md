# CJO Frontend Design System

Tài liệu quy chuẩn UI/UX dành cho Codex và các AI agent khi tạo mới, sửa hoặc review giao diện trong `frontend/`. Mọi thành phần và trang mới phải bám theo các quy tắc về kiến trúc route, khoảng cách, token màu, primitive và trạng thái dữ liệu dưới đây để giữ đồng nhất trên toàn ứng dụng CJO.

---

## 1. Kiến trúc Route & Tách trang (Bắt buộc)

1. **Không thiết kế gộp trang tạo mới vào trang danh sách.**
   - Luôn tách route riêng theo chuẩn:
     - `/<resource>`: Trang danh sách (chỉ chứa toolbar lọc, bảng/danh sách, phân trang và nút CTA điều hướng sang trang tạo).
     - `/<resource>/new`: Trang tạo mới riêng (dùng `AdminPage` + nút quay lại danh sách).
     - `/<resource>/[id]`: Trang chi tiết / chỉnh sửa (và các tab/sub-route như `/runs`, `/published` nếu có).
   - Không nhồi form tạo đối tượng mới vào đầu trang danh sách bằng nút bật/tắt inline (chỉ cho phép sửa nhanh một thuộc tính nhỏ như đổi tên tại trang chi tiết nếu không cần trang sửa riêng).
2. **Đăng ký điều hướng và Breadcrumb đồng bộ khi thêm route mới:**
   - Thêm mục vào `frontend/src/components/admin/navigation.ts` nếu là màn hình chính trên sidebar.
   - Cập nhật `frontend/src/components/admin/AdminHeader.tsx` để breadcrumb hiển thị đúng tên mục và tên trang con (`/new`, `/[id]`, …), không để rơi về nhãn mặc định của mục khác.
3. **Trang dùng `useSearchParams()`:**
   - Mọi Client Component đọc `useSearchParams()` phải được bọc trong `<Suspense>` tại `page.tsx` tương ứng để `next build` thành công.

---

## 2. CSS Tokens (`frontend/src/app/globals.css`)

Sử dụng trực tiếp Tailwind theme token đã khai báo trong `@theme` (không hardcode mã hex trong component):

| Nhóm | Token | Giá trị | Mục đích sử dụng |
| --- | --- | --- | --- |
| Primary | `primary`, `primary-hover`, `primary-soft` | `#1d4ed8`, `#1e40af`, `#eff6ff` | CTA chính, link tương tác, nền card/item đang chọn, nhóm node **Channel** (`EMAIL`, `ZNS`) |
| Focus | `focus` | `#2563eb` | Outline `2px` khi điều hướng bằng bàn phím (`:focus-visible`) |
| Nền & Bề mặt | `canvas`, `surface`, `surface-subtle` | `#f4f5f7`, `#ffffff`, `#f8fafc` | Nền trang (`canvas`), nền panel/card/drawer (`surface`), nền header bảng & KPI card (`surface-subtle`) |
| Viền | `line`, `control` | `#e2e8f0`, `#8492a6` | Viền panel/bảng (`line`), viền input/select (`control`) |
| Chữ | `foreground`, `muted` | `#0f172a`, `#475569` | Nội dung chính (`foreground`), nhãn phụ/metadata/placeholder (`muted`) |
| Thành công | `success`, `success-soft` | `#166534`, `#dcfce7` | Trạng thái hoàn tất/đã phát hành/đã chốt, nhóm node **Starter**, nút **Tiếp tục** (`RESUME`) |
| Cảnh báo / Chờ | `warning`, `warning-soft` | `#92400e`, `#fef3c7` | Trạng thái bản nháp/chờ/bắt buộc, nhóm node **Wait**, nút **Tạm dừng** (`PAUSE`) |
| Kiểm tra | `check`, `check-soft` | `#6b21a8`, `#f3e8ff` | Nhóm node **Check** (`CHECK_CONDITION`, `CHECK_INTERACTION`), badge chế độ khớp **Bất kỳ** (`ANY`) |
| Nội dung AI | `ai`, `ai-soft` | `#5b21b6`, `#ede9fe` | Thanh nổi và nhãn ở trang đề xuất do AI tạo, giúp phân biệt với trang Journey thật. Không dùng cho nút thao tác |
| Lỗi / Nguy hiểm | `danger`, `danger-soft` | `#991b1b`, `#fee2e2` | Lỗi form, xung đột `409`, nhánh **Kết thúc**, nút **Dừng hẳn** (`STOP`) |
| Trung tính | `neutral`, `neutral-soft` | `#334155`, `#f1f5f9` | Badge chưa phát hành, tùy chọn, tag mã monospace |

> **Lưu ý:** Không dùng các class không tồn tại như `bg-selected` hay `bg-info-soft`; luôn dùng `bg-primary-soft`.

---

## 3. Spacing, Padding, Margin & Bo góc

1. **Thang khoảng cách (nhịp 4px):** Chỉ dùng `gap-1.5` (6px), `gap-2` (8px), `gap-3` (12px), `gap-4` (16px), `space-y-4` (16px), `space-y-5` (20px).
2. **Padding theo từng vùng:**
   - **Vùng trang ngoài:** `AdminShell` đã có padding ngoài (`p-4 lg:p-6`); các trang dùng `AdminPage` bên trong **không** tự thêm padding ngoài thừa.
   - **`panel` chứa bảng danh sách:** **Không** đặt `p-*` lên chính thẻ `panel`; chia 3 tầng rõ ràng bên trong:
     1. Toolbar lọc: `border-b border-line p-4`
     2. Bảng: `overflow-x-auto` (các ô dùng `cell` = `px-4 py-3`)
     3. Phân trang: `Pagination` (`border-t border-line px-4 py-2.5`)
   - **`panel` chứa form / wizard:** `p-4 lg:p-6`.
   - **`panel` tóm tắt / sidebar phụ / thẻ con (KPI, card chọn):** `p-3` hoặc `p-4`.
3. **Margin:**
   - **Ưu tiên `space-y-*` và `gap-*` trên container cha (`flex`/`grid`)** thay vì rải `mt-*`/`mb-*` lên từng phần tử con.
   - Chỉ dùng `mt-0.5` hoặc `mt-1` cho dòng mô tả phụ/note ngay dưới tiêu đề hoặc ô nhập.
4. **Bo góc:**
   - `rounded-control` (6px): button, input, select, hộp icon nhỏ.
   - `rounded-panel` (10px): panel, card lựa chọn, KPI card, alert box.
   - `rounded-full`: pill badge trạng thái.
   - `rounded` (4px): tag mã nội bộ monospace (`font-mono text-xs`).

---

## 4. Style Primitives & Nút theo ngữ nghĩa (`frontend/src/components/ui/styles.ts`)

Luôn tái sử dụng class từ `@/components/ui/styles`:
- `primary`: CTA chính (tạo mới, lưu, phát hành, tiếp tục bước).
- `secondary`: nút phụ, quay lại, hủy, làm mới, đặt lại bộ lọc.
- `input`: `<input>` và `<select>` chuẩn (`min-h-9`, `rounded-control`).
- `squareButton`: nút vuông có viền chỉ chứa icon. Không viết `${secondary} size-9 px-0` vì padding của `secondary` vẫn bóp icon.
- `cell`: `<th>` và `<td>` của bảng (`border-b border-line px-4 py-3`).
- `panel`: khung trắng viền nhẹ (`rounded-panel border border-line bg-surface`).

Với nút có ngữ nghĩa trạng thái đặc biệt, phân màu rõ ràng thay vì dùng `secondary` xám trắng:
- **Tiếp tục / Kích hoạt (`RESUME`):** `border-success/30 bg-success-soft text-success`
- **Tạm dừng / Cảnh báo (`PAUSE`):** `border-warning/30 bg-warning-soft text-warning`
- **Dừng hẳn / Xóa / Bỏ thay đổi (`STOP`):** `border-danger/30 bg-danger-soft text-danger` (hoặc `border-danger bg-danger text-white` cho nút xác nhận chính thức trong banner xung đột).

---

## 5. Component dùng chung (`frontend/src/components/admin/` & `ui/`)

| Component | Đường dẫn | Quy tắc sử dụng |
| --- | --- | --- |
| `AdminPage` | `components/admin/AdminPage.tsx` | Bao bọc mọi trang quản trị. Đặt nút quay lại, làm mới và CTA chính vào prop `actions` ở góc phải trên cùng (không đặt nút quay lại trơ trọi dưới thân trang). |
| `SearchField` | `components/admin/SearchField.tsx` | Dùng cho mọi ô tìm kiếm trong toolbar bảng hoặc bước chọn dữ liệu. Đã tích hợp icon `Search` bên trái và nút xóa nhanh `X` bên phải. |
| `Pagination` | `components/admin/Pagination.tsx` | **Không viết phân trang rời và không dùng chữ `"Trang trước"` / `"Trang sau"`.** Dùng icon `ChevronsLeft`, `ChevronLeft`, `ChevronRight`, `ChevronsRight`. Truyền `totalPages`, `totalItems`, `pageSize`, `onPageChange` khi biết tổng trang; truyền `first`, `previous`, `next` khi API dùng cursor/offset. |
| `FlowSteps` | `components/admin/FlowSteps.tsx` | Thanh bước cho các luồng wizard nhiều bước. |
| `Drawer` | `components/admin/Drawer.tsx` | Drawer trượt phải cho xem chi tiết nhanh hoặc cấu hình phụ. |
| `JourneyWorkspace` | `components/journeys/JourneyWorkspace.tsx` | Khung cho trang có sơ đồ: canvas phủ kín, `WorkspaceBar` nổi phía trên và bảng phụ bên phải. Chọn `tone` là `ai` cho đề xuất AI, `draft` cho bản nháp, `published` cho cấu hình đã phát hành. Cùng file có `JourneyPills`, `MetaPill`, `StatusBadge`, `IconAction` (nút icon có nhãn khi rê chuột), `WorkspaceBanner` và `IssueList`. |
| `Notice` | `components/ui/Notice.tsx` | Hiển thị lỗi API hoặc cảnh báo chuẩn trong form/bảng. |
| `ConfirmDialog` | `components/ui/ConfirmDialog.tsx` | Dùng hook `useConfirm()` cho mọi thao tác phá hủy, phát hành hoặc thay đổi trạng thái vận hành. |

---

## 6. Quy ước Icon (`lucide-react`)

- Chỉ dùng icon từ `lucide-react`. Luôn gắn `aria-hidden="true"` cho icon đi kèm chữ; nút chỉ có icon bắt buộc có `aria-label` và `title`.
- **Kích thước chuẩn:**
  - `12px – 13px`: icon trong pill badge (`CheckCircle2`, `Clock`, `FileEdit`, `Layers3`, …).
  - `14px – 16px`: icon trong nút bấm (`ArrowLeft`, `ArrowRight`, `Plus`, `Save`, `RefreshCw`, `RotateCcw`, `Filter`, `ArrowUpDown`), ô tìm kiếm (`Search`), và link cột đầu tiên của bảng (`Megaphone`, `Route`, `Layers3`, `User`, `CalendarClock`, `Mail`, `MessageSquare`, `Plug`).
  - `17px – 18px`: icon trong hộp vuông bo góc (`size-9` / `size-10`) của Summary Card, KPI Card và thẻ lựa chọn lớn (`FolderCheck`, `FolderPlus`, `CalendarClock`, `Repeat`).

---

## 7. Trạng thái dữ liệu, Ngôn ngữ & Responsive

1. **4 trạng thái bắt buộc cho mọi màn tải dữ liệu (`useQuery`):**
   - **Đang tải (`isPending`):** `role="status"` kèm chữ `"Đang tải …"` (`p-4 text-sm text-muted`).
   - **Lỗi (`error`):** Dùng `<Notice>` + nút **Thử lại** (`RefreshCw` icon) gọi `refetch()`.
   - **Rỗng (`length === 0`):** Phân biệt rõ **chưa có dữ liệu** với **không khớp bộ lọc** (`p-6 text-center text-sm text-muted`).
   - **Đang gửi (`isPending` mutation):** Vô hiệu hóa nút gửi (hoặc `<fieldset disabled={busy}>`), đổi nhãn sang `"Đang lưu…"` / `"Đang tạo…"`.
2. **Tiếng Việt nhất quán & không lộ enum thô:** Mọi trạng thái (`FINALIZED`, `EVALUATING`, `ACTIVE`, …) phải ánh xạ sang nhãn tiếng Việt kèm pill badge màu + icon.
3. **Đồng bộ URL & Lỗi tại chỗ:**
   - Các danh sách phân trang từ server giữ `q`, `sort`, `page` và bộ lọc trên `URLSearchParams`.
   - Lỗi validation hiển thị ngay dưới field (`role="alert" className="text-sm text-danger"`); chỉ dùng toast cho kết quả thao tác thành công hoặc lỗi chung không gắn field.
4. **Responsive & Accessibility:**
   - Lưới tự co từ 1 cột (mobile) → 2 cột (`sm:`/`md:`) → 3–4 cột hoặc 2 cột bất đối xứng (`lg:`/`xl:`).
   - Bảng luôn bọc `overflow-x-auto`, cột header dùng `<th scope="col">`.
   - Card chọn dùng `aria-pressed={selected}`, stepper dùng `aria-current="step"`.

---

## 8. Mẫu bố cục chuẩn cho trang mới

- **Trang Danh sách:** `AdminPage` (`title` + `actions`) → `section.panel` gồm Toolbar (`SearchField` + `<select>` lọc/sắp xếp + nút `Đặt lại`) → Bảng (`cell` + cột tên có icon + mã monospace pill + trạng thái badge) → `Pagination`.
- **Trang Tạo mới / Wizard:** `AdminPage` → `FlowSteps` (nếu nhiều bước) → Lưới 2 cột trên desktop (`lg:grid-cols-[minmax(0,1fr)_320px]`: Form bên trái `p-4 lg:p-6`, Tóm tắt bên phải `p-4`) → Lưu ý định dạng màu xám (`text-xs font-normal text-muted`) dưới các field đặc thù.
- **Trang Chi tiết / Giám sát:** `AdminPage` (nút quay lại & hành động chính trong `actions`) → Dải **Summary / KPI Cards** (hộp icon màu + nhãn + số liệu) → Banner cảnh báo viền trái `border-l-4` (nếu có) → Nội dung chính chia card/lưới 2 cột gọn gàng.

---

## 9. Checklist tự kiểm tra trước khi bàn giao

Trước khi kết thúc task frontend, tự rà soát lại các điểm sau:
1. Có vô tình gộp form tạo mới vào trang danh sách không? (Nếu có → tách ra `/new`).
2. Route mới đã được khai báo trong `navigation.ts` (nếu cần) và `AdminHeader.tsx` (breadcrumb) chưa?
3. Đã dùng `Pagination` và `SearchField` dùng chung, không còn chữ `"Trang trước"` / `"Trang sau"` hay bảng thiếu `cell` chưa?
4. Các nút hành động, badge trạng thái và KPI card đã có icon Lucide và màu ngữ nghĩa đúng token trong `globals.css` chưa?
5. Đã kiểm tra format trong `frontend/` chưa? Xem [quy tắc kiểm chứng](skills/cjo-frontend-design/SKILL.md#kiểm-chứng).

```powershell
npm run format
npm run format:check
```
