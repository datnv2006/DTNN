import { fakeAsync, tick } from '@angular/core/testing';
import { type Observable, of, throwError } from 'rxjs';
import type { SimTransaction } from '../dto/sim-sign.dto';
import { describeEnd, isTerminalStatus, POLL_INTERVAL_MS, pollTransaction, type SimEnd } from './sim-sign-poll';

const tx = (status: string, extra: Partial<SimTransaction> = {}): SimTransaction => ({
  transactionId: 'T1',
  status,
  ...extra,
});

describe('pollTransaction (ĐT §7.5)', () => {
  /** Mỗi lần hỏi lấy phần tử kế; `Error` = lỗi mạng. */
  function run(script: Array<SimTransaction | Error>, ticks: number) {
    let calls = 0;
    const seen: string[] = [];
    let completed = false;
    const fetch = (): Observable<SimTransaction> => {
      const item = script[Math.min(calls++, script.length - 1)];
      return item instanceof Error ? throwError(() => item) : of(item);
    };
    const sub = pollTransaction(fetch).subscribe({
      next: (t) => seen.push(t.status),
      complete: () => {
        completed = true;
      },
    });
    tick(POLL_INTERVAL_MS * ticks);
    sub.unsubscribe();
    return { calls, seen, completed };
  }

  it('không hỏi ngay lúc đăng ký, rồi hỏi mỗi 2 giây', fakeAsync(() => {
    expect(run([tx('WAITING_CONFIRM')], 0).calls).toBe(0);
    expect(run([tx('WAITING_CONFIRM')], 3).calls).toBe(3);
  }));

  it('dừng ngay khi COMPLETED và phát lần cuối', fakeAsync(() => {
    const r = run([tx('WAITING_CONFIRM'), tx('COMPLETED')], 10);
    expect(r.seen).toEqual(['WAITING_CONFIRM', 'COMPLETED']);
    expect(r.calls).toBe(2);
    expect(r.completed).toBeTrue();
  }));

  for (const end of ['FAILED', 'EXPIRED', 'CANCELLED']) {
    it(`dừng ở ${end}`, fakeAsync(() => {
      const r = run([tx('WAITING_CONFIRM'), tx(end)], 10);
      expect(r.calls).toBe(2);
      expect(r.completed).toBeTrue();
    }));
  }

  it('trạng thái lạ (SIGNATURE_RECEIVED, ...) KHÔNG dừng, hỏi tiếp tới trạng thái kết thúc', fakeAsync(() => {
    const r = run([tx('SIGNATURE_RECEIVED'), tx('SOMETHING_NEW'), tx('COMPLETED')], 10);
    expect(r.seen).toEqual(['SIGNATURE_RECEIVED', 'SOMETHING_NEW', 'COMPLETED']);
    expect(r.calls).toBe(3);
  }));

  it('lỗi mạng một lần hỏi bị bỏ qua và hỏi tiếp, không kết thúc giao dịch', fakeAsync(() => {
    const r = run([new Error('offline'), new Error('offline'), tx('COMPLETED')], 10);
    expect(r.seen).toEqual(['COMPLETED']);
    expect(r.calls).toBe(3);
  }));
});

describe('describeEnd / isTerminalStatus (ĐT §9.2)', () => {
  it('chỉ 4 trạng thái là kết thúc', () => {
    expect(['PREPARED', 'WAITING_CONFIRM', 'SIGNATURE_RECEIVED', 'X'].some(isTerminalStatus)).toBeFalse();
    expect(['COMPLETED', 'FAILED', 'EXPIRED', 'CANCELLED'].every(isTerminalStatus)).toBeTrue();
  });

  it('chưa kết thúc ⇒ null', () => {
    expect(describeEnd(tx('SIGNATURE_RECEIVED'))).toBeNull();
  });

  it('COMPLETED ⇒ completed', () => {
    expect(describeEnd(tx('COMPLETED'))).toEqual({ kind: 'completed' });
  });

  it('FAILED ⇒ "Ký số thất bại: {errorMessage}"', () => {
    expect(describeEnd(tx('FAILED', { errorMessage: 'Người dùng từ chối' }))).toEqual({
      kind: 'failed',
      message: 'Ký số thất bại: Người dùng từ chối',
    });
  });

  it('EXPIRED không errorMessage ⇒ câu hết thời gian chờ PIN', () => {
    const expected: SimEnd = { kind: 'failed', message: 'Quá thời gian chờ nhập PIN trên điện thoại.' };
    expect(describeEnd(tx('EXPIRED'))).toEqual(expected);
    expect(describeEnd(tx('EXPIRED', { errorMessage: '  ' }))).toEqual(expected);
  });

  it('EXPIRED có errorMessage ⇒ dùng errorMessage', () => {
    expect(describeEnd(tx('EXPIRED', { errorMessage: 'Hết hạn' }))).toEqual({
      kind: 'failed',
      message: 'Ký số thất bại: Hết hạn',
    });
  });

  it('CANCELLED ⇒ "Đã huỷ yêu cầu ký số."', () => {
    expect(describeEnd(tx('CANCELLED'))).toEqual({ kind: 'failed', message: 'Đã huỷ yêu cầu ký số.' });
  });
});
