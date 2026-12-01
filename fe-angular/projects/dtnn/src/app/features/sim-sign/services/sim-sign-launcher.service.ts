import { inject, Injectable } from '@angular/core';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { apiDtnn } from '@core/api.dtnn.const';
import { catchError, map, type Observable, of, switchMap, take, tap } from 'rxjs';
import { SimSignDialogComponent, type SimSignDialogData } from '../components/sim-sign-dialog/sim-sign-dialog.component';
import type { SimSignConfig, SimSignOutcome, SimSignTarget } from '../dto/sim-sign.dto';
import { SimSignApiService } from './sim-sign-api.service';

export const CONFIG_FAILED_MESSAGE = 'Không lấy được cấu hình ký số, vui lòng thử lại.';
export const SUBMITTED_NEED_SIGN_MESSAGE = 'Văn bản đã gửi, vui lòng ký số để hoàn tất bước của bạn.';

/**
 * BE báo `simSignRequired=true` ở kết quả gửi duyệt khi SIM bật: bước của người gửi còn mở, phải ký bằng màn SIM.
 * Chấp nhận cả envelope `{data:…}` lẫn dữ liệu trần.
 */
export function isSimSignRequired(response: unknown): boolean {
  const body = response as { simSignRequired?: unknown; data?: { simSignRequired?: unknown } | null } | null;
  return body?.simSignRequired === true || body?.data?.simSignRequired === true;
}

/** Gốc API từng luồng có ký SIM — ghép `/{id}/sim-sign/document|save` (ĐT §8). */
export const SIM_SIGN_BASE = apiDtnn.simSign.base;

/**
 * Cổng vào ký số SIM cho 3 luồng duyệt. Chỗ đang mở hộp PIN / xác nhận duyệt gọi {@link sign} trước:
 * - `disabled` — cấu hình trả `enabled=false` ⇒ chạy luồng cũ y nguyên. Không lấy được cấu hình (5xx/mạng) KHÔNG phải
 *   `disabled`: báo lỗi và trả `cancelled` — luồng cũ sẽ bị BE từ chối 409 khi SIM đang bật;
 * - `signed`   — đã ký và BE đã lưu bản ký ⇒ chỉ cần tải lại dữ liệu (toast "Ký số thành công" do màn ký hiện);
 * - `cancelled` — người dùng bỏ ⇒ không làm gì.
 */
@Injectable({ providedIn: 'root' })
export class SimSignLauncher {
  private readonly api = inject(SimSignApiService);
  private readonly dialogs = inject(CommonDialogService);
  private readonly toast = inject(ToastService);

  sign(target: SimSignTarget): Observable<SimSignOutcome> {
    return this.api.config().pipe(
      take(1),
      map((config): SimSignConfig | null => config),
      catchError(() => {
        this.toast.error(CONFIG_FAILED_MESSAGE);
        return of(null);
      }),
      switchMap((config) => {
        if (!config) {
          return of<SimSignOutcome>('cancelled');
        }
        return config.enabled ? this.open({ target, config }) : of<SimSignOutcome>('disabled');
      }),
    );
  }

  /**
   * Ký số SIM đang bật? `null` = không lấy được cấu hình (đã báo lỗi bằng toast) ⇒ người gọi dừng, KHÔNG rơi về luồng
   * cũ. Dùng để bỏ bước hỏi PIN ở màn gửi duyệt: khi SIM bật, PIN chỉ thu ở màn "Ký số SIM".
   */
  isEnabled(): Observable<boolean | null> {
    return this.api.config().pipe(
      take(1),
      map((config): boolean | null => config.enabled),
      catchError(() => {
        this.toast.error(CONFIG_FAILED_MESSAGE);
        return of(null);
      }),
    );
  }

  /**
   * Sau khi gửi duyệt thành công: nếu `response.simSignRequired` thì mở màn ký ngay cho văn bản đó. Đóng màn mà chưa ký
   * ⇒ văn bản vẫn "Chờ duyệt" (nút Phê duyệt còn đó) và hiện toast nhắc. Không yêu cầu ký ⇒ phát `null`, không làm gì.
   */
  signAfterSubmit(target: SimSignTarget, response: unknown): Observable<SimSignOutcome | null> {
    if (!isSimSignRequired(response)) {
      return of(null);
    }
    return this.sign(target).pipe(
      tap((outcome) => {
        if (outcome !== 'signed') {
          this.toast.info(SUBMITTED_NEED_SIGN_MESSAGE);
        }
      }),
    );
  }

  private open(data: SimSignDialogData): Observable<SimSignOutcome> {
    return this.dialogs
      .openDialog(SimSignDialogComponent, data, { width: '1100px', dismissableMask: false })
      .pipe(
        take(1),
        map((result) => (result === 'signed' ? 'signed' : 'cancelled')),
      );
  }
}
