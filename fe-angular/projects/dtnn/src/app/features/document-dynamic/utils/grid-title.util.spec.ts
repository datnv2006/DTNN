import { resolveGridTitle } from './grid-title.util';

describe('resolveGridTitle', () => {
  const values: Record<string, string> = { ORG_UNIT_ID: 'Chi cục Hà Nội' };
  const labelOf = (key: string): string | undefined => values[key];

  it('tên không có biến giữ nguyên', () => {
    expect(resolveGridTitle('Vật tư - thiết bị bàn giao', labelOf)).toBe('Vật tư - thiết bị bàn giao');
  });

  it('biến có giá trị được thay bằng nhãn của ô', () => {
    expect(resolveGridTitle('Đại diện bên nhận - {ORG_UNIT_ID}', labelOf)).toBe('Đại diện bên nhận - Chi cục Hà Nội');
  });

  it('ô chưa có giá trị: bỏ cụm biến và dấu nối thừa ở cuối', () => {
    expect(resolveGridTitle('Đại diện bên nhận - {SUPPLIER_NAME}', labelOf)).toBe('Đại diện bên nhận');
  });

  it('biến có chữ dự phòng: ô trống hiện chữ dự phòng, ô có giá trị hiện giá trị', () => {
    expect(resolveGridTitle('Bên nhận — Đại diện {TEST_ORG_NAME|đơn vị thử nghiệm}', labelOf)).toBe(
      'Bên nhận — Đại diện đơn vị thử nghiệm',
    );
    expect(resolveGridTitle('Bên nhận — Đại diện {TEST_ORG_NAME|đơn vị thử nghiệm}', (k) => (k === 'TEST_ORG_NAME' ? 'Viện ABC' : undefined))).toBe(
      'Bên nhận — Đại diện Viện ABC',
    );
  });

  it('chỉ có biến và trống: không để lộ dấu ngoặc nhọn', () => {
    expect(resolveGridTitle('{SUPPLIER_NAME}', labelOf)).toBe('');
  });

  it(':lower viết thường nhãn chèn giữa câu; chữ dự phòng giữ nguyên như khai', () => {
    const raw = 'Thời điểm hút khí lô/ngăn {GOODS_CATEGORY:lower|thóc (gạo)} chênh lệch';
    expect(resolveGridTitle(raw, (k) => (k === 'GOODS_CATEGORY' ? 'Muối' : undefined))).toBe(
      'Thời điểm hút khí lô/ngăn muối chênh lệch',
    );
    expect(resolveGridTitle(raw, () => undefined)).toBe('Thời điểm hút khí lô/ngăn thóc (gạo) chênh lệch');
  });
});
