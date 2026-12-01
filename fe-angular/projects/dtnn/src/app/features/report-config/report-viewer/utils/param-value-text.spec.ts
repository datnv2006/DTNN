import { paramValueText, sameParamValue } from './param-value-text';

describe('paramValueText', () => {
  it('null/undefined ⇒ chuỗi rỗng', () => {
    expect(paramValueText(null)).toBe('');
    expect(paramValueText(undefined)).toBe('');
  });

  it('kiểu nguyên thuỷ giữ đúng kết quả của String()', () => {
    expect(paramValueText('Chi cục')).toBe('Chi cục');
    expect(paramValueText('')).toBe('');
    expect(paramValueText(10)).toBe('10');
    expect(paramValueText(0)).toBe('0');
    expect(paramValueText(false)).toBe('false');
    expect(paramValueText(BigInt(5))).toBe('5');
  });

  it('Date giữ đúng kết quả của String()', () => {
    const date = new Date(2026, 9, 12);
    expect(paramValueText(date)).toBe(String(date));
  });

  it('mảng nối bằng dấu phẩy như String()', () => {
    expect(paramValueText([1, 'x', null])).toBe('1,x,');
    expect(paramValueText([])).toBe('');
  });

  it('object ra JSON, không ra [object Object]', () => {
    expect(paramValueText({ a: 1 })).toBe('{"a":1}');
  });

  it('object JSON.stringify không được (vòng lặp, BigInt) thì không ném lỗi', () => {
    const circular: Record<string, unknown> = {};
    circular['self'] = circular;
    expect(paramValueText(circular)).toBe('[object Object]');
    expect(paramValueText({ n: BigInt(1) })).toBe('[object Object]');
  });
});

describe('sameParamValue', () => {
  it('null / undefined / chuỗi rỗng là như nhau; số với chuỗi số là như nhau', () => {
    expect(sameParamValue(null, '')).toBeTrue();
    expect(sameParamValue(undefined, null)).toBeTrue();
    expect(sameParamValue(5, '5')).toBeTrue();
  });

  it('Date so theo thời điểm, không theo object', () => {
    expect(sameParamValue(new Date(2026, 9, 22), new Date(2026, 9, 22))).toBeTrue();
    expect(sameParamValue(new Date(2026, 9, 22), new Date(2026, 9, 23))).toBeFalse();
  });

  it('giá trị khác nhau', () => {
    expect(sameParamValue('141', null)).toBeFalse();
    expect(sameParamValue('ALL', 'DRAFT')).toBeFalse();
  });
});
