import { toneTextClass } from './option-tone.util';

describe('toneTextClass', () => {
  it('ánh xạ TONE khai trong SQL nguồn sang màu chữ, không phân biệt hoa thường', () => {
    expect(toneTextClass('SUCCESS')).toBe('text-green-600 font-semibold');
    expect(toneTextClass(' danger ')).toBe('text-red-600 font-semibold');
  });

  it('không khai hoặc giá trị lạ ⇒ chuỗi rỗng (giữ màu mặc định, không chèn class tuỳ ý)', () => {
    expect(toneTextClass(undefined)).toBe('');
    expect(toneTextClass('')).toBe('');
    expect(toneTextClass('bg-red-500 hidden')).toBe('');
  });
});
