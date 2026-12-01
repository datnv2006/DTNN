import { inject, Injectable } from '@angular/core';
import { CommonDialogService, DIALOG_ICON_ENUM, DialogConfirmComponent, ToastService } from '@cdtnn-core/ui';
import { SIM_SIGN_BASE, SimSignLauncher } from '@features/sim-sign/services/sim-sign-launcher.service';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, EMPTY, Observable, switchMap } from 'rxjs';
import {
  ReasonDialogLabels,
  RejectDialogComponent,
} from '../../quality/shared/components/reject-dialog/reject-dialog.component';
import { openBlobInNewTab } from '../shared/services/file-download.util';
import { CANCEL_REASON_MAX_LENGTH } from './constants/report-viewer.const';
import { ReportInstance, ReportInstanceFileVariant } from './dto/report-viewer.dto';
import { ReportViewerFacade } from './report-viewer.facade';
import { ReportViewerService } from './services/report-viewer.service';
import { ReportViewerStore } from './store/report-viewer.store';
import { buildPeriodText, lowerFirst, tidySentence } from './utils/report-instance-text';

/** Bản báo cáo sắp lập — chưa có trên server. */
export interface DraftInstance {
  orgId: number | null;
  orgName: string;
  params: Record<string, unknown>;
}

type ConfirmKind = 'save' | 'saveAndSubmit' | 'submit' | 'approve' | 'cancel';

/**
 * Luồng của một bản báo cáo đã lập theo prototype `cl-bao-cao-common.js`: Lưu · Lưu và gửi duyệt ·
 * Gửi duyệt · Phê duyệt (hỏi xác nhận → Ký số nhập PIN) · Từ chối (nhập lý do — backend bắt buộc) · Xóa.
 *
 * Tách khỏi `ReportViewerFacade` để facade đó giữ phần xem/xuất. Mỗi hàm gọi `onDone(bản mới)` khi
 * thành công để màn hình quyết định đóng popup hay hiện tiếp bản đã ký.
 */
@Injectable()
export class ReportInstanceActionsFacade {
  private readonly service = inject(ReportViewerService);
  private readonly store = inject(ReportViewerStore);
  private readonly viewer = inject(ReportViewerFacade);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly simSign = inject(SimSignLauncher);

  /** Chỉ nhận PDF của lần mở chi tiết GẦN NHẤT — bấm dòng A rồi dòng B, file A về muộn không được đè lên B. */
  private fileRequestId = 0;

  /** Lưu bản Dự thảo; `submit` = Lưu và gửi duyệt. */
  save(draft: DraftInstance, submit: boolean, onDone: (row: ReportInstance) => void): void {
    const form = this.store.getForm();
    if (!form) {
      return;
    }
    const kind: ConfirmKind = submit ? 'saveAndSubmit' : 'save';
    this.confirm(kind, draft.orgName, buildPeriodText(this.translate, draft.params), () => {
      const created$ = this.service.createInstance({
        reportConfigId: form.reportConfigId,
        orgId: draft.orgId,
        orgName: draft.orgName,
        params: draft.params,
      });
      // Lưu xong mà Gửi duyệt lỗi (vd báo cáo chưa cấu hình quy trình): bản Dự thảo ĐÃ có trên server — vẫn
      // chuyển sang bản đó, không để popup ở chế độ lập mới (bấm Lưu lần nữa là ra bản Dự thảo thứ hai).
      const result$: Observable<ReportInstance> = submit
        ? created$.pipe(
            switchMap((row) =>
              this.service.submitInstance(row.reportInstanceId).pipe(
                catchError(() => {
                  this.viewer.refreshInstances();
                  onDone(row);
                  return EMPTY;
                }),
              ),
            ),
          )
        : created$;
      this.run(result$, submit ? 'submitSuccess' : 'saveSuccess', onDone, submit);
    });
  }

  submit(row: ReportInstance, onDone: (row: ReportInstance) => void): void {
    this.confirm('submit', this.orgOf(row), this.periodOf(row), () =>
      this.run(this.service.submitInstance(row.reportInstanceId), 'submitSuccess', onDone, true),
    );
  }

  /**
   * Phê duyệt = ký bước hiện tại. Ký số SIM bật ⇒ màn "Ký số SIM" thay hộp xác nhận (BE lưu bản ký + hoàn thành
   * bước, màn chỉ nạp lại bản báo cáo). Tắt ⇒ luồng cũ: xác nhận → gọi API ký số (không PIN — hanx 08/10).
   */
  approve(row: ReportInstance, onDone: (row: ReportInstance) => void): void {
    this.simSign
      .sign({ baseUrl: SIM_SIGN_BASE.reportInstance, id: row.reportInstanceId })
      .subscribe((outcome) => {
        if (outcome === 'disabled') {
          this.confirm('approve', this.orgOf(row), this.periodOf(row), () =>
            this.run(this.service.approveInstance(row.reportInstanceId), 'approveSuccess', onDone),
          );
        } else if (outcome === 'signed') {
          this.reloadAfterSimSign(row.reportInstanceId, onDone);
        }
      });
  }

  private reloadAfterSimSign(id: number, onDone: (row: ReportInstance) => void): void {
    this.service.getInstance(id).subscribe({
      next: (updated) => {
        this.viewer.refreshInstances();
        onDone(updated);
      },
      error: () => this.viewer.refreshInstances(),
    });
  }

  reject(row: ReportInstance, onDone: (row: ReportInstance) => void): void {
    const labels: ReasonDialogLabels = {
      titleKey: 'reportViewer.instance.reject.title',
      reasonKey: 'reportViewer.instance.reject.reason',
      placeholderKey: 'reportViewer.instance.reject.placeholder',
      confirmKey: 'reportViewer.instance.action.reject',
    };
    this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }).subscribe((reason) => {
      if (typeof reason !== 'string' || !reason) {
        return;
      }
      this.run(this.service.rejectInstance(row.reportInstanceId, reason), 'rejectSuccess', onDone);
    });
  }

  /**
   * Hủy bản Đã duyệt (BA nút 4): popup Lý do hủy → xác nhận "Xác nhận Hủy biểu mẫu …" → gọi API. Lý do trống (chỉ có
   * khoảng trắng) hoặc quá 500 ký tự thì báo lỗi, không gọi API; backend vẫn kiểm lại.
   */
  cancel(row: ReportInstance, onDone: (row: ReportInstance) => void): void {
    const labels: ReasonDialogLabels = {
      titleKey: 'reportViewer.instance.cancel.title',
      reasonKey: 'reportViewer.instance.cancel.reason',
      placeholderKey: 'reportViewer.instance.cancel.placeholder',
      confirmKey: 'reportViewer.instance.action.cancel',
    };
    this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }).subscribe((reason) => {
      if (typeof reason !== 'string') {
        return;
      }
      if (!reason) {
        this.toastService.error(this.translate.instant('reportViewer.instance.cancel.reasonRequired'));
        return;
      }
      if (reason.length > CANCEL_REASON_MAX_LENGTH) {
        this.toastService.error(this.translate.instant('reportViewer.instance.cancel.reasonTooLong',
          { max: CANCEL_REASON_MAX_LENGTH }));
        return;
      }
      this.confirm('cancel', this.orgOf(row), this.periodOf(row), () =>
        this.run(this.service.cancelInstance(row.reportInstanceId, reason), 'cancelSuccess', onDone),
      );
    });
  }

  delete(row: ReportInstance, onDone: () => void): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('reportViewer.instance.confirm.deleteTitle'),
        description: this.translate.instant('reportViewer.instance.confirm.deleteDesc'),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'reportViewer.instance.confirm.back',
        btnConfirmLabel: 'reportViewer.instance.confirm.ok',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.service.deleteInstance(row.reportInstanceId).subscribe({
            next: () => {
              this.toastService.success(this.translate.instant('reportViewer.instance.message.deleteSuccess'));
              this.viewer.refreshInstances();
              onDone();
            },
            // AppInterceptor đã hiện lỗi backend.
            error: () => undefined,
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Nạp PDF đã lưu của bản (bản hiện hành nếu đã gửi duyệt, không thì bản chưa ký) vào khung xem. */
  loadFile(row: ReportInstance, onReady: () => void): void {
    const variant: ReportInstanceFileVariant = row.hasCurrentFile ? 'current' : 'unsigned';
    const requestId = ++this.fileRequestId;
    this.store.setExporting(true);
    this.service.instanceFile(row.reportInstanceId, variant).subscribe({
      next: (response) => {
        this.store.setExporting(false);
        if (requestId !== this.fileRequestId) {
          return;
        }
        const url = openBlobInNewTab(response);
        this.store.setPreviewUrl(url);
        if (url) {
          onReady();
        }
      },
      error: () => {
        this.store.setExporting(false);
        this.toastService.error(this.translate.instant('reportViewer.message.viewFailed'));
      },
    });
  }

  /** `afterSubmit`: kết quả là của Gửi duyệt ⇒ BE báo `simSignRequired` thì mở màn Ký số SIM ngay sau đó. */
  private run(
    request$: Observable<ReportInstance>,
    successKey: string,
    onDone: (row: ReportInstance) => void,
    afterSubmit = false,
  ): void {
    request$.subscribe({
      next: (row) => {
        this.toastService.success(this.translate.instant(`reportViewer.instance.message.${successKey}`));
        this.viewer.refreshInstances();
        onDone(row);
        if (afterSubmit) {
          this.simSign
            .signAfterSubmit({ baseUrl: SIM_SIGN_BASE.reportInstance, id: row.reportInstanceId }, row)
            .subscribe((outcome) => {
              if (outcome === 'signed') {
                this.reloadAfterSimSign(row.reportInstanceId, onDone);
              }
            });
        }
      },
      // AppInterceptor đã hiện lỗi backend (vd chưa cấu hình quy trình duyệt, chưa gán người ký).
      error: () => this.viewer.refreshInstances(),
    });
  }

  /** Hộp xác nhận chung của prototype: "{Hành động} báo cáo" / "Xác nhận … biểu mẫu {tên} {kỳ} của {Đơn vị}?". */
  private confirm(kind: ConfirmKind, orgName: string, period: string, onConfirm: () => void): void {
    const name = lowerFirst(this.store.getForm()?.name);
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant(`reportViewer.instance.confirm.${kind}Title`),
        description: tidySentence(
          this.translate.instant(`reportViewer.instance.confirm.${kind}Desc`, {
            name,
            period,
            // Báo cáo không có tham số Đơn vị ⇒ bỏ hẳn cụm "của …" thay vì để câu cụt "của?".
            org: orgName ? this.translate.instant('reportViewer.instance.confirm.ofOrg', { org: orgName }) : '',
          }),
        ),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'reportViewer.instance.confirm.back',
        btnConfirmLabel: 'reportViewer.instance.confirm.ok',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          onConfirm();
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private orgOf(row: ReportInstance): string {
    return row.orgName && !row.orgName.startsWith('ID: ') && row.orgName !== '-' ? row.orgName : '';
  }

  private periodOf(row: ReportInstance): string {
    return buildPeriodText(this.translate, row.params, row.periodType, row.time);
  }
}
