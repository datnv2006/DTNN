import { inspectionTimeKeys, inspectionTimePrefill, isInspectionFilterEntry } from './route-inspection-prefill.util';

describe('inspectionTimePrefill — điền sẵn Quý / ngày kiểm tra từ thanh lọc màn QLCL', () => {
  it('Định kỳ: điền Quý 1..4', () => {
    expect(inspectionTimePrefill('2', '3', null)).toEqual({ INSPECTION_PERIOD_NO: '3' });
    expect(inspectionTimePrefill('2', ' 1 ', '2026-10-22')).toEqual({ INSPECTION_PERIOD_NO: '1' });
  });

  it('Đột xuất: điền ngày yyyy-MM-dd', () => {
    expect(inspectionTimePrefill('3', null, '2026-10-22')).toEqual({ INSPECTION_FROM_DATE: '2026-10-22' });
    expect(inspectionTimePrefill('3', '2', ' 2026-10-21 ')).toEqual({ INSPECTION_FROM_DATE: '2026-10-21' });
  });

  it('Quý / ngày sai định dạng thì bỏ, không để rác từ URL vào form', () => {
    for (const bad of ['0', '5', 'Q2', '12', '', null, undefined]) {
      expect(inspectionTimePrefill('2', bad, null)).toEqual({});
    }
    for (const bad of ['22/10/2026', '2026-1-1', 'abc', '', null, undefined]) {
      expect(inspectionTimePrefill('3', null, bad)).toEqual({});
    }
  });

  it('Loại kiểm tra khác (hoặc chưa có) thì không điền thời gian kiểm tra', () => {
    for (const kind of ['0', '1', '4', '5', '', null, undefined]) {
      expect(inspectionTimePrefill(kind, '2', '2026-10-22')).toEqual({});
    }
  });

  it('Quý không đi kèm Đột xuất và ngày không đi kèm Định kỳ', () => {
    expect(inspectionTimePrefill('3', '2', null)).toEqual({});
    expect(inspectionTimePrefill('2', null, '2026-10-22')).toEqual({});
  });
});

describe('inspectionTimeKeys — ô thời gian kiểm tra khóa theo Loại kiểm tra', () => {
  it('Định kỳ ⇒ Quý, Đột xuất ⇒ ngày kiểm tra', () => {
    expect(inspectionTimeKeys('2')).toEqual(['INSPECTION_PERIOD_NO']);
    expect(inspectionTimeKeys('3')).toEqual(['INSPECTION_FROM_DATE']);
  });

  it('Loại kiểm tra khác hoặc chưa có thì không có ô nào', () => {
    for (const kind of ['0', '1', '4', '5', '', null, undefined]) {
      expect(inspectionTimeKeys(kind)).toEqual([]);
    }
  });
});

describe('isInspectionFilterEntry — form mở từ màn QLCL Lương thực / Muối', () => {
  it('nhận entrySource QUALITY cùng nhóm LT hoặc MUOI (không phân biệt hoa thường, bỏ khoảng trắng)', () => {
    expect(isInspectionFilterEntry('QUALITY', 'LT')).toBeTrue();
    expect(isInspectionFilterEntry(' quality ', 'muoi')).toBeTrue();
    expect(isInspectionFilterEntry('QUALITY', 'VT')).toBeTrue();
  });

  it('không nhận Kho, thiếu nhóm, hoặc đường vào khác (menu, quy trình)', () => {
    for (const [source, group] of [
      ['QUALITY', 'KHO'], ['QUALITY', ''], ['QUALITY', null], ['QUALITY', undefined],
      ['WORKFLOW', 'LT'], ['DIRECT', 'MUOI'], ['', 'LT'], [null, 'LT'], [undefined, 'MUOI'],
    ] as const) {
      expect(isInspectionFilterEntry(source, group)).toBeFalse();
    }
  });
});
