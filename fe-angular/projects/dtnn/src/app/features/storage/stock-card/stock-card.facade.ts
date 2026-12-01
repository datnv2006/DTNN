import { Injectable, computed, inject, signal } from '@angular/core';
import { switchMap, type Observable } from 'rxjs';
import { StockCardCancelDialogComponent } from './components/stock-card-cancel-dialog/stock-card-cancel-dialog.component';
import { StockCardPinDialogComponent } from './components/stock-card-pin-dialog/stock-card-pin-dialog.component';
import { StockCardRejectDialogComponent } from './components/stock-card-reject-dialog/stock-card-reject-dialog.component';
import { flowOfCategoryCode, type GoodsCategoryOption } from '../shared/dto/storage-common.dto';
import { GoodsCategoryOptionService } from '../shared/services/goods-category-option.service';
import type { StockCardDocDialogData, StockCardPageResponse, StockCardPagingParams } from './dto/stock-card-common.dto';
import { formatDateTimeMinute } from './utils/stock-card.util';
import { StockCardListFacade } from './stock-card-list.facade';
import {
  StockCardSubmitDialogComponent,
  type StockCardSubmitResult,
} from './components/stock-card-submit-dialog/stock-card-submit-dialog.component';
import { STOCK_CARD_LABEL } from './constants/stock-card.const';
import { SIGN_SUBMIT_MODE, STORAGE_DIALOG_WIDTH } from '../shared/constants/storage.const';
import type {
  StockCardFlow,
  StockCardRecord,
  StockCardSavedResult,
  StockCardSearchCriteria,
} from './dto/stock-card.dto';
import { StockCardService } from './services/stock-card.service';
import { StockCardStore } from './store/stock-card.store';

/**
 * Điều phối màn **Thẻ kiểm kê** (Lưu kho).
 *
 * Danh sách / phân trang / chọn nhiều dòng / điều hướng list ↔ trang chi tiết dùng lại
 * `StockCardListFacade`. Phần riêng: ô **Loại hàng** liệt kê tất cả loại hàng, `flow` suy ra từ loại
 * hàng đang chọn (`flowOfCategoryCode`) để quyết định ĐVT/nhãn Lương thực · Muối hay Vật tư; luồng
 * duyệt (Gửi duyệt / Phê duyệt / Từ chối / Hủy — cuối file).
 */
@Injectable()
export class StockCardFacade extends StockCardListFacade<StockCardRecord, StockCardSearchCriteria> {
  private readonly service = inject(StockCardService);
  private readonly storeRef = inject(StockCardStore);
  private readonly goodsCategoryService = inject(GoodsCategoryOptionService);

  readonly goodsCategories = signal<GoodsCategoryOption[]>([]);
  readonly goodsCategoryId = signal<number | null>(null);

  readonly flow = computed<StockCardFlow>(() => {
    const id = this.goodsCategoryId();
    return flowOfCategoryCode(this.goodsCategories().find((o) => o.id === id)?.categoryCode);
  });

  protected override get store(): StockCardStore {
    return this.storeRef;
  }

  protected override get i18nPrefix(): string {
    return 'stockCard';
  }

  protected override fetch(
    params: StockCardSearchCriteria & StockCardPagingParams,
  ): Observable<StockCardPageResponse<StockCardRecord>> {
    return this.service.search({ ...params, goodsCategoryId: this.goodsCategoryId() });
  }

  protected override remove(id: number): Observable<void> {
    return this.service.delete(id);
  }

  /**
   * Nạp Loại hàng trước, chọn loại đầu tiên rồi mới tải danh sách (danh sách luôn theo 1 loại hàng).
   * `screenFlow` = key của route (`data.flow`): chỉ giữ loại hàng thuộc màn đang mở (Lương thực · Muối / Vật tư).
   */
  override init(screenFlow?: StockCardFlow | null): void {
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
    this.store.setSelectedIds([]);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /**
   * Lưu xong ở lại trang chi tiết ở chế độ XEM (theo prototype), nạp lại bảng phía sau. Bấm "Lưu và
   * gửi duyệt" thì backend đã lưu + gửi duyệt cùng một transaction (the-kiem-ke.md:163), bản ghi trả về
   * mang trạng thái mới — ở đây chỉ báo đúng thông điệp.
   */
  handleFormSaved(result: StockCardSavedResult): void {
    // Lưu và gửi duyệt: 1 toast theo prototype (saveRecord) — trình ký ngoài đi thẳng Đã duyệt nên báo "phê duyệt".
    let message: string = STOCK_CARD_LABEL.saveSuccess;
    if (result.submitted) {
      message =
        result.signSubmitMode === SIGN_SUBMIT_MODE.EXTERNAL
          ? STOCK_CARD_LABEL.saveAndApproveExternalSuccess
          : STOCK_CARD_LABEL.saveAndSubmitSuccess;
    }
    this.toastService.success(message);
    if (result.record) {
      this.store.setViewMode('view', result.record);
    } else {
      this.store.setViewMode('list', null);
    }
    this.fetchList();
  }

  /**
   * Ghi đè để dùng nhãn riêng của màn: lớp nền dựng khóa `<prefix>.message.*` trong `vi.json`
   * (file dùng chung, màn này không thêm khóa). Xóa từ trang chi tiết thì quay về danh sách.
   */
  override confirmDelete(row: StockCardRecord): void {
    this.confirm(STOCK_CARD_LABEL.deleteTitle, STOCK_CARD_LABEL.deleteConfirm, (dialogRef) => {
      this.remove(row.id).subscribe({
        next: () => {
          dialogRef.close(true);
          this.toastService.success(STOCK_CARD_LABEL.deleteSuccess);
          if (this.viewMode() !== 'list') {
            this.backToList(true);
            return;
          }
          this.fetchList();
        },
        error: () => dialogRef.close(false),
      });
    });
  }

  /**
   * Xóa hàng loạt qua `/delete-many` — BE validate CẢ BATCH trước khi xóa (một dòng không phải Dự
   * thảo thì chặn toàn bộ, không xóa lẻ các dòng đúng). Khác lớp nền (`forkJoin` gọi lặp N lần).
   */
  override confirmBulkDelete(): void {
    const ids = this.store.getSelectedIds();
    if (!ids.length) {
      return;
    }
    this.confirm(
      STOCK_CARD_LABEL.deleteTitle,
      STOCK_CARD_LABEL.bulkDeleteConfirm.replace('{count}', String(ids.length)),
      (dialogRef) => {
        this.service.deleteMany(ids).subscribe({
          next: () => {
            dialogRef.close(true);
            this.toastService.success(STOCK_CARD_LABEL.deleteSuccess);
            this.store.setSelectedIds([]);
            this.fetchList();
          },
          // AppInterceptor đã hiện toast lỗi (vd: có dòng không phải Dự thảo) — không xóa gì cả.
          error: () => dialogRef.close(false),
        });
      },
    );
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
        link.download = `the-kiem-ke-${new Date().toISOString().slice(0, 10)}.xlsx`;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.store.setLoading(false),
    });
  }

  // ----- Luồng duyệt (StockCardWorkflowSupport, inout-service) --------------------------------
  // DuThao --submit--> ChoDuyet (nội bộ) | DaDuyet (bên ngoài) --approve/reject--> DaDuyet/TuChoi
  // DaDuyet --cancel--> DaHuy. Mỗi popup một component riêng của module (Pin / Reject / Cancel).

  /**
   * Popup "Hình thức trình ký"; bấm Hủy popup thì không gửi gì. Bên ngoài kèm file → upload trước
   * (lấy `documentId`) rồi mới gọi `submit()`, đúng thứ tự BE cần (`documentIds` bắt buộc khi EXTERNAL).
   */
  openSubmitDialog(row: StockCardRecord): void {
    this.dialogService.openDialog(StockCardSubmitDialogComponent, {}, { width: STORAGE_DIALOG_WIDTH.SUBMIT }).subscribe((value) => {
      const data = value as StockCardSubmitResult | null;
      if (data) {
        this.submitRecord(row, data);
      }
    });
  }

  /** Phần gọi API của Gửi duyệt — dùng chung cho nút "Gửi duyệt" và "Lưu và gửi duyệt". */
  private submitRecord(row: StockCardRecord, data: StockCardSubmitResult): void {
    const request$ =
      data.signSubmitMode === SIGN_SUBMIT_MODE.EXTERNAL && data.file
        ? this.service.uploadApprovalDocument(data.file).pipe(
            switchMap((documentId) => this.service.submit(row.id, data, [documentId])),
          )
        : this.service.submit(row.id, data);
    this.runWorkflow(request$, STOCK_CARD_LABEL.submitSuccess);
  }

  /** Popup "Ký số" — Mã PIN bắt buộc không rỗng (mock, không verify chữ ký số thật). */
  openApproveDialog(row: StockCardRecord): void {
    this.dialogService.openDialog(StockCardPinDialogComponent, this.docDialogData(row), { width: STORAGE_DIALOG_WIDTH.APPROVE }).subscribe((value) => {
      const pin = value as string | null;
      if (pin) {
        this.runWorkflow(this.service.approve(row.id, pin), STOCK_CARD_LABEL.approveSuccess);
      }
    });
  }

  /** Popup lý do từ chối — lý do bắt buộc, dialog tự chặn trước khi trả về. */
  openRejectDialog(row: StockCardRecord): void {
    this.dialogService.openDialog(StockCardRejectDialogComponent, this.docDialogData(row), { width: STORAGE_DIALOG_WIDTH.REJECT }).subscribe((value) => {
      const reason = value as string | null;
      if (reason) {
        this.runWorkflow(this.service.reject(row.id, reason), STOCK_CARD_LABEL.rejectSuccess);
      }
    });
  }

  /** Popup "Hủy văn bản" cho thẻ Đã duyệt — lý do hủy bắt buộc. */
  openCancelDialog(row: StockCardRecord): void {
    this.dialogService
      .openDialog(StockCardCancelDialogComponent, this.docDialogData(row), { width: STORAGE_DIALOG_WIDTH.REJECT })
      .subscribe((value) => {
        const reason = value as string | null;
        if (reason) {
          this.runWorkflow(this.service.cancel(row.id, reason), STOCK_CARD_LABEL.cancelSuccess);
        }
      });
  }

  /** Dòng "Chứng từ" của popup duyệt: prototype Thẻ kiểm kê lấy Thời điểm kiểm kê làm tóm tắt chứng từ. */
  private docDialogData(row: StockCardRecord): StockCardDocDialogData {
    return { documentSummary: formatDateTimeMinute(row.cutoffTime) };
  }

  /** Chạy một bước duyệt rồi nạp lại bảng; đang ở trang chi tiết thì hiện luôn bản ghi mới. */
  private runWorkflow(request$: Observable<StockCardRecord>, successMessage: string): void {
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
