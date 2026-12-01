import type { StatusType } from '@cdtnn-core/ui';
import type { MyWorkItem } from '../dto/my-work.dto';

/** Một badge trên thẻ việc: màu `cmmStatusBadge` + khoá i18n của chữ. */
export interface MyWorkBadge {
  status: StatusType;
  key: string;
}

/**
 * Badge của thẻ việc. Thư viện chỉ có 4 màu (`active` xanh lá · `blue` · `danger` đỏ · `disabled` xám) nên
 * Quá hạn / Sắp hết hạn cùng `danger`, phân biệt bằng chữ. Chờ duyệt dùng `blue` như badge prototype.
 */
export function myWorkBadges(item: MyWorkItem, pending: boolean, now: Date = new Date()): MyWorkBadge[] {
  if (!pending) {
    return item.signResult === 'REJECTED'
      ? [{ status: 'danger', key: 'myWork.badgeRejected' }]
      : [{ status: 'active', key: 'myWork.badgeSigned' }];
  }
  const badges: MyWorkBadge[] = [];
  const due = item.dueDate ? new Date(item.dueDate).getTime() : Number.NaN;
  if (!Number.isNaN(due) && due < now.getTime()) {
    badges.push({ status: 'danger', key: 'myWork.badgeOverdue' });
  } else if (item.dueSoon) {
    badges.push({ status: 'danger', key: 'myWork.badgeDueSoon' });
  }
  badges.push({ status: 'blue', key: 'myWork.badgePending' });
  return badges;
}

/** Đích điều hướng của 1 thẻ việc, dạng tách sẵn cho `router.navigate(commands, { queryParams })`. */
export interface MyWorkLink {
  commands: string[];
  queryParams?: Record<string, string | number>;
}

/**
 * Màn mở khi bấm thẻ việc — cùng khuôn `LINK_TEMPLATE` của thông báo ký duyệt:
 * - chứng từ ⇒ `/document-dynamic/{import|export}/{id}` (`NONE`/trống rơi về `import`: màn chứng từ chỉ nhận 2 chiều,
 *   chiều chỉ quyết định tab cây — bản ghi vẫn nạp theo id);
 * - báo cáo ⇒ `/report/viewer/{mã cấu hình}?instanceId={id}` — viewer tự mở đúng bản rồi xoá query.
 *
 * Báo cáo thiếu mã cấu hình (cấu hình đã xoá) ⇒ `null`, thẻ không bấm được thay vì mở viewer rỗng.
 */
export function myWorkLink(item: MyWorkItem): MyWorkLink | null {
  if (item.ownerTable === 'REPORT_INSTANCE') {
    if (!item.reportConfigCode) {
      return null;
    }
    return { commands: ['/report/viewer', item.reportConfigCode], queryParams: { instanceId: item.ownerId } };
  }
  const direction = item.direction?.toUpperCase() === 'EXPORT' ? 'export' : 'import';
  const commands = ['/document-dynamic', direction, String(item.ownerId)];
  return item.docTypeCode ? { commands, queryParams: { docCode: item.docTypeCode } } : { commands };
}

/** Khoảng thời gian tương đối: khoá i18n `myWork.time.*` + số. Mốc tương lai / thiếu ⇒ `null`. */
export interface RelativeTime {
  key: string;
  count: number;
}

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;

export function relativeTime(iso: string | null | undefined, now: Date = new Date()): RelativeTime | null {
  if (!iso) {
    return null;
  }
  const at = new Date(iso);
  const diff = now.getTime() - at.getTime();
  if (Number.isNaN(diff)) {
    return null;
  }
  if (diff < MINUTE) {
    return { key: 'myWork.time.justNow', count: 0 };
  }
  if (diff < HOUR) {
    return { key: 'myWork.time.minutes', count: Math.floor(diff / MINUTE) };
  }
  if (diff < DAY) {
    return { key: 'myWork.time.hours', count: Math.floor(diff / HOUR) };
  }
  return { key: 'myWork.time.days', count: Math.floor(diff / DAY) };
}
