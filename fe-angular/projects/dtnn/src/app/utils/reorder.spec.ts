import { moveItem } from './reorder';

describe('moveItem', () => {
  const abcde = ['a', 'b', 'c', 'd', 'e'] as const;

  it('chuyển lên đúng 1 vị trí (tương đương nút ↑)', () => {
    expect(moveItem(abcde, 2, 1)).toEqual(['a', 'c', 'b', 'd', 'e']);
  });

  it('chuyển xuống đúng 1 vị trí (tương đương nút ↓)', () => {
    expect(moveItem(abcde, 2, 3)).toEqual(['a', 'b', 'd', 'c', 'e']);
  });

  it('kéo-thả qua nhiều vị trí: phần tử đích nằm đúng chỉ số `to`', () => {
    expect(moveItem(abcde, 0, 4)).toEqual(['b', 'c', 'd', 'e', 'a']);
    expect(moveItem(abcde, 4, 0)).toEqual(['e', 'a', 'b', 'c', 'd']);
    expect(moveItem(abcde, 1, 3)).toEqual(['a', 'c', 'd', 'b', 'e']);
  });

  it('không đổi mảng gốc', () => {
    const source = ['a', 'b', 'c'];
    const moved = moveItem(source, 0, 2);
    expect(source).toEqual(['a', 'b', 'c']);
    expect(moved).not.toBe(source);
  });

  it('giữ nguyên tham chiếu phần tử (không clone record)', () => {
    const a = { id: 1 };
    const b = { id: 2 };
    const moved = moveItem([a, b], 0, 1);
    expect(moved[0]).toBe(b);
    expect(moved[1]).toBe(a);
  });

  it('no-op trả về CHÍNH mảng gốc: trùng vị trí hoặc ngoài biên', () => {
    expect(moveItem(abcde, 2, 2)).toBe(abcde);
    expect(moveItem(abcde, -1, 2)).toBe(abcde);
    expect(moveItem(abcde, 2, -1)).toBe(abcde);
    expect(moveItem(abcde, 5, 2)).toBe(abcde);
    expect(moveItem(abcde, 2, 5)).toBe(abcde);
    expect(moveItem(abcde, 0.5, 2)).toBe(abcde);
  });

  it('mảng rỗng / 1 phần tử: không có gì để đổi', () => {
    expect(moveItem([], 0, 0)).toEqual([]);
    const one = ['x'];
    expect(moveItem(one, 0, 1)).toBe(one);
  });
});
