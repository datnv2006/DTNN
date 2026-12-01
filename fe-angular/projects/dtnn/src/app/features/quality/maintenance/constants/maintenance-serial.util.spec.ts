import {
  SERIAL_TYPE_FALLBACK_OPTIONS,
  type PartRow,
  findPartProblem,
  isValidLotQty,
  nonBlankParts,
  pickSerialTypeOptions,
  serialNoLabelKey,
  serialNoPlaceholderKey,
  serialTypeLabel,
  toPartPayload,
} from './maintenance-serial.util';

const row = (partName: string, partSerialNo: string, key = `${partName}${partSerialNo}`): PartRow => ({
  key,
  partName,
  partSerialNo,
});

describe('maintenance-serial.util — Kiểu quản lý serial + Bộ phận thiết bị (bao-hanh-vt-tb.md 28/10)', () => {
  describe('nhãn / placeholder ô serial theo kiểu', () => {
    it('kiểu 1 → "Số serial lô"; kiểu 2 và 3 → "Số serial tổng"; chưa chọn → "Số serial"', () => {
      expect(serialNoLabelKey('1')).toBe('qualityMaintenance.field.serialNoLot');
      expect(serialNoLabelKey('2')).toBe('qualityMaintenance.field.serialNoTotal');
      expect(serialNoLabelKey('3')).toBe('qualityMaintenance.field.serialNoTotal');
      expect(serialNoLabelKey(null)).toBe('qualityMaintenance.field.serialNo');
      expect(serialNoLabelKey('9')).toBe('qualityMaintenance.field.serialNo');
    });

    it('placeholder đi theo đúng nhãn', () => {
      expect(serialNoPlaceholderKey('1')).toBe('qualityMaintenance.placeholder.serialNoLot');
      expect(serialNoPlaceholderKey('3')).toBe('qualityMaintenance.placeholder.serialNoTotal');
      expect(serialNoPlaceholderKey(undefined)).toBe('qualityMaintenance.placeholder.serialNo');
    });
  });

  describe('nguồn Kiểu quản lý serial', () => {
    it('danh mục có đủ 1/2/3 thì giữ nguyên, mã ngoài 1/2/3 bị loại', () => {
      const options = pickSerialTypeOptions([
        { value: '1', label: 'Theo lô' },
        { value: '2', label: 'Theo thiết bị' },
        { value: '3', label: 'Theo thiết bị + bộ phận' },
        { value: 'KHAC', label: 'Mã lạ' },
      ]);

      expect(options.map((option) => option.value)).toEqual(['1', '2', '3']);
      expect(options[0].label).toBe('Theo lô');
    });

    it('danh mục rỗng / không có mã hợp lệ → dùng dự phòng nhúng 3 giá trị theo md', () => {
      expect(pickSerialTypeOptions([])).toBe(SERIAL_TYPE_FALLBACK_OPTIONS);
      expect(pickSerialTypeOptions(null)).toBe(SERIAL_TYPE_FALLBACK_OPTIONS);
      expect(pickSerialTypeOptions([{ value: 'A', label: 'A' }])).toBe(SERIAL_TYPE_FALLBACK_OPTIONS);
      expect(SERIAL_TYPE_FALLBACK_OPTIONS.map((option) => option.label)).toEqual([
        'Quản lý serial theo lô hàng',
        'Quản lý serial theo thiết bị',
        'Quản lý serial theo thiết bị và bộ phận',
      ]);
    });

    it('serialTypeLabel tra tên theo mã; mã trống/lạ → chuỗi rỗng', () => {
      expect(serialTypeLabel(SERIAL_TYPE_FALLBACK_OPTIONS, '3')).toBe('Quản lý serial theo thiết bị và bộ phận');
      expect(serialTypeLabel(SERIAL_TYPE_FALLBACK_OPTIONS, null)).toBe('');
      expect(serialTypeLabel(SERIAL_TYPE_FALLBACK_OPTIONS, '7')).toBe('');
    });
  });

  describe('bảng Bộ phận thiết bị', () => {
    it('dòng bỏ trống cả 2 ô (kể cả toàn khoảng trắng) bị bỏ qua khi lưu', () => {
      const rows = [row('Động cơ', 'DC-1'), row('', ''), row('  ', '  '), row('', 'ML-2')];

      expect(nonBlankParts(rows).map((item) => item.partSerialNo)).toEqual(['DC-1', 'ML-2']);
    });

    it('payload cắt khoảng trắng, tên trống thành null', () => {
      expect(toPartPayload([row(' Động cơ ', ' DC-1 '), row('', 'ML-2')])).toEqual([
        { partName: 'Động cơ', partSerialNo: 'DC-1' },
        { partName: null, partSerialNo: 'ML-2' },
      ]);
    });

    it('dòng có tên mà thiếu serial → báo STT dòng theo vị trí người dùng thấy (kể cả khi có dòng trống phía trên)', () => {
      const rows = [row('Động cơ', 'DC-1'), row('', ''), row('Máy phát', '  ')];

      expect(findPartProblem(rows)).toEqual({ kind: 'serialRequired', row: 3 });
    });

    it('thiếu serial được báo trước, lỗi trùng chỉ báo khi mọi dòng đã có serial', () => {
      const rows = [row('A', 'X-1'), row('B', 'x-1'), row('C', '')];

      expect(findPartProblem(rows)?.kind).toBe('serialRequired');
    });

    it('serial trùng không phân biệt hoa thường → liệt kê các serial trùng, mỗi serial một lần', () => {
      const rows = [row('A', 'ab-01'), row('B', 'AB-01'), row('C', 'ab-01'), row('D', 'cd-02'), row('E', 'CD-02'), row('F', 'ef')];

      expect(findPartProblem(rows)).toEqual({ kind: 'duplicate', serials: ['ab-01', 'cd-02'] });
    });

    it('serial có dấu tiếng Việt cũng so khớp không phân biệt hoa thường', () => {
      expect(findPartProblem([row('A', 'đc-01'), row('B', 'ĐC-01')])).toEqual({ kind: 'duplicate', serials: ['đc-01'] });
    });

    it('bảng hợp lệ hoặc rỗng → không có lỗi', () => {
      expect(findPartProblem([])).toBeNull();
      expect(findPartProblem([row('', ''), row('A', '1'), row('B', '2')])).toBeNull();
    });
  });

  describe('Số lượng theo lô', () => {
    it('trống là hợp lệ (ô không bắt buộc)', () => {
      expect(isValidLotQty(null)).toBeTrue();
      expect(isValidLotQty(undefined)).toBeTrue();
      expect(isValidLotQty('')).toBeTrue();
    });

    it('chỉ nhận số nguyên > 0 — 0, âm, thập phân, chữ đều sai', () => {
      expect(isValidLotQty(1)).toBeTrue();
      expect(isValidLotQty('250')).toBeTrue();
      for (const bad of [0, -1, 1.5, '0', 'abc']) {
        expect(isValidLotQty(bad)).withContext(`${bad}`).toBeFalse();
      }
    });
  });
});
