import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { type CDTNNPaginatorState, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { type ProcessGroupOption, type ProcessOption, ProcessOptionService } from '@core/services/process-option.service';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import {
  DOCUMENT_MANAGEMENT_EXEC_STATUS_META,
  type DocumentManagementOption,
  MENU_CODE_BY_NHAP_XUAT,
  NHAP_XUAT,
  type NhapXuat,
} from './constants/document-management.const';
import type { DocumentManagement, DocumentManagementSearchCriteria } from './dto/document-management.dto';
import { DocumentManagementService } from './services/document-management.service';
import { DocumentManagementStore } from './store/document-management.store';
import {
  directionOfNhapXuat,
  documentNoOf,
  hinhThucOptionsOf,
  isoToDmy,
  labelOfOption,
  lyDoOf,
  methodKey,
  statusLabelKeyOf,
} from './utils/document-management.util';
import { buildCsv } from './utils/document-management-export.util';

const toOption = (o: ProcessOption): DocumentManagementOption => ({ label: o.label, value: o.value });

/**
 * Facade danh sách Quản lý văn bản + danh mục Loại hàng / Hình thức dùng chung với trang Thêm mới / Sửa / Xem
 * (cùng một instance trong phiên — xem `document-management.routes.ts`).
 */
@Injectable()
export class DocumentManagementFacade extends FacadeRegistry {
  private readonly service = inject(DocumentManagementService);
  private readonly store = inject(DocumentManagementStore);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly processOptions = inject(ProcessOptionService);

  private currentCriteria: DocumentManagementSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly donViOptions = this.store.getDonViOptions;
  /** Loại hàng = nhóm hàng của menu nhập/xuất (giá trị = mã nhóm) + `GOODS_CATEGORY` chưa thuộc nhóm nào — xem `loadOptions`. */
  readonly loaiHangOptions = this.store.getLoaiHangOptions;
  /** Tên trạng thái duyệt theo mã, từ `AP_DOMAIN APPROVE_STATUS`. */
  readonly statusNames = this.store.getStatusNames;

  init(): void {
    this.loadOptions();
    this.loadDonViOptions();
    this.loadStatusNames();
    this.fetchList();
  }

  /** Tên `GOODS_CATEGORY` theo mã — chỉ để dịch mã cũ không còn là mục của ô Loại hàng. */
  private categoryLabels = new Map<string, string>();

  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  /**
   * Nạp Loại hàng và Hình thức của MỌI nhóm hàng × chiều — cùng nguồn 2 ô chọn của màn quy trình nhập/xuất
   * (`ProcessOptionService`, cache theo phiên). Cần đủ bộ để hiển thị tên ở danh sách/CSV, không chỉ cho ô đang chọn.
   *
   * Loại hàng = nhóm hàng của menu Nhập/Xuất (văn bản mới lưu mã nhóm) cộng `GOODS_CATEGORY` chưa thuộc nhóm nào (văn bản
   * cũ lưu mã này) — mã thuộc nhóm thì chỉ hiện nhóm, không hiện 2 dòng cùng nghĩa. Hình thức khai theo mã menu
   * (`{MENU}_METHOD_{mã nhóm}`); bộ hình thức đăng ký cả dưới các mã `GOODS_CATEGORY` của nhóm để lọc theo mã cũ vẫn ra đúng bộ.
   */
  loadOptions(): void {
    let categories: ProcessOption[] = [];
    const groups = new Map<string, ProcessGroupOption>();
    const publishLoaiHang = (): void => {
      const covered = new Set([...groups.values()].flatMap((g) => [g.value, ...g.categoryCodes]));
      this.store.setLoaiHangOptions([
        ...[...groups.values()].map(toOption),
        ...categories.filter((c) => !covered.has(c.value)).map(toOption),
      ]);
    };
    this.processOptions.goodsCategories().subscribe((list) => {
      categories = list;
      this.categoryLabels = new Map(list.map((c) => [c.value, c.label]));
      publishLoaiHang();
    });
    for (const nx of [NHAP_XUAT.NHAP, NHAP_XUAT.XUAT]) {
      const menuCode = MENU_CODE_BY_NHAP_XUAT[nx];
      const direction = directionOfNhapXuat(nx);
      this.processOptions.goodsGroups(menuCode).subscribe((list) => {
        for (const group of list) {
          groups.set(group.value, group);
          this.processOptions.methodOptions(menuCode, group.value).subscribe((methods) => {
            for (const key of new Set([group.value, ...group.categoryCodes])) {
              this.store.setMethodOptions(methodKey(direction, key), methods.map(toOption));
            }
          });
        }
        publishLoaiHang();
      });
    }
  }

  /** Hình thức theo Nhập/Xuất + Loại hàng đang chọn (xem {@link hinhThucOptionsOf}); đọc signal nên dùng được trong `computed`. */
  hinhThucOptions(nx?: NhapXuat | null, loaiHang?: string | null): DocumentManagementOption[] {
    return hinhThucOptionsOf(this.store.getMethodOptions(), nx, loaiHang);
  }

  /** Tên Loại hàng / Hình thức từ mã; mã không còn trong danh sách thì hiện chính mã. */
  labelOfLoaiHang(code?: string | null): string {
    const label = labelOfOption(this.store.getLoaiHangOptions(), code);
    // Văn bản cũ còn lưu mã GOODS_CATEGORY đã gộp vào nhóm: lấy tên từ danh mục loại hàng thay vì hiện mã trần.
    return code && label === code ? (this.categoryLabels.get(code) ?? label) : label;
  }

  labelOfHinhThuc(code?: string | null): string {
    return labelOfOption(hinhThucOptionsOf(this.store.getMethodOptions()), code);
  }

  /** Đơn vị ban hành cho bộ lọc; gọi lại sau khi thêm văn bản mới. */
  /** Lỗi / rỗng thì giữ nguyên: 5 trạng thái cố định vẫn hiện bằng i18n, mã lạ hiện chính mã. */
  loadStatusNames(): void {
    this.service.listApprovalStatuses().subscribe({
      next: (rows) => this.store.setStatusNames(Object.fromEntries(rows.map((r) => [r.value, r.label]))),
      error: () => this.store.setStatusNames({}),
    });
  }

  /** Nhãn trạng thái duyệt: i18n cho 5 mã cố định, tên danh mục cho mã khác (Hết hiệu lực), thiếu thì chính mã. */
  statusLabel(code: string): string {
    const key = statusLabelKeyOf(code);
    return key ? this.translate.instant(key) : (this.statusNames()[code] ?? code);
  }

  loadDonViOptions(): void {
    this.service
      .listDonVi()
      .subscribe((names) => this.store.setDonViOptions(names.map((n) => ({ label: n, value: n }))));
  }

  search(criteria: DocumentManagementSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    if (this.store.getPageSize() !== event.recordPerPage) {
      this.store.setPageSize(event.recordPerPage);
      this.store.setCurrentPage(0);
    } else {
      this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    }
    this.fetchList();
  }

  /** Xóa mềm — chỉ Dự thảo chưa thực hiện (nút chỉ hiện ở trạng thái đó, BE kiểm lại). */
  confirmDelete(row: Pick<DocumentManagement, 'id'>, onDone?: () => void): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'documentManagement.message.deleteSuccess',
      onDone: () => {
        this.loadDonViOptions();
        this.fetchList();
        onDone?.();
      },
    });
  }

  /** Xuất toàn bộ kết quả theo bộ lọc ĐÃ ÁP DỤNG (không phải nội dung nháp chưa tìm). */
  exportList(): void {
    this.service.searchAll(this.currentCriteria).subscribe((rows) => {
      const t = (key: string): string => this.translate.instant(key);
      const headers = [
        'common.order',
        'documentManagement.column.nhapXuat',
        'documentManagement.column.loaiHang',
        'documentManagement.column.hinhThuc',
        'documentManagement.column.documentType',
        'documentManagement.column.documentNo',
        'documentManagement.column.capThucHien',
        'documentManagement.column.ngayBanHanh',
        'documentManagement.column.donViBanHanh',
        'documentManagement.column.trichYeu',
        'documentManagement.column.soVbCanCu',
        'documentManagement.column.capVbCanCu',
        'documentManagement.column.ngayVbCanCu',
        'documentManagement.column.trangThai',
        'documentManagement.column.trangThaiThucHien',
        'documentManagement.column.lyDo',
      ].map(t);
      const body = rows.map((r, i) => [
        i + 1,
        t(r.nhapXuat === NHAP_XUAT.XUAT ? 'documentManagement.nhapXuat.xuat' : 'documentManagement.nhapXuat.nhap'),
        this.labelOfLoaiHang(r.loaiHang),
        this.labelOfHinhThuc(r.hinhThuc),
        r.loaiQd,
        documentNoOf(r),
        r.capThucHien,
        isoToDmy(r.ngayBanHanh),
        r.donViBanHanh,
        r.trichYeu,
        r.soVbCanCu,
        r.capVbCanCu,
        isoToDmy(r.ngayVbCanCu),
        this.statusLabel(r.trangThai),
        t(DOCUMENT_MANAGEMENT_EXEC_STATUS_META[r.trangThaiThucHien].labelKey),
        lyDoOf(r),
      ]);
      saveAs(new Blob([buildCsv(headers, body)], { type: 'text/csv;charset=utf-8' }), 'Danh_sach_van_ban.csv');
      this.toastService.success(this.translate.instant('documentManagement.message.exportSuccess'));
    });
  }

  /** Lỗi HTTP (400 nghiệp vụ, 5xx…) đã được toast toàn cục; chỉ báo thêm khi lỗi không đi qua HTTP. */
  private reportUnexpected(err: unknown, titleKey: string): void {
    if (!(err instanceof HttpErrorResponse)) {
      this.feedback.showLocalError(titleKey);
    }
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service.search(this.currentCriteria, this.store.getCurrentPage() + 1, this.store.getPageSize()).subscribe({
      next: (res) => {
        this.store.setList(res.content, res.totalElements);
        this.store.setLoading(false);
      },
      error: (err) => {
        this.store.setLoading(false);
        this.reportUnexpected(err, 'common.loadFailed');
      },
    });
  }
}
