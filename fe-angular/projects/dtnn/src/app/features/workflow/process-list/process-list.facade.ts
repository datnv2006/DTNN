import { computed, inject, Injectable, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { forkJoin } from 'rxjs';
import { ApDomainService } from '../../category/ap-domain/services/ap-domain.service';
import { ProcessListService } from './services/process-list.service';
import { parseBpmnLite } from '../designer/bpmn/bpmn-xml-lite';
import { DiagramIssue, validateDiagram } from '../designer/bpmn/diagram-validator';
import { loadConditionVarCatalog } from '../designer/bpmn/condition-variables';
import { diagramIssuesHtml } from '../designer/bpmn/diagram-issues-html';
import { ProcessListStore } from './store/process-list.store';
import { WfDraft, WfDraftSearchCriteria, WfDraftStatus } from './dto/process-list.dto';
import {
  WF_DRAFT_DEFAULT_SORT,
  WF_DRAFT_STATUS_DOMAIN_TYPE,
  WF_DRAFT_STATUS_FALLBACK,
} from './constants/process-list.const';

@Injectable()
export class ProcessListFacade extends FacadeRegistry {
  private readonly service = inject(ProcessListService);
  private readonly store = inject(ProcessListStore);
  private readonly apDomainService = inject(ApDomainService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly router = inject(Router);

  private currentCriteria: WfDraftSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly criteria = (): WfDraftSearchCriteria => this.currentCriteria;

  /** Mốc đổi ngôn ngữ — `onLangChange` phát SAU khi loader nạp xong `vi`, nên bắt được cả lần F5. */
  private readonly langTick = toSignal(this.translate.onLangChange, { initialValue: null });

  /**
   * Dịch nhãn trong `computed()` bám `langTick`, KHÔNG `instant()` lúc nạp: F5 thẳng vào màn thì
   * gói `vi` chưa về kịp, nhãn chốt cứng thành key/tiếng Anh vĩnh viễn.
   */
  readonly statusOptions = computed(() => {
    this.langTick();
    return this.store.getStatusCodes().map((code) => ({
      value: code,
      label: this.translate.instant(`workflow.status.${code}`),
    }));
  });
  readonly selectedKey = this.store.getSelectedKey;
  /** processKey đang đồng bộ — tắt nút của dòng đó, chặn bấm 2 lần. */
  readonly deployingKey = signal<string | undefined>(undefined);

  init(): void {
    this.loadStatusOptions();
    this.fetchList();
  }

  /**
   * Gọi khi rời HẲN màn (`ProcessPageComponent` huỷ), KHÔNG gọi khi chuyển qua lại designer.
   *
   * Facade khai ở `providers` của route ⇒ instance sống qua lần rời màn; không xoá `currentCriteria`
   * thì quay lại màn, ô lọc trống mà lưới vẫn lọc theo từ khoá cũ.
   */
  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  /**
   * 3 lựa chọn trạng thái lấy từ AP_DOMAIN. Gọi lỗi hoặc chưa seed → dùng danh sách dự phòng
   * thay vì để ô lọc rỗng trơn (người dùng không hiểu vì sao không lọc được).
   */
  loadStatusOptions(): void {
    this.apDomainService.getByTypeActive(WF_DRAFT_STATUS_DOMAIN_TYPE).subscribe({
      next: (rows) => {
        // Khử trùng theo giá trị: AP_DOMAIN sửa được qua màn admin, 2 dòng cùng `value` (vd thêm tay
        // bản ghi PUBLISHED thứ hai) làm ô lọc hiện 2 lựa chọn "Đã đồng bộ" giống hệt nhau.
        const codes = [...new Set((rows ?? []).map((row) => (row.value ?? row.code) as WfDraftStatus).filter(Boolean))];
        this.store.setStatusCodes(codes.length ? codes : WF_DRAFT_STATUS_FALLBACK);
      },
      error: () => this.store.setStatusCodes(WF_DRAFT_STATUS_FALLBACK),
    });
  }

  search(criteria: WfDraftSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(WF_DRAFT_DEFAULT_SORT.sortField, WF_DRAFT_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  /**
   * `CDTNNPaginatorState.currentPage` là **1-based**, store giữ **0-based** ⇒ phải trừ 1.
   * Lưu thẳng thì bấm trang 2 gửi `page: 3`, đổi số dòng/trang (paginator phát `currentPage: 1`)
   * nhảy sang trang 2.
   */
  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  selectRow(row: WfDraft): void {
    this.store.setSelectedKey(row.processKey);
  }

  // --- Điều hướng sang designer: đổi query param, KHÔNG mở dialog -------------------------------
  // Giữ đúng convention của bản gốc (`?mode=create|update|detail&id={processKey}`): F5 / chia sẻ
  // link vẫn ở đúng quy trình, và bấm lại menu (về base URL) tự quay về danh sách.

  openCreate(): void {
    this.router.navigate([], { queryParams: { mode: 'create', id: null }, queryParamsHandling: 'merge' });
  }

  openUpdate(row: WfDraft): void {
    this.router.navigate([], {
      queryParams: { mode: 'update', id: row.processKey },
      queryParamsHandling: 'merge',
    });
  }

  openDetail(row: WfDraft): void {
    this.router.navigate([], {
      queryParams: { mode: 'detail', id: row.processKey },
      queryParamsHandling: 'merge',
    });
  }

  /** Không tự `fetchList()`: màn danh sách dựng lại sẽ gọi `init()` — gọi ở đây là bắn API 2 lần. */
  backToList(): void {
    this.router.navigate([], { queryParams: { mode: null, id: null }, queryParamsHandling: 'merge' });
  }

  /** Chỉ cho đồng bộ khi chưa đồng bộ (DRAFT) hoặc sửa sau khi đồng bộ (MODIFIED). */
  canDeploy(row: WfDraft): boolean {
    return row.draftStatus !== 'PUBLISHED' && !this.deployingKey();
  }

  /**
   * Đồng bộ ngay từ bảng — BE đọc bản đã lưu, nạp engine, đặt PUBLISHED. Xong thì nạp lại danh sách
   * để badge + nút đổi theo trạng thái thật của BE, không tự sửa dòng ở FE.
   */
  deploy(row: WfDraft): void {
    if (!this.canDeploy(row)) {
      return;
    }
    this.deployingKey.set(row.processKey);
    // Kiểm sơ đồ ĐÃ LƯU trước khi đồng bộ — cùng luật với designer. Trước đây lệnh này bỏ qua kiểm tra ⇒
    // Lưu "Vẫn lưu nháp" rồi ra danh sách bấm Đồng bộ là lọt (nhóm khai sai Loại chứng từ, tester báo 07/10).
    // Nạp danh mục biến điều kiện ngay trước khi kiểm — màn danh sách không mở designer nên chưa có.
    forkJoin([this.service.getByProcessKey(row.processKey), loadConditionVarCatalog(this.apDomainService)]).subscribe({
      next: ([draft]) => {
        let issues: DiagramIssue[];
        try {
          issues = validateDiagram(parseBpmnLite(draft?.bpmnXml ?? ''));
        } catch {
          issues = [{ key: 'workflow.message.loadError', params: {} }];
        }
        if (issues.length) {
          this.deployingKey.set(undefined);
          this.showDeployIssues(issues);
          return;
        }
        this.doDeploy(row);
      },
      error: (err) => {
        this.deployingKey.set(undefined);
        this.toastService.error(
          err?.error?.error || err?.error?.message || this.translate.instant('workflow.message.loadError'),
        );
      },
    });
  }

  /** Hộp thoại liệt kê lỗi sơ đồ — chỉ có nút Đóng: Đồng bộ là bản hồ sơ thật sẽ chạy theo nên phải chặn. */
  private showDeployIssues(issues: DiagramIssue[]): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('workflow.validate.title'),
        description: diagramIssuesHtml(this.translate, issues, 'workflow.validate.introDeploy'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'workflow.validate.close',
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private doDeploy(row: WfDraft): void {
    // Dòng nào trong bảng cũng là bản nháp đã có khoá của chính nó ⇒ gửi originalKey = khoá để BE hiểu là
    // LÊN PHIÊN BẢN. Thiếu nó, BE coi là tạo mới và chặn ngay khi khoá đã có trong engine.
    this.service.deploy({ processKey: row.processKey, originalKey: row.processKey }).subscribe({
      next: () => {
        this.deployingKey.set(undefined);
        this.toastService.success(this.translate.instant('workflow.message.deploySuccess', { key: row.processKey }));
        this.fetchList();
      },
      error: (err) => {
        this.deployingKey.set(undefined);
        this.toastService.error(
          err?.error?.error || err?.error?.message || this.translate.instant('workflow.message.deployFailed'),
        );
      },
    });
  }

  confirmDelete(row: WfDraft): void {
    // Nháp chưa đồng bộ thì chưa có gì trong engine ⇒ không nói "ngừng áp dụng" (tester báo 08/10).
    const key = row.draftStatus === 'DRAFT' ? 'workflow.message.deleteConfirmDraft' : 'workflow.message.deleteConfirm';
    const description = this.translate.instant(key, {
      name: row.name || row.processKey,
    });
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('workflow.message.deleteTitle'),
        description,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('workflow.message.deleteSuccess'));
              if (this.store.getSelectedKey() === row.processKey) {
                this.store.setSelectedKey(undefined);
              }
              this.fetchList();
            },
            error: (err) => {
              this.toastService.error(
                err?.error?.error || err?.error?.message || this.translate.instant('common.deleteFailed'),
              );
            },
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // Store giữ page 0-based cho paginator; BE nhận 1-based (backend/CLAUDE.md §13).
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content, res.totalElements);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
