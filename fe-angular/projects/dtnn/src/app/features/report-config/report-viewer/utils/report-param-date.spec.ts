import { formatReportParamDate } from './report-param-date';

describe('formatReportParamDate', () => {
  const date = new Date(2026, 0, 1);

  it('mặc định dd/MM/yyyy — mẫu backend đọc khi tham số không khai FORMAT', () => {
    expect(formatReportParamDate(date)).toBe('01/01/2026');
    expect(formatReportParamDate(date, '  ')).toBe('01/01/2026');
  });

  it('theo FORMAT kiểu Java của tham số', () => {
    expect(formatReportParamDate(date, 'dd/MM/yyyy')).toBe('01/01/2026');
    expect(formatReportParamDate(new Date(2026, 10, 1), 'MM/yyyy')).toBe('11/2026');
    expect(formatReportParamDate(date, 'yyyy')).toBe('2026');
  });
});
