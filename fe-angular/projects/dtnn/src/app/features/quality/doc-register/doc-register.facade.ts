import { Injectable, inject, signal } from '@angular/core';
import { DIALOG_ICON_ENUM, DialogConfirmComponent } from '@cdtnn-core/ui';
import { saveAs } from 'file-saver';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, Subject, finalize, takeUntil } from 'rxjs';
import type {
  QualityDialogMode,
  QualityDialogResult,
  QualityPageResponse,
  QualityPagingParams,
} from '../shared/dto/quality-common.dto';
import { QualityListFacade } from '../shared/quality-list.facade';
import { DocRegisterFormDialogComponent } from './components/doc-register-form-dialog/doc-register-form-dialog.component';
import { DocRegisterImportDialogComponent } from './components/doc-register-import-dialog/doc-register-import-dialog.component';
import {
  DOC_REGISTER_EXPORT_FILE_NAME,
  DOC_REGISTER_FORM_DIALOG_WIDTH,
  DOC_REGISTER_IMPORT_DIALOG_WIDTH,
} from './constants/doc-register.const';
import type {
  DocRegisterFormDialogData,
  DocRegisterImportResult,
  DocRegisterOptions,
  DocRegisterRecord,
  DocRegisterSearchCriteria,
  DocRegisterTreeSelection,
} from './dto/doc-register.dto';
import { DocRegisterService } from './services/doc-register.service';
import { DocRegisterStore } from './store/doc-register.store';
import { isSameTreeSelection } from './utils/doc-register.util';

/**
 * Điều phối màn **Quản lý chứng thư**.
 *
 * Phần danh sách / phân trang / nạp lại nằm ở `QualityListFacade`; ở đây là phần riêng của màn: cây Loại hàng / Tên hàng
 * (nút đang chọn ghép AND vào mọi lần tìm và xuất), nguồn combobox, popup Thêm/Sửa/Xem, xóa mềm, xuất và nhập file.
 *
 * Điều kiện lọc gồm ba nguồn ghép AND: ô tìm nhanh + Lọc nâng cao (component truyền qua `search()`) và nút cây (facade
 * giữ trong store, tự ghép vào mỗi lần gọi API) — nên đổi nút cây không cần component dựng lại điều kiện.
 */
@Injectable()
export class DocRegisterFacade extends QualityListFacade<DocRegisterRecord, DocRegisterSearchCriteria> {
  private readonly service = inject(DocRegisterService);
  private readonly storeRef = inject(DocRegisterStore);

  /** Đang tải chi tiết để mở popup Sửa/Xem — chặn bấm lặp mở hai popup. */
  private detailLoading = false;

  /**
   * Phát mỗi khi bắt đầu nạp danh sách mới hoặc rời màn: lần nạp trước (nếu còn chờ) bị hủy. Ô tìm nhanh gọi lại sau mỗi
   * lần ngừng gõ — không hủy thì kết quả của lần gõ cũ về muộn sẽ đè lên kết quả của lần gõ mới.
   */
  private readonly cancelListRequest = new Subject<void>();

  /**
   * Chỉ phát khi rời màn (`destroy`): hủy các lần nạp phụ còn chờ (cây, nguồn combobox, chi tiết) để khỏi mở popup hay ghi
   * state muộn sau khi đã rời màn.
   */
  private readonly leaveScreen = new Subject<void>();

  /** Đang xuất Excel: khóa nút Xuất để không bấm chồng lần hai. */
  readonly exporting = signal(false);

  protected override get store(): DocRegisterStore {
    return this.storeRef;
  }

  protected override get i18nPrefix(): string {
    return 'qualityDocRegister';
  }

  get tree() {
    return this.storeRef.getTree;
  }

  get treeLoading() {
    return this.storeRef.getTreeLoading;
  }

  get treeSelection() {
    return this.storeRef.getTreeSelection;
  }

  get options() {
    return this.storeRef.getOptions;
  }

  override init(): void {
    this.loadOptions();
    this.loadTree();
    super.init();
  }

  /**
   * Facade khai ở `providers` của ROUTE nên có thể sống qua các lần rời/quay lại màn: phải xóa cả điều kiện lọc đã nhớ,
   * không thì quay lại ô tìm kiếm trống mà lưới vẫn lọc theo từ khóa cũ.
   */
  override destroy(): void {
    this.cancelListRequest.next();
    this.leaveScreen.next();
    this.criteria = {};
    this.detailLoading = false;
    this.exporting.set(false);
    super.destroy();
  }

  protected override fetch(
    params: DocRegisterSearchCriteria & QualityPagingParams,
  ): Observable<QualityPageResponse<DocRegisterRecord>> {
    this.cancelListRequest.next();
    return this.service.search({ ...params, ...this.treeCriteria() }).pipe(takeUntil(this.cancelListRequest));
  }

  protected override remove(id: number): Observable<void> {
    return this.service.delete(id);
  }

  protected override rowLabel(row: DocRegisterRecord): string {
    return row.docNo ?? String(row.id);
  }

  // ----- Cây Loại hàng / Tên hàng + nguồn combobox ----------------------------------------------

  /** Nạp lại cây — gọi sau mỗi lần thêm / sửa / xóa / nhập để số đếm từng nút khớp dữ liệu. */
  loadTree(): void {
    this.storeRef.setTreeLoading(true);
    this.service
      .tree()
      .pipe(takeUntil(this.leaveScreen))
      .subscribe({
        next: (tree) => {
          this.storeRef.setTree(tree);
          this.storeRef.setTreeLoading(false);
        },
        // Interceptor đã báo lỗi; cây giữ nguyên bản đang có.
        error: () => this.storeRef.setTreeLoading(false),
      });
  }

  /** Nạp lại nguồn combobox — Gói thầu chỉ gồm giá trị đang có trong dữ liệu nên đổi theo mỗi lần lưu. */
  loadOptions(): void {
    this.service
      .options()
      .pipe(takeUntil(this.leaveScreen))
      .subscribe({
        next: (options) => this.storeRef.setOptions(options),
        error: () => undefined,
      });
  }

  /**
   * Bấm một nút trên cây. Lọc lại từ trang đầu, GIỮ ô tìm nhanh và Lọc nâng cao (ghép AND — md dòng 37). Bấm lại đúng
   * nút đang chọn thì không gọi lại.
   */
  selectTreeNode(selection: DocRegisterTreeSelection): void {
    if (isSameTreeSelection(this.storeRef.getTreeSelection(), selection)) {
      return;
    }
    this.storeRef.setTreeSelection(selection);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Bấm tiêu đề cột: sắp xếp chạy ở backend nên nạp lại từ trang đầu. */
  changeSort(event: { field?: string; order?: number } | null | undefined): void {
    const field = event?.field;
    if (!field) {
      return;
    }
    const direction = event?.order === -1 ? 'DESC' : 'ASC';
    if (this.store.getSortField() === field && this.store.getSortDirection() === direction) {
      return;
    }
    this.store.setSort(field, direction);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Hai trường cây gửi kèm mọi lần tìm / xuất: nút Tên hàng gửi cả Loại hàng cha lẫn Tên hàng. */
  private treeCriteria(): Pick<DocRegisterSearchCriteria, 'treeGoodsCategoryId' | 'treeGoodsId'> {
    const { categoryId, goodsId } = this.storeRef.getTreeSelection();
    return { treeGoodsCategoryId: categoryId, treeGoodsId: goodsId };
  }

  /** Điều kiện lọc ĐANG ÁP DỤNG (tìm nhanh + lọc nâng cao + nút cây) — dùng cho cả xuất file. */
  private currentFilter(): DocRegisterSearchCriteria {
    return { ...this.criteria, ...this.treeCriteria() };
  }

  // ----- Popup Thêm / Sửa / Xem -----------------------------------------------------------------

  /**
   * Mở popup Thêm mới / Cập nhật / Chi tiết (cùng một component, đổi theo `mode`).
   *
   * Sửa/Xem nạp lại chi tiết từ backend rồi mới mở: dòng trên lưới không mang danh sách tệp đính kèm, và bản ghi có thể đã
   * bị người khác đổi từ lúc lưới được nạp.
   */
  openFormDialog(mode: QualityDialogMode, row?: DocRegisterRecord): void {
    if (mode === 'add') {
      this.showFormDialog(mode, undefined);
      return;
    }
    if (!row || this.detailLoading) {
      return;
    }
    this.detailLoading = true;
    this.service
      .getById(row.id)
      .pipe(
        takeUntil(this.leaveScreen),
        finalize(() => {
          this.detailLoading = false;
        }),
      )
      .subscribe({
        next: (record) => this.showFormDialog(mode, record),
        error: () => undefined,
      });
  }

  private showFormDialog(mode: QualityDialogMode, record: DocRegisterRecord | undefined): void {
    this.withOptions((options) => {
      const data: DocRegisterFormDialogData = { mode, record, options };
      this.dialogService
        .openDialog(DocRegisterFormDialogComponent, data, { width: DOC_REGISTER_FORM_DIALOG_WIDTH })
        .subscribe((value) => this.handleFormResult(value));
    });
  }

  /** Popup cần trọn bộ nguồn combobox; chưa có (lần nạp đầu lỗi) thì nạp ngay rồi mới mở. */
  private withOptions(next: (options: DocRegisterOptions) => void): void {
    const cached = this.storeRef.getOptions();
    if (cached) {
      next(cached);
      return;
    }
    this.service
      .options()
      .pipe(takeUntil(this.leaveScreen))
      .subscribe({
        next: (options) => {
          this.storeRef.setOptions(options);
          next(options);
        },
        error: () => undefined,
      });
  }

  private handleFormResult(value: unknown): void {
    const result = value as QualityDialogResult<DocRegisterRecord> | null | undefined;
    if (!result?.record) {
      return;
    }
    const messageKey = result.savedMode === 'edit' ? 'updateSuccess' : 'createSuccess';
    this.toastService.success(this.translate.instant(`${this.i18nPrefix}.message.${messageKey}`));
    // Thêm mới: về trang đầu cho bản ghi mới (mặc định mới nhất lên đầu) nằm ngay tầm mắt.
    if (result.savedMode !== 'edit') {
      this.store.setCurrentPage(0);
    }
    this.refreshAfterChange();
  }

  /** Lưới + cây + nguồn combobox cùng nạp lại sau thay đổi dữ liệu. */
  private refreshAfterChange(): void {
    this.fetchList();
    this.loadTree();
    this.loadOptions();
  }

  // ----- Xóa mềm --------------------------------------------------------------------------------

  /**
   * Popup xác nhận xóa mềm. Câu chữ theo md dòng 119 — chữ "Hết hiệu lực" in đậm — nên truyền chuỗi đã dịch có
   * thẻ `<strong>` (hộp xác nhận của core vẽ nội dung bằng `innerHTML`).
   */
  override confirmDelete(row: DocRegisterRecord): void {
    // Hộp xác nhận của core nghe cả phím Enter — Enter + bấm nút xác nhận sát nhau không được gửi hai lệnh xóa (lệnh thứ
    // hai gặp bản ghi đã Hết hiệu lực nên báo lỗi ngay sau toast thành công).
    let deleting = false;
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        subtitle: 'common.deleteSubtitle',
        description: this.translate.instant(`${this.i18nPrefix}.message.deleteConfirm`, {
          status: this.translate.instant('common.inactive'),
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          if (deleting) {
            return;
          }
          deleting = true;
          this.remove(row.id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant(`${this.i18nPrefix}.message.deleteSuccess`));
              this.refreshAfterChange();
            },
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  // ----- Xuất / nhập file -----------------------------------------------------------------------

  /** "Xuất danh sách" theo ĐÚNG điều kiện lọc hiện hành (gồm cả nút cây) — file Excel do backend dựng. */
  exportList(): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.service
      .exportList(this.currentFilter())
      .pipe(finalize(() => this.exporting.set(false)))
      .subscribe({
        next: (blob) => this.saveBlob(blob, DOC_REGISTER_EXPORT_FILE_NAME),
        error: () => undefined,
      });
  }

  /**
   * Popup "Nhập từ file": nhập xong không dòng nào lỗi thì popup tự đóng và báo "Đã nhập N bản ghi." (md); có dòng lỗi thì
   * popup đã hiện kết quả từng dòng nên không báo thêm. Đóng lại có dòng đã nhập thì nạp lại lưới + cây.
   */
  openImportDialog(): void {
    this.dialogService
      .openDialog(DocRegisterImportDialogComponent, {}, { width: DOC_REGISTER_IMPORT_DIALOG_WIDTH })
      .subscribe((value) => {
        const result = value as DocRegisterImportResult | null | undefined;
        if (result?.skipped === 0) {
          this.toastService.success(
            this.translate.instant(`${this.i18nPrefix}.import.success`, { count: result.imported }),
          );
        }
        if (result && result.imported > 0) {
          this.store.setCurrentPage(0);
          this.refreshAfterChange();
        }
      });
  }

  /** Tách riêng để spec thay được — test không được phát sinh tải file thật. */
  protected saveBlob(blob: Blob, fileName: string): void {
    // `saveAs` (cùng cách popup nhập file tải file mẫu) lo cả việc giữ URL tạm đủ lâu cho trình duyệt tải xong.
    saveAs(blob, fileName);
  }
}
