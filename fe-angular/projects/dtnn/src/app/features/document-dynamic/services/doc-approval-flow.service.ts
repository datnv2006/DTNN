import { inject, Injectable } from '@angular/core';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import {
  SubmitApprovalDialogComponent,
  type SubmitApprovalDialogData,
} from '@features/quality/shared/components/submit-approval-dialog/submit-approval-dialog.component';
import { catchError, map, type Observable, of, switchMap, take } from 'rxjs';
import { SignMethodDialogComponent, type SignMethodDialogData } from '../components/sign-method-dialog/sign-method-dialog.component';
import { NO_APPROVAL_METHOD_MESSAGE, type SignMethod } from '../dto/doc-approval-methods.dto';
import type { DocSubmitRequest } from '../dto/document-dynamic.dto';
import { DocumentDynamicService } from './document-dynamic.service';

/** Kết quả hộp "Hình thức gửi duyệt": body gửi duyệt + tệp phê duyệt ngoài (nếu có). */
export type SubmitChoice = DocSubmitRequest & { file?: File | null; extSystem?: boolean };

/** Hình thức ký số chứng từ động hỗ trợ trên FE: USB chưa có bản cài đặt (BE cũng lọc bỏ). */
type SupportedSignMethod = Exclude<SignMethod, 'USB'>;

/**
 * Hỏi hình thức ký/duyệt THEO CHỨNG TỪ (rule ACTION_POLICY, `GET …/approval-methods`) cho cả màn chi tiết lẫn danh sách.
 * Lỗi gọi cấu hình ⇒ toast (do service) rồi `null`: không đoán hình thức khi chưa biết cấu hình.
 */
@Injectable({ providedIn: 'root' })
export class DocApprovalFlowService {
  private readonly api = inject(DocumentDynamicService);
  private readonly dialogs = inject(CommonDialogService);
  private readonly toast = inject(ToastService);

  /**
   * Loại ký qua QLVB có cho chọn "Bên ngoài" không (`submitModes` chứa EXTERNAL). Lỗi cấu hình ⇒ false:
   * rơi về đường QLVB-không-hỏi như trước (service đã toast lỗi).
   */
  offersExternal(id: number): Observable<boolean> {
    return this.api.getApprovalMethods(id).pipe(
      map((methods) => methods.submitModes.includes('EXTERNAL')),
      catchError(() => of(false)),
    );
  }

  /** Mở hộp "Hình thức gửi duyệt" chỉ với lựa chọn của chứng từ. `null` = bỏ / lỗi cấu hình. */
  chooseSubmit(id: number): Observable<SubmitChoice | null> {
    return this.api.getApprovalMethods(id).pipe(
      switchMap((methods) =>
        this.dialogs.openDialog(
          SubmitApprovalDialogComponent,
          {
            allowFile: true,
            submitModes: methods.submitModes,
            signMethods: methods.signMethods,
            defaultSignMethod: methods.defaultSignMethod,
          } satisfies SubmitApprovalDialogData,
          { width: '520px' },
        ),
      ),
      take(1),
      map((value) => (value as SubmitChoice | null) ?? null),
      catchError(() => of(null)),
    );
  }

  /**
   * Loại chữ ký số để Phê duyệt: 1 hình thức ⇒ đi thẳng; >1 ⇒ hỏi (chọn sẵn mặc định); không có ⇒ báo và `null`.
   * Người gọi: `SIM` ⇒ màn ký SIM; `REMOTE` ⇒ hộp PIN + `approve`.
   */
  chooseApprove(id: number): Observable<SupportedSignMethod | null> {
    return this.api.getApprovalMethods(id).pipe(
      switchMap((methods): Observable<SupportedSignMethod | null> => {
        const usable = methods.signMethods.filter((m): m is SupportedSignMethod => m !== 'USB');
        if (usable.length === 0) {
          this.toast.error(NO_APPROVAL_METHOD_MESSAGE);
          return of(null);
        }
        if (usable.length === 1) {
          return of(usable[0]);
        }
        const preset = methods.defaultSignMethod;
        return this.dialogs
          .openDialog(
            SignMethodDialogComponent,
            {
              methods: usable,
              defaultMethod: preset && preset !== 'USB' ? preset : null,
            } satisfies SignMethodDialogData,
            { width: '420px' },
          )
          .pipe(
            take(1),
            map((value) => (value as SupportedSignMethod | null) ?? null),
          );
      }),
      catchError(() => of(null)),
    );
  }
}
