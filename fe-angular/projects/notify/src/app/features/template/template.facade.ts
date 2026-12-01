import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { NOTIFY_AP_DOMAIN_TYPE } from '@core/api.notify.const';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TemplateFormDialogComponent } from './components/template-form-dialog/template-form-dialog.component';
import type {
  ApDomainOption,
  NtfTemplate,
  TemplateDialogMode,
  TemplateDialogResult,
  TemplatePageResponse,
  TemplateSearchCriteria,
} from './dto/template.dto';
import { TemplateService } from './services/template.service';
import { TemplateStore } from './store/template.store';

/**
 * Điều phối màn cấu hình template. Component CHỈ được gọi facade (Rule §3).
 *
 * Đi theo khuôn màn DANH MỤC (hanx chốt 2026-09-08): list + tìm kiếm + Thêm/Sửa/Xoá/Copy,
 * thêm/sửa/copy mở **dialog**. Khuôn gốc: `projects/dtnn/.../category/ap-domain`.
 */
@Injectable()
export class TemplateFacade extends FacadeRegistry {
  private readonly service = inject(TemplateService);
  private readonly store = inject(TemplateStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn, KHÔNG tự chế (Rule §11.10). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: TemplateSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly orgUnits = this.store.getOrgUnits;
  readonly modules = this.store.getModules;
  readonly channels = this.store.getChannels;
  readonly smsEndpoints = this.store.getSmsEndpoints;

  init(): void {
    this.loadApDomains();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: TemplateSearchCriteria): void {
    this.currentCriteria = criteria;
    // Đổi điều kiện lọc thì về trang 1 (Rule §11.5) — không thì đang ở trang 5 mà kết quả
    // mới chỉ có 2 trang, người dùng thấy bảng rỗng và tưởng không có dữ liệu.
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  reset(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    // `currentPage` là 1-based (bắt buộc trong `CDTNNPaginatorState`), store giữ 0-based.
    this.store.setCurrentPage(Math.max(0, (state.currentPage ?? 1) - 1));
    this.store.setPageSize(state.recordPerPage);
    this.fetchList();
  }

  /**
   * Mở dialog. 4 mode: `add` · `edit` · `copy` · `view`.
   *
   * Mode `copy`: nhân bản nội dung nhưng **xoá `id`** và bắt người dùng đổi ít nhất một trong
   * 4 khoá — `UK_NTF_TEMPLATE_1` unique trên đúng bộ (đơn vị, phân hệ, kênh, sự kiện).
   * Không đổi thì backend trả `notifyTemplate.validation.duplicate`.
   */
  openFormDialog(mode: TemplateDialogMode, editData?: NtfTemplate): void {
    const data = mode === 'copy' && editData ? { ...editData, id: 0 } : editData;
    this.dialogService
      .openDialog(
        TemplateFormDialogComponent,
        {
          mode,
          editData: data,
          orgUnits: this.store.getOrgUnits(),
          modules: this.store.getModules(),
          channels: this.store.getChannels(),
          smsEndpoints: this.store.getSmsEndpoints(),
        },
        // Rộng hơn dialog danh mục thường (720px): dialog này 2 cột — form + editor bên trái,
        // preview bên phải.
        { width: '1100px' },
      )
      .subscribe((value) => {
        // `openDialog` trả Observable<unknown> -> thu hẹp kiểu ở đây, không ép ở chữ ký callback.
        const result = value as TemplateDialogResult | null;
        if (!result) {
          return;
        }
        // Chế độ Xem bấm "Xoá": popup tự đóng, hộp xác nhận mở ở đây (một nguồn câu chữ duy nhất).
        if (result.deleteRequested) {
          if (editData) {
            this.confirmDelete(editData);
          }
          return;
        }
        // Bám `savedMode` chứ KHÔNG bám `mode`: mở ở Xem rồi bấm Sửa thì `mode` vẫn là 'view',
        // dùng nó sẽ báo "Thêm mới thành công" cho một lượt cập nhật.
        const messageKey =
          result.savedMode === 'edit'
            ? 'notifyTemplate.message.updateSuccess'
            : 'notifyTemplate.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        this.fetchList();
      });
  }

  /** Xoá **mềm** (Rule §11.11) — backend đặt `STATUS=0`, dòng vẫn hiện với badge trạng thái. */
  confirmDelete(row: NtfTemplate): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'notifyTemplate.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  /**
   * Bam header co `isShowSort` -> sort SERVER-SIDE.
   *
   * `cdtnn-table` chi phat `onSort`, no KHONG tu sap du lieu; khong noi event nay vao store thi
   * mui ten doi chieu nhung thu tu dong giu nguyen — nhin ra nhu bang bi treo.
   * Ve trang 1: dang o trang 5 ma doi sort thi 10 dong dang xem khong con lien quan gi.
   */
  changeSort(event: { field?: string; order?: number }): void {
    if (!event.field) {
      return;
    }
    this.store.setSort(event.field, event.order === -1 ? 'DESC' : 'ASC');
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // Backend nhận page 1-based (quy ước FE của dự án), store giữ 0-based cho paginator.
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res: TemplatePageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }

  /**
   * Nạp 4 danh mục mã MỘT lần khi vào màn. Dropdown rỗng nghĩa là `AP_DOMAIN` chưa seed
   * (xem `notify-service/src/main/resources/db/ntf-seed.sql`) hoặc prefix `/category/api/`
   * chưa khai ở proxy/nginx.
   */
  private loadApDomains(): void {
    this.service.loadApDomain(NOTIFY_AP_DOMAIN_TYPE.ORG_UNIT).subscribe({
      next: (v: ApDomainOption[]): void => this.store.setOrgUnits(v ?? []),
    });
    this.service.loadApDomain(NOTIFY_AP_DOMAIN_TYPE.MODULE).subscribe({
      next: (v: ApDomainOption[]): void => this.store.setModules(v ?? []),
    });
    this.service.loadApDomain(NOTIFY_AP_DOMAIN_TYPE.CHANNEL).subscribe({
      next: (v: ApDomainOption[]): void => this.store.setChannels(v ?? []),
    });
    this.service.loadApDomain(NOTIFY_AP_DOMAIN_TYPE.SMS_ENDPOINT).subscribe({
      next: (v: ApDomainOption[]): void => this.store.setSmsEndpoints(v ?? []),
    });
  }

}
