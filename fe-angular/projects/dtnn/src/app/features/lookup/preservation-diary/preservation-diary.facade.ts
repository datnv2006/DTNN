import { Injectable, inject, type Signal } from '@angular/core';
import type { Observable } from 'rxjs';
import { DocumentPrintPreviewDialogComponent } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import type { QualityPageResponse, QualityPagingParams } from '../../quality/shared/dto/quality-common.dto';
import { QualityListFacade } from '../../quality/shared/quality-list.facade';
import type {
  PreservationDiarySearchCriteria,
  PreservationDocHistory,
  PreservationLotRecord,
} from './dto/preservation-diary.dto';
import { PreservationDiaryService } from './services/preservation-diary.service';
import { PreservationDiaryStore } from './store/preservation-diary.store';

@Injectable()
export class PreservationDiaryFacade extends QualityListFacade<PreservationLotRecord, PreservationDiarySearchCriteria> {
  private readonly diaryService = inject(PreservationDiaryService);
  private readonly diaryStore = inject(PreservationDiaryStore);

  protected override get store(): PreservationDiaryStore {
    return this.diaryStore;
  }

  protected override get i18nPrefix(): string {
    return 'qualityPreservationDiary';
  }

  get historyList(): Signal<PreservationDocHistory[]> {
    return this.diaryStore.getHistoryList;
  }

  get historyLoading(): Signal<boolean> {
    return this.diaryStore.getHistoryLoading;
  }

  get selectedLot(): Signal<PreservationLotRecord | null> {
    return this.diaryStore.getSelectedLotRecord;
  }

  protected override fetch(
    params: PreservationDiarySearchCriteria & QualityPagingParams,
  ): Observable<QualityPageResponse<PreservationLotRecord>> {
    const pageIndex = Math.max(0, (params.page ?? 1) - 1);
    return this.diaryService.searchLots(params, pageIndex, params.pageSize ?? 10);
  }

  protected override remove(_id: number): Observable<void> {
    // Màn tra cứu chỉ đọc — không có chức năng xóa
    throw new Error('Read-only lookup screen');
  }

  protected override rowLabel(row: PreservationLotRecord): string {
    return `${row.goodsName} (${row.lotName} - ${row.buildingName})`;
  }

  protected override onListLoaded(rows: PreservationLotRecord[]): void {
    const current = this.selectedLot();
    if (rows.length > 0) {
      const stillExists = rows.find((r) => r.id === current?.id);
      this.selectLot(stillExists ?? rows[0]);
    } else {
      this.selectLot(null);
    }
  }

  /** Chọn một lô hàng -> Tải lịch sử biên bản/phiếu của lô đó. */
  selectLot(lot: PreservationLotRecord | null): void {
    this.diaryStore.setSelectedLotRecord(lot);
    if (!lot) {
      this.diaryStore.setHistoryList([]);
      return;
    }
    this.diaryStore.setHistoryLoading(true);
    this.diaryService.getDocHistoryOfLot(lot.id, this.criteria).subscribe({
      next: (docs: PreservationDocHistory[]) => {
        this.diaryStore.setHistoryList(docs);
        this.diaryStore.setHistoryLoading(false);
      },
      error: () => {
        this.diaryStore.setHistoryList([]);
        this.diaryStore.setHistoryLoading(false);
      },
    });
  }

  /**
   * Bấm "Xem sổ bảo quản":
   * 1. Nạp bảng lịch sử biên bản/phiếu của lô bên dưới.
   * 2. Mở popup Xem trước Sổ theo dõi bảo quản đầy đủ (M05-HD) chuẩn từ Backend.
   */
  openPreservationBookModal(lot: PreservationLotRecord): void {
    this.selectLot(lot);
    this.dialogService.openDialog(
      DocumentPrintPreviewDialogComponent,
      {
        source$: this.diaryService.renderBookPdf(lot.id),
        canDecide: false,
        banner: `Sổ theo dõi bảo quản (M05-HD) · ${lot.bookNo || lot.lotName}`,
      },
      { width: '1100px' },
    );
  }

  /**
   * Bấm "Xem" trên dòng nhật ký:
   * Mở popup xem trước bản in chính thức từ Backend (17 loại biên bản/phiếu QLCL).
   */
  openDocPreviewModal(doc: PreservationDocHistory, _lot: PreservationLotRecord): void {
    if (doc.id) {
      this.dialogService.openDialog(
        DocumentPrintPreviewDialogComponent,
        {
          source$: this.diaryService.previewDoc(doc.id),
          canDecide: false,
          banner: `${doc.docType} · ${doc.docNo}`,
        },
        { width: '1100px' },
      );
    }
  }

  /** Xuất Excel phẳng 2 cấp nhat-ky-bao-quan.xlsx. */
  exportExcel(): void {
    this.diaryService.exportExcel(this.criteria);
  }

  /** Xuất PDF nhat-ky-bao-quan.pdf theo đặc tả tra-cuu-nhat-ky-bao-quan.md:144. */
  exportPdf(): void {
    this.diaryService.exportPdf(this.criteria);
  }
}
