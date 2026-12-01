import { HttpErrorResponse } from '@angular/common/http';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { base64ToBytes } from './sim-sign-base64.util';
import { simErrorCode, simErrorMessage } from './sim-sign-error.util';
import { formatCountdown, formatVnDate } from './sim-sign-format.util';
import { newIdempotencyKey } from './sim-sign-idempotency.util';
import { PIN_FORMAT_MESSAGE, PIN_REQUIRED_MESSAGE, validatePin } from './sim-sign-pin.util';
import { toTemplateInput, validateTemplateForm, validateTemplateImage } from './signature-template-validation';

describe('validatePin (popup "Phê duyệt — Ký số")', () => {
  it('rỗng / toàn khoảng trắng / null ⇒ "Vui lòng nhập mã PIN."', () => {
    for (const v of ['', '   ', null, undefined]) {
      expect(validatePin(v)).toBe(PIN_REQUIRED_MESSAGE);
    }
    expect(PIN_REQUIRED_MESSAGE).toBe('Vui lòng nhập mã PIN.');
  });

  it('4–8 chữ số (khoảng trắng hai đầu bỏ) ⇒ hợp lệ', () => {
    for (const v of ['1234', '123456', '12345678', ' 123456 ']) {
      expect(validatePin(v)).withContext(v).toBeNull();
    }
  });

  it('sai định dạng (chữ, ngắn hơn 4, dài hơn 8, ký tự lạ) ⇒ "Mã PIN gồm 4–8 chữ số."', () => {
    for (const v of ['1', '123', '123456789', 'abcd', '12a4', '12 34', '１２３４', '12.4']) {
      expect(validatePin(v)).withContext(v).toBe(PIN_FORMAT_MESSAGE);
    }
    expect(PIN_FORMAT_MESSAGE).toBe('Mã PIN gồm 4–8 chữ số.');
  });
});

describe('simErrorMessage / simErrorCode (ĐT §6.2)', () => {
  const problem = (status: number, body: unknown) => new HttpErrorResponse({ status, error: body });

  it('lấy `detail` của problem+json', () => {
    expect(simErrorMessage(problem(404, { detail: 'Chưa khai báo SIM', errorCode: 'SIGN_NO_PHONE' }))).toBe(
      'Chưa khai báo SIM',
    );
    expect(simErrorCode(problem(404, { errorCode: 'SIGN_NO_PHONE' }))).toBe('SIGN_NO_PHONE');
  });

  it('envelope chuẩn của BE (không có detail) ⇒ lấy `message`', () => {
    expect(simErrorMessage(problem(409, { message: 'Hồ sơ không ở trạng thái ký', errorCode: 'X' }))).toBe(
      'Hồ sơ không ở trạng thái ký',
    );
  });

  it('đọc được lỗi đã bị SilentErrorInterceptor bọc', () => {
    const silent = new SilentHttpError(problem(409, { detail: 'Đang chờ', errorCode: 'SIGN_ALREADY_PENDING' }));
    expect(simErrorMessage(silent)).toBe('Đang chờ');
    expect(simErrorCode(silent)).toBe('SIGN_ALREADY_PENDING');
  });

  it('status 0 ⇒ câu mất kết nối; 401 ⇒ câu từ chối xác thực; khác ⇒ câu chung', () => {
    expect(simErrorMessage(problem(0, null))).toBe('Không kết nối được máy chủ, vui lòng thử lại.');
    expect(simErrorMessage(problem(401, null))).toContain('từ chối xác thực');
    expect(simErrorMessage(problem(500, '<html>'))).toBe('Có lỗi xảy ra, vui lòng thử lại.');
    expect(simErrorMessage(new Error('x'))).toBe('Có lỗi xảy ra, vui lòng thử lại.');
    expect(simErrorCode(new Error('x'))).toBeNull();
  });
});

describe('validateTemplateImage / validateTemplateForm (ĐT §7.3, §9.3)', () => {
  it('chỉ PNG/JPEG ≤ 500 KB', () => {
    expect(validateTemplateImage({ type: 'image/png', size: 1000 })).toBeNull();
    expect(validateTemplateImage({ type: 'image/jpeg', size: 500 * 1024 })).toBeNull();
    expect(validateTemplateImage({ type: 'image/webp', size: 10 })).toBe('Chỉ chấp nhận ảnh PNG hoặc JPEG.');
    expect(validateTemplateImage({ type: 'image/gif', size: 10 })).toBe('Chỉ chấp nhận ảnh PNG hoặc JPEG.');
    expect(validateTemplateImage({ type: 'image/png', size: 500 * 1024 + 1 })).toBe('Ảnh vượt quá 500 KB.');
  });

  const ok = { name: 'Chữ ký', code: '', width: null, height: null, isDefault: false };

  it('tên bắt buộc ≤ 100, mã ≤ 50, kích thước 20–1000, thêm mới phải có ảnh', () => {
    expect(validateTemplateForm(ok, true)).toEqual({});
    expect(validateTemplateForm({ ...ok, name: '  ' }, true).name).toBeDefined();
    expect(validateTemplateForm({ ...ok, name: 'x'.repeat(101) }, true).name).toBeDefined();
    expect(validateTemplateForm({ ...ok, code: 'x'.repeat(51) }, true).code).toBeDefined();
    expect(validateTemplateForm({ ...ok, width: 19 }, true).width).toBeDefined();
    expect(validateTemplateForm({ ...ok, height: 1001 }, true).height).toBeDefined();
    expect(validateTemplateForm({ ...ok, width: 20, height: 1000 }, true)).toEqual({});
    expect(validateTemplateForm(ok, false).image).toBeDefined();
  });

  it('toTemplateInput bỏ mã / kích thước trống ("trống = theo ảnh")', () => {
    expect(toTemplateInput({ ...ok, name: ' A ', isDefault: true })).toEqual({ name: 'A', isDefault: true });
    expect(toTemplateInput({ name: 'A', code: ' C1 ', width: 270, height: 58, isDefault: false })).toEqual({
      name: 'A',
      code: 'C1',
      width: 270,
      height: 58,
      isDefault: false,
    });
  });
});

describe('newIdempotencyKey (ĐT §6.3)', () => {
  const FORMAT = /^[A-Za-z0-9._:-]{8,100}$/;

  it('mỗi lần một khoá mới, đúng định dạng', () => {
    const keys = new Set(Array.from({ length: 20 }, () => newIdempotencyKey()));
    expect(keys.size).toBe(20);
    for (const k of keys) {
      expect(k).toMatch(FORMAT);
    }
  });

  it('không có crypto.randomUUID (http thuần) vẫn ra UUID v4 hợp lệ', () => {
    // Che bản trên prototype bằng thuộc tính riêng của đối tượng, xong thì gỡ để các spec khác dùng lại được.
    Object.defineProperty(crypto, 'randomUUID', { value: undefined, configurable: true });
    let key: string;
    try {
      key = newIdempotencyKey();
    } finally {
      delete (crypto as unknown as Record<string, unknown>)['randomUUID'];
    }
    expect(key).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(key).toMatch(FORMAT);
  });
});

describe('định dạng / base64', () => {
  it('formatCountdown mm:ss, âm thì 00:00, không có hạn thì null', () => {
    const now = Date.parse('2026-10-24T03:26:47.000Z');
    expect(formatCountdown('2026-10-24T03:31:47.000Z', now)).toBe('05:00');
    expect(formatCountdown('2026-10-24T03:26:49.100Z', now)).toBe('00:03');
    expect(formatCountdown('2026-10-24T03:20:00.000Z', now)).toBe('00:00');
    expect(formatCountdown(null, now)).toBeNull();
    expect(formatCountdown('không phải ngày', now)).toBeNull();
  });

  it('formatVnDate theo giờ Việt Nam', () => {
    expect(formatVnDate('2027-10-23T08:24:47Z')).toBe('23/10/2027');
    expect(formatVnDate('2027-10-23T18:00:00Z')).toBe('24/10/2027');
    expect(formatVnDate('x')).toBe('');
  });

  it('base64ToBytes giải đúng và chịu được tiền tố data URL', () => {
    expect(Array.from(base64ToBytes('JVBERg=='))).toEqual([0x25, 0x50, 0x44, 0x46]);
    expect(Array.from(base64ToBytes('data:application/pdf;base64,JVBERg=='))).toEqual([0x25, 0x50, 0x44, 0x46]);
    expect(() => base64ToBytes('***')).toThrow();
  });
});
