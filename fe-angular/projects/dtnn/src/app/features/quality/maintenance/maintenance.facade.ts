import { Injectable, inject } from '@angular/core';
import { DIALOG_ICON_ENUM, DialogConfirmComponent } from '@cdtnn-core/ui';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, forkJoin, map, of, switchMap } from 'rxjs';
import { getApprovalStatusLabel } from '../shared/constants/quality-common.const';
import { PreservationSignDialogComponent } from '../preservation-book/components/preservation-sign-dialog/preservation-sign-dialog.component';
import type { PreservationSignDialogData } from '../preservation-book/dto/preservation-book.dto';
import {
  type ReasonDialogLabels,
  RejectDialogComponent,
} from '../shared/components/reject-dialog/reject-dialog.component';
import {
  type SubmitApprovalDialogData,
  SubmitApprovalDialogComponent,
} from '../shared/components/submit-approval-dialog/submit-approval-dialog.component';
import type {
  QualityPageResponse,
  QualityPagingParams,
  QualitySubmitRequest,
} from '../shared/dto/quality-common.dto';
import { QualityListFacade } from '../shared/quality-list.facade';
import { WarrantyLogDialogComponent } from './components/warranty-log-dialog/warranty-log-dialog.component';
import {
  MAINTENANCE_MAX_LENGTH,
  canDeleteMaintenance,
  getMaintenanceOperationTypeLabel,
  maintenanceTab,
  warrantyCoverageLabel,
  warrantyGoodsTitle,
} from './constants/maintenance.const';
import type {
  MaintenanceRecord,
  MaintenanceSavedResult,
  MaintenanceSearchCriteria,
  MaintenanceTabKey,
  WarrantyLogDialogData,
  WarrantySubmitChoice,
} from './dto/maintenance.dto';
import { MaintenanceService } from './services/maintenance.service';
import { MaintenanceStore } from './store/maintenance.store';

/**
 * Điều phối màn **Quản lý bảo hành bảo dưỡng** (3 tab).
 *
 * Phần danh sách/xóa dùng lại `QualityListFacade`; ở đây là phần riêng: ép `serviceType` theo tab,
 * luồng duyệt (Gửi duyệt · Phê duyệt · Từ chối — Bảo hành/Bảo dưỡng KHÔNG có Hủy văn bản, md 01/10), popup Nhật ký bảo hành, panel lịch sử.
 */
@Injectable()
export class MaintenanceFacade extends QualityListFacade<MaintenanceRecord, MaintenanceSearchCriteria> {
  private readonly service = inject(MaintenanceService);
  private readonly storeRef = inject(MaintenanceStore);


  protected override get store(): MaintenanceStore {
    return this.storeRef;
  }

  protected override get i18nPrefix(): string {
    return 'qualityMaintenance';
  }

  protected override fetch(
    params: MaintenanceSearchCriteria & QualityPagingParams,
  ): Observable<QualityPageResponse<MaintenanceRecord>> {
    // Tab Bảo hành sắp theo Ngày bắt đầu bảo hành giảm dần (đặc tả 30/09 "Thứ tự").
    const sort = this.tabKey() === 'bao-hanh' ? { sortField: 'warrantyStartDate', sortDirection: 'DESC' } : {};
    return this.service.search({ ...params, ...sort, serviceType: this.tabConfig().serviceType });
  }

  /**
   * Tab Bảo hành & Bảo dưỡng: panel thông tin luôn hiện một dòng — giữ dòng đang chọn nếu còn trong
   * trang (lấy bản mới vừa tải), không thì chọn dòng đầu trang; trang rỗng thì đóng panel.
   */
  protected override onListLoaded(rows: MaintenanceRecord[]): void {
    if (this.tabKey() !== 'bao-hanh' && this.tabKey() !== 'bao-duong') {
      return;
    }
    const currentId = this.store.getSelectedRow()?.id;
    const next = rows.find((row) => row.id === currentId) ?? rows[0] ?? null;
    if (!next) {
      this.store.setSelectedRow(null);
      this.storeRef.setServiceLogs([]);
      return;
    }
    this.selectWarrantyRow(next);
  }

  /** Bấm một dòng tab Bảo hành → panel hiện dòng đó (không đóng khi bấm lại, khác tab Bảo dưỡng). */
  selectWarrantyRow(row: MaintenanceRecord): void {
    this.store.setSelectedRow(row);
    this.loadServiceLogs(row);
  }

  protected override remove(id: number): Observable<void> {
    return this.service.delete(id);
  }

  protected override rowLabel(row: MaintenanceRecord): string {
    return row.docNo ?? row.equipmentCode ?? String(row.id);
  }

  get serviceLogs() {
    return this.storeRef.getServiceLogs;
  }

  get serviceLogsLoading() {
    return this.storeRef.getServiceLogsLoading;
  }

  override init(): void {
    this.store.setActiveTab('bao-hanh');
    super.init();
  }

  private tabKey(): MaintenanceTabKey {
    return (this.store.getActiveTab() as MaintenanceTabKey) ?? 'bao-hanh';
  }

  tabConfig() {
    return maintenanceTab(this.tabKey());
  }

  changeTab(tab: MaintenanceTabKey): void {
    this.store.setActiveTab(tab);
    this.store.setSelectedIds([]);
    this.store.setSelectedRow(null);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Mở panel lịch sử bảo hành; bấm lại đúng dòng đang mở thì đóng. */
  openServiceLogs(row: MaintenanceRecord): void {
    if (this.store.getSelectedRow()?.id === row.id) {
      this.store.setSelectedRow(null);
      return;
    }
    this.store.setSelectedRow(row);
    this.loadServiceLogs(row);
  }

  private loadServiceLogs(row: MaintenanceRecord): void {
    this.storeRef.setServiceLogsLoading(true);
    this.service.serviceLogs(row.id).subscribe({
      next: (rows) => {
        this.storeRef.setServiceLogs(rows);
        this.storeRef.setServiceLogsLoading(false);
      },
      error: () => {
        // Thiết bị chưa có lần bảo hành nào là bình thường — hiện lưới rỗng, không bung toast lỗi.
        this.storeRef.setServiceLogs([]);
        this.storeRef.setServiceLogsLoading(false);
      },
    });
  }

  closeServiceLogs(): void {
    this.store.setSelectedRow(null);
  }

  /**
   * Lưu xong ở trang form.
   *
   * Đặc tả (1-Man-hinh-chinh.md): Lưu / Lưu và gửi duyệt KHÔNG quay lại danh sách — ở lại màn chi
   * tiết, chuyển sang chế độ Xem với toolbar theo trạng thái.
   *
   * Tab Bảo hành theo `bao-hanh-vt-tb.md` (28/10): Lưu báo "Đã lưu hồ sơ bảo hành (Dự thảo)."; Lưu và gửi duyệt — form đã
   * hỏi Hình thức gửi duyệt (+ ký số PIN khi trong hệ thống) TRƯỚC khi lưu, nên ở đây chỉ việc gửi duyệt theo lựa chọn đó:
   * trong hệ thống → Chờ duyệt, bên ngoài → Đã duyệt. Tab Bảo dưỡng giữ luồng cũ.
   */
  handleFormSaved(result: MaintenanceSavedResult): void {
    if (this.tabKey() === 'bao-hanh') {
      this.handleWarrantySaved(result);
      return;
    }
    const messageKey =
      result.savedMode === 'edit' ? 'qualityMaintenance.message.updateSuccess' : 'qualityMaintenance.message.createSuccess';
    this.toastService.success(this.translate.instant(messageKey));
    this.fetchList();
    if (!result.record) {
      this.backToList();
      return;
    }
    this.store.setViewMode('view', result.record);
    if (result.submitAfterSave) {
      this.openSubmitDialog(result.record);
    }
  }

  /** Bấm Xóa ngay trên trang xem chi tiết — xóa xong quay về danh sách. */
  handleFormDelete(): void {
    const row = this.editingRow();
    if (!row) {
      return;
    }
    this.confirm(
      this.translate.instant('qualityMaintenance.message.deleteTitle'),
      this.translate.instant('qualityMaintenance.message.deleteConfirm', { name: this.rowLabel(row) }),
      (dialogRef) => {
        this.remove(row.id).subscribe({
          next: () => {
            dialogRef.close(true);
            this.toastService.success(this.translate.instant('qualityMaintenance.message.deleteSuccess'));
            this.backToList(true);
          },
          error: () => dialogRef.close(false),
        });
      },
    );
  }

  /**
   * Xóa hàng loạt — CHỈ hồ sơ Dự thảo (bao-hanh-vt-tb.md 28/10 "Xóa"; backend cũng chặn): chưa chọn dòng → "Vui lòng chọn
   * ít nhất một bản ghi Dự thảo."; có dòng không phải Dự thảo → "Chỉ được xóa bản ghi ở trạng thái Dự thảo." và KHÔNG xóa
   * dòng nào (không âm thầm bỏ qua). Hợp lệ → hỏi "Bạn có chắc chắn muốn xóa [N] bản ghi đã chọn?".
   */
  override confirmBulkDelete(): void {
    const selected = new Set(this.store.getSelectedIds());
    const rows = this.store.getList().filter((row) => selected.has(row.id));
    if (!selected.size || !rows.length) {
      this.toastService.warn(this.translate.instant('qualityMaintenance.message.bulkDeleteNoSelection'));
      return;
    }
    if (rows.some((row) => !canDeleteMaintenance(row.approvalStatus))) {
      this.toastService.warn(this.translate.instant('qualityMaintenance.message.bulkDeleteOnlyDraft'));
      return;
    }
    const draftIds = rows.map((row) => row.id);
    const description =
      draftIds.length === 1
        ? this.translate.instant('qualityMaintenance.message.deleteConfirm')
        : this.translate.instant('qualityMaintenance.message.bulkDeleteConfirm', { count: draftIds.length });

    this.confirm(this.translate.instant('qualityMaintenance.message.deleteTitle'), description, (dialogRef) => {
      forkJoin(draftIds.map((id) => this.remove(id))).subscribe({
        next: () => {
          dialogRef.close(true);
          this.toastService.success(this.translate.instant('qualityMaintenance.message.deleteSuccess'));
          this.store.setSelectedIds([]);
          this.store.setSelectedRow(null);
          this.fetchList();
        },
        error: () => {
          dialogRef.close(false);
          this.store.setSelectedIds([]);
          this.fetchList();
        },
      });
    });
  }

  /** "Xuất danh sách" theo tab — theo bộ lọc đang áp dụng, không phân trang. */
  exportList(): void {
    this.store.setLoading(true);
    const isBd = this.tabKey() === 'bao-duong';
    const export$ = isBd
      ? this.service.exportMaintenanceList({ ...this.criteria, serviceType: this.tabConfig().serviceType })
      : this.service.exportList({ ...this.criteria, serviceType: this.tabConfig().serviceType });

    export$.subscribe({
      next: (blob) => {
        this.store.setLoading(false);
        const fileName = isBd
          ? 'Danh-sach-bao-duong-vat-tu-thiet-bi.xlsx'
          : 'Danh-sach-bao-hanh-vat-tu-thiet-bi.xlsx';
        this.saveBlob(blob, fileName);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Menu ⋮ → "Tải xuống": CSV 1 dòng của hồ sơ, UTF-8 có BOM để Excel đọc đúng tiếng Việt
   * (`Bao-hanh-vat-tu-thiet-bi-<id>.csv` — 4 cột theo md 28/10; `Bao-duong-vat-tu-thiet-bi-<id>.csv` giữ bộ cột cũ).
   */
  downloadRow(row: MaintenanceRecord): void {
    const isBd = this.tabKey() === 'bao-duong';
    const cell = (value: string | number | boolean | null | undefined): string =>
      `"${String(value ?? '').replaceAll('"', '""')}"`;

    if (isBd) {
      const header = [
        'Loại vật tư thiết bị', 'Tên hàng', 'Số serial', 'Số hợp đồng', 'Điểm kho', 'Kho', 'Ngăn/Lô',
        'Chu kỳ BD', 'Ngày BD gần nhất', 'Ngày BD kế tiếp', 'Loại bảo dưỡng', 'Đơn vị bảo dưỡng',
        'Địa chỉ', 'Nội dung bảo dưỡng', 'Kết quả bảo dưỡng', 'Trạng thái',
      ];
      const values = [
        row.goodsCategoryName, warrantyGoodsTitle(row), row.serialNo, row.contractNo, row.siteName,
        row.warehouseName, row.binName, row.maintenanceCycleMonths ? `${row.maintenanceCycleMonths} tháng/lần` : '',
        row.lastMaintenanceDate, row.nextMaintenanceDate, getMaintenanceOperationTypeLabel(row.warrantyType),
        row.providerOrg, row.providerAddress, row.defectDesc, row.resultDesc,
        getApprovalStatusLabel(row.approvalStatus),
      ];
      const csv = `\uFEFF${header.map(cell).join(',')}\r\n${values.map(cell).join(',')}\r\n`;
      this.saveBlob(new Blob([csv], { type: 'text/csv;charset=utf-8' }), `Bao-duong-vat-tu-thiet-bi-${row.id}.csv`);
      return;
    }

    // bao-hanh-vt-tb.md 28/10 "Tải xuống": CSV 1 dòng gồm đúng 4 cột Loại vật tư thiết bị, Tên hàng, Trạng thái bảo hành, Trạng thái.
    const header = ['Loại vật tư thiết bị', 'Tên hàng', 'Trạng thái bảo hành', 'Trạng thái'];
    const values = [row.goodsCategoryName, warrantyGoodsTitle(row), warrantyCoverageLabel(row.warrantyState),
      getApprovalStatusLabel(row.approvalStatus)];
    const csv = `\uFEFF${header.map(cell).join(',')}\r\n${values.map(cell).join(',')}\r\n`;
    this.saveBlob(new Blob([csv], { type: 'text/csv;charset=utf-8' }), `Bao-hanh-vat-tu-thiet-bi-${row.id}.csv`);
  }

  /** Tách riêng để spec thay được — test không được phát sinh tải file thật. */
  protected saveBlob(blob: Blob, fileName: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    URL.revokeObjectURL(url);
  }

  // ----- Luồng duyệt -----------------------------------------------------------------------------

  /** Tab Bảo hành: xem `handleFormSaved`. Gửi duyệt lỗi thì hồ sơ đã lưu (Dự thảo) vẫn mở ở chế độ Xem. */
  private handleWarrantySaved(result: MaintenanceSavedResult): void {
    this.fetchList();
    if (!result.record) {
      this.toastService.success(this.translate.instant('qualityMaintenance.message.warrantySaved'));
      this.backToList();
      return;
    }
    this.store.setViewMode('view', result.record);
    if (!result.submitAfterSave || !result.submitChoice) {
      this.toastService.success(this.translate.instant('qualityMaintenance.message.warrantySaved'));
      return;
    }
    this.submitWarranty(result.record.id, result.submitChoice, true);
  }

  /**
   * Hỏi Hình thức gửi duyệt của hồ sơ bảo hành (`bao-hanh-vt-tb.md` "Popup Hình thức gửi duyệt"): popup chọn hình thức →
   * Trong hệ thống: popup **Gửi duyệt — Ký số** (người lập nhập Mã PIN bắt buộc); Bên ngoài: bắt buộc Số văn bản + Ngày
   * phê duyệt + tệp văn bản, KHÔNG ký số. Hủy ở bất kỳ popup nào → `null` (không gửi, hồ sơ giữ Dự thảo).
   *
   * PIN chỉ kiểm không rỗng ở FE, không gửi lên: backend chưa có dịch vụ ký số (cùng quy ước `PinDialogComponent`).
   */
  askWarrantySubmitChoice(): Observable<WarrantySubmitChoice | null> {
    const options: SubmitApprovalDialogData = {
      allowFile: true,
      extApprovalNoMaxLength: MAINTENANCE_MAX_LENGTH.extApprovalNo,
      extApprovalNoPlaceholder: this.translate.instant('qualityMaintenance.placeholder.extApprovalNo'),
      uploadHint: this.translate.instant('qualityWorkflow.submit.upload'),
      fileAccept: '.pdf,.doc,.docx,.png,.jpg,.jpeg',
    };
    return this.dialogService.openDialog(SubmitApprovalDialogComponent, options, { width: '520px' }).pipe(
      switchMap((value): Observable<WarrantySubmitChoice | null> => {
        const data = value as (QualitySubmitRequest & { file?: File | null }) | null;
        if (!data) {
          return of(null);
        }
        if (data.signSubmitMode === 'EXTERNAL') {
          const { signSubmitMode, extApprovalNo, extApprovalDate } = data;
          return of({ request: { signSubmitMode, extApprovalNo, extApprovalDate }, file: data.file ?? null });
        }
        return this.dialogService
          .openDialog(PreservationSignDialogComponent, { mode: 'submit' } satisfies PreservationSignDialogData, {
            width: '520px',
          })
          .pipe(
            map(
              (pin): WarrantySubmitChoice | null =>
                (pin as string | null)?.trim() ? { request: { signSubmitMode: 'INTERNAL' } } : null,
            ),
          );
      }),
    );
  }

  /**
   * Gửi duyệt hồ sơ bảo hành theo lựa chọn đã hỏi: bên ngoài thì tải văn bản phê duyệt lên TRƯỚC (lỗi tải thì chưa đổi
   * trạng thái), rồi gọi API. Câu báo theo md: trong hệ thống → Chờ duyệt; bên ngoài → Đã duyệt; `savedFirst` = đi từ
   * "Lưu và gửi duyệt".
   */
  private submitWarranty(id: number, choice: WarrantySubmitChoice, savedFirst: boolean): void {
    const external = choice.request.signSubmitMode === 'EXTERNAL';
    const prefix = savedFirst ? 'warrantySavedAndSubmitted' : 'warrantySubmitted';
    const upload$ = external && choice.file ? this.service.uploadApprovalDocument(id, choice.file) : of(null);
    this.runWorkflow(
      upload$.pipe(switchMap(() => this.service.submit(id, choice.request))),
      `qualityMaintenance.message.${prefix}${external ? 'External' : ''}`,
    );
  }

  /**
   * Gửi duyệt (màn Xem). Tab Bảo hành: popup Hình thức gửi duyệt → ký số PIN (xem {@link askWarrantySubmitChoice}); bấm Hủy
   * thì không gửi gì. Tab Bảo dưỡng: popup "Hình thức gửi duyệt" như cũ.
   */
  openSubmitDialog(row: MaintenanceRecord): void {
    if (this.tabKey() === 'bao-hanh') {
      this.askWarrantySubmitChoice().subscribe((choice) => {
        if (choice) {
          this.submitWarranty(row.id, choice, false);
        }
      });
      return;
    }
    this.dialogService
      .openDialog(SubmitApprovalDialogComponent, {}, { width: '520px' })
      .subscribe((value) => {
        const data = value as QualitySubmitRequest | null;
        if (data) {
          this.runWorkflow(this.service.submit(row.id, data), 'qualityMaintenance.message.submitSuccess');
        }
      });
  }

  /**
   * Phê duyệt. Tab Bảo hành: popup **Phê duyệt — Ký số** (Loại chữ ký số · Chứng thư số · Mã PIN bắt buộc); nhập PIN mới
   * chuyển Đã duyệt, Hủy thì giữ Chờ duyệt (bao-hanh-vt-tb.md 28/10). Tab Bảo dưỡng: hỏi lại vì bước không lùi được bằng
   * một cú bấm.
   */
  confirmApprove(row: MaintenanceRecord): void {
    if (this.tabKey() === 'bao-hanh') {
      this.dialogService
        .openDialog(
          PreservationSignDialogComponent,
          { mode: 'approve', hintKey: 'qualityMaintenance.sign.approveHint' } satisfies PreservationSignDialogData,
          { width: '520px' },
        )
        .subscribe((value) => {
          if ((value as string | null)?.trim()) {
            this.runWorkflow(this.service.approve(row.id), 'qualityMaintenance.message.warrantyApproved');
          }
        });
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('qualityWorkflow.action.approve'),
        description: this.translate.instant('qualityMaintenance.message.approveConfirm', { name: this.rowLabel(row) }),
        iconType: DIALOG_ICON_ENUM.INFO,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'qualityWorkflow.action.approve',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          this.runWorkflow(this.service.approve(row.id), 'qualityMaintenance.message.approveSuccess');
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /** Popup lý do từ chối — lý do bắt buộc, dialog tự chặn trước khi trả về. */
  openRejectDialog(row: MaintenanceRecord): void {
    // Popup "Từ chối phê duyệt" của hồ sơ bảo hành (md 28/10): tiêu đề, nút "Xác nhận từ chối", nút "Đóng", câu báo
    // "Vui lòng nhập lý do từ chối." — tab Bảo dưỡng giữ nhãn mặc định.
    const labels: ReasonDialogLabels =
      this.tabKey() === 'bao-hanh'
        ? {
            titleKey: 'qualityMaintenance.reject.title',
            confirmKey: 'qualityWorkflow.reject.confirm',
            closeKey: 'common.close',
            requiredMessageKey: 'qualityMaintenance.reject.required',
          }
        : {};
    this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }).subscribe((value) => {
      const reason = value as string | null;
      if (reason) {
        // "Đã từ chối hồ sơ bảo hành/bảo dưỡng. Lý do: <lý do>" (bao-hanh-vt-tb.md dòng 146).
        const messageKey =
          this.tabKey() === 'bao-hanh' ? 'qualityMaintenance.message.warrantyRejected' : 'qualityMaintenance.message.maintenanceRejected';
        this.runWorkflow(this.service.reject(row.id, reason), messageKey, { reason });
      }
    });
  }

  /** Popup "Nhật ký bảo hành" — lọc theo Loại vật tư thiết bị đang chọn trên form. */
  openWarrantyLogs(goodsCategoryId?: number | null, excludeId?: number | null): void {
    const open = (data: WarrantyLogDialogData) =>
      this.dialogService.openDialog(WarrantyLogDialogComponent, data, { width: '900px' }).subscribe();
    if (goodsCategoryId == null) {
      open({ rows: [], noCategory: true });
      return;
    }
    this.service.warrantyLogs(goodsCategoryId, excludeId).subscribe({
      next: (rows) => open({ rows, noCategory: false }),
      error: () => open({ rows: [], noCategory: false }),
    });
  }

  /**
   * Chạy một bước duyệt rồi nạp lại bảng; đang ở trang chi tiết thì hiện luôn bản ghi mới để toolbar
   * đổi theo trạng thái mới.
   */
  private runWorkflow(
    request$: Observable<MaintenanceRecord>,
    messageKey: string,
    messageParams?: Record<string, string>,
  ): void {
    this.store.setLoading(true);
    request$.subscribe({
      next: (record) => {
        this.store.setLoading(false);
        this.toastService.success(this.translate.instant(messageKey, messageParams));
        if (this.viewMode() !== 'list') {
          this.store.setViewMode('view', record);
        }
        this.fetchList();
      },
      error: () => this.store.setLoading(false),
    });
  }

}
