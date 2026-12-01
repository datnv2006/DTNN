import { blockSignKeys } from './number-key.util';

describe('blockSignKeys — ô số không âm', () => {
  const press = (key: string) => {
    const event = new KeyboardEvent('keydown', { key, cancelable: true });
    return { blocked: blockSignKeys(event), prevented: event.defaultPrevented };
  };

  it('chặn "-", "+", "e", "E" (tester 21/10: Thời hạn bảo hành vẫn nhận "–" và "+")', () => {
    for (const key of ['-', '+', 'e', 'E']) {
      expect(press(key)).toEqual({ blocked: true, prevented: true });
    }
  });

  it('chữ số và phím điều hướng vẫn gõ được', () => {
    for (const key of ['0', '9', 'Backspace', 'Delete', 'ArrowUp', 'ArrowDown', 'Tab']) {
      expect(press(key)).toEqual({ blocked: false, prevented: false });
    }
  });
});
