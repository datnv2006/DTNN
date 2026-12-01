import { Injectable, inject, signal } from '@angular/core';
import { switchMap, type Observable } from 'rxjs';
import { BinCardPinDialogComponent, type BinCardPinDialogData } from './components/bin-card-pin-dialog/bin-card-pin-dialog.component';
import { BinCardRejectDialogComponent, type BinCardReasonDialogLabels } from './components/bin-card-reject-dialog/bin-card-reject-dialog.component';
import { flowOfCategoryCode, type GoodsCategoryOption, type StorageFlow } from '../shared/dto/storage-common.dto';
import { GoodsCategoryOptionService } from '../shared/services/goods-category-option.service';
import type { BinCardPageResponse, BinCardPagingParams } from './dto/bin-card-common.dto';
import { BinCardListFacade } from './bin-card-list.facade';
import {
  BinCardSubmitDialogComponent,
  type BinCardSubmitResult,
} from './components/bin-card-submit-dialog/bin-card-submit-dialog.component';
import { BIN_CARD_LABEL } from './constants/bin-card.const';
import { SIGN_SUBMIT_MODE, STORAGE_DIALOG_WIDTH } from '../shared/constants/storage.const';
import type { BinCardRecord, BinCardSavedResult, BinCardSearchCriteria } from './dto/bin-card.dto';
import { BinCardService } from './services/bin-card.service';
import { BinCardStore } from './store/bin-card.store';

/**
 * Điều phối màn **Thẻ kho** (Lưu kho).
 *
 * Danh sách / phân trang / điều hướng list ↔ trang chi tiết dùng lại `BinCardListFacade`. Không có thêm mới / xóa
 * thủ công (the-kho.md: bản ghi chỉ sinh qua Tổng hợp thẻ). Trục **Loại hàng** (thay 2 màn prototype Lương thực·Muối /
 * Vật tư, cùng cách màn Thẻ kiểm kê) luôn ép vào filter và vào Tổng hợp thẻ, và luồng duyệt (Gửi duyệt / Phê duyệt /
 * Từ chối / Hủy — cuối file, cùng cách `StockCardFacade`).
 */
@Injectable()
export class BinCardFacade extends BinCardListFacade<BinCardRecord, BinCardSearchCriteria> {
  private readonly service = inject(BinCardService);
  private readonly storeRef = inject(BinCardStore);
  private readonly goodsCategoryService = inject(GoodsCategoryOptionService);

  readonly goodsCategories = signal<GoodsCategoryOption[]>([]);
  readonly goodsCategoryId = signal<number | null>(null);

  protected override get store(): BinCardStore {
    return this.storeRef;
  }

  protected override fetch(
    params: BinCardSearchCriteria & BinCardPagingParams,
  ): Observable<BinCardPageResponse<BinCardRecord>> {
    return this.service.search({ ...params, goodsCategoryId: this.goodsCategoryId() });
  }

  /**
   * Nạp Loại hàng trước, chọn loại đầu tiên rồi mới tải danh sách (danh sách luôn theo 1 loại hàng).
   * `screenFlow` = key của route (`data.flow`): chỉ giữ loại hàng thuộc màn đang mở (Lương thực · Muối / Vật tư).
   */
  override init(screenFlow?: StorageFlow | null): void {
    this.goodsCategoryService.options().subscribe({
      next: (all) => {
        const options = screenFlow ? all.filter((o) => flowOfCategoryCode(o.categoryCode) === screenFlow) : all;
        this.goodsCategories.set(options);
        if (this.goodsCategoryId() == null && options.length) {
          this.goodsCategoryId.set(options[0].id);
        }
        this.fetchList();
      },
      error: () => this.fetchList(),
    });
  }

  changeGoodsCategory(goodsCategoryId: number | null): void {
    this.goodsCategoryId.set(goodsCategoryId);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /**
   * Lưu xong ở lại trang chi tiết ở chế độ XEM (theo prototype), nạp lại bảng phía sau. Bấm "Lưu và
   * gửi duyệt" thì hình thức trình ký đã chọn TRƯỚC khi lưu (the-kho.md:134) — gửi duyệt luôn ở đây.
   */
  handleFormSaved(result: BinCardSavedResult): void {
    const submitAfterSave = !!(result.submit && result.record);
    // Lưu và gửi duyệt: chỉ 1 toast (của bước gửi duyệt, theo prototype), không kèm "Đã lưu thẻ kho".
    if (!submitAfterSave) {
      this.toastService.success(BIN_CARD_LABEL.saveSuccess);
    }
    if (result.record) {
      this.store.setViewMode('view', result.record);
    } else {
      this.store.setViewMode('list', null);
    }
    this.fetchList();
    if (result.submit && result.record) {
      const message =
        result.submit.signSubmitMode === SIGN_SUBMIT_MODE.EXTERNAL
          ? BIN_CARD_LABEL.saveAndApproveExternalSuccess
          : BIN_CARD_LABEL.saveAndSubmitSuccess;
      this.submitRecord(result.record, result.submit, message);
    }
  }

  exportList(): void {
    this.store.setLoading(true);
    this.service.exportList({
      ...this.criteria,
      goodsCategoryId: this.goodsCategoryId(),
      page: this.store.getCurrentPage() + 1,
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    }).subscribe({
      next: (blob) => {
        this.store.setLoading(false);
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `the-kho-${new Date().toISOString().slice(0, 10)}.xlsx`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Tổng hợp thẻ (the-kho.md §Mục đích): sinh thẻ Dự thảo cho phiếu đã duyệt chưa có thẻ còn hiệu lực, theo Loại
   * hàng đang chọn, rồi nạp lại danh sách. Phiếu không lập được thẻ hiện riêng kèm lý do (prototype báo bằng alert).
   */
  summarize(): void {
    this.store.setLoading(true);
    this.service.summarize(this.goodsCategoryId()).subscribe({
      next: ({ createdVoucherNos, skipped }) => {
        if (!createdVoucherNos.length && !skipped.length) {
          this.store.setLoading(false);
          this.toastService.success(BIN_CARD_LABEL.summarizeNone);
          return;
        }
        if (createdVoucherNos.length) {
          this.toastService.success(
            BIN_CARD_LABEL.summarizeCreated(createdVoucherNos.length, createdVoucherNos.join(', ')),
          );
        }
        if (skipped.length) {
          this.toastService.warn(BIN_CARD_LABEL.summarizeSkipped(skipped.length, groupByReason(skipped)));
        }
        this.store.setCurrentPage(0);
        this.fetchList();
      },
      error: () => this.store.setLoading(false),
    });
  }

  // ----- Luồng duyệt (StockCardWorkflowSupport, inout-service) --------------------------------
  // DuThao --submit--> ChoDuyet (nội bộ) | DaDuyet (bên ngoài) --approve/reject--> DaDuyet/TuChoi
  // DaDuyet --cancel--> DaHuy. Popup dùng bản clone riêng của bin-card, chỉ truyền `data` để đổi
  // nhãn (BinCardRejectDialogComponent dùng chung Từ chối/Hủy).

  /**
   * Popup "Hình thức trình ký"; bấm Hủy popup thì không gửi gì. Bên ngoài kèm file → upload trước
   * (lấy `documentId`) rồi mới gọi `submit()`, đúng thứ tự BE cần (`documentIds` bắt buộc khi EXTERNAL).
   */
  openSubmitDialog(row: BinCardRecord): void {
    this.dialogService.openDialog(BinCardSubmitDialogComponent, {}, { width: STORAGE_DIALOG_WIDTH.SUBMIT }).subscribe((value) => {
      const data = value as BinCardSubmitResult | null;
      if (data) {
        this.submitRecord(row, data);
      }
    });
  }

  /** Phần gọi API của Gửi duyệt — dùng chung cho nút "Gửi duyệt" và "Lưu và gửi duyệt". */
  private submitRecord(row: BinCardRecord, data: BinCardSubmitResult, successMessage: string = BIN_CARD_LABEL.submitSuccess): void {
    const request$ =
      data.signSubmitMode === SIGN_SUBMIT_MODE.EXTERNAL && data.file
        ? this.service
            .uploadApprovalDocument(data.file)
            .pipe(switchMap((documentId) => this.service.submit(row.id, data, [documentId])))
        : this.service.submit(row.id, data);
    this.runWorkflow(request$, successMessage);
  }

  /** Popup "Ký số" — Mã PIN bắt buộc không rỗng (mock, không verify chữ ký số thật). */
  openApproveDialog(row: BinCardRecord): void {
    this.dialogService.openDialog(BinCardPinDialogComponent, { documentNo: row.voucherNo } satisfies BinCardPinDialogData, { width: STORAGE_DIALOG_WIDTH.APPROVE }).subscribe((value) => {
      const pin = value as string | null;
      if (pin) {
        this.runWorkflow(this.service.approve(row.id, pin), BIN_CARD_LABEL.approveSuccess);
      }
    });
  }

  /** Popup lý do từ chối — lý do bắt buộc, dialog tự chặn trước khi trả về. */
  openRejectDialog(row: BinCardRecord): void {
    this.dialogService
      .openDialog(
        BinCardRejectDialogComponent,
        {
          titleKey: 'qualityWorkflow.action.reject',
          confirmKey: 'qualityWorkflow.reject.confirm',
          // Prototype `btnConfirmQlNkTuChoi`: nút chữ thuần, không icon (nút Xác nhận hủy mới có icon).
          confirmIcon: '',
          documentNo: row.voucherNo,
        } satisfies BinCardReasonDialogLabels,
        { width: STORAGE_DIALOG_WIDTH.REJECT },
      )
      .subscribe((value) => {
        const reason = value as string | null;
        if (reason) {
          this.runWorkflow(this.service.reject(row.id, reason), BIN_CARD_LABEL.rejectSuccess);
        }
      });
  }

  /** "Hủy" thẻ Đã duyệt — dùng lại popup lý do, chỉ đổi nhãn qua `data` (khóa `qualityWorkflow.cancel.*` có sẵn). */
  openCancelDialog(row: BinCardRecord): void {
    this.dialogService
      .openDialog(
        BinCardRejectDialogComponent,
        {
          titleKey: 'qualityWorkflow.cancelDocument.title',
          reasonKey: 'qualityWorkflow.cancel.reason',
          placeholderKey: 'qualityWorkflow.cancelDocument.reasonPlaceholder',
          confirmKey: 'qualityWorkflow.cancelDocument.confirm',
          messageKey: 'qualityWorkflow.cancelDocument.message',
          closeKey: 'common.close',
          documentNo: row.voucherNo,
          documentWithLabel: false,
        } satisfies BinCardReasonDialogLabels,
        { width: STORAGE_DIALOG_WIDTH.REJECT },
      )
      .subscribe((value) => {
        const reason = value as string | null;
        if (reason) {
          this.runWorkflow(this.service.cancel(row.id, reason), BIN_CARD_LABEL.cancelSuccess);
        }
      });
  }

  /** Chạy một bước duyệt rồi nạp lại bảng; đang ở trang chi tiết thì hiện luôn bản ghi mới. */
  private runWorkflow(request$: Observable<BinCardRecord>, successMessage: string): void {
    this.store.setLoading(true);
    request$.subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.toastService.success(successMessage);
        if (this.viewMode() !== 'list') {
          this.store.setViewMode('view', record);
        }
        this.fetchList();
      },
      error: () => this.store.setLoading(false),
    });
  }
}

/**
 * Gom phiếu bị bỏ qua theo lý do — "<lý do>: PNK/1, PNK/2" — để toast không lặp lại cùng một câu cho từng phiếu.
 * Lý do của "dòng thiếu đơn giá" có số phiếu trong câu nên vẫn tách riêng từng phiếu.
 */
function groupByReason(skipped: { voucherNo: string; reason: string }[]): string {
  const byReason = new Map<string, string[]>();
  for (const { voucherNo, reason } of skipped) {
    byReason.set(reason, [...(byReason.get(reason) ?? []), voucherNo]);
  }
  return [...byReason.entries()]
    .map(([reason, voucherNos]) => (reason.includes(voucherNos[0]) ? reason : `${reason}: ${voucherNos.join(', ')}`))
    .join(' · ');
}
