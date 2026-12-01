import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, type OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import {
  CdtnnMetricCardComponent,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  CmmTextDirective,
  ToastService,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ExtensionApproveDialogComponent } from '../../components/extension-approve-dialog/extension-approve-dialog.component';
import { MyWorkTaskItemComponent } from '../../components/my-work-task-item/my-work-task-item.component';
import type { ExtensionDecision, ExtensionRequest, MyWorkFilter, MyWorkItem, MyWorkSummary } from '../../dto/my-work.dto';
import { MyWorkService } from '../../services/my-work.service';
import { myWorkLink } from '../../utils/my-work.util';

/**
 * "Việc của tôi" — trang chủ `/` của app (hanx chốt 12/10). Bám prototype
 * `Document/business/modules/nhap-hang-du-tru-quoc-gia/dashboard/index.html` (2 thẻ KPI, 3 tab lọc, 2 nhóm Đang chờ
 * duyệt / Đã thực hiện) nhưng dựng bằng component thư viện: tab lọc là `cmm-tabs` (hanx chốt thay pill của prototype),
 * chữ `cmmHeading`/`cmmText`, badge `cmmStatusBadge`, nút `cmm-button`.
 */
@Component({
  selector: 'dtnn-my-work-page',
  standalone: true,
  imports: [
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmButtonComponent,
    CmmTabsComponent,
    CmmTabListComponent,
    CmmTabComponent,
    CdtnnMetricCardComponent,
    MyWorkTaskItemComponent,
    ExtensionApproveDialogComponent,
  ],
  templateUrl: './my-work-page.component.html',
  styleUrl: './my-work-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MyWorkPageComponent implements OnInit {
  private readonly service = inject(MyWorkService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly summary = signal<MyWorkSummary | null>(null);
  readonly loading = signal(true);
  readonly failed = signal(false);
  readonly filter = signal<MyWorkFilter>('all');

  /** Đề nghị gia hạn đang chờ mình phê duyệt (md quyet-dinh-xuat-giao-nhiem-vu.md §6.4) — đứng đầu nhóm Đang chờ duyệt. */
  readonly extensions = signal<ExtensionRequest[]>([]);
  /** Đề nghị đang mở popup Phê duyệt gia hạn. */
  readonly activeExtension = signal<ExtensionRequest | null>(null);
  readonly extensionBusy = signal(false);
  /** Thẻ việc của đề nghị: cùng khuôn thẻ chứng từ để dùng chung `dtnn-my-work-task-item`. */
  readonly extensionItems = computed<MyWorkItem[]>(() =>
    this.extensions().map((e) => ({
      ownerTable: 'DOC_HEADER',
      ownerId: e.docExtensionRequestId,
      code: e.docNo,
      typeName: this.translate.instant('myWork.extension.cardTitle'),
      docTypeCode: e.docTypeCode,
      direction: e.direction,
      stepName: this.translate.instant('myWork.extension.cardStep'),
      orgName: e.orgName,
      actionAt: e.createdAt,
    })),
  );
  readonly pendingTotal = computed(() => (this.summary()?.pendingCount ?? 0) + this.extensions().length);
  readonly pending = computed(() => this.summary()?.pending ?? []);
  readonly done = computed(() => this.summary()?.done ?? []);
  readonly showPending = computed(() => this.filter() !== 'done');
  readonly showDone = computed(() => this.filter() !== 'pending');
  readonly subtitleParts = computed(() => {
    const s = this.summary();
    return [s?.orgUnitName, s?.positionName].filter((v): v is string => !!v);
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.failed.set(false);
    this.service
      .getSummary()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.summary.set(data);
          this.loading.set(false);
          this.loadExtensions();
        },
        error: () => {
          // Lỗi HTTP đã được interceptor chung báo toast; ở đây chỉ đổi màn sang trạng thái "thử lại".
          this.failed.set(true);
          this.loading.set(false);
        },
      });
  }

  /** Đề nghị gia hạn là phần phụ của trang chủ: lỗi thì bỏ qua, không làm hỏng các thẻ việc khác. */
  private loadExtensions(): void {
    this.service
      .getExtensionRequests()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (list) => this.extensions.set(list ?? []), error: () => this.extensions.set([]) });
  }

  /** Bấm thẻ đề nghị ⇒ popup Phê duyệt gia hạn thực hiện. */
  openExtension(item: MyWorkItem): void {
    this.activeExtension.set(this.extensions().find((e) => e.docExtensionRequestId === item.ownerId) ?? null);
  }

  closeExtension(): void {
    this.activeExtension.set(null);
  }

  decideExtension(kind: 'approve' | 'reject', decision: ExtensionDecision): void {
    const request = this.activeExtension();
    if (!request) {
      return;
    }
    this.extensionBusy.set(true);
    const call$ =
      kind === 'approve'
        ? this.service.approveExtension(request.docExtensionRequestId, decision)
        : this.service.rejectExtension(request.docExtensionRequestId, decision);
    call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.extensionBusy.set(false);
        this.activeExtension.set(null);
        this.extensions.update((list) => list.filter((e) => e.docExtensionRequestId !== request.docExtensionRequestId));
        this.toastService.success(
          this.translate.instant(kind === 'approve' ? 'myWork.extension.approved' : 'myWork.extension.rejected'),
        );
      },
      // Lỗi nghiệp vụ (ngày không sau hạn hiện tại, đã xử lý…) do interceptor chung báo; popup giữ nguyên để sửa
      error: () => this.extensionBusy.set(false),
    });
  }

  setFilter(value: string | number | undefined): void {
    if (value === 'all' || value === 'pending' || value === 'done') {
      this.filter.set(value);
    }
  }

  open(item: MyWorkItem): void {
    const link = myWorkLink(item);
    if (link) {
      void this.router.navigate(link.commands, { queryParams: link.queryParams });
    }
  }
}
