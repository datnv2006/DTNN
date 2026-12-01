import { FormControl } from '@angular/forms';
import { maxUtf8Bytes, utf8ByteLength } from './utf8-byte-length';

describe('utf8-byte-length', () => {
  it('đếm byte UTF-8, chữ có dấu chiếm nhiều byte hơn số ký tự', () => {
    expect(utf8ByteLength('ABC')).toBe(3);
    expect(utf8ByteLength('Đối chiếu ký, mã hiệu')).toBe(30); // 21 ký tự
    expect(utf8ByteLength('')).toBe(0);
    expect(utf8ByteLength(null)).toBe(0);
  });

  describe('maxUtf8Bytes', () => {
    it('chuỗi ít ký tự nhưng vượt byte bị từ chối (ca ORA-12899)', () => {
      const text = 'ế'.repeat(30); // 30 ký tự, 90 byte
      expect(maxUtf8Bytes(50)(new FormControl(text))).toEqual({ maxbytes: { requiredLength: 50, actualLength: 90 } });
    });

    it('đúng bằng giới hạn thì hợp lệ, bỏ khoảng trắng hai đầu', () => {
      expect(maxUtf8Bytes(5)(new FormControl('  abcde  '))).toBeNull();
      expect(maxUtf8Bytes(5)(new FormControl('abcdef'))).not.toBeNull();
    });

    it('rỗng hoặc không phải chuỗi thì hợp lệ (để Validators.required lo)', () => {
      expect(maxUtf8Bytes(5)(new FormControl(''))).toBeNull();
      expect(maxUtf8Bytes(5)(new FormControl(null))).toBeNull();
    });
  });
});
