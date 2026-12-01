# Lịch sử thay đổi dữ liệu

> Màn **tra cứu, chỉ đọc** nhật ký thay đổi dữ liệu (thêm / sửa / xoá) do cơ chế audit ghi lại. Không có Thêm / Sửa / Xoá trên màn.
> Việc **bật/tắt ghi vết cho từng entity** nằm ở màn khác — *Hệ thống › Lịch sử thao tác* của app DTNN (`projects/dtnn/.../audit-config`, bảng `AUDIT_CONFIG`). Entity chưa bật ở đó thì màn này **không có dữ liệu**.

| | |
| --- | --- |
| App | `fe-angular/projects/log` (app Tra cứu log, deploy cổng riêng) |
| Menu | *Tra cứu log › Lịch sử thay đổi dữ liệu* — cũng là màn mặc định khi vào app |
| Mã nguồn | `projects/log/src/app/features/audit-log/` |
| Route | `/audit-log` (chỉ có `tokenGuard` — đăng nhập là vào được) |
| Engine | `AuditLogListComponent` (`pages/audit-log-list`) · popup `AuditLogDetailDialogComponent` · điều phối `AuditLogFacade` |
| API | log-service `/log/api/audit-log/…` — `POST search` · `GET {id}/detail` (khai ở `core/api.log.const.ts`) |
| Backend | `library/fis-audit` — `AuditLogController` + `AuditLogQueryServiceImpl` (bật bằng `audit.api.enabled=true`) |
| Nguồn dữ liệu | MongoDB `table_log` (1 dòng / bản ghi bị đổi) + `column_log` (giá trị cũ/mới từng cột). **Không có bảng Oracle.** |

---

## 1. Mục đích

Cho quản trị viên tra **ai đã thêm / sửa / xoá bản ghi nào, ở bảng nào, lúc nào**, và xem **giá trị cũ → mới của từng cột**.

Đường đi dữ liệu (theo chú thích trong `api.log.const.ts` và `fis-audit`):

1. Service nghiệp vụ ghi DB → listener Hibernate phát sự kiện (chỉ với entity bật trong `AUDIT_CONFIG`).
2. Sự kiện qua Kafka topic `dtnn.audit.entity-change`.
3. `AuditEventKafkaListener` ghi Mongo: `table_log` (mức bản ghi) + `column_log` (mức cột).
4. Màn này đọc `table_log` cho lưới, đọc thêm `column_log` khi mở chi tiết.

---

## 2. Quy tắc chung

- **Chỉ đọc.** Nhật ký là bản ghi đã xảy ra — không sửa, không xoá.
- **Luôn có khoảng ngày mặc định 7 ngày gần nhất** (`AUDIT_LOG_DEFAULT_RANGE_DAYS = 7`) khi mở màn và khi bấm *Đặt lại*. Lý do (chú thích code): collection log lớn, không lọc là quét cả collection.
- Ngày gửi lên backend là `LocalDateTime`: *Từ ngày* ghép `T00:00:00`, *Đến ngày* ghép `T23:59:59` (backend lọc `gte` / `lte`, nên trọn cả ngày cuối).
- Ô chữ được cắt khoảng trắng 2 đầu + gộp khoảng trắng giữa; rỗng thì **không gửi** điều kiện đó.
- Ô *Tìm nhanh* và nút *Tìm kiếm* của khối lọc nâng cao **dùng chung một hàm** — tìm nhanh vẫn giữ nguyên các điều kiện đang có ở khối lọc nâng cao (kể cả khoảng ngày).
- Đổi điều kiện lọc / đổi sắp xếp → **về trang 1**.
- Không kiểm quyền chức năng ở FE. Chú thích backend: route `/log/**` **phải được siết ở gateway**, chỉ mở cho nhóm quản trị (log chứa giá trị cũ/mới, có thể nhạy cảm).

---

## 3. Màn hình danh sách

Bố cục 1 card: **Tiêu đề** *Lịch sử thay đổi dữ liệu* + ô tìm nhanh + nút *Lọc nâng cao* (cùng hàng) → **khối lọc nâng cao** (mở sẵn) → đường kẻ → **lưới** → **phân trang**. Không có nút *Thêm mới*.

### 3.1 Tìm nhanh (trên header)

| Trường | Loại | Mặc định | Mô tả |
| --- | --- | --- | --- |
| Tên bảng | Ô tìm kiếm (có nút xoá nhanh) | Rỗng | Gợi ý *"Nhập tên bảng, ví dụ AP_DOMAIN"*. Bấm Enter / icon kính lúp, hoặc bấm xoá nhanh → tìm ngay. **Không tự tìm khi gõ.** Backend đổi **HOA** rồi so **khớp chính xác** tên bảng vật lý (`AP_DOMAIN` ✓, `ap_domain` ✓, `AP_DOM` ✗). |

### 3.2 Lọc nâng cao

Nút **Lọc nâng cao** / **Ẩn lọc nâng cao** (icon phễu) bật/tắt khối này. **Mở sẵn** khi vào màn.

| Trường | Loại | Mặc định | Mô tả |
| --- | --- | --- | --- |
| Loại thao tác | SelectInput (xoá được) | Trống = *Tất cả* | 3 giá trị cố định: **Thêm mới** (`INSERT`) · **Cập nhật** (`UPDATE`) · **Xoá** (`DELETE`). Khớp chính xác. |
| Người thực hiện | TextInput | Rỗng | Backend khớp **CHỨA**, không phân biệt hoa/thường (regex, ký tự đặc biệt được escape). |
| Mã dòng | TextInput | Rỗng | Khoá chính của bản ghi bị đổi (`rowId`). Khớp **chính xác**. |
| Từ ngày | Date (`dd/mm/yyyy` theo trình duyệt) | Hôm nay − 7 ngày | Lọc `actionDate >= ngày 00:00:00`. |
| Đến ngày | Date | Hôm nay | Lọc `actionDate <= ngày 23:59:59`. |

### 3.3 Nút

| \# | Nút | Mô tả |
| --- | --- | --- |
| 1 | Lọc nâng cao / Ẩn lọc nâng cao | Ẩn/hiện khối §3.2. Ẩn khối **không xoá** giá trị đang nhập — vẫn được gửi khi tìm. |
| 2 | Đặt lại *(icon replay)* | Xoá ô tìm nhanh + mọi ô lọc, điền lại khoảng **7 ngày**, về trang 1, sắp mặc định, tải lại lưới. Không đóng khối lọc nâng cao. |
| 3 | Tìm kiếm | Áp dụng tìm nhanh + lọc nâng cao, về trang 1. Enter trong ô lọc cũng kích hoạt. |

### 3.4 Lưới

Mặc định sắp theo **Thời điểm giảm dần** (mới nhất trước).

| \# | Cột | Nguồn (`table_log`) | Căn | Mô tả |
| --- | --- | --- | --- | --- |
| 1 | STT | — | — | Cột thứ tự của `cdtnn-table` (`isShowOrder`). |
| 2 | Bảng dữ liệu | `tableName` | Trái | Tên bảng vật lý, chữ HOA. Có biểu tượng sắp xếp. |
| 3 | Mã dòng | `rowId` | Trái | Khoá chính bản ghi bị đổi. Cố ý **không** cho sắp xếp. |
| 4 | Loại thao tác | `actionType` | Giữa | Badge: **Thêm mới** · **Cập nhật** (cùng màu `active`) · **Xoá** (màu `disabled`). Giá trị lạ → hiện nguyên mã, badge `disabled`. Có biểu tượng sắp xếp. |
| 5 | Người thực hiện | `userId` | Trái | Có biểu tượng sắp xếp. |
| 6 | Thời điểm | `actionDate` | Giữa | `dd/MM/yyyy HH:mm:ss`, không cắt `…`, không xuống dòng. Có biểu tượng sắp xếp. |
| 7 | Thao tác | — | — | Ghim mép phải. Chỉ có **Xem** (icon mắt) → mở popup §4. |

Lưới rỗng: *"Không có dữ liệu"*.

### 3.5 Phân trang

Mặc định **10 dòng/trang**; chọn 5 / 10 / 20 / 50 / 100. Gửi `page` 1-based lên backend.

---

## 4. Popup Chi tiết thay đổi dữ liệu

Rộng 900px. Tiêu đề *"Chi tiết thay đổi dữ liệu"*, nút **×** ở góc và nút **Đóng** ở chân popup.

Gọi `GET /audit-log/{id}/detail` (`{id}` = `table_log._id`) **mỗi lần bấm Xem**.

### 4.1 Thông tin lượt thay đổi (lưới 2 cột)

| Nhãn | Nguồn | Ghi chú |
| --- | --- | --- |
| Bảng dữ liệu | `tableName` | |
| Mã dòng | `rowId` | |
| Loại thao tác | `actionType` | Hiện **mã thô** (`INSERT` / `UPDATE` / `DELETE`), không dịch như ở lưới. |
| Người thực hiện | `userId` | |
| Thời điểm | `actionDate` | `dd/MM/yyyy HH:mm:ss`. |

### 4.2 Bảng diff từng cột

| Cột | Nguồn (`column_log`) | Mô tả |
| --- | --- | --- |
| Cột | `columnName` | Tên cột DB (chữ HOA, theo contract `schemaVersion=2`). |
| Giá trị cũ | `oldValue` | Chữ xám. `null` / rỗng hiện **—**. Giữ xuống dòng, cắt từ khi quá dài. |
| Giá trị mới | `newValue` | Như trên. |

- Không có dòng diff nào → *"Không có dữ liệu"*. Chú thích backend: có thể rỗng khi consumer chưa ghi xong `column_log`.
- Thứ tự dòng diff: theo thứ tự Mongo trả về, **không sắp xếp** ở cả FE lẫn backend.
- Bảng cuộn ngang trong khung riêng (rộng tối thiểu 640px), không làm trang cuộn ngang.

---

## 5. Kiểm tra dữ liệu và thông báo

| \# | Tình huống | Hành vi |
| --- | --- | --- |
| 1 | Không có kết quả | Lưới hiện *"Không có dữ liệu"*. |
| 2 | *Từ ngày* > *Đến ngày* | **Không kiểm ở FE**, vẫn gửi đi → backend trả rỗng. |
| 3 | Xoá trống cả 2 ô ngày rồi tìm | **Không chặn** — gửi đi không có khoảng ngày, backend quét toàn bộ `table_log`. |
| 4 | `id` không tồn tại khi mở chi tiết | Backend ném `NotFoundException` (khoá message `auditLog.notFound`); hiển thị qua interceptor lỗi chung, popup không mở. |
| 5 | Lỗi từ backend | Hiển thị qua interceptor lỗi chung của app; lưới tắt trạng thái tải. Màn không có xử lý riêng. |

---

## 6. Lệch FE ↔ backend / điểm cần soát

Đọc từ code, **chưa chạy thật** để xác nhận.

| \# | Nội dung | FE | Backend | Đề xuất |
| --- | --- | --- | --- | --- |
| 1 | Sắp xếp theo cột | 4 cột có biểu tượng sắp xếp, gửi `sorts` trong body | `AuditLogQueryServiceImpl` **bỏ qua `sorts`**, luôn sắp cứng `actionDate DESC` | Bấm tiêu đề cột **không đổi thứ tự**. Sửa backend đọc `request.getSorts()`, hoặc bỏ `isShowSort` ở FE. |
| 2 | Khoá phụ khi trùng thời điểm | Gửi tie-break `id DESC` | Không dùng (do #1) | `actionDate` trùng giây → lật trang có thể trùng/thiếu dòng. Đi cùng cách sửa #1. |
| 3 | Index | Chú thích FE: tên bảng "có index" | Document `TableLog` chỉ khai `@Indexed` cho `moduleLogId` | **[CẦN XÁC NHẬN]** index trên `tableName` / `actionDate` có được tạo ngoài code (script Mongo) không. |
| 4 | Nhãn Loại thao tác ở popup | Mã thô `INSERT` | — | Dùng lại `AUDIT_ACTION_META` như ở lưới cho thống nhất. |
| 5 | Màu badge | *Thêm mới* và *Cập nhật* cùng màu | — | [Inference] Khó phân biệt bằng mắt; cân nhắc màu riêng cho từng loại. |
| 6 | Kiểm khoảng ngày | Không kiểm *Từ > Đến*, không chặn bỏ trống | — | Thêm kiểm *Từ ≤ Đến* và bắt buộc ít nhất 1 mốc ngày (đúng ý chú thích "không quét cả collection"). |
| 7 | Phân quyền | Chỉ `tokenGuard` | `require-authentication: false` ở service nghiệp vụ (chú thích controller) | **[CẦN XÁC NHẬN]** gateway đã siết `/log/**` cho nhóm quản trị chưa. |

---

## 7. Tiêu chí chấp nhận

- Vào app log (hoặc menu *Tra cứu log › Lịch sử thay đổi dữ liệu*) → mở `/audit-log`, tiêu đề *Lịch sử thay đổi dữ liệu*.
- Mở màn: khối lọc nâng cao đang mở, *Từ ngày* = hôm nay − 7, *Đến ngày* = hôm nay; lưới chỉ có dòng trong khoảng đó, mới nhất ở trên.
- Gõ `ap_domain` vào ô tìm nhanh → Enter → chỉ còn dòng có Bảng dữ liệu = `AP_DOMAIN`. Gõ `AP_DOM` → không có dòng nào.
- Chọn Loại thao tác *Xoá* → chỉ còn badge *Xoá*.
- Người thực hiện nhập một phần tên (khác hoa/thường) → vẫn ra dòng của người đó.
- Chọn *Đến ngày* = hôm nay → có cả thay đổi xảy ra lúc 23:xx hôm nay.
- *Đặt lại* → mọi ô trống, khoảng ngày về 7 ngày, trang 1.
- Lưới đúng thứ tự cột: STT · Bảng dữ liệu · Mã dòng · Loại thao tác · Người thực hiện · Thời điểm · Thao tác.
- Bấm Xem → popup có 5 thông tin + bảng *Cột / Giá trị cũ / Giá trị mới*; giá trị null hiện **—**.
- Thêm mới 1 bản ghi ở màn nghiệp vụ (entity đã bật audit) → dòng *Thêm mới* xuất hiện; popup chi tiết: Giá trị cũ toàn **—**.
- Phân trang đổi 20 dòng/trang → lưới tải lại, về trang 1.
- [Inference] Bấm tiêu đề cột *Thời điểm* để đổi chiều sắp xếp → thứ tự **không đổi** (lệch §6 #1). Dùng làm ca kiểm thử hồi quy sau khi sửa.
