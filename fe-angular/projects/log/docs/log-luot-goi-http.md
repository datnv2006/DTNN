# Log lượt gọi HTTP

> Màn **tra cứu, chỉ đọc** log từng lượt gọi HTTP của các service backend, **cả 2 chiều**: request đi **vào** service (`SERVER`) và service **gọi ra** hệ thống khác (`CLIENT`). Dùng để dò lỗi, tìm lượt gọi chậm và xem trọn vết một request nghiệp vụ. Không có Thêm / Sửa / Xoá.

| | |
| --- | --- |
| App | `fe-angular/projects/log` (app Tra cứu log, deploy cổng riêng) |
| Menu | *Tra cứu log › Log lượt gọi HTTP* |
| Mã nguồn | `projects/log/src/app/features/http-log/` |
| Route | `/http-log` (chỉ có `tokenGuard` — đăng nhập là vào được) |
| Engine | `HttpLogListComponent` (`pages/http-log-list`) · popup `HttpLogDetailDialogComponent` · điều phối `HttpLogFacade` |
| API | log-service `/log/api/http-exchange-log/…` — `POST search` · `GET {id}` (khai ở `core/api.log.const.ts`) |
| Backend | `library/fis-logging-processor` — `HttpExchangeLogController` + `HttpExchangeLogServiceImpl` (bật bằng `logging.processor.api.enabled=true`) |
| Nguồn dữ liệu | MongoDB `http_exchange_log`. **Không có bảng Oracle.** |

---

## 1. Mục đích

Cho quản trị viên / đội vận hành trả lời được:

- Lượt gọi nào lỗi (HTTP ≥ 400, hoặc gọi ra ngoài thất bại)?
- Lượt gọi nào chậm hơn ngưỡng?
- Một request nghiệp vụ đã gọi tiếp sang những đâu, mỗi chặng mất bao lâu, gửi/nhận gì?

Đường đi dữ liệu (theo chú thích trong `api.log.const.ts` và `HttpExchangeLog`):

1. Logbook ở mỗi service bắt lượt gọi vào/ra.
2. Bản tin qua Kafka topic `dtnn.log.http-exchange`.
3. `HttpLogKafkaListener` ghi Mongo `http_exchange_log` — **1 document = 1 lượt gọi**, chứa cả chiều gửi lẫn chiều nhận; khoá `_id` = `correlationId` của Logbook.

**Hai mã cần phân biệt:**

| Mã | Ý nghĩa | Duy nhất? |
| --- | --- | --- |
| `id` | Mã của **một lượt gọi** (`correlationId`) | Có |
| `requestId` (*Mã request*) | Mã của **một request nghiệp vụ**: 1 lượt gọi vào + N lượt gọi ra do nó sinh ra | **Không** — dùng để nối trọn vết |

---

## 2. Quy tắc chung

- **Chỉ đọc.**
- **Luôn có khoảng thời gian mặc định** khi mở màn và khi bấm *Đặt lại*: *Từ* = **00:00:00 hôm qua**, *Đến* = **23:59:59 hôm nay** (`HTTP_LOG_DEFAULT_RANGE_DAYS = 1`). Lý do (chú thích code): collection rất lớn — đo DEV 08/09/2026 là 417.457 document.
- Thời gian gửi lên backend dạng `yyyy-MM-ddTHH:mm:ss` **không có `Z`** (giờ địa phương); cả 2 mốc đều **bao gồm** (`gte` / `lte`).
- Ô chữ được cắt khoảng trắng 2 đầu + gộp khoảng trắng giữa; rỗng thì **không gửi** điều kiện đó.
- Ô *Tìm nhanh* và nút *Tìm kiếm* **dùng chung một hàm** — tìm nhanh vẫn giữ các điều kiện của khối lọc nâng cao (kể cả khoảng thời gian).
- Đổi điều kiện lọc / đổi sắp xếp → **về trang 1**.
- API danh sách **không trả headers/body** (nặng + chứa `Authorization` và dữ liệu nghiệp vụ). Chỉ popup chi tiết mới gọi API lấy đủ.
- Không kiểm quyền chức năng ở FE. Chú thích backend: route `/log/**` **phải được siết ở gateway**, chỉ mở cho nhóm quản trị.

---

## 3. Màn hình danh sách

Bố cục 1 card: **Tiêu đề** *Log lượt gọi HTTP* + ô tìm nhanh + nút *Lọc nâng cao* (cùng hàng) → **khối lọc nâng cao** (mở sẵn, lưới 5 cột × 2 hàng) → đường kẻ → **lưới** → **phân trang**. Không có nút *Thêm mới*.

### 3.1 Tìm nhanh (trên header)

| Trường | Loại | Mặc định | Mô tả |
| --- | --- | --- | --- |
| Đường dẫn | Ô tìm kiếm (có nút xoá nhanh) | Rỗng | Gợi ý *"Nhập một phần đường dẫn, VD: plan"*. Bấm Enter / icon kính lúp, hoặc bấm xoá nhanh → tìm ngay. **Không tự tìm khi gõ.** Backend khớp **CHỨA**, không phân biệt hoa/thường, trên `path` (không gồm query string): `plan` khớp `/api/plan/search`. |

### 3.2 Lọc nâng cao

Nút **Lọc nâng cao** / **Ẩn lọc nâng cao** (icon phễu) bật/tắt khối này. **Mở sẵn** khi vào màn. Thứ tự ô:

| \# | Trường | Loại | Mặc định | Mô tả |
| --- | --- | --- | --- | --- |
| 1 | Từ thời điểm | Ngày-giờ (tới giây) | 00:00:00 hôm qua | `startedAt >= …` |
| 2 | Đến thời điểm | Ngày-giờ (tới giây) | 23:59:59 hôm nay | `startedAt <= …` |
| 3 | Service | TextInput | Rỗng | Gợi ý *"VD: import-service"*. Tên service ghi log (`appName`), khớp **chính xác, phân biệt hoa/thường**. |
| 4 | Chiều gọi | SelectInput (xoá được) | Trống = *Tất cả* | **Gọi vào** (`SERVER`) · **Gọi ra** (`CLIENT`). |
| 5 | Method | SelectInput (xoá được) | Trống = *Tất cả* | `GET` · `POST` · `PUT` · `PATCH` · `DELETE`. Khớp chính xác, không phân biệt hoa/thường. |
| 6 | HTTP status | Số | Rỗng | Gợi ý *"VD: 500"*. Khớp **chính xác** một mã. |
| 7 | Chỉ lượt lỗi | SelectInput (xoá được) | Trống = *Tất cả* | **Chỉ 1 lựa chọn**: *"Chỉ lượt lỗi (>= 400)"*. Backend lấy lượt có `status >= 400` **HOẶC** có `error`. Bỏ chọn = không lọc (FE cố ý không bao giờ gửi `false`, vì `false` nghĩa là "chỉ lấy lượt KHÔNG lỗi"). |
| 8 | Thời gian xử lý | SelectInput (xoá được) | Trống = *Tất cả* | `> 500ms` · `> 1s` · `> 3s` · `> 10s` → backend lọc `durationMs >=` ngưỡng tương ứng (500 / 1000 / 3000 / 10000). |
| 9 | Host | TextInput | Rỗng | Khớp **chính xác**. Lượt *Gọi vào* = host được gọi; lượt *Gọi ra* = host đích bên ngoài. |
| 10 | Mã request | TextInput | Rỗng | Gợi ý *"Dán mã request để xem trọn vết"*. Khớp **chính xác**. |

Backend còn nhận lọc `port` nhưng màn **không có ô** cho trường này.

### 3.3 Nút

| \# | Nút | Mô tả |
| --- | --- | --- |
| 1 | Lọc nâng cao / Ẩn lọc nâng cao | Ẩn/hiện khối §3.2. Ẩn khối **không xoá** giá trị đang nhập — vẫn được gửi khi tìm. |
| 2 | Đặt lại *(icon replay)* | Xoá ô tìm nhanh + mọi ô lọc, điền lại khoảng thời gian mặc định, về trang 1, sắp mặc định (*Bắt đầu* giảm dần), tải lại lưới. Không đóng khối lọc nâng cao. |
| 3 | Tìm kiếm | Áp dụng tìm nhanh + lọc nâng cao, về trang 1. Enter trong ô lọc cũng kích hoạt. |

### 3.4 Lưới

Mặc định sắp theo **Bắt đầu giảm dần** (mới nhất trước), khoá phụ `id` giảm dần.

| \# | Cột | Nguồn | Căn | Sắp xếp | Mô tả |
| --- | --- | --- | --- | --- | --- |
| 1 | STT | — | — | — | Cột thứ tự (`isShowOrder`). |
| 2 | Chiều gọi | `origin` | Giữa | Có | Badge **Gọi vào** (màu `active`) · **Gọi ra** (màu `blue`). Giá trị lạ → hiện nguyên mã, màu `disabled`. |
| 3 | Service | `appName` | Trái | Có | |
| 4 | Method | `method` | Giữa | — | |
| 5 | Đường dẫn | `path` | Trái | — | Cột rộng nhất (320px). Chỉ `path`, **không** kèm host/query. |
| 6 | HTTP status | `status` | Giữa | Có | Badge số: **≥ 400 → màu `danger`** (đỏ); < 400 → `active`; rỗng (chưa có response — timeout / lỗi mạng) → **—** màu `disabled`. |
| 7 | Thời gian | `durationMs` | Phải | Có | `<n> ms`; rỗng → **—**. |
| 8 | Người dùng | `username` | Trái | — | |
| 9 | Mã request | `requestId` | Trái | — | |
| 10 | Bắt đầu | `startedAt` | Giữa | Có | `dd/MM/yyyy HH:mm:ss`, không cắt `…`, không xuống dòng. |
| 11 | Thao tác | — | — | — | Ghim mép phải. **Xem** (icon mắt) → popup §4 · **Xem trọn vết theo mã request** (icon sơ đồ, hiện thẳng, có tooltip) → §3.6. Dòng không có `requestId` → nút trọn vết **bị khoá**. |

Chỉ cho sắp xếp cột có index Mongo; *Đường dẫn* và *Mã request* cố ý không sắp xếp (chú thích code: bấm vào là quét cả collection). Lưới rỗng: *"Không có dữ liệu"*.

### 3.5 Phân trang

Mặc định **10 dòng/trang**; chọn 5 / 10 / 20 / 50 / 100. Gửi `page` 1-based lên backend.

### 3.6 Xem trọn vết theo mã request

Bấm nút trọn vết ở một dòng:

1. Xoá ô tìm nhanh và **mọi** ô lọc, chỉ điền *Mã request* = mã của dòng đó.
2. **Xoá luôn khoảng thời gian** — lượt gọi ra có thể rơi sang ngoài khoảng đang chọn.
3. Mở khối lọc nâng cao (nếu đang ẩn) để người dùng thấy đang lọc theo gì.
4. Sắp **Bắt đầu tăng dần** (đọc theo trình tự xảy ra), về trang 1, tải lại.

Kết quả: 1 dòng *Gọi vào* + các dòng *Gọi ra* của cùng request.

---

## 4. Popup Chi tiết lượt gọi HTTP

Rộng 1100px. Tiêu đề *"Chi tiết lượt gọi HTTP"*, nút **×** ở góc và nút **Đóng** ở chân popup.

Gọi `GET /http-exchange-log/{id}` (`{id}` = `correlationId`) **mỗi lần bấm Xem**.

### 4.1 Thông tin lượt gọi (lưới 2 cột)

| Nhãn | Nguồn | Ghi chú |
| --- | --- | --- |
| Đường gọi | `method` + `scheme://host:port` + `path` + `?query` | Dòng đầu, chiếm 2 cột. Dựng lại URL đầy đủ. |
| Chiều gọi | `origin` | Hiện **mã thô** `SERVER` / `CLIENT`, không dịch như ở lưới. |
| HTTP status | `status` | Số thô, không badge. |
| Service | `appName` | |
| Thời gian | `durationMs` | `<n> ms`. |
| Người dùng | `username` | |
| IP người gọi | `remoteAddr` | Lượt *Gọi vào*: IP gọi vào service. Lượt *Gọi ra*: IP của request **gốc** sinh ra lượt này — **không phải** IP đích (chú thích entity). |
| Máy ghi log | `hostName (hostIp)` | Máy chủ chạy service ghi log. |
| Service đích | `targetService` | Chỉ có nghĩa với lượt *Gọi ra*. |
| Bắt đầu | `startedAt` | `dd/MM/yyyy HH:mm:ss`. |
| Kết thúc | `endedAt` | `dd/MM/yyyy HH:mm:ss`. |
| Mã request | `requestId` | Chiếm 2 cột. |

Trường rỗng/thiếu hiện **—** (backend bỏ hẳn field null khỏi JSON).

### 4.2 Khối Lỗi

Chỉ hiện khi có `error` (lỗi khi gọi ra ngoài): khung nền đỏ, tiêu đề *"Lỗi"*, nội dung chữ đơn cách, giữ xuống dòng. Đặt **trên** các tab nội dung.

### 4.3 Nội dung gửi / nhận (4 tab)

| Tab | Nguồn |
| --- | --- |
| Header gửi | `requestHeaders` |
| **Body gửi** *(mở mặc định)* | `requestBody` |
| Header nhận | `responseHeaders` |
| Body nhận | `responseBody` |

- Nội dung là JSON hợp lệ → **định dạng lại** (thụt 2 khoảng trắng); không phải JSON → hiện nguyên văn.
- Hiện bằng **chữ thuần** (không dựng HTML từ nội dung — chống XSS), khung cao tối đa 420px, cuộn trong khung.
- Rỗng → *"Không có nội dung (lượt gọi không có body, hoặc body đã bị cắt theo ngưỡng cấu hình)"*.
- [Inference] Body dài có thể **đã bị cắt** ở phía ghi log (ngưỡng `logging.http.max-body-chars`) — khi đó JSON hỏng và hiện nguyên văn là bình thường.
- ⚠️ *Header gửi* hiện **nguyên** header `Authorization` (token). Đây là lý do route phải giới hạn cho quản trị.

---

## 5. Kiểm tra dữ liệu và thông báo

| \# | Tình huống | Hành vi |
| --- | --- | --- |
| 1 | Không có kết quả | Lưới hiện *"Không có dữ liệu"*. |
| 2 | *Từ thời điểm* > *Đến thời điểm* | **Không kiểm ở FE**, vẫn gửi đi → backend trả rỗng. |
| 3 | Xoá trống cả 2 mốc thời gian rồi tìm | **Không chặn** — backend quét toàn bộ collection. |
| 4 | Bấm trọn vết ở dòng không có `requestId` | Nút bị khoá; nếu lọt qua thì hàm cũng bỏ qua, không gọi API. |
| 5 | `id` không tồn tại khi mở chi tiết | Backend ném `NotFoundException("HttpExchangeLog", "id", …)`; hiển thị qua interceptor lỗi chung, popup không mở. |
| 6 | Lỗi từ backend | Hiển thị qua interceptor lỗi chung của app; lưới tắt trạng thái tải. Màn không có xử lý riêng. |

---

## 6. Lệch FE ↔ backend / điểm cần soát

Đọc từ code, **chưa chạy thật** để xác nhận.

| \# | Nội dung | Hiện trạng | Đề xuất |
| --- | --- | --- | --- |
| 1 | Sắp xếp sau *Xem trọn vết* | Trọn vết đặt sắp **Bắt đầu tăng dần** và giữ nguyên cho các lần *Tìm kiếm* sau; chỉ *Đặt lại* mới trả về giảm dần | **[CẦN XÁC NHẬN]** có muốn tìm kiếm thường quay lại "mới nhất trước" không. |
| 2 | Dán *Mã request* bằng tay | Vẫn giữ khoảng thời gian đang chọn → có thể **thiếu** lượt gọi ra rơi ngoài khoảng; khác với nút trọn vết (xoá khoảng thời gian) | Gợi ý trong ô nói "xem trọn vết" nhưng hành vi không giống nút trọn vết. Cân nhắc tự bỏ khoảng thời gian khi có Mã request. |
| 3 | Nhãn *Chỉ lượt lỗi (>= 400)* | Backend lấy cả lượt có `error` dù `status` rỗng / < 400 | Sửa nhãn cho đúng (vd *"Chỉ lượt lỗi (≥ 400 hoặc lỗi kết nối)"*). |
| 4 | Nhãn ngưỡng chậm `> 500ms` | Backend lọc `>=` | Lệch biên 1 giá trị; ghi nhận. |
| 5 | Lượt *Gọi ra* lỗi kết nối | Lưới có `hasError` nhưng **không hiển thị**; status rỗng → badge **—** xám, không có dấu hiệu lỗi | Thêm dấu hiệu lỗi (vd badge đỏ khi `hasError`). |
| 6 | Sắp xếp mặc định | FE luôn gửi `startedAt DESC, id DESC`; backend chỉ dùng mặc định `startedAt DESC, requestId ASC` (khớp index `ix_http_time_request`) khi **không** có `sorts` | [Inference] Khoá phụ `id` không nằm trong index nào → Mongo có thể phải sắp trong bộ nhớ. **[CẦN XÁC NHẬN]** bằng `explain()` trên DEV. |
| 7 | Nhãn ở popup | *Chiều gọi* hiện `SERVER`/`CLIENT` thô | Dùng lại nhãn *Gọi vào / Gọi ra* như ở lưới. |
| 8 | Ví dụ ở ô *Service* | `VD: import-service` | [Inference] Có thể đã cũ sau đợt đổi tên service 29/09; kiểm tên `appName` thật trên DEV. |
| 9 | Kiểm khoảng thời gian | Không kiểm *Từ > Đến*, không chặn bỏ trống | Thêm kiểm *Từ ≤ Đến* và bắt buộc ít nhất 1 mốc. |
| 10 | Phân quyền | Chỉ `tokenGuard`; popup lộ `Authorization` + body nghiệp vụ | **[CẦN XÁC NHẬN]** gateway đã siết `/log/**` cho nhóm quản trị chưa. |

---

## 7. Tiêu chí chấp nhận

- Menu *Tra cứu log › Log lượt gọi HTTP* mở `/http-log`, tiêu đề *Log lượt gọi HTTP*.
- Mở màn: khối lọc nâng cao đang mở, *Từ thời điểm* = 00:00:00 hôm qua, *Đến thời điểm* = 23:59:59 hôm nay; lưới mới nhất ở trên.
- Gõ `PLAN` vào ô tìm nhanh → Enter → chỉ còn dòng có đường dẫn chứa `plan` (không phân biệt hoa/thường).
- Chọn *Chỉ lượt lỗi* → mọi dòng có status ≥ 400, hoặc là lượt *Gọi ra* có lỗi.
- Chọn *Thời gian xử lý* `> 3s` → mọi dòng có Thời gian ≥ 3000 ms.
- Chọn *Chiều gọi* = *Gọi ra* → chỉ còn badge *Gọi ra*.
- Status ≥ 400 hiện badge đỏ; status rỗng hiện **—**.
- Bấm tiêu đề cột *Thời gian* → lưới sắp theo thời gian xử lý, về trang 1.
- Bấm *Xem trọn vết* ở một dòng có Mã request → ô *Mã request* được điền, 2 ô thời gian trống, lưới gồm 1 *Gọi vào* + các *Gọi ra* cùng mã, sắp theo thời gian tăng dần.
- Dòng không có Mã request → nút trọn vết bị khoá.
- Bấm *Xem* → popup có URL đầy đủ, 4 tab, tab *Body gửi* mở sẵn; body JSON được định dạng thụt lề.
- Lượt gọi ra lỗi → popup có khung đỏ *Lỗi*.
- *Đặt lại* → mọi ô trống, khoảng thời gian về mặc định, sắp *Bắt đầu* giảm dần, trang 1.
