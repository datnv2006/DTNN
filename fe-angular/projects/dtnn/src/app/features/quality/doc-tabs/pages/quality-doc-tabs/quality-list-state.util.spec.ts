import { buildFilterDefs } from './quality-doc-list-config';
import { restoreQualityFilters, serializeQualityFilters } from './quality-list-state.util';

describe('Lưu/khôi phục lọc nâng cao QLCL', () => {
  const defs = buildFilterDefs({ fields: [{ fieldKey: 'DOC_DATE', widget: 'DATE' }], listCols: [
    { fieldKey: 'DOC_DATE', label: 'Ngày', inAdvFilter: 1, filterOp: 'BETWEEN', status: 1 },
    { fieldKey: 'SUPPLIER_NAME', label: 'Nhà cung cấp', inAdvFilter: 1, filterOp: 'LIKE', status: 1 },
  ] } as any);
  it('giữ tiếng Việt và khôi phục Date của khoảng ngày, bỏ control ngoài cấu hình', () => {
    const date = new Date(2026, 9, 27);
    const raw = serializeQualityFilters({ f_DOC_DATE_from: date, f_SUPPLIER_NAME: 'Lương thực Kinh Bắc', obsolete: 'x', empty: null });
    expect(restoreQualityFilters(raw, defs)).toEqual({ f_DOC_DATE_from: date, f_SUPPLIER_NAME: 'Lương thực Kinh Bắc' });
  });
  it('URL sai định dạng không làm hỏng màn hình hoặc điền giá trị sai vào datepicker', () => {
    expect(restoreQualityFilters('{', defs)).toEqual({});
    expect(restoreQualityFilters('[1]', defs)).toEqual({});
    expect(restoreQualityFilters('{"f_DOC_DATE_from":"invalid","f_SUPPLIER_NAME":{"x":1}}', defs)).toEqual({});
    expect(serializeQualityFilters({ f_SUPPLIER_NAME: '', empty: null })).toBeNull();
  });
});
