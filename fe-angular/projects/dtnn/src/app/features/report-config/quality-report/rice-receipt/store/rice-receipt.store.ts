import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../../shared/constants/report-shared.const';
import {
  QualityReportRow,
  ReportCriteria,
  ReportSource,
  UnitOption,
  ViewerState,
} from '../dto/rice-receipt.dto';

/** Trạng thái của màn Báo cáo chất lượng gạo nhập kho. */
@Injectable()
export class RiceReceiptStore extends StoreBase {
  /** Đơn vị của người dùng (phần tử đầu) và các đơn vị con, đã làm phẳng cho ô Đơn vị. */
  private readonly units = signal<UnitOption[]>([]);
  /** Đã nạp xong người dùng + cây đơn vị hay chưa — trước đó chưa được kết luận "thiếu đơn vị". */
  private readonly unitsLoaded = signal(false);
  private readonly list = signal<QualityReportRow[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(REPORT_DEFAULT_PAGE_SIZE);
  /** Checkbox đang check: Xuất dữ liệu hệ thống / Xuất dữ liệu đã ký; `null` = không check cái nào. */
  private readonly source = signal<ReportSource | null>(null);
  /** Đang gọi API xem / xuất / lập / lưu / xóa — dùng để khóa nút, tránh bấm hai lần. */
  private readonly busy = signal(false);
  /** Khung xem biểu mẫu đang mở; `null` = đang đóng. */
  private readonly viewer = signal<ViewerState | null>(null);
  /** Nhãn Trạng thái theo mã chữ (`DRAFT`…), lấy từ Danh mục dùng chung; trống cho tới khi nạp xong. */
  private readonly statusLabels = signal<Record<string, string>>({});
  /** Nhãn Cấp đơn vị theo mã cấp (`DEPT`…), lấy từ Danh mục dùng chung. */
  private readonly levelLabels = signal<Record<string, string>>({});
  /** Nhãn của kỳ Năm, lấy từ Danh mục dùng chung; chuỗi rỗng = chưa nạp. */
  private readonly periodLabel = signal('');

  getUnits = computed(() => this.units());
  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSource = computed(() => this.source());
  getBusy = computed(() => this.busy());
  getViewer = computed(() => this.viewer());
  getStatusLabels = computed(() => this.statusLabels());
  getLevelLabels = computed(() => this.levelLabels());
  getPeriodLabel = computed(() => this.periodLabel());

  /** Đơn vị của người đang đăng nhập — đơn vị lập báo cáo. */
  getUserUnit = computed<UnitOption | null>(() => this.units()[0] ?? null);
  /** Nạp xong mà không xác định được đơn vị của người dùng (E-16). */
  getNoUnit = computed(() => this.unitsLoaded() && !this.units().length);
  /** Màn dùng được khi đã nạp xong và người dùng có đơn vị. */
  private readonly ready = computed(() => this.unitsLoaded() && this.units().length > 0);
  /** Tìm kiếm, ô Trạng thái, ô Cấp đơn vị: chỉ bật khi không checkbox nào được check (FR-008, FR-009). */
  getSearchEnabled = computed(() => this.ready() && this.source() === null);
  /** Xem báo cáo, Xuất excel: chỉ bật khi một checkbox đang check. */
  getReportEnabled = computed(() => this.ready() && this.source() !== null);
  /** Lập báo cáo: luôn bật khi người dùng có đơn vị (FR-006). */
  getCreateEnabled = computed(() => this.ready());

  /** Ghi danh sách đơn vị và đánh dấu đã nạp xong; danh sách rỗng nghĩa là tài khoản chưa gán đơn vị. */
  setUnits(units: UnitOption[]): void {
    this.units.set(units);
    this.unitsLoaded.set(true);
  }

  setList(list: QualityReportRow[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }

  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
  }

  setBusy(busy: boolean): void {
    this.busy.set(busy);
  }

  setViewer(viewer: ViewerState | null): void {
    this.viewer.set(viewer);
  }

  setStatusLabels(labels: Record<string, string>): void {
    this.statusLabels.set(labels);
  }

  setLevelLabels(labels: Record<string, string>): void {
    this.levelLabels.set(labels);
  }

  setPeriodLabel(label: string): void {
    this.periodLabel.set(label);
  }

  /** Check một checkbox thì bỏ checkbox kia; bỏ check cái đang chọn thì không còn cái nào (FR-007). */
  toggleSource(kind: ReportSource, checked: boolean): void {
    if (checked) {
      this.source.set(kind);
    } else if (this.source() === kind) {
      this.source.set(null);
    }
  }

  clearSource(): void {
    this.source.set(null);
  }

  /**
   * Giá trị mặc định của bộ lọc và của popup Lập báo cáo: đơn vị của người dùng, mọi cấp, năm hiện tại − 1,
   * Đợt nhập Tất cả, mọi trạng thái (Bảng T1 của spec).
   */
  defaultCriteria(): ReportCriteria {
    return {
      orgId: this.getUserUnit()?.value ?? null,
      orgLevel: null,
      year: new Date().getFullYear() - 1,
      batch: null,
      approvalStatus: null,
    };
  }

  override reset(): void {
    this.units.set([]);
    this.unitsLoaded.set(false);
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(REPORT_DEFAULT_PAGE_SIZE);
    this.source.set(null);
    this.busy.set(false);
    this.viewer.set(null);
    this.statusLabels.set({});
    this.levelLabels.set({});
    this.periodLabel.set('');
  }
}
