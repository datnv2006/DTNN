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

/** Cấu hình một lượt xoá mềm.
 * 
 * @param delete$ Lời gọi API xoá — gọi lúc người dùng bấm Xác nhận, không gọi trước.
 * @param successKey Key i18n câu báo xoá xong, vd `apDomain.message.deleteSuccess`.
 * @param onDone Chạy sau khi xoá xong — thường là nạp lại danh sách.
 */
export interface SoftDeleteConfig {
  delete$: () => Observable<unknown>;
  successKey: string;
  onDone: () => void;
}

/** Cấu hình hộp xác nhận tuỳ chỉnh 
 * @param titleKey Key i18n câu báo lỗi, vd `apDomain.message.deleteError`.
 * @param descriptionKey Key i18n câu báo lỗi, vd `apDomain.message.deleteError`.
 * @param iconType Icon type.
 * @param btnCancelLabel Key i18n câu báo lỗi, vd `apDomain.message.deleteError`.
 * @param btnConfirmLabel Key i18n câu báo lỗi, vd `apDomain.message.deleteError`.
 * @param onConfirm Xử lý khi user bấm Xác nhận.
 */
export interface ConfirmConfig {
  titleKey: string;
  descriptionKey: string;
  iconType?: DIALOG_ICON_ENUM;
  btnCancelLabel?: string;
  btnConfirmLabel?: string;
  /** Xử lý khi user bấm Xác nhận. */
  onConfirm: () => void;
  /** Gọi khi hộp bị đóng mà không xác nhận (bấm Quay lại / Hủy / ESC) — vd khôi phục ô vừa đổi. */
  onCancel?: () => void;
}

/** Toast + hộp xác nhận dùng CHUNG cho mọi màn CRUD.
 * @param dialogService Service hộp thoại.
 * @param toastService Service toast.
 * @param translate Service dịch.
 */
@Injectable({ providedIn: 'root' })
export class CrudFeedbackService {
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  /**
   * Hộp xác nhận tuỳ chỉnh — dùng cho bulk actions, policy actions, và mọi thao tác cần hỏi trước khi gọi.
   *
   * @param config Cấu hình: `titleKey`/`descriptionKey` là i18n key cho title/description của dialog;
   *               `onConfirm` được gọi khi user bấm Xác nhận (không gọi API ở đây — gọi trong `onConfirm`);
   *               `successKey` tuỳ chọn — nếu truyền thì tự động showSuccess sau khi `onConfirm` xong.
   */
  confirm(config: ConfirmConfig): void {
    const {
      titleKey,
      descriptionKey,
      iconType = DIALOG_ICON_ENUM.WARNING,
      btnCancelLabel = 'common.back',
      btnConfirmLabel = 'common.confirm',
      onConfirm,
      onCancel,
    } = config;

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: titleKey,
        description: descriptionKey,
        iconType,
        btnCancelLabel,
        btnConfirmLabel,
        submitHandler: (dialogRef: DynamicDialogRef) => {
          try {
            onConfirm();
            dialogRef.close(true);
          } catch {
            dialogRef.close(false);
          }
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe((confirmed) => {
        if (!confirmed) {
          onCancel?.();
        }
      });
  }

  /**
   * Hỏi xác nhận trước khi bỏ các thay đổi chưa lưu.
   * @param onDiscard Gọi khi user xác nhận bỏ thay đổi.
   * @param onCancel Gọi khi user giữ lại thay đổi (tuỳ chọn).
   */
  confirmDiscardChanges(onDiscard: () => void, onCancel?: () => void): void {
    this.confirm({
      titleKey: 'common.discardTitle',
      descriptionKey: 'common.discardConfirm',
      iconType: DIALOG_ICON_ENUM.WARNING,
      btnCancelLabel: 'common.cancel',
      btnConfirmLabel: 'common.confirm',
      onConfirm: onDiscard,
      onCancel,
    });
  }

  /** Hộp xác nhận **xoá mềm** cho màn danh mục.
   * @param config Cấu hình xoá mềm.
   */
  confirmSoftDelete(config: SoftDeleteConfig): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        description: this.translate.instant('common.deleteConfirm', {
          status: this.translate.instant('common.inactive'),
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        subtitle: 'common.deleteSubtitle', // Figma Popup/Top phụ đề (chỉ hiện ở theme dtnn_v1)
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          config.delete$().subscribe({
            next: () => {
              dialogRef.close(true);
              this.showSuccess(config.successKey);
              config.onDone();
            },
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Hộp xác nhận **xoá hẳn** (hard delete).
   * @param config Cấu hình xoá hẳn.
   */
  confirmHardDelete(config: SoftDeleteConfig): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        description: this.translate.instant('common.deleteConfirmHard'),
        iconType: DIALOG_ICON_ENUM.DELETE,
        subtitle: 'common.deleteSubtitle', // Figma Popup/Top phụ đề (chỉ hiện ở theme dtnn_v1)
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          config.delete$().subscribe({
            next: () => {
              dialogRef.close(true);
              this.showSuccess(config.successKey);
              config.onDone();
            },
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Hộp xác nhận SỬA — cho màn có tác động policy/hệ thống (vd. audit-config).
   * Tách khỏi {@link confirmSoftDelete}/{@link confirmHardDelete} vì câu chữ khác
   * (SAVE chứ không phải DELETE).
   *
   * @param config Cấu hình cập nhật: `confirm$` chạy đúng lúc user bấm Xác nhận; `successKey`
   *               là key i18n câu báo lưu xong; `onDone` chạy sau khi lưu xong; `onCancel` chạy khi
   *               hộp đóng mà KHÔNG lưu được (API lỗi, bấm Quay lại, ESC) — để màn gọi mở khoá form.
   */
  confirmUpdate(config: {
    confirm$: () => Observable<unknown>;
    successKey: string;
    onDone: () => void;
    onCancel?: () => void;
  }): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.updateTitle',
        description: this.translate.instant('common.updateConfirm'),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.save',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          config.confirm$().subscribe({
            next: () => {
              dialogRef.close(true);
              this.showSuccess(config.successKey);
              config.onDone();
            },
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe((saved) => {
        if (!saved) {
          config.onCancel?.();
        }
      });
  }

  /** Toast thành công — biến thể chỉ tiêu đề (h56) của component doc §notification. */
  showSuccess(titleKey: string, params?: Record<string, unknown>): void {
    this.toastService.success(this.translate.instant(titleKey, params));
  }

  /** Toast cảnh báo cho thao tác không khả dụng do trạng thái nghiệp vụ. */
  showWarning(titleKey: string): void {
    this.toastService.warn(this.translate.instant(titleKey));
  }

  /**
   * Toast lỗi cho lỗi **KHÔNG đi qua HTTP**.
   * @param titleKey Key i18n câu báo lỗi, vd `apDomain.message.deleteError`.
   */
  showLocalError(titleKey: string): void {
    this.toastService.error(this.translate.instant(titleKey), this.translate.instant('common.tryAgain'), {
      sticky: true,
    });
  }
}
