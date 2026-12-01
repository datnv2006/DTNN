import { kindFieldLabel } from './kind-field-label.util';

describe('kindFieldLabel', () => {
  it('BBLM / BBBGM: Số quyết định đổi thành "Số quyết định xuất" ở Trước khi xuất kho', () => {
    expect(kindFieldLabel('BBLM', 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định xuất');
    expect(kindFieldLabel('BBBGM', 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định xuất');
    expect(kindFieldLabel(' bbbgm ', 'DECISION_NO', ' 4 ', 'Số quyết định')).toBe('Số quyết định xuất');
  });

  it('BBLM_VT / BBBGM_VT: Số QĐ/Lệnh nhập kho đổi nhãn ở Trước khi xuất kho', () => {
    expect(kindFieldLabel('BBLM_VT', 'ORDER_NO', '4', 'Số QĐ/Lệnh nhập kho')).toBe('Số quyết định xuất');
    expect(kindFieldLabel('BBBGM_VT', 'ORDER_NO', '4', 'Số QĐ/Lệnh nhập kho')).toBe('Số quyết định xuất');
    expect(kindFieldLabel('BBBGM_VT', 'ORDER_NO', '0', 'Số QĐ/Lệnh nhập kho')).toBe('Số QĐ/Lệnh nhập kho');
  });

  it('loại kiểm tra khác 4 hoặc chưa có loại giữ nguyên nhãn cấu hình', () => {
    for (const kind of ['0', '1', '2', '3', '', null, undefined]) {
      expect(kindFieldLabel('BBLM', 'DECISION_NO', kind, 'Số quyết định')).toBe('Số quyết định');
    }
  });

  it('chứng từ / ô khác không đổi nhãn dù cùng loại kiểm tra', () => {
    expect(kindFieldLabel('PKTCL', 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định');
    expect(kindFieldLabel('BBBGM_VT', 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định');
    expect(kindFieldLabel('BBLM', 'CONTRACT_NO', '4', 'Số hợp đồng')).toBe('Số hợp đồng');
    expect(kindFieldLabel('BBLM_VT', 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định');
    expect(kindFieldLabel(null, 'DECISION_NO', '4', 'Số quyết định')).toBe('Số quyết định');
  });
});

import { qualityDecisionFieldOf } from './kind-field-label.util';

describe('BBKTNQ và ô Số quyết định theo biên bản', () => {
  it('BBKTNQ: Số QĐ/Lệnh nhập kho đổi nhãn "Số quyết định xuất" ở Trước khi xuất kho (md 03 dòng 58)', () => {
    expect(kindFieldLabel('BBKTNQ', 'DECISION_NO', '4', 'Số QĐ/Lệnh nhập kho')).toBe('Số quyết định xuất');
    expect(kindFieldLabel('BBKTNQ', 'DECISION_NO', '0', 'Số QĐ/Lệnh nhập kho')).toBe('Số QĐ/Lệnh nhập kho');
  });

  it('ô mang Số quyết định: DECISION_NO ở Lương thực · Muối · BBKTNQ, ORDER_NO ở BBLM/BBBGM Vật tư, mã khác null', () => {
    expect(qualityDecisionFieldOf('BBLM')).toBe('DECISION_NO');
    expect(qualityDecisionFieldOf(' bbbgm ')).toBe('DECISION_NO');
    expect(qualityDecisionFieldOf('BBLM_VT')).toBe('ORDER_NO');
    expect(qualityDecisionFieldOf('BBBGM_VT')).toBe('ORDER_NO');
    // cây điền sẵn số QĐ vào đúng ô có trên form BBKTNQ (G2 29/10)
    expect(qualityDecisionFieldOf('BBKTNQ')).toBe('DECISION_NO');
    expect(qualityDecisionFieldOf('BBLDVH')).toBeNull();
    expect(qualityDecisionFieldOf('PKNCL')).toBeNull();
    expect(qualityDecisionFieldOf(null)).toBeNull();
  });
});
