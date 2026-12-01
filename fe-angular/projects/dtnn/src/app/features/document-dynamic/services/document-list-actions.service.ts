import { inject, Injectable } from '@angular/core';
import { CommonDialogService, DIALOG_ICON_ENUM, DialogConfirmComponent, ToastService } from '@cdtnn-core/ui';
import { PinDialogComponent } from '@features/quality/shared/components/pin-dialog/pin-dialog.component';
import {
  type ReasonDialogLabels,
  RejectDialogComponent,
} from '@features/quality/shared/components/reject-dialog/reject-dialog.component';
import { SIM_SIGN_BASE, SimSignLauncher } from '@features/sim-sign/services/sim-sign-launcher.service';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { catchError, forkJoin, from, map, type Observable, of, switchMap, take, tap } from 'rxjs';
import { SignerPlanApiService } from '../components/signer-plan-dialog/signer-plan-api.service';
import { confirmExtSign, confirmSigners } from '../components/signer-plan-dialog/signer-plan-dialog.component';
import type { DocHeaderDto, DocHeaderSearchParams } from '../dto/document-dynamic.dto';
import { blobErrorMessage } from '../utils/blob-error.util';
import { DELETE_CONFIRM_TITLE_KEY, deleteConfirmDescription } from '../utils/document-delete-confirm.util';
import { documentFileName, exportListFileName, isSerialVoucher, serialFileName } from '../utils/document-file-name.util';
import { openRequiredTextDialog } from '../utils/required-text-dialog.util';
import { DocApprovalFlowService, type SubmitChoice } from './doc-approval-flow.service';
import { DocumentDynamicService } from './document-dynamic.service';

/** Mã thao tác trong menu ⋮ của một dòng — khớp `RowActionMenuItem.action` ở `document-list-row-actions.ts`. */
export type DocumentRowAction = 'submit' | 'approve' | 'reject' | 'cancel' | 'clone' | 'download';

/**
 * Các thao tác của danh sách chứng từ ngoài việc tải dữ liệu: thao tác trên MỘT dòng (gửi duyệt, duyệt,
 * từ chối, hủy, nhân bản, tải file, xóa) và "Xuất danh sách". Mở hộp thoại cần thiết, gọi `business-minutes`,
 * báo kết quả bằng toast. Cùng luồng với màn chi tiết nhưng không phụ thuộc form đang mở.
 *
 * Thao tác trên dòng phát `true` khi dữ liệu đã đổi (danh sách cần tải lại), `false` khi người dùng đóng hộp
 * thoại hoặc thao tác lỗi. Lỗi HTTP đã được interceptor chung báo bằng toast kèm message của BE nên ở đây
 * không báo thêm lần nữa; riêng API trả tệp thì message nằm trong Blob, xem {@link blobErrorMessage}.
 * Quyền duyệt và luật theo trạng thái do BE quyết định — FE chỉ hiện nút theo trạng thái dòng.
 */
@Injectable({ providedIn: 'root' })
export class DocumentListActionsService {
  private readonly api = inject(DocumentDynamicService);
  private readonly dialogs = inject(CommonDialogService);
  private readonly signerPlanApi = inject(SignerPlanApiService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly simSign = inject(SimSignLauncher);
  private readonly flow = inject(DocApprovalFlowService);

  run(action: DocumentRowAction, row: DocHeaderDto): Observable<boolean> {
    const id = row.docHeaderId;
    if (!id) {
      return of(false);
    }
    switch (action) {
      case 'submit':
        return this.submit(id);
      case 'approve':
        return this.approve(id);
      case 'reject':
        return this.reject(id);
      case 'cancel':
        return this.cancel(id);
      case 'clone':
        return this.call(this.api.clone(id), 'documentList.message.cloneSuccess');
      case 'download':
        // Xuất hàng theo serial: Tải xuống = file serial đã lưu (md xuat-hang-theo-serial.md:57), không phải bản in
        return isSerialVoucher(row.docTypeCode) ? this.downloadSerials(id, row.docNo) : this.download(id, row.docNo);
      default:
        // `menuAction` của cdtnn-row-actions phát chuỗi tự do — mã lạ thì bỏ qua.
        return of(false);
    }
  }

  /** Xóa chứng từ — BE chỉ cho xóa bản Dự thảo; hỏi xác nhận trước khi gọi. */
  delete(row: DocHeaderDto): Observable<boolean> {
    const id = row.docHeaderId;
    if (!id) {
      return of(false);
    }
    return this.confirm(
      DELETE_CONFIRM_TITLE_KEY,
      deleteConfirmDescription(this.translate, row.docTypeName, row.docNo),
      'common.delete',
      DIALOG_ICON_ENUM.DELETE,
    ).pipe(
      switchMap((confirmed) =>
        confirmed ? this.call(this.api.deleteDocument(id), 'documentList.message.deleteSuccess') : of(false),
      ),
    );
  }

  /**
   * Xóa nhiều dòng đã tích (chỉ bản Dự thảo): một hộp xác nhận cho cả lô rồi xóa từng bản ghi; phát `true` khi đã xóa xong
   * (danh sách cần tải lại). Một dòng lỗi thì phát `false` — danh sách vẫn nên tải lại vì các dòng trước đã xóa.
   */
  deleteMany(rows: DocHeaderDto[]): Observable<boolean> {
    const ids = rows.map((r) => r.docHeaderId).filter((id): id is number => !!id);
    if (!ids.length) {
      return of(false);
    }
    const description =
      ids.length === 1
        ? deleteConfirmDescription(this.translate, rows[0].docTypeName, rows[0].docNo)
        : this.translate.instant('documentList.confirm.bulkDeleteDescription', { count: ids.length });
    return this.confirm(DELETE_CONFIRM_TITLE_KEY, description, 'common.delete', DIALOG_ICON_ENUM.DELETE).pipe(
      switchMap((confirmed) =>
        confirmed
          ? this.call(
              forkJoin(ids.map((id) => this.api.deleteDocument(id))),
              'documentList.message.bulkDeleteSuccess',
            )
          : of(false),
      ),
    );
  }

  /**
   * "Xuất danh sách": BE dựng .xlsx cho TOÀN BỘ danh sách đang lọc (không chỉ trang hiện tại); tên tệp theo
   * tên danh sách đang xem kèm ngày xuất. Báo thành công bằng toast như các màn xuất khác; phát `true` khi
   * đã lưu tệp.
   */
  exportList(
    params: DocHeaderSearchParams,
    listName?: string | null,
    options?: { withDate?: boolean },
  ): Observable<boolean> {
    return this.api.exportList(params).pipe(
      tap((blob) => {
        saveAs(blob, exportListFileName(listName, new Date(), options?.withDate ?? true));
        this.toast.success(this.translate.instant('documentList.message.exportSuccess'));
      }),
      map(() => true),
      catchError((err) => this.reportBlobError(err, 'documentList.message.exportFailed')),
    );
  }

  /** Gửi duyệt: loại ký qua QLVB thì xác nhận rồi gửi thẳng; còn lại chọn hình thức trình ký ({@link submitWithMode}). */
  private submit(id: number): Observable<boolean> {
    // Loại chứng từ ký qua QLVB (hanx 12/10): chỉ xác nhận rồi gửi thẳng, không popup hình thức / người ký.
    // Có thêm lựa chọn "Bên ngoài" (submitModes chứa EXTERNAL) ⇒ popup chọn giữa QLVB và upload văn bản.
    return this.signerPlanApi.submitChannel(id).pipe(
      switchMap((channel) => {
        if (!channel.extSignEndpoint) {
          return this.submitWithMode(id);
        }
        return this.flow.offersExternal(id).pipe(
          switchMap((offersExternal) =>
            offersExternal
              ? this.submitWithMode(id)
              : confirmExtSign(this.dialogs, channel.endpointName).pipe(
                  switchMap((ok) => (ok ? this.submitToExtSystem(id) : of(false))),
                ),
          ),
        );
      }),
    );
  }

  private submitToExtSystem(id: number): Observable<boolean> {
    return this.call(this.api.submit(id, { signSubmitMode: 'INTERNAL' }), 'documentList.message.submitSuccess', id);
  }

  /** Chọn hình thức trình ký → gửi duyệt. Trình ký bên ngoài phải tải văn bản phê duyệt lên trước để có `documentId`. */
  private submitWithMode(id: number): Observable<boolean> {
    return this.flow
      .chooseSubmit(id)
      .pipe(
        switchMap((result: SubmitChoice | null) => {
          if (!result) {
            return of(false);
          }
          if (result.extSystem) {
            return this.submitToExtSystem(id);
          }
          const external = result.signSubmitMode === 'EXTERNAL';
          if (external && !result.file) {
            this.toast.error(this.translate.instant('documentList.message.needApprovalFile'));
            return of(false);
          }
          const uploadedIds: Observable<number[] | undefined> =
            external && result.file
              ? this.api.uploadApprovalDocument(result.file).pipe(map((documentId) => [documentId]))
              : of(undefined);
          const submitRequest = uploadedIds.pipe(
            switchMap((documentIds) =>
              this.api.submit(id, {
                signSubmitMode: result.signSubmitMode,
                ...(result.signMethod ? { signMethod: result.signMethod } : {}),
                extApprovalNo: result.extApprovalNo,
                extApprovalDate: result.extApprovalDate,
                ...(documentIds ? { documentIds } : {}),
              }),
            ),
          );
          // Trình trong hệ thống: popup "Người ký" (chọn người ký thay theo bước) đã lưu xong mới gửi duyệt.
          const signersChosen = external ? of(true) : confirmSigners(this.dialogs, id);
          const successKey = external
            ? 'documentList.message.externalApprovalRecorded'
            : 'documentList.message.submitSuccess';
          return signersChosen.pipe(switchMap((ok) => (ok ? this.call(submitRequest, successKey, id) : of(false))));
        }),
      );
  }

  /**
   * Phê duyệt theo hình thức của chứng từ ({@link DocApprovalFlowService.chooseApprove}): SIM ⇒ màn "Ký số SIM"
   * (ký + BE lưu xong thì danh sách tải lại); REMOTE ⇒ hộp PIN; không chọn được ⇒ không làm gì.
   */
  private approve(id: number): Observable<boolean> {
    return this.flow.chooseApprove(id).pipe(
      switchMap((method) => {
        if (method === 'REMOTE') {
          return this.approveWithPin(id);
        }
        if (method !== 'SIM') {
          return of(false);
        }
        return this.simSign.sign({ baseUrl: SIM_SIGN_BASE.businessMinutes, id }).pipe(
          tap((outcome) => {
            if (outcome === 'disabled') {
              this.toast.error('Ký số SIM chưa được bật, liên hệ quản trị hệ thống.');
            }
          }),
          map((outcome) => outcome === 'signed'),
        );
      }),
    );
  }

  /** Luồng cũ: nhập mã PIN ký số (popup Ký số), cũng là bước xác nhận vì duyệt không lùi được. */
  private approveWithPin(id: number): Observable<boolean> {
    return openRequiredTextDialog(
      () => this.dialogs.openDialog(PinDialogComponent, {}, { width: '420px' }),
      () => this.toast.warn(this.translate.instant('documentList.message.pinRequired')),
    ).pipe(
      switchMap((pin) =>
        pin ? this.call(this.api.approve(id, pin), 'documentList.message.approveSuccess') : of(false),
      ),
    );
  }

  /** Từ chối — lý do bắt buộc. */
  private reject(id: number): Observable<boolean> {
    return this.askReason({}, 'documentList.message.rejectReasonRequired').pipe(
      switchMap((reason) =>
        reason ? this.call(this.api.reject(id, reason), 'documentList.message.rejectSuccess') : of(false),
      ),
    );
  }

  /** Hủy văn bản (Đã duyệt; Chờ duyệt nếu loại chứng từ cho) — lý do bắt buộc. */
  private cancel(id: number): Observable<boolean> {
    const labels: ReasonDialogLabels = {
      titleKey: 'qualityWorkflow.cancel.title',
      reasonKey: 'qualityWorkflow.cancel.reason',
      placeholderKey: 'qualityWorkflow.cancel.reasonPlaceholder',
      closeKey: 'common.close',
      requiredMessageKey: 'qualityWorkflow.cancel.reasonRequired',
      confirmKey: 'qualityWorkflow.action.cancelDoc',
      confirmIcon: 'pi pi-times-circle',
    };
    return this.askReason(labels, 'documentList.message.cancelReasonRequired').pipe(
      switchMap((reason) =>
        reason ? this.call(this.api.cancel(id, reason), 'documentList.message.cancelSuccess') : of(false),
      ),
    );
  }

  /** Tải serial đã lưu của phiếu ra `serial-{số phiếu serial}.xlsx` (số có dấu "/" đổi thành "-" để làm tên tệp). */
  private downloadSerials(id: number, docNo?: string): Observable<boolean> {
    return this.api.exportSerials(id).pipe(
      tap((blob) => saveAs(blob, serialFileName(docNo || String(id)))),
      map(() => false),
      catchError((err) => this.reportBlobError(err, 'documentList.message.downloadFailed')),
    );
  }

  /** Tải văn bản sinh từ mẫu in; đuôi tệp theo loại nội dung BE trả về (PDF hoặc Word). */
  private download(id: number, docNo?: string): Observable<boolean> {
    return this.api.renderDocument(id, true).pipe(
      tap((blob) => saveAs(blob, documentFileName(docNo || String(id), blob.type))),
      // Tải file không đổi dữ liệu — danh sách không cần tải lại.
      map(() => false),
      catchError((err) => this.reportBlobError(err, 'documentList.message.downloadFailed')),
    );
  }

  /**
   * Gọi API và báo thành công bằng toast; lỗi thì chỉ trả `false` — interceptor chung đã báo message của BE.
   * `signAfterSubmitId` (chỉ ở Gửi duyệt): BE báo `simSignRequired` ⇒ mở màn Ký số SIM cho chứng từ đó rồi mới phát kết quả.
   */
  private call(request$: Observable<unknown>, successKey: string, signAfterSubmitId?: number): Observable<boolean> {
    return request$.pipe(
      tap((res) => {
        this.toast.success(this.translate.instant(successKey));
        const warning = (res as DocHeaderDto | null)?.warning;
        if (warning) {
          this.toast.warn(warning);
        }
      }),
      switchMap((res) =>
        signAfterSubmitId
          ? this.simSign
              .signAfterSubmit({ baseUrl: SIM_SIGN_BASE.businessMinutes, id: signAfterSubmitId }, res)
              .pipe(map(() => true))
          : of(true),
      ),
      catchError(() => of(false)),
    );
  }

  /** Lỗi của API trả tệp: báo message thật của BE nếu đọc được, không thì báo câu chung. Luôn trả `false`. */
  private reportBlobError(err: unknown, fallbackKey: string): Observable<boolean> {
    return from(blobErrorMessage(err)).pipe(
      tap((message) => this.toast.error(message ?? this.translate.instant(fallbackKey))),
      map(() => false),
    );
  }

  private confirm(
    titleKey: string,
    description: string,
    confirmLabelKey: string,
    iconType: DIALOG_ICON_ENUM,
  ): Observable<boolean> {
    return this.dialogs
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant(titleKey),
        description,
        iconType,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: confirmLabelKey,
        submitHandler: (ref: DynamicDialogRef) => ref.close(true),
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .pipe(
        take(1),
        map((value) => value === true),
      );
  }

  /** Hộp nhập lý do; nhập toàn khoảng trắng thì báo `blankKey` và mở lại, trả `null` khi người dùng đóng hộp. */
  private askReason(labels: ReasonDialogLabels, blankKey: string): Observable<string | null> {
    return openRequiredTextDialog(
      () => this.dialogs.openDialog(RejectDialogComponent, labels, { width: '520px' }),
      () => this.toast.warn(this.translate.instant(blankKey)),
    );
  }
}
