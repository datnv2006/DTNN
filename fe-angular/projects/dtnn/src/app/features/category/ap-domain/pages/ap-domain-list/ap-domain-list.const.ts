import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Định nghĩa cột bảng Danh mục dùng chung.
 *
 * Theo `Document/business/docs/nhap-hang/danh-muc/danh-muc-dung-chung.md` (§Bảng danh sách) và
 * Rule/frontend-angular.md:
 *  - §11.1 — cột **Thao tác** là cột CUỐI, `isFrozen` ghim mép phải, header `common.action`
 *    (cấm để rỗng, cấm icon bánh răng).
 *  - §11.4 — ký tự căn trái, **ngày và trạng thái căn giữa**.
 *  - §11.2 — ngày đi qua `dateTemplate` (`formatDate`), KHÔNG dùng cờ `isDateTimeField`
 *    (có trong type nhưng thư viện không xử lý).
 *
 * Cột STT không khai ở đây — bật bằng `props.isShowOrder = true` (§11.1).
 *
 * ## Bề rộng cột: chỉ khai `width`
 *
 * `width` là knob DUY NHẤT của màn. Không khai `minWidth` ở đây — việc biến `width` thành sàn
 * thật là trách nhiệm của `cdtnn-table`, không phải của từng màn tự nhớ khai 2 thuộc tính.
 *
 * ⚠️ **Đang chờ core**: bản `@cdtnn-core/ui@0.8.1` (build 2026-09-23 11:54) chưa làm việc đó,
 * nên tạm thời `width` ở đây **chưa có tác dụng** — cột bị bóp về bề rộng chữ ở tiêu đề.
 *
 * Lý do (đo bằng Chrome headless, repro `plans/reports/_do-width-vs-minwidth.html`): không chỗ
 * nào khai `table-layout` (cdtnn-table, primeng@21.1.9, @primeuix/styles@2.0.3 đều không) nên
 * bảng chạy `auto`; dưới `auto` thì `width` chỉ là **ưu tiên**, còn
 * `.cdtnn-cell--ellipsis { width: 0 }` kéo min-content của ô xuống ~0 nên trình duyệt bóp cột
 * thoải mái. Số đo: khai `width: 180px` ⇒ render **100.6px** và cắt chữ; thêm `min-width` ⇒
 * **213px**, hiện đủ.
 *
 * Bản vá core: `buildHeaderStyle()` / `buildCellStyle()` khai `width` thì phát kèm `min-width`
 * cùng giá trị. Khi bản đó về, file này **không phải sửa gì** — `width` tự có hiệu lực.
 *
 * ## `noEllipsis` cho 2 cột ngày
 *
 * Độc lập với chuyện bề rộng. `dd/MM/yyyy HH:mm:ss` mà bị `.cdtnn-cell--ellipsis` cắt thì ra
 * `23/09/2026…` — mất luôn phần giờ, đúng thứ người dùng cần đọc. `noEllipsis: true` tắt class
 * đó cho 2 cột ngày. Bù lại `white-space: nowrap` của class cũng mất theo, nên vẫn phải giữ
 * `ap-col-nowrap` (xem `.scss`) để ngày không rớt xuống 2 dòng.
 *
 * KHÔNG áp `noEllipsis` cho `name`/`value`/`createdBy`/`updatedBy`: `NAME`/`VALUE` là
 * `VARCHAR2(500)`, `CREATED_BY`/`UPDATED_BY` là `VARCHAR2(100)` — cho hiện đủ là bảng nở ngang
 * vô chừng. 4 cột đó để core cắt `...` kèm tooltip (core đọc tooltip từ **chữ đã render**, không
 * phải giá trị thô) và làm chỗ co giãn cho cả bảng.
 */

/** Đi cùng `white-space: nowrap` trong `ap-domain-list.component.scss`. */
const NOWRAP = 'ap-col-nowrap';

export const AP_DOMAIN_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'apDomain.column.type', field: 'type', isShowSort: true, width: '180px', index: 1 },
    { header: 'apDomain.column.code', field: 'code', isShowSort: true, width: '160px', index: 2 },
    { header: 'apDomain.column.name', field: 'name', isShowSort: true, width: '250px', index: 3 },
    { header: 'apDomain.column.value', field: 'value', isShowSort: true, width: '180px', index: 4 },
    {
      header: 'common.status',
      field: 'status',
      width: '140px',
      customTemplate: statusTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 5,
    },
    { header: 'common.createdBy', field: 'createdBy', width: '160px', index: 6 },
    {
      // 180px = `dd/MM/yyyy HH:mm:ss` ở Inter 16px + 32px padding ô
      // (`bodyCell.padding: 0.75rem 1rem`, 1rem = 16px vì html font-size 16px).
      header: 'common.createdDate',
      field: 'createdAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 7,
    },
    { header: 'common.updatedBy', field: 'updatedBy', width: '160px', index: 8 },
    {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 9,
    },
    {
      // Không khai `width`: bề rộng do core tự co theo số nút thật (tối thiểu = chữ tiêu đề); core bỏ qua width/minWidth của cột Thao tác.
      header: 'common.action',
      field: '',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 10,
    },
  ],
];
