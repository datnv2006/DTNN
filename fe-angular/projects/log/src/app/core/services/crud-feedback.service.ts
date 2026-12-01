import { inject, Injectable } from '@angular/core';
import {
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { Observable } from 'rxjs';

/** Cấu hình một lượt xoá mềm. */
export interface SoftDeleteConfig {
  /** Lời gọi API xoá — gọi lúc người dùng bấm Xác nhận, không gọi trước. */
  delete$: () => Observable<unknown>;
  /** Key i18n câu báo xoá xong, vd `apDomain.message.deleteSuccess`. */
  successKey: string;
  /** Chạy sau khi xoá xong — thường là nạp lại danh sách. */
  onDone: () => void;
}

/** Cấu hình một lượt xoá HẲN. Khác `SoftDeleteConfig`: cần câu diễn giải hệ quả riêng. */
export interface HardDeleteConfig extends SoftDeleteConfig {
  /**
   * Key i18n câu diễn giải hệ quả, hiện Ở TRÊN câu hỏi.
   *
   * Bắt buộc truyền, không có mặc định: xoá hẳn thì hệ quả mỗi màn mỗi khác (mất vết, ngừng ghi
   * log, đứt tham chiếu…) và người dùng phải đọc đúng cái sắp xảy ra trước khi bấm.
   */
  descriptionKey: string;
}

/**
 * Toast + hộp xác nhận dùng CHUNG cho mọi màn CRUD.
 *
 * <p><b>Nguồn câu chữ:</b> `Document/business/docs/GPCP-Component-Docs.html` mục `#notification`
 * và `#confirmmodal` (Rule/frontend-angular.md §11.7 — "cấm tự dựng toast / hộp xác nhận riêng
 * cho màn của mình", "cấm mỗi màn tự chế câu confirm").</p>
 *
 * <p>Trước khi có lớp này, 5 màn CRUD chép nguyên khối ~25 dòng `confirmDelete` của nhau, mỗi màn
 * một bộ câu chữ riêng (`<feature>.message.deleteTitle`), và toast lỗi thì nhét thẳng câu lỗi của
 * backend làm <b>title</b> — sai cả 2 điều §11.7 chốt: title phải ngắn một dòng, phần diễn giải để
 * ở detail; toast lỗi phải `sticky`.</p>
 */
@Injectable({ providedIn: 'root' })
export class CrudFeedbackService {
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  /**
   * Hộp xác nhận **xoá mềm** cho màn danh mục — câu chữ chuẩn của component doc §confirmmodal
   * mẫu DELETE, gồm 2 dòng: hệ quả (bản ghi chuyển trạng thái) rồi mới tới câu hỏi.
   *
   * <p>Dòng hệ quả là phần trước đây bị thiếu: backend không xoá dòng mà set `STATUS = 0`
   * (Rule §11.13), người dùng chỉ thấy câu "Bạn có chắc chắn muốn xóa..." sẽ tưởng mất dữ liệu.</p>
   *
   * <p>⚠️ Chỉ dùng cho **danh mục**. Dòng trong lưới con của form chi tiết là <b>xoá thật</b>
   * (§11.13) — đừng gọi hàm này ở đó, câu "sẽ chuyển trạng thái" là nói dối.</p>
   */
  confirmSoftDelete(config: SoftDeleteConfig): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        // `description` render bằng innerHTML nên xuống dòng bằng <br> (xem template của lib).
        description: this.translate.instant('common.deleteConfirm', {
          status: this.translate.instant('common.inactive'),
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          config.delete$().subscribe({
            next: () => {
              dialogRef.close(true);
              this.showSuccess(config.successKey);
              config.onDone();
            },
            // Lỗi HTTP đã có toast từ AppInterceptor -> Rule §6 cấm feature toast lại.
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /**
   * Hộp xác nhận **xoá HẲN** (hard delete) — dùng cho bảng cấu hình, không phải danh mục.
   *
   * <p>Tách khỏi {@link confirmSoftDelete} vì câu chữ của nó ("Bản ghi sẽ chuyển trạng thái Hết
   * hiệu lực") <b>nói sai sự thật</b> khi backend `DELETE` thật: người dùng đọc xong tưởng còn
   * cứu được, bấm Xác nhận rồi mới biết dữ liệu đã mất.</p>
   *
   * <p>Vẫn đi qua `DialogConfirmComponent` của lib để câu chữ, icon và bố cục nút thống nhất —
   * Rule §11.7 cấm mỗi màn tự chế hộp xác nhận riêng.</p>
   */
  confirmHardDelete(config: HardDeleteConfig): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        // `description` render bằng innerHTML nên xuống dòng bằng <br> (xem template của lib).
        description: `${this.translate.instant(config.descriptionKey)}<br>${this.translate.instant('common.deleteHardConfirm')}`,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          config.delete$().subscribe({
            next: () => {
              dialogRef.close(true);
              this.showSuccess(config.successKey);
              config.onDone();
            },
            // Lỗi HTTP đã có toast từ AppInterceptor -> Rule §6 cấm feature toast lại.
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Toast thành công — biến thể chỉ tiêu đề (h56) của component doc §notification. */
  showSuccess(titleKey: string): void {
    this.toastService.success(this.translate.instant(titleKey));
  }

  /**
   * Toast lỗi cho lỗi **KHÔNG đi qua HTTP** — đọc file hỏng, parse lỗi, validate cục bộ.
   *
   * <p><b>Đừng dùng cho lỗi HTTP.</b> `AppInterceptor` đã bắt mọi lỗi HTTP (trừ 401) và toast qua
   * `ExceptionHandler.handleError`; feature toast thêm lần nữa là ra <b>2 toast</b> cho một lỗi —
   * đúng cái Rule/frontend-angular.md §6 cấm ("cấm bắt lại lỗi HTTP chung ở feature").</p>
   *
   * <p>⚠️ Toast của đối tác hiện title hardcode `'Error'` (tiếng Anh, không qua i18n) và
   * <b>không</b> `sticky` — lệch §11.7 + §9. `exception-handler.ts` là file `[VENDORED]`, §0 cấm
   * sửa tay; muốn đúng thì phải xin đối tác thêm cơ chế cho request tự lo phần báo lỗi.</p>
   */
  showLocalError(titleKey: string): void {
    this.toastService.error(this.translate.instant(titleKey), this.translate.instant('common.tryAgain'), {
      sticky: true,
    });
  }
}
