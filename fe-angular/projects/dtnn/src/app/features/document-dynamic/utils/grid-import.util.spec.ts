import { matchImportOption, normalizeImportDate, normalizeImportText } from './grid-import.util';

describe('grid-import.util', () => {
  const kho = [
    { label: 'Kho Hà Nội', value: 1 },
    { label: 'Kho Đà Nẵng', value: 2 },
  ];

  describe('normalizeImportText', () => {
    it('bỏ dấu tiếng Việt (kể cả đ/Đ), hạ chữ thường, gộp khoảng trắng', () => {
      expect(normalizeImportText('  Kho   Đà Nẵng ')).toBe('kho da nang');
      expect(normalizeImportText(null)).toBe('');
    });
  });

  describe('matchImportOption', () => {
    it('khớp theo giá trị lưu trước (tệp xuất từ hệ thống ghi mã)', () => {
      expect(matchImportOption('2', kho)?.label).toBe('Kho Đà Nẵng');
    });

    it('khớp theo tên hiển thị không phân biệt dấu và hoa thường', () => {
      expect(matchImportOption('kho ha noi', kho)?.value).toBe(1);
      expect(matchImportOption('KHO ĐÀ NẴNG', kho)?.value).toBe(2);
    });

    it('không khớp / ô trống thì undefined', () => {
      expect(matchImportOption('Kho Huế', kho)).toBeUndefined();
      expect(matchImportOption('   ', kho)).toBeUndefined();
      expect(matchImportOption('1', [])).toBeUndefined();
    });
  });

  describe('normalizeImportDate', () => {
    it('dd/MM/yyyy (chữ) → yyyy-MM-dd', () => {
      expect(normalizeImportDate('7/10/2026')).toBe('2026-10-07');
      expect(normalizeImportDate('07-10-2026')).toBe('2026-10-07');
    });

    it('đã là yyyy-MM-dd hoặc dạng khác thì giữ nguyên', () => {
      expect(normalizeImportDate('2026-10-07')).toBe('2026-10-07');
      expect(normalizeImportDate('Quý 4')).toBe('Quý 4');
    });
  });
});
