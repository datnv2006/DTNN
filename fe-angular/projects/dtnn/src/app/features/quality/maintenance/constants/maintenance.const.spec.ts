import { isReversedDateRange, warrantyCoveragePanelBadge, warrantyCoveragePanelLabel } from './maintenance.const';

describe('maintenance.const — lỗi tester 21/10', () => {
  it('isReversedDateRange: chỉ lệch khi Đến ngày TRƯỚC Từ ngày (so theo ngày, bỏ giờ); thiếu ô thì không tính', () => {
    expect(isReversedDateRange(new Date(2026, 9, 21), new Date(2026, 9, 20))).toBeTrue();
    expect(isReversedDateRange(new Date(2026, 9, 21, 18), new Date(2026, 9, 21, 8))).toBeFalse();
    expect(isReversedDateRange(new Date(2026, 9, 20), new Date(2026, 9, 21))).toBeFalse();
    expect(isReversedDateRange(null, new Date(2026, 9, 20))).toBeFalse();
    expect(isReversedDateRange(new Date(2026, 9, 20), null)).toBeFalse();
  });

  it('panel Thông tin bảo hành: Còn bảo hành xanh ✓, Hết hạn bảo hành xám ✕, chưa có dữ liệu thì trống', () => {
    expect(warrantyCoveragePanelLabel('ACTIVE')).toBe('✓ Còn bảo hành');
    expect(warrantyCoveragePanelBadge('ACTIVE')).toBe('active');
    expect(warrantyCoveragePanelLabel('EXPIRED')).toBe('✕ Hết hạn bảo hành');
    expect(warrantyCoveragePanelBadge('EXPIRED')).toBe('disabled');
    expect(warrantyCoveragePanelLabel(null)).toBe('');
  });
});
