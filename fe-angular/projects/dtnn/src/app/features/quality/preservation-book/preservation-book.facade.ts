import { Injectable, inject } from '@angular/core';
import { DIALOG_ICON_ENUM } from '@cdtnn-core/ui';
import { type Observable, map, of, switchMap } from 'rxjs';
import type {
  QualityDialogResult,
  QualityOption,
  QualityPageResponse,
  QualityPagingParams,
} from '../shared/dto/quality-common.dto';
import { QualityListFacade } from '../shared/quality-list.facade';
import { DocumentPrintPreviewDialogComponent } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import type {
  DocumentPrintPreviewData,
  DocumentPrintPreviewResult,
} from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import { confirmSigners } from '../../document-dynamic/components/signer-plan-dialog/signer-plan-dialog.component';
import { saveBlobResponse } from '../../report-config/shared/services/file-download.util';
import {
  type ReasonDialogLabels,
  RejectDialogComponent,
} from '../shared/components/reject-dialog/reject-dialog.component';
import { SubmitApprovalDialogComponent } from '../shared/components/submit-approval-dialog/submit-approval-dialog.component';
import { QualityFileDownloadService } from '../shared/services/quality-file-download.service';
import { PreservationIncidentDialogComponent } from './components/preservation-incident-dialog/preservation-incident-dialog.component';
import { PreservationLogDialogComponent } from './components/preservation-log-dialog/preservation-log-dialog.component';
import { PreservationSignDialogComponent } from './components/preservation-sign-dialog/preservation-sign-dialog.component';
import type {
  PreservationIncidentDialogData,
  PreservationIncidentFile,
  PreservationBook,
  PreservationLogDialogData,
  PreservationLogDialogResult,
  PreservationBookRequest,
  PreservationBookSearchCriteria,
  PreservationBookSubmitRequest,
  PreservationLog,
  PreservationSignDialogData,
} from './dto/preservation-book.dto';
import {
  PRESERVATION_BOOK_PERMISSION,
  PRESERVATION_CHECK_TYPE_OPTIONS,
  PRESERVATION_LOG_PERMISSION,
  type PreservationCluster,
} from './constants/preservation-book.const';
import { SIM_SIGN_BASE, SimSignLauncher } from '@features/sim-sign/services/sim-sign-launcher.service';
import { CurrentUserService } from '@core/services/current-user.service';
import { PreservationBookService } from './services/preservation-book.service';
import { PreservationBookStore } from './store/preservation-book.store';

/**
 * Điều phối màn **Sổ theo dõi bảo quản** (Mẫu M05-HD).
 *
 * Hai vùng thay nhau: danh sách (kèm panel nhật ký bung inline) và trang chi tiết M05-HD. Ghi chép chỉ THÊM được khi sổ
 * Đã mở (không sửa/xóa — chỉ Hủy bản ghi): từ panel bằng nút "Thêm chi tiết sổ" ({@link openAddLog}) hoặc từ trang chi tiết
 * bằng "+ Thêm ghi chép" (component chi tiết tự gọi service).
 */
@Injectable()
export class PreservationBookFacade extends QualityListFacade<PreservationBook, PreservationBookSearchCriteria> {
  private readonly service = inject(PreservationBookService);
  private readonly storeRef = inject(PreservationBookStore);
  private readonly fileDownload = inject(QualityFileDownloadService);
  private readonly simSign = inject(SimSignLauncher);
  private readonly currentUser = inject(CurrentUserService);

  protected override get store(): PreservationBookStore {
    return this.storeRef;
  }

  protected override get i18nPrefix(): string {
    return 'qualityPreservationBook';
  }

  protected override fetch(
    params: PreservationBookSearchCriteria & QualityPagingParams,
  ): Observable<QualityPageResponse<PreservationBook>> {
    return this.service.search(params);
  }

  protected override remove(id: number): Observable<void> {
    return this.service.delete(id);
  }

  protected override rowLabel(row: PreservationBook): string {
    return row.bookNo ?? String(row.id);
  }

  get logs() {
    return this.storeRef.getLogs;
  }

  get logsLoading() {
    return this.storeRef.getLogsLoading;
  }

  /** Màn danh sách báo cụm đang chọn mỗi lần đổi — popup Nhập kết quả xử lý sự cố dựa vào đây để biết có khối Phụ kiện không. */
  setCluster(cluster: PreservationCluster): void {
    this.storeRef.setCluster(cluster);
  }

  // ----- Panel nhật ký bung dưới bảng -----------------------------------------------------------

  /** Bấm vào dòng mở nhật ký của sổ đó; bấm lại đúng sổ đang mở thì đóng. */
  openLogs(row: PreservationBook): void {
    if (this.store.getSelectedRow()?.id === row.id) {
      this.store.setSelectedRow(null);
      return;
    }
    this.store.setSelectedRow(row);
    this.fetchLogs(row.id);
  }

  closeLogs(): void {
    this.store.setSelectedRow(null);
  }

  /**
   * Đặc tả 30/09: panel "mặc định LUÔN mở nhật ký của bản ghi đầu tiên trong trang khi chưa chọn
   * dòng nào … reset về bản ghi đầu trang khi đổi tab/tìm kiếm/đổi trang".
   *
   * `search()`/đổi trang của lớp cha đã bỏ chọn dòng TRƯỚC khi gọi API, nên tới đây mà không còn
   * dòng chọn (hoặc dòng chọn đã rơi khỏi trang) thì mở dòng đầu; nạp lại sau Lưu/duyệt thì giữ
   * dòng đang mở và làm tươi nhật ký của nó.
   */
  protected override onListLoaded(rows: PreservationBook[]): void {
    const open = this.store.getSelectedRow();
    const kept = open ? rows.find((row) => row.id === open.id) : undefined;
    const target = kept ?? rows[0] ?? null;
    this.store.setSelectedRow(target);
    if (target) {
      this.fetchLogs(target.id);
    } else {
      this.storeRef.setLogs([]);
    }
  }

  /** Icon "Xem chi tiết" của một lần ghi ở panel — mở modal Ghi chép ở chế độ chỉ đọc. */
  openLogDetail(log: PreservationLog): void {
    const book = this.store.getSelectedRow();
    if (!book) {
      return;
    }
    this.dialogService
      .openDialog(
        PreservationLogDialogComponent,
        { mode: 'view', book, editData: log, openIncidentFile: (file: PreservationIncidentFile) => this.openIncidentFile(file) },
        { width: '980px' },
      )
      .subscribe();
  }

  /**
   * Icon "Nhập kết quả xử lý sự cố" của dòng nhật ký có sự cố, chưa hủy (đặc tả 21/10) — lưu xong làm tươi nhật ký để
   * dòng chuyển Đã xử lý + hiện Phạm vi xử lý.
   */
  openIncident(log: PreservationLog): void {
    const book = this.store.getSelectedRow();
    if (!book || !log.id) {
      return;
    }
    const data: PreservationIncidentDialogData = {
      log,
      // Khối Đối tượng có sự cố / Phụ kiện / Số lượng chỉ có ở sổ Vật tư - thiết bị (So-bao-quan.md 28/10).
      showAccessoryBlock: this.storeRef.getCluster() === 'VAT_TU',
      loadAccessories: () => this.service.accessoryOptions(book),
      uploadFile: (file) => this.service.uploadIncidentFile(file),
      save: (body) => this.service.saveIncident(book.id, log.id as number, body),
      openFile: (file) => this.openIncidentFile(file),
    };
    this.dialogService.openDialog(PreservationIncidentDialogComponent, data, { width: '720px' }).subscribe((saved) => {
      if (saved) {
        this.fetchLogs(book.id);
      }
    });
  }

  /** Xem/tải 1 file đính kèm kết quả xử lý sự cố. */
  openIncidentFile(file: PreservationIncidentFile): void {
    this.fileDownload.open(file.fileId, file.fileName);
  }

  /**
   * Nút "Thêm chi tiết sổ" ở panel nhật ký (md dòng 63): chỉ khi Trạng thái sổ = Đã mở. Mở popup Ghi chép bảo quản (thêm
   * mới) rồi ghi NGAY lên server — cùng cách "+ Thêm ghi chép" ở màn Xem.
   *
   * ⚠ Cố ý LỆCH md: chưa có bước "bắt buộc quét/tải mã QR" + đồng hồ 15 phút (anh Tú 16/10 xác nhận đang mô phỏng —
   * `PreservationLogDialogComponent` cũng ghi chú như vậy).
   */
  openAddLog(book: PreservationBook, checkTypeOptions: QualityOption<string>[] = PRESERVATION_CHECK_TYPE_OPTIONS): void {
    // Nút vốn đã ẩn với sổ chưa Đã mở; chặn thêm ở đây phòng gọi nhầm — backend chặn cùng điều kiện (`requireCanAdd`).
    if (!(book?.id && PRESERVATION_LOG_PERMISSION.canAddLog(book))) {
      return;
    }
    const warehouseId = book.warehouseId;
    const data: PreservationLogDialogData = {
      mode: 'add',
      book,
      checkTypeOptions,
      // Chỉ tiêu nạp theo Loại hàng + Tên hàng của SỔ và Loại kiểm tra vừa chọn trong popup.
      loadCriteria: (checkType: string) => this.service.criteria(book.goodsCategoryId, book.goodsId, checkType),
      openIncidentFile: (file: PreservationIncidentFile) => this.openIncidentFile(file),
      // Người thực hiện + Chức danh của ghi chép MỚI = thủ kho phụ trách lô/ngăn/kho của sổ (cùng API tự điền bìa).
      loadPerformer:
        warehouseId == null
          ? undefined
          : () =>
              this.service
                .stockInfo(warehouseId)
                .pipe(map((info) => ({ name: info.keeper, position: info.keeperPosition }))),
    };
    this.dialogService.openDialog(PreservationLogDialogComponent, data, { width: '980px' }).subscribe((value) => {
      const result = value as PreservationLogDialogResult | null;
      if (result?.record) {
        this.addLog(book, result.record);
      }
    });
  }

  private addLog(book: PreservationBook, record: PreservationLog): void {
    this.store.setLoading(true);
    this.service.addLog(book.id, record).subscribe({
      next: () => {
        this.store.setLoading(false);
        this.toastService.success(this.translate.instant('qualityPreservationBook.message.addLogSuccess'));
        // Số ghi chép đổi nên nạp lại cả danh sách; `onListLoaded` giữ dòng đang mở và nạp lại nhật ký của nó.
        this.fetchList();
      },
      // AppInterceptor đã hiện toast lỗi từ backend.
      error: () => this.store.setLoading(false),
    });
  }

  private fetchLogs(bookId: number): void {
    this.storeRef.setLogsLoading(true);
    this.service.logs(bookId).subscribe({
      next: (rows) => {
        this.storeRef.setLogs(rows);
        this.storeRef.setLogsLoading(false);
      },
      error: () => {
        // Sổ mới lập chưa có nhật ký là bình thường — hiện lưới rỗng, không bung toast lỗi.
        this.storeRef.setLogs([]);
        this.storeRef.setLogsLoading(false);
      },
    });
  }

  // ----- Trang chi tiết -------------------------------------------------------------------------

  /** Kết quả lưu từ TRANG chi tiết — chuyển sang màn Xem chi tiết của sổ vừa lưu và nạp lại bảng phía sau. */
  handleFormSaved(result: QualityDialogResult<PreservationBook>): void {
    // So-bao-quan.md dòng 131: Lưu → báo "Đã lưu sổ theo dõi bảo quản", chuyển sang màn Xem chi tiết (tester TC_QLCL_STDBQ_0142).
    this.toastService.success(this.translate.instant('qualityPreservationBook.message.saveSuccess'));
    if (result.record) {
      this.store.setViewMode('view', result.record as PreservationBook);
      this.fetchList();
      return;
    }
    this.backToList(true);
  }

  /** Bấm Xóa ngay trên trang chi tiết. */
  handleFormDelete(): void {
    const row = this.editingRow();
    if (row) {
      this.requestDelete(row);
    }
  }

  /**
   * Xóa có chặn trước: sổ đã có chi tiết nhật ký thì báo "Không thể xóa" (đặc tả 30/09), không mở
   * hộp xác nhận. Backend chặn cùng điều kiện.
   */
  requestDelete(row: PreservationBook): void {
    if ((row.logCount ?? 0) > 0) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.message.deleteHasLogs'));
      return;
    }
    this.confirmDelete(row);
  }

  /** Xóa hàng loạt cũng chặn trước như xóa từng dòng: có sổ đã có chi tiết nhật ký thì báo số sổ đó, không hỏi xác nhận. */
  override confirmBulkDelete(): void {
    const selected = new Set(this.selectedIds());
    const withLogs = this.list().filter((row) => selected.has(row.id) && (row.logCount ?? 0) > 0).length;
    if (withLogs > 0) {
      this.toastService.warn(
        this.translate.instant('qualityPreservationBook.message.bulkDeleteHasLogs', { count: withLogs }),
      );
      return;
    }
    super.confirmBulkDelete();
  }

  // ----- Trạng thái sổ: Đóng sổ / Mở lại sổ ------------------------------------------------------

  /** md "Đóng sổ / Mở lại sổ": luôn hỏi xác nhận — popup nút [Không] / [Đóng sổ], câu hỏi và thông báo kèm Số sổ. */
  confirmCloseBook(row: PreservationBook): void {
    const name = this.rowLabel(row);
    this.confirm(
      this.translate.instant('qualityPreservationBook.message.closeTitle'),
      this.translate.instant('qualityPreservationBook.message.closeConfirm', { name }),
      (dialogRef) => {
        this.changeLogStatus(this.service.closeBook(row.id), 'qualityPreservationBook.message.closeSuccess', name);
        dialogRef.close(true);
      },
      {
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.no',
        btnConfirmLabel: 'qualityPreservationBook.action.closeBook',
      },
    );
  }

  confirmReopenBook(row: PreservationBook): void {
    const name = this.rowLabel(row);
    this.confirm(
      this.translate.instant('qualityPreservationBook.message.reopenTitle'),
      this.translate.instant('qualityPreservationBook.message.reopenConfirm', { name }),
      (dialogRef) => {
        this.changeLogStatus(this.service.reopenBook(row.id), 'qualityPreservationBook.message.reopenSuccess', name);
        dialogRef.close(true);
      },
      {
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.no',
        btnConfirmLabel: 'qualityPreservationBook.action.reopenBook',
      },
    );
  }

  private changeLogStatus(request: Observable<PreservationBook>, successKey: string, name: string): void {
    this.store.setLoading(true);
    request.subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.toastService.success(this.translate.instant(successKey, { name }));
        this.refreshAfterWorkflow(record);
      },
      // Mở lại bị chặn (đã có sổ khác đang mở…): interceptor đã hiện thông báo của backend.
      error: () => this.store.setLoading(false),
    });
  }

  // ----- Luồng duyệt ----------------------------------------------------------------------------

  /**
   * Mở popup "Hình thức gửi duyệt"; bấm Hủy thì không gửi gì cả.
   *
   * Bên ngoài: bắt buộc Số VB + Ngày + file scan (`allowFile`), KHÔNG ký số. Trong hệ thống: mở tiếp popup chọn người
   * ký 4 bước (mặc định thủ kho của điểm kho) — xác nhận mới lưu người ký — rồi popup **Gửi duyệt — Ký số** (người lập
   * nhập Mã PIN bắt buộc; So-bao-quan.md 28/10) và CUỐI CÙNG mới gửi duyệt: backend ký ngay chân của người lập rồi chuyển
   * Chờ duyệt. Hủy ở bất kỳ popup nào ⇒ không gửi, sổ giữ Dự thảo.
   */
  openSubmitDialog(row: PreservationBook): void {
    this.dialogService
      .openDialog(SubmitApprovalDialogComponent, { allowFile: true }, { width: '520px' })
      .subscribe((value) => {
        const data = value as PreservationBookSubmitRequest | null;
        if (!data) {
          return;
        }
        if (data.signSubmitMode === 'EXTERNAL') {
          this.submitForApproval(row.id, data);
          return;
        }
        confirmSigners(this.dialogService, row.id, this.service.signerSource).subscribe((confirmed) => {
          if (!confirmed) {
            return;
          }
          this.askSubmitPin().subscribe((pinOk) => {
            if (pinOk) {
              this.submitForApproval(row.id, data);
            }
          });
        });
      });
  }

  /**
   * Bước PIN của Gửi duyệt trong hệ thống: popup **Gửi duyệt — Ký số** (Loại chữ ký số · Chứng thư số · Mã PIN bắt buộc, nút
   * "Ký số và gửi duyệt"). Ký số SIM bật ⇒ KHÔNG hỏi PIN ở đây (PIN thu ở màn "Ký số SIM" ngay sau khi gửi, như báo cáo
   * chất lượng); không lấy được cấu hình SIM ⇒ dừng (launcher đã báo lỗi), không rơi về luồng cũ. PIN chỉ kiểm không rỗng,
   * không gửi lên backend (cùng quy ước Phê duyệt).
   */
  private askSubmitPin(): Observable<boolean> {
    return this.simSign.isEnabled().pipe(
      switchMap((enabled): Observable<boolean> => {
        if (enabled === null) {
          return of(false);
        }
        if (enabled) {
          return of(true);
        }
        return this.dialogService
          .openDialog(PreservationSignDialogComponent, { mode: 'submit' } satisfies PreservationSignDialogData, {
            width: '520px',
          })
          .pipe(map((pin) => !!(pin as string | null)?.trim()));
      }),
    );
  }

  /**
   * Popup **"Phê duyệt — Ký số"** (Loại chữ ký số · Chứng thư số · Mã PIN bắt buộc — đặc tả `So-bao-quan.md`, tester
   * 16/10). PIN chỉ kiểm không rỗng; backend kiểm người được giao bước ký. Chưa có API danh sách chứng thư nên 2 ô chọn
   * mỗi ô một lựa chọn mặc định.
   */
  openApproveDialog(row: PreservationBook): void {
    // Ký số SIM bật ⇒ màn "Ký số SIM" thay popup PIN; BE lưu bản ký + hoàn thành bước, màn chỉ nạp lại sổ.
    this.simSign.sign({ baseUrl: SIM_SIGN_BASE.preservationBook, id: row.id }).subscribe((outcome) => {
      if (outcome === 'disabled') {
        this.openPinApproveDialog(row);
      } else if (outcome === 'signed') {
        this.reloadAfterSimSign(row.id);
      }
    });
  }

  private reloadAfterSimSign(id: number): void {
    this.store.setLoading(true);
    this.service.getById(id).subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.refreshAfterWorkflow(record);
      },
      error: () => {
        this.store.setLoading(false);
        this.fetchList();
      },
    });
  }

  private openPinApproveDialog(row: PreservationBook): void {
    this.dialogService
      .openDialog(PreservationSignDialogComponent, { mode: 'book', bookNo: row.bookNo } satisfies PreservationSignDialogData, {
        width: '520px',
      })
      .subscribe((value) => {
        const pin = value as string | null;
        if (pin) {
          this.approve(row.id, pin);
        }
      });
  }

  /**
   * Mở popup **"Từ chối phê duyệt sổ"** — lý do bắt buộc, dialog tự chặn trước khi trả về. Tiêu đề riêng của sổ
   * (tester báo 16/10: không dùng "Từ chối chứng từ" của luồng chứng từ).
   */
  openRejectDialog(row: PreservationBook): void {
    const labels: ReasonDialogLabels = { titleKey: 'qualityPreservationBook.reject.title' };
    this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }).subscribe((value) => {
      const reason = value as string | null;
      if (reason) {
        this.reject(row.id, reason);
      }
    });
  }


  /**
   * Gọi API gửi duyệt. Bên ngoài kèm file → upload trước (lấy `documentId`) rồi mới `submit`, đúng thứ tự
   * backend cần (`documentIds` bắt buộc khi EXTERNAL).
   */
  submitForApproval(id: number, data?: PreservationBookSubmitRequest): void {
    this.store.setLoading(true);
    const request$ =
      data?.signSubmitMode === 'EXTERNAL' && data.file
        ? this.service
            .uploadApprovalDocument(data.file)
            .pipe(switchMap((documentId) => this.service.submit(id, data, [documentId])))
        : this.service.submit(id, data);
    request$.subscribe({
      next: (record) => {
        this.store.setLoading(false);
        // So-bao-quan.md (popup Hình thức gửi duyệt): trong hệ thống → Chờ duyệt; bên ngoài → Đã duyệt ngay.
        const submitKey =
          data?.signSubmitMode === 'EXTERNAL'
            ? 'qualityPreservationBook.message.submitExternalSuccess'
            : 'qualityPreservationBook.message.submitSuccess';
        this.toastService.success(this.translate.instant(submitKey));
        this.warnIfAny(record);
        this.refreshAfterWorkflow(record);
        // SIM bật: bước của người gửi còn mở ⇒ mở màn Ký số SIM ngay; không ký thì sổ vẫn "Chờ duyệt".
        this.simSign.signAfterSubmit({ baseUrl: SIM_SIGN_BASE.preservationBook, id }, record).subscribe((outcome) => {
          if (outcome === 'signed') {
            this.reloadAfterSimSign(id);
          }
        });
      },
      error: () => this.store.setLoading(false),
    });
  }

  approve(id: number, pin: string): void {
    this.store.setLoading(true);
    this.service.approve(id, pin).subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.toastService.success(this.approveMessage(record));
        this.warnIfAny(record);
        this.refreshAfterWorkflow(record);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Câu báo sau Phê duyệt (So-bao-quan.md, nút Ký số và phê duyệt): đủ 4 chân ký → "Đã ghi nhận ký số — … Đã duyệt.";
   * chưa đủ → "Đã ghi nhận ký số của <chân ký>."; backend không xác định được chân ký thì báo câu chung.
   */
  private approveMessage(record: PreservationBook): string {
    if (record.approvalStatus === 'DaDuyet') {
      return this.translate.instant('qualityPreservationBook.message.approveDone');
    }
    const step = record.signedStepName?.trim();
    return step
      ? this.translate.instant('qualityPreservationBook.message.approveStep', { step })
      : this.translate.instant('qualityPreservationBook.message.approveSuccess');
  }

  /** Backend kèm `warning` (vd lưu ý sau khi ký) thì báo thêm một toast cảnh báo. */
  private warnIfAny(record: PreservationBook): void {
    if (record.warning) {
      this.toastService.warn(record.warning);
    }
  }

  reject(id: number, reason: string): void {
    this.store.setLoading(true);
    this.service.reject(id, reason).subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.toastService.success(this.translate.instant('qualityPreservationBook.message.rejectSuccess'));
        this.refreshAfterWorkflow(record);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Sau mỗi bước duyệt: cập nhật bản ghi đang mở VÀ nạp lại bảng.
   *
   * Đang ở trang chi tiết mà chỉ cập nhật bản ghi thì khi bấm Quay lại, dòng trên bảng vẫn mang
   * trạng thái cũ cho tới khi F5 (đúng lỗi đã gặp ở màn Quy trình kiểm tra kho). Nạp lại rẻ hơn
   * nhiều so với việc người dùng nhìn sai trạng thái.
   */
  private refreshAfterWorkflow(record: PreservationBook): void {
    if (this.store.getViewMode() !== 'list') {
      this.store.setViewMode(this.store.getViewMode(), record);
    }
    this.fetchList();
  }

  // ----- Xem / tải văn bản M05-HD (PDF từ backend) ----------------------------------------------

  /**
   * Nút "Xem": nhúng PDF của `GET /{id}/render` — bản ký cuối (Đã duyệt), file scan (bên ngoài) hoặc
   * bản sinh từ mẫu (Dự thảo). Phê duyệt / Từ chối trong popup chỉ hiện cho người được giao bước ký.
   */
  openDocumentPreview(row: PreservationBook): void {
    const data: DocumentPrintPreviewData = {
      ...this.previewLabels(),
      source$: this.service.render(row.id),
      canDecide: PRESERVATION_BOOK_PERMISSION.canDecide(row.approvalStatus, row.canSign),
    };
    this.dialogService
      .openDialog(DocumentPrintPreviewDialogComponent, data, { width: '960px' })
      .subscribe((value) => {
        const action = value as DocumentPrintPreviewResult | undefined;
        if (action === 'approve') {
          this.openApproveDialog(row);
        } else if (action === 'reject') {
          this.openRejectDialog(row);
        }
      });
  }

  /**
   * "Xem văn bản" ở Thêm mới / Chỉnh sửa (So-bao-quan.md dòng 129): mở ngay popup Xem trước theo dữ liệu đang có trên form —
   * không validate, không tự Lưu. Không có Phê duyệt / Từ chối trong popup (sổ chưa trình).
   */
  openDraftPreview(payload: PreservationBookRequest): void {
    const data: DocumentPrintPreviewData = {
      ...this.previewLabels(),
      source$: this.service.preview(payload),
      canDecide: false,
    };
    this.dialogService.openDialog(DocumentPrintPreviewDialogComponent, data, { width: '960px' }).subscribe();
  }

  /**
   * Nhãn popup Xem trước của sổ (So-bao-quan.md, Màn hình Xem trước & Phê duyệt): tiêu đề "Xem trước", dòng "Vai trò
   * đăng nhập: <tên>", khung "XEM TRƯỚC MẪU SỔ THEO DÕI BẢO QUẢN" (dải chú thích trên văn bản).
   */
  private previewLabels(): Pick<DocumentPrintPreviewData, 'title' | 'subtitle' | 'banner'> {
    return {
      title: this.translate.instant('qualityPreservationBook.print.previewTitle'),
      subtitle: this.translate.instant('qualityPreservationBook.print.loginRole', {
        name: this.currentUser.user()?.fullName ?? '',
      }),
      banner: this.translate.instant('qualityPreservationBook.print.previewFrame'),
    };
  }

  /** Menu ⋮ "Tải xuống" — tên file lấy từ `Content-Disposition`, thiếu thì theo số sổ. */
  downloadDocument(row: PreservationBook): void {
    this.store.setLoading(true);
    this.service.download(row.id).subscribe({
      next: (response) => {
        this.store.setLoading(false);
        saveBlobResponse(response, `so-theo-doi-bao-quan-${this.rowLabel(row)}.pdf`);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /** "Xuất danh sách" theo ĐÚNG điều kiện lọc đang áp dụng — file do backend dựng. */
  exportList(): void {
    this.store.setLoading(true);
    this.service.exportList(this.criteria).subscribe({
      next: (blob) => {
        this.store.setLoading(false);
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        // Đặc tả 30/09: tên file = tên danh sách, không dấu, nối bằng dấu `-`.
        link.download = 'DANH-SACH-SO-THEO-DOI-BAO-QUAN.xlsx';
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.store.setLoading(false),
    });
  }
}
