import { ReportInstance } from '../dto/report-viewer.dto';

/** Giá trị các cột danh sách theo Bảng T2 (spec 002) — ghi đè các cột người lập sẵn có. */
export interface PerformerColumnValues {
  orgName: string;
  createdUserName: string;
  createdAt: string;
  createdUserPosition: string;
  reasonText: string;
}

/**
 * Báo cáo bật `reportView.performerColumns`: cột Người thực hiện / Ngày thực hiện / Chức vụ lấy người tác động cuối
 * thay cho người lập, cột Đơn vị hiện "mã - tên", thêm cột Lý do hủy/từ chối ("—" khi trống).
 */
export function performerColumnValues(row: ReportInstance): PerformerColumnValues {
  const name = row.orgName || (row.orgId != null ? `ID: ${row.orgId}` : '-');
  const reason = row.reason?.trim();
  return {
    orgName: row.orgCode ? `${row.orgCode} - ${name}` : name,
    createdUserName: row.performerName || '-',
    createdAt: row.performedAt || '-',
    createdUserPosition: row.performerPosition || '-',
    reasonText: reason || '—',
  };
}
