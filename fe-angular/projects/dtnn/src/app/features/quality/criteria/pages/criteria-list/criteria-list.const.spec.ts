import type { TemplateRef } from '@angular/core';
import { QUALITY_CRITERIA_ITEM_COLUMNS } from './criteria-list.const';

/**
 * Cột bảng "DANH SÁCH CHỈ TIÊU" (md 21/10, màn Yêu cầu về chất lượng hàng): STT · Loại chỉ tiêu · Mã chỉ tiêu · Tên chỉ
 * tiêu · Yêu cầu · Đơn vị tính · Thao tác. "Tiêu chuẩn áp dụng" chỉ nhập ở popup, KHÔNG hiển thị thành cột.
 */
describe('QUALITY_CRITERIA_ITEM_COLUMNS', () => {
  const action = {} as TemplateRef<unknown>;
  const fields = (warehouseScope: boolean, readOnly = false): string[] =>
    QUALITY_CRITERIA_ITEM_COLUMNS({ action }, warehouseScope, readOnly)[0].map((column) => String(column.field));

  it('màn chất lượng hàng: Loại · Mã · Tên · Yêu cầu · Đơn vị tính · Thao tác — không có cột Tiêu chuẩn áp dụng', () => {
    expect(fields(false)).toEqual(['sectionTitle', 'itemCode', 'name', 'requirement', 'uom', '']);
    expect(fields(false)).not.toContain('regulationName');
  });

  it('màn nhà kho: không có cột Đơn vị tính và cũng không có Tiêu chuẩn áp dụng', () => {
    expect(fields(true)).toEqual(['sectionTitle', 'itemCode', 'name', 'requirement', '']);
  });

  it('bộ Hết hiệu lực / trang Xem: chỉ xem nên bỏ cột Thao tác', () => {
    expect(fields(false, true)).toEqual(['sectionTitle', 'itemCode', 'name', 'requirement', 'uom']);
    expect(fields(true, true)).toEqual(['sectionTitle', 'itemCode', 'name', 'requirement']);
  });
});
