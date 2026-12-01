import moment from 'moment';

/**
 * Định dạng ngày dùng CHUNG toàn app (Rule/frontend-angular.md §11.2).
 *
 * **Hai bộ định dạng KHÁC NHAU — đây là chỗ dễ lẫn nhất:**
 *
 * | | Định dạng | Nguồn chốt |
 * |---|---|---|
 * | Truyền qua **API** | `yyyy-MM-dd` · RFC 3339 `2026-08-27T09:50:48+07:00` | Sheet chuẩn liên danh |
 * | **Hiển thị** cho người dùng | `dd/MM/yyyy` · `dd/MM/yyyy HH:mm:ss` | Quy định chung dòng 37 (STT 29) |
 *
 * Đổi 2026-08-27: trước đây API cũng dùng `dd/MM/yyyy`. Nay backend đã theo chuẩn liên danh nên
 * FE phải tự chuyển đổi ở **tầng service** (biên vào/ra), không rải trong component.
 *
 * Field ngày trong DTO vẫn khai kiểu `string` — giữ nguyên chuỗi backend trả về, chỉ đổi sang
 * `Date` khi cần đưa vào control lịch, và đổi sang chuỗi hiển thị khi đưa lên template.
 */

// ---- Định dạng API (backend) ----

/** Ngày thuần: `2026-08-27` */
export const API_DATE = 'YYYY-MM-DD';

/** Thời điểm RFC 3339 có offset: `2026-08-27T09:50:48+07:00` */
export const API_DATETIME = 'YYYY-MM-DDTHH:mm:ssZ';

// ---- Định dạng hiển thị ----

/** `27/08/2026` */
export const DISPLAY_DATE = 'DD/MM/YYYY';

/** `27/08/2026 09:50:48` */
export const DISPLAY_DATETIME = 'DD/MM/YYYY HH:mm:ss';

/** Cuối ngày — lọc "đến ngày" trên trường CÓ GIỜ phải gửi kèm, nếu không mất dữ liệu ngày cuối. */
export const END_OF_DAY = '23:59:59';

/**
 * Danh sách định dạng chấp nhận khi ĐỌC chuỗi ngày.
 *
 * Để cả định dạng hiển thị `dd/MM/yyyy` ở cuối danh sách vì giai đoạn chuyển tiếp còn dữ liệu cũ
 * và còn API của bên thứ ba chưa đổi; bỏ đi thì những chỗ đó lặng lẽ ra chuỗi rỗng.
 */
const PARSE_FORMATS: moment.MomentFormatSpecification = [
  moment.ISO_8601,
  API_DATETIME,
  API_DATE,
  DISPLAY_DATETIME,
  DISPLAY_DATE,
];

// ---- Gửi đi (Date → chuỗi API) ----

/** `Date` của control lịch → `2026-08-27` để gửi API. */
export const toApiDate = (value?: Date | null): string | null =>
  value ? moment(value).format(API_DATE) : null;

/** `Date` → `2026-08-27T09:50:48+07:00` (RFC 3339) để gửi API. */
export const toApiDateTime = (value?: Date | null): string | null =>
  value ? moment(value).format(API_DATETIME) : null;

/** Ghép `23:59:59` để lọc "đến ngày" trên trường có giờ, trả về chuỗi RFC 3339. */
export const toApiDateEndOfDay = (value?: Date | null): string | null => {
  if (!value) {
    return null;
  }
  return moment(value).endOf('day').millisecond(0).format(API_DATETIME);
};

// ---- Nhận về (chuỗi API → Date) ----

/**
 * Chuỗi ngày từ API → `Date` cho control lịch.
 *
 * Dùng moment ở chế độ strict; `new Date('25/08/2026')` cho kết quả sai hoặc `Invalid Date`
 * tùy trình duyệt nên **cấm** dùng.
 */
export const fromApiDate = (value?: string | null): Date | null => {
  if (!value) {
    return null;
  }
  const parsed = moment(value, PARSE_FORMATS, true);
  return parsed.isValid() ? parsed.toDate() : null;
};

/** Chuỗi thời điểm từ API → `Date`; nhận cả chuỗi chỉ có ngày. */
export const fromApiDateTime = (value?: string | null): Date | null => fromApiDate(value);

// ---- Hiển thị ----

/**
 * Chuỗi ngày bất kỳ do backend trả về → chuỗi hiển thị `dd/MM/yyyy`.
 *
 * Đây là hàm mà **template gọi**. Không dùng `API_DATE` cho việc hiển thị — người dùng sẽ thấy
 * `2026-08-27` thay vì `27/08/2026`.
 */
export const formatDate = (value?: string | null, withTime = false): string => {
  if (!value) {
    return '';
  }
  const parsed = moment(value, PARSE_FORMATS, true);
  if (!parsed.isValid()) {
    return '';
  }
  return parsed.format(withTime ? DISPLAY_DATETIME : DISPLAY_DATE);
};
