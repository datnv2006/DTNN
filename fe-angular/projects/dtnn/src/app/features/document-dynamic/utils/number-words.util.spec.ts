import { amountInWords, numberToVietnameseWords } from './number-words.util';

describe('number-words.util — đọc số thành chữ (ô Bằng chữ, checklist xuất hàng 5.3)', () => {
  const cases: [number, string][] = [
    [0, 'không'],
    [1, 'một'],
    [5, 'năm'],
    [10, 'mười'],
    [15, 'mười lăm'],
    [21, 'hai mươi mốt'],
    [24, 'hai mươi tư'],
    [25, 'hai mươi lăm'],
    [100, 'một trăm'],
    [105, 'một trăm linh năm'],
    [110, 'một trăm mười'],
    [115, 'một trăm mười lăm'],
    [1000, 'một nghìn'],
    [1001, 'một nghìn không trăm linh một'],
    [1010, 'một nghìn không trăm mười'],
    [40000, 'bốn mươi nghìn'],
    [50000, 'năm mươi nghìn'],
    [120500, 'một trăm hai mươi nghìn năm trăm'],
    [2500000, 'hai triệu năm trăm nghìn'],
    [1000000000, 'một tỷ'],
  ];

  for (const [value, words] of cases) {
    it(`${value} → ${words}`, () => {
      expect(numberToVietnameseWords(value)).toBe(words);
    });
  }

  it('phần thập phân đọc từng chữ số sau "phẩy"', () => {
    expect(numberToVietnameseWords(1.5)).toBe('một phẩy năm');
    expect(numberToVietnameseWords('2,05')).toBe('hai phẩy không năm');
  });

  it('số âm, không phải số hoặc quá lớn thì null', () => {
    expect(numberToVietnameseWords(-1)).toBeNull();
    expect(numberToVietnameseWords('abc')).toBeNull();
    expect(numberToVietnameseWords(null)).toBeNull();
    expect(numberToVietnameseWords(Number.NaN)).toBeNull();
    expect(numberToVietnameseWords(1e15)).toBeNull();
  });

  it('amountInWords viết hoa chữ đầu và kèm đơn vị tính', () => {
    expect(amountInWords(50000, 'kilôgam')).toBe('Năm mươi nghìn kilôgam');
    expect(amountInWords(50000)).toBe('Năm mươi nghìn');
    expect(amountInWords(50000, '  ')).toBe('Năm mươi nghìn');
  });

  it('chưa có số thì để trống', () => {
    expect(amountInWords(null, 'kilôgam')).toBe('');
    expect(amountInWords('', 'kilôgam')).toBe('');
  });
});
