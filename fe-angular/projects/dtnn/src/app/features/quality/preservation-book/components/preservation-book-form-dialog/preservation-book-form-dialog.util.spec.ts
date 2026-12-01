import { isReversedPeriod, withSavedContract } from './preservation-book-form-dialog.component';

describe('Thời gian nhập của bìa sổ', () => {
  it('đến ngày trước từ ngày là khoảng NGƯỢC — phải chặn lưu', () => {
    expect(isReversedPeriod(new Date(2026, 8, 30), new Date(2026, 7, 26))).toBeTrue();
  });

  it('cùng ngày (kể cả lệch giờ) hoặc đến sau từ thì hợp lệ', () => {
    expect(isReversedPeriod(new Date(2026, 8, 30, 15), new Date(2026, 8, 30, 8))).toBeFalse();
    expect(isReversedPeriod(new Date(2026, 8, 1), new Date(2026, 8, 5))).toBeFalse();
  });

  it('thiếu một đầu thì không coi là ngược', () => {
    expect(isReversedPeriod(null, new Date(2026, 8, 5))).toBeFalse();
    expect(isReversedPeriod(new Date(2026, 8, 5), null)).toBeFalse();
  });
});

describe('Sổ đã lưu mở lại khi dòng hợp đồng không còn trong danh sách', () => {
  const options = [{ key: 'HD-01|22', label: 'HD-01 · Thóc tẻ', contractNo: 'HD-01', goodsId: 22 }];

  it('thêm lựa chọn mang đúng số HĐ đã lưu để ô không trống', () => {
    const result = withSavedContract(options, {
      id: 7,
      contractNo: 'HD-09',
      goodsId: 5,
      goodsName: 'Muối hạt',
      origin: 'Việt Nam',
    });
    expect(result[0].key).toBe('HD-09|5');
    expect(result[0].label).toBe('HD-09 · Muối hạt');
    expect(result[0].origin).toBe('Việt Nam');
    expect(result).toHaveSize(2);
  });

  it('đã có trong danh sách hoặc sổ chưa có HĐ thì giữ nguyên', () => {
    expect(withSavedContract(options, { id: 7, contractNo: 'HD-01', goodsId: 22 })).toBe(options);
    expect(withSavedContract(options, { id: 7, contractNo: null })).toBe(options);
  });

  it('sổ cũ lập theo QĐ (chỉ có Số QĐ, chưa có Số HĐ) → không thêm lựa chọn, ô Số hợp đồng để trống cho người dùng chọn', () => {
    expect(withSavedContract(options, { id: 7, decisionNo: 'QD-OLD/2025', goodsId: 22 })).toBe(options);
  });

  it('HĐ còn dòng không mã hàng (sổ tự chọn Tên hàng) → dùng dòng đó, không thêm lựa chọn', () => {
    const noGoods = [{ key: 'HD-02|', label: 'HD-02', contractNo: 'HD-02', goodsId: null }];
    expect(withSavedContract(noGoods, { id: 8, contractNo: 'HD-02', goodsId: 22 })).toBe(noGoods);
  });
});
