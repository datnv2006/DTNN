import type { TranslateService } from '@ngx-translate/core';
import { buildPeriodText, lowerFirst, tidySentence } from './report-instance-text';

/** Dịch giả: trả khoá + tham số để kiểm đúng nhánh và đúng giá trị truyền vào. */
const translate = {
  instant: (key: string, params?: Record<string, unknown>) => `${key.split('.').pop()}(${JSON.stringify(params)})`,
} as unknown as TranslateService;

describe('report-instance-text', () => {
  describe('buildPeriodText', () => {
    it('kỳ Năm + khoảng ngày từ tham số của form (dd/MM/yyyy)', () => {
      const text = buildPeriodText(translate, {
        p_CHUKYBC: 'N',
        p_TIME: '01/01/2026',
        p_TuNgay: '01/01/2026',
        p_DenNgay: '31/12/2026',
      });
      expect(text).toBe('year({"year":2026}) range({"from":"01/01/2026","to":"31/12/2026"})');
    });

    it('kỳ Tháng lấy từ bản đã lập (periodType + time yyyy-MM-dd của backend)', () => {
      expect(buildPeriodText(translate, {}, 'T', '2026-11-01')).toBe('month({"month":"11","year":2026})');
    });

    it('kỳ Quý tính quý theo tháng của thời gian', () => {
      expect(buildPeriodText(translate, { PERIOD_TYPE: 'Q', TIME: '2026-08-01' })).toBe(
        'quarter({"quarter":3,"year":2026})',
      );
    });

    it('thiếu một trong hai ngày thì bỏ khoảng ngày; không có thời gian thì bỏ kỳ', () => {
      expect(buildPeriodText(translate, { p_TuNgay: '01/01/2026' })).toBe('');
      expect(buildPeriodText(translate, null, '-', '-')).toBe('');
    });
  });

  it('lowerFirst hạ chữ đầu để đặt giữa câu', () => {
    expect(lowerFirst('Báo cáo chất lượng gạo xuất kho')).toBe('báo cáo chất lượng gạo xuất kho');
    expect(lowerFirst(null)).toBe('');
  });

  it('tidySentence gộp khoảng trắng khi một phần câu trống', () => {
    expect(tidySentence('Xác nhận lưu biểu mẫu x  của  ?')).toBe('Xác nhận lưu biểu mẫu x của?');
  });
});
