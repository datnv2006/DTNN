import { catchError, EMPTY, exhaustMap, type Observable, takeWhile, timer } from 'rxjs';
import type { SimTransaction } from '../dto/sim-sign.dto';

/** Trạng thái kết thúc (ĐT §7.5). Mọi trạng thái khác — kể cả trạng thái lạ — là "hỏi tiếp". */
export const TERMINAL_STATUSES: readonly string[] = ['COMPLETED', 'FAILED', 'EXPIRED', 'CANCELLED'];

export const isTerminalStatus = (status: string): boolean => TERMINAL_STATUSES.includes(status);

export const POLL_INTERVAL_MS = 2000;

/**
 * Hỏi giao dịch mỗi `periodMs` (ĐT §7.5) cho tới khi kết thúc; phát mọi lần trả lời, lần cuối là trạng thái kết thúc.
 * Lỗi một lần hỏi (mạng, 5xx) bị bỏ qua và hỏi tiếp — không kết thúc giao dịch, server tự hết hạn.
 * `exhaustMap`: lần hỏi trước chưa về thì bỏ nhịp này, tránh hủy liên tục khi mạng chậm hơn chu kỳ.
 */
export function pollTransaction(
  fetch: () => Observable<SimTransaction>,
  periodMs: number = POLL_INTERVAL_MS,
): Observable<SimTransaction> {
  return timer(periodMs, periodMs).pipe(
    exhaustMap(() => fetch().pipe(catchError(() => EMPTY))),
    takeWhile((tx) => !isTerminalStatus(tx.status), true),
  );
}

export type SimEnd = { kind: 'completed' } | { kind: 'failed'; message: string };

/** Giao dịch kết thúc → câu hiển thị (ĐT §9.2). `null` nếu chưa kết thúc. */
export function describeEnd(tx: SimTransaction): SimEnd | null {
  switch (tx.status) {
    case 'COMPLETED':
      return { kind: 'completed' };
    case 'CANCELLED':
      return { kind: 'failed', message: 'Đã huỷ yêu cầu ký số.' };
    case 'FAILED':
    case 'EXPIRED': {
      const detail = tx.errorMessage?.trim();
      if (detail) {
        return { kind: 'failed', message: `Ký số thất bại: ${detail}` };
      }
      return {
        kind: 'failed',
        message: tx.status === 'EXPIRED' ? 'Quá thời gian chờ nhập PIN trên điện thoại.' : 'Ký số thất bại.',
      };
    }
    default:
      return null;
  }
}

/** Giao dịch còn chờ (để theo dõi tiếp khi tạo mới bị 409 SIGN_ALREADY_PENDING). */
export const isPendingStatus = (status: string): boolean => !isTerminalStatus(status);
