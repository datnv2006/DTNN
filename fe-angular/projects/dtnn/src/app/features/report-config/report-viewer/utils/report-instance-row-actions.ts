import { RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { REPORT_INSTANCE_ACTION, REPORT_INSTANCE_ROW_ACTIONS } from '../constants/report-viewer.const';
import { ReportInstance } from '../dto/report-viewer.dto';
import { ReportViewPolicy } from './report-parameter-rules';

/**
 * Menu thao tác cho từng dòng báo cáo đã lập:
 * - Luôn có: Xem chi tiết
 * - Dự thảo (DRAFT): Gửi duyệt · Xóa (Xóa ẩn khi báo cáo khai `reportView.delete = false`)
 * - Chờ duyệt (PENDING): Phê duyệt · Từ chối — CHỈ người được giao bước đang chờ (`canSign`); người khác chỉ Xem
 * - Đã duyệt (APPROVED): Hủy — CHỈ khi backend trả `canCancel`
 * - Từ chối / Hủy: Xem chi tiết
 */
export function instanceRowActions(row?: ReportInstance, policy: ReportViewPolicy = {}): RowActionMenuItem[] {
  const status = (row?.approvalStatus || '').toUpperCase();
  if (status === 'DRAFT') {
    return policy.delete === false
      ? REPORT_INSTANCE_ROW_ACTIONS.DRAFT.filter((item) => item.action !== REPORT_INSTANCE_ACTION.DELETE)
      : REPORT_INSTANCE_ROW_ACTIONS.DRAFT;
  }
  if (status === 'PENDING' && row?.canSign) {
    return REPORT_INSTANCE_ROW_ACTIONS.PENDING;
  }
  if (status === 'APPROVED' && row?.canCancel) {
    return REPORT_INSTANCE_ROW_ACTIONS.APPROVED_CANCELLABLE;
  }
  return REPORT_INSTANCE_ROW_ACTIONS.DEFAULT;
}

/** Nút trong popup chi tiết (prototype): như menu dòng nhưng bỏ Xem chi tiết và Xóa (Xóa chỉ ở menu dòng). */
export function detailRowActions(row: ReportInstance): RowActionMenuItem[] {
  const hidden = new Set<string>([REPORT_INSTANCE_ACTION.VIEW_DETAIL, REPORT_INSTANCE_ACTION.DELETE]);
  return instanceRowActions(row).filter((item) => !hidden.has(item.action));
}
