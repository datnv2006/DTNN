export const AP_DOMAIN_REQUEST_ID = {
  SEARCH: 'AP_DOMAIN_SEARCH',
  CREATE: 'AP_DOMAIN_CREATE',
  UPDATE: 'AP_DOMAIN_UPDATE',
  DELETE: 'AP_DOMAIN_DELETE',
  BY_TYPE_ACTIVE: 'AP_DOMAIN_BY_TYPE_ACTIVE',
} as const;

/**
 * Nguồn cho dropdown **Trạng thái** ở vùng lọc nâng cao — chính `AP_DOMAIN` tự tra vào nó
 * (danh mục tự tham chiếu). **hanx chốt 2026-09-23: dùng `CATSTATUS`** (trước là `COMMON_STATUS`).
 *
 * ⚠️ DB DEV đang có **BA** danh mục trạng thái song song, `_sync_db.py` chỉ thêm chứ không xoá
 * nên cả ba còn nguyên. Đo lại 2026-09-23 **sau khi vá** trên `10.15.24.105/orcl`:
 *
 * | TYPE            | Hiệu lực | Hết hiệu lực | CODE   |
 * |-----------------|----------|--------------|--------|
 * | `CATSTATUS`     | VALUE=`1`| VALUE=`0`    | số     |  ← ĐANG DÙNG
 * | `COMMON_STATUS` | VALUE=`1`| VALUE=`0`    | chữ    |  ← QCVN-TCVN dùng
 * | `STATUS`        | VALUE=`1`| VALUE=`0`    | số     |
 *
 * Quy ước DB là `1 = hoạt động, 0 = không` (`database-design.md` §6.2 · `CHECK STATUS IN (0,1)`).
 *
 * **ĐÃ VÁ 2026-09-23** — trước đó `CATSTATUS` bị **đảo tên**: `CODE='0'` mang tên *Hiệu lực*.
 * Hệ quả: chọn *Hiệu lực* ở bộ lọc gửi `status=0`, trả về đúng những bản ghi ĐÃ HẾT hiệu lực,
 * trong khi badge cột Trạng thái vẫn đọc `1 = Hiệu lực` — hai bên nói ngược nhau và **không có
 * gì báo lỗi**. Nguồn sai là DB chứ không phải sheet: sheet PB8 vẫn ghi đúng `Mã 1 = Hiệu lực`,
 * DB được seed từ một bản sheet cũ hơn rồi không nạp lại. Vá bằng
 * `Document/database/fix-ap-domain-catstatus-dao-ten.py` (chỉ đổi `NAME`, giữ `CODE`/`VALUE`).
 *
 * Xem thêm: chốt review DB 22/09 quy định `AP_DOMAIN.TYPE` = TÊN CỘT, theo đó `CATSTATUS` được
 * đổi thành `STATUS`. Quyết định dùng `CATSTATUS` ở đây đi ngược chốt đó — cố ý, hanx quyết.
 */
export const AP_DOMAIN_COMMON_STATUS_TYPE = 'CATSTATUS';

/** `AP_DOMAIN.STATUS NUMBER(1)` — 1 = Hiệu lực, 0 = Hết hiệu lực (database-design.md §6.2). */
export const AP_DOMAIN_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

export const AP_DOMAIN_DEFAULT_PAGE_SIZE = 10;

/**
 * Bộ tuỳ chọn số bản ghi/trang — **hanx chốt 2026-09-23: chỉ 10 / 20 / 50**.
 *
 * ⚠️ LỆCH `Rule/frontend-angular.md` §11.6, và lệch có chủ ý:
 * §11.6 ghi *"**Bắt buộc** page size mặc định 10, tuỳ chọn 5 / 10 / 20 / 50 / 100 (mẫu
 * `AP_DOMAIN_PAGE_SIZE_OPTIONS` — nhân bản, đừng tự chế bộ khác)"*, tức hằng NÀY đang được
 * Rule nêu đích danh làm **bản mẫu** cho 9 màn khác chép theo. Đổi ở đây mà không sửa §11.6 thì
 * Rule tự mâu thuẫn với chính file nó trỏ tới.
 *
 * Mốc **100** bị bỏ: §11.6 dựng nó để người dùng tăng số bản ghi/trang khi cần sắp xếp trên tập
 * lớn (sắp xếp chạy trên server theo trang). Bỏ đi thì tập > 50 bản ghi phải lật trang để xem.
 *
 * Mặc định vẫn 10 (`AP_DOMAIN_DEFAULT_PAGE_SIZE`) nên vẫn nằm trong danh sách — bỏ 10 đi là
 * dropdown mở ra không khớp giá trị nào.
 */
export const AP_DOMAIN_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/**
 * Sắp xếp mặc định gửi lên server (Rule §11.6).
 *
 * `createdAt DESC` là bắt buộc — nó quyết định bản ghi nào rơi vào trang 1. Kèm `id DESC` làm
 * khoá phụ vì `CREATED_AT` là `DATE` của Oracle, chỉ tới GIÂY: nhiều bản ghi tạo cùng giây sẽ
 * đảo thứ tự giữa các lần gọi, gây trùng/thiếu dòng khi lật trang.
 */
export const AP_DOMAIN_DEFAULT_SORT = {
  sortField: 'createdAt',
  sortDirection: 'DESC',
} as const;

/** Khoá phụ, luôn đi kèm sort mặc định. */
export const AP_DOMAIN_TIE_BREAK_SORT = {
  field: 'id',
  direction: 'DESC',
} as const;

/**
 * `maxLength` lấy đúng độ dài cột DB (Rule §11.4 · `Document/database/database-design.md` §6.2):
 * `TYPE VARCHAR2(100)` · `CODE VARCHAR2(100)` · `NAME VARCHAR2(500)` · `VALUE VARCHAR2(500)` ·
 * `DESCRIPTION VARCHAR2(500)`.
 */
export const AP_DOMAIN_MAX_LENGTH = {
  TYPE: 100,
  CODE: 100,
  NAME: 500,
  VALUE: 500,
  DESCRIPTION: 500,
} as const;
