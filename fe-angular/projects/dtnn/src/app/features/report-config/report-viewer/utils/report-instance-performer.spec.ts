import { ReportInstance } from '../dto/report-viewer.dto';
import { performerColumnValues } from './report-instance-performer';

describe('performerColumnValues (Bảng T2)', () => {
  const row = (extra: Partial<ReportInstance>): ReportInstance =>
    ({ reportInstanceId: 1, reportConfigId: 57, params: {}, approvalStatus: 'APPROVED', hasUnsignedFile: true, hasCurrentFile: true, ...extra }) as ReportInstance;

  it('fills the existing columns with the last actor, their position and "code - name" for the unit', () => {
    expect(performerColumnValues(row({
      orgCode: 'DK-HN-01', orgName: 'Điểm kho Phúc Lý', performerName: 'ktv.pl - Lê Văn Điểm',
      performedAt: '27/10/2026 09:05:07', performerPosition: 'Trưởng điểm kho',
    }))).toEqual({
      orgName: 'DK-HN-01 - Điểm kho Phúc Lý', createdUserName: 'ktv.pl - Lê Văn Điểm',
      createdAt: '27/10/2026 09:05:07', createdUserPosition: 'Trưởng điểm kho', reasonText: '—',
    });
  });

  it('shows the reason of a rejected or cancelled report and a dash when empty', () => {
    expect(performerColumnValues(row({ approvalStatus: 'REJECTED', reason: 'Thiếu số liệu' })).reasonText).toBe('Thiếu số liệu');
    expect(performerColumnValues(row({ approvalStatus: 'CANCELLED', reason: '  ' })).reasonText).toBe('—');
  });

  it('falls back to dashes and the plain unit name when the backend sends nothing', () => {
    expect(performerColumnValues(row({ orgName: 'Điểm kho Phúc Lý' }))).toEqual({
      orgName: 'Điểm kho Phúc Lý', createdUserName: '-', createdAt: '-', createdUserPosition: '-', reasonText: '—',
    });
  });
});
