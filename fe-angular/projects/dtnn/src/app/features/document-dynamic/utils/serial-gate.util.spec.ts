import { serialGateReason } from './serial-gate.util';

describe('serialGateReason — khóa Lưu / Gửi duyệt theo số serial (md xuat-hang-theo-serial.md:115)', () => {
  it('Lưu cần ít nhất 1 serial', () => {
    expect(serialGateReason('save', 0, 120)).toBe('Chọn ít nhất 1 serial để lưu');
    expect(serialGateReason('save', 1, 120)).toBeNull();
    expect(serialGateReason('save', 120, 120)).toBeNull();
  });

  it('Gửi duyệt cần ĐỦ đúng số serial theo phiếu, thông báo nêu số cần và số đang chọn', () => {
    expect(serialGateReason('submit', 119, 120)).toBe('Cần chọn đủ 120 serial theo phiếu để gửi duyệt (đang chọn 119)');
    expect(serialGateReason('submit', 0, 5)).toBe('Cần chọn đủ 5 serial theo phiếu để gửi duyệt (đang chọn 0)');
    expect(serialGateReason('submit', 120, 120)).toBeNull();
  });

  it('chọn nhiều hơn SL phiếu cũng không gửi duyệt được', () => {
    expect(serialGateReason('submit', 121, 120)).toBe('Cần chọn đủ 120 serial theo phiếu để gửi duyệt (đang chọn 121)');
  });

  it('chưa biết SL phiếu thì chỉ cần có serial', () => {
    expect(serialGateReason('submit', 0, null)).toBe('Chọn ít nhất 1 serial để lưu');
    expect(serialGateReason('submit', 3, null)).toBeNull();
  });
});
