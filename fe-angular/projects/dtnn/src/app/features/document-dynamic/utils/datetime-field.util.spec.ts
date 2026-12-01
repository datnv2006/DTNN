import { formatDateTimeDisplay, isDateTimeWidget, parseDateTimeValue, toIsoDateTimeMinute } from './datetime-field.util';

describe('datetime-field.util — ô ngày giờ (checklist xuất hàng 1.10)', () => {
  it('toIsoDateTimeMinute giữ giờ địa phương, bỏ giây', () => {
    expect(toIsoDateTimeMinute(new Date(2026, 9, 5, 8, 7, 59))).toBe('2026-10-05T08:07');
  });

  it('đọc được ISO có giờ, ISO chỉ ngày và dạng dd/MM/yyyy HH:mm', () => {
    expect(toIsoDateTimeMinute(parseDateTimeValue('2026-10-05T14:30')!)).toBe('2026-10-05T14:30');
    expect(toIsoDateTimeMinute(parseDateTimeValue('2026-10-05T14:30:45')!)).toBe('2026-10-05T14:30');
    expect(toIsoDateTimeMinute(parseDateTimeValue('2026-10-05')!)).toBe('2026-10-05T00:00');
    expect(toIsoDateTimeMinute(parseDateTimeValue('05/10/2026 09:15')!)).toBe('2026-10-05T09:15');
    expect(toIsoDateTimeMinute(parseDateTimeValue('05/10/2026')!)).toBe('2026-10-05T00:00');
  });

  it('giá trị Date được giữ nguyên, Date hỏng và chuỗi lạ cho null', () => {
    const now = new Date(2026, 0, 2, 3, 4);
    expect(parseDateTimeValue(now)).toBe(now);
    expect(parseDateTimeValue(new Date('x'))).toBeNull();
    expect(parseDateTimeValue('hôm qua')).toBeNull();
    expect(parseDateTimeValue(null)).toBeNull();
    expect(parseDateTimeValue(12)).toBeNull();
  });

  it('ngày không có thật không bị dồn sang tháng sau', () => {
    expect(parseDateTimeValue('2026-02-31T10:00')).toBeNull();
    expect(parseDateTimeValue('31/02/2026')).toBeNull();
  });

  it('formatDateTimeDisplay hiện dd/MM/yyyy HH:mm, chuỗi chỉ ngày thì null để nơi gọi dùng cách cũ', () => {
    expect(formatDateTimeDisplay('2026-10-05T14:30')).toBe('05/10/2026 14:30');
    expect(formatDateTimeDisplay('2026-10-05T14:30:45')).toBe('05/10/2026 14:30');
    expect(formatDateTimeDisplay('2026-10-05')).toBeNull();
  });

  it('isDateTimeWidget không phân biệt hoa thường', () => {
    expect(isDateTimeWidget('datetime')).toBeTrue();
    expect(isDateTimeWidget('DATE')).toBeFalse();
    expect(isDateTimeWidget(null)).toBeFalse();
  });
});
