import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  type OnInit,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { take } from 'rxjs';
import type { SignatureTemplate, SignFrame, SimSignConfig, SimSignOutcome, SimSignTarget } from '../../dto/sim-sign.dto';
import { SimSignApiService } from '../../services/sim-sign-api.service';
import { NO_PHONE_MESSAGE, NO_TEMPLATE_MESSAGE, SimSignFlow } from '../../services/sim-sign-flow';
import { imageSize } from '../../utils/image-size.util';
import { ObjectUrlStore } from '../../utils/object-url-store';
import { formatCountdown, formatVnDate } from '../../utils/sim-sign-format.util';
import { frameToPdfRect } from '../../utils/sim-sign-geometry';
import {
  SignatureTemplateDialogComponent,
  type SignatureTemplateDialogData,
  type SignatureTemplateDialogResult,
} from '../signature-template-dialog/signature-template-dialog.component';
import { type PageViewTemplate, SimSignPageViewComponent } from '../sim-sign-page-view/sim-sign-page-view.component';
import { SimSignPinDialogComponent } from '../sim-sign-pin-dialog/sim-sign-pin-dialog.component';

export interface SimSignDialogData {
  target: SimSignTarget;
  config: SimSignConfig;
}

/**
 * Màn "Ký số SIM" (ĐT §9.1–9.2). Đóng với `'signed'` (đã ký + BE đã lưu) hoặc `'cancelled'`.
 * Trạng thái ký nằm ở {@link SimSignFlow}; component chỉ vẽ, đổi khung ↔ point PDF và mở các hộp con.
 */
@Component({
  selector: 'dtnn-sim-sign-dialog',
  standalone: true,
  imports: [CmmButtonComponent, CmmHeadingDirective, CmmTextDirective, SimSignPageViewComponent],
  providers: [SimSignFlow],
  templateUrl: './sim-sign-dialog.component.html',
  styleUrl: './sim-sign-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimSignDialogComponent implements OnInit {
  readonly flow = inject(SimSignFlow);
  private readonly api = inject(SimSignApiService);
  private readonly ref = inject(DynamicDialogRef);
  private readonly dialogs = inject(CommonDialogService);
  private readonly toast = inject(ToastService);
  private readonly data = inject(DynamicDialogConfig).data as SimSignDialogData;
  private readonly urls = new ObjectUrlStore();
  private readonly destroyRef = inject(DestroyRef);
  private destroyed = false;
  private readonly pageView = viewChild(SimSignPageViewComponent);

  readonly page = signal(1);
  readonly pageCount = signal(1);
  readonly frame = signal<SignFrame | null>(null);
  readonly selected = signal<PageViewTemplate | null>(null);
  readonly asking = signal(false);
  readonly pdfError = signal<string | null>(null);
  private readonly now = signal(Date.now());

  readonly busy = computed(() => ['submitting', 'saving', 'waiting'].includes(this.flow.phase()));
  readonly message = computed(() => this.flow.error() ?? (this.flow.noPhone() ? NO_PHONE_MESSAGE : null));
  readonly countdown = computed(() => formatCountdown(this.flow.transaction()?.expiresAt, this.now()));
  readonly waitingText = computed(() =>
    this.flow.pinOnWeb
      ? 'Đang ký số, vui lòng chờ...'
      : `Vui lòng xác nhận yêu cầu ký trên điện thoại ${this.flow.profile()?.phoneMasked ?? ''} và nhập mã PIN của SIM.`,
  );
  readonly signerLine = computed(() => {
    const profile = this.flow.profile();
    if (!profile?.hasPhone) {
      return '';
    }
    const cert = profile.simCertificate;
    const certText = cert
      ? `Chứng thư: ${cert.subject}, hết hạn ${formatVnDate(cert.notAfter)}`
      : 'Chứng thư: chưa kiểm tra';
    return `Số điện thoại ký: ${profile.phoneMasked ?? ''} · ${certText}`;
  });

  constructor() {
    // Đếm ngược chỉ chạy khi đang chờ.
    effect((onCleanup) => {
      if (this.flow.phase() === 'waiting') {
        const timer = setInterval(() => this.now.set(Date.now()), 1000);
        onCleanup(() => clearInterval(timer));
      }
    });
    // Chọn mẫu ⇒ tải ảnh (qua HttpClient có token) + cỡ ảnh cho khung xem trước.
    effect(() => {
      const template = this.flow.template();
      untracked(() => void this.prepareTemplate(template));
    });
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.urls.revokeAll();
    });
  }

  ngOnInit(): void {
    this.flow.init(this.data.target, this.data.config);
    this.flow.saved$.pipe(take(1)).subscribe(() => {
      this.toast.success('Ký số thành công');
      this.close('signed');
    });
  }

  private async prepareTemplate(template: SignatureTemplate | null): Promise<void> {
    const previous = this.selected();
    if (!template) {
      this.selected.set(null);
      this.urls.revoke(previous?.url);
      return;
    }
    this.api
      .templateImage(template.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: async (blob) => {
          const natural = await imageSize(blob);
          // Đóng màn trong lúc đo ảnh ⇒ không tạo blob URL (kho đã đóng, không ai thu hồi được).
          if (this.destroyed || this.flow.template()?.id !== template.id) {
            return;
          }
          this.selected.set({ template, natural, url: this.urls.add(blob) });
          this.urls.revoke(previous?.url);
        },
        // Không tải được ảnh: vẫn ký được bằng mẫu đã chọn, chỉ không có xem trước.
        error: () => this.selected.set({ template, natural: null, url: '' }),
      });
  }

  changePage(delta: number): void {
    this.page.update((p) => Math.min(Math.max(p + delta, 1), this.pageCount()));
  }

  openTemplates(): void {
    const data: SignatureTemplateDialogData = { currentId: this.flow.template()?.id ?? null };
    this.dialogs
      .openDialog(SignatureTemplateDialogComponent, data, { width: '820px', dismissableMask: false })
      .pipe(take(1))
      .subscribe((value) => {
        const result = value as SignatureTemplateDialogResult | null;
        const current = this.flow.template();
        if (result?.chosen) {
          this.flow.chooseTemplate(result.chosen);
        } else if (current && result?.deletedIds.includes(current.id)) {
          this.flow.chooseTemplate(null);
        } else if (current) {
          const updated = result?.updated.find((t) => t.id === current.id);
          if (updated) {
            this.flow.chooseTemplate(updated);
          }
        }
      });
  }

  /** "Thực hiện ký": kiểm mẫu → (pinOnWeb) popup PIN | (bên thứ 3) hộp xác nhận → tạo giao dịch. */
  onSign(): void {
    const frame = this.frame();
    const viewport = this.pageView()?.viewport();
    if (!this.flow.canSign() || this.asking()) {
      return;
    }
    if (!this.flow.template()) {
      this.flow.reportError(NO_TEMPLATE_MESSAGE);
      return;
    }
    if (!frame || !viewport) {
      return;
    }
    const request = { page: this.page(), rect: frameToPdfRect(viewport, frame) };
    this.asking.set(true);
    const asked$ = this.flow.pinOnWeb
      ? this.dialogs.openDialog(
          SimSignPinDialogComponent,
          { subject: this.flow.profile()?.simCertificate?.subject ?? null },
          { width: '420px', dismissableMask: false },
        )
      : this.dialogs.openDialog(DialogConfirmComponent, {
          title: 'Ký số',
          description: 'Bạn có chắc chắn muốn ký số văn bản này?',
          iconType: DIALOG_ICON_ENUM.WARNING,
          btnCancelLabel: 'common.cancel',
          btnConfirmLabel: 'Ký số',
          submitHandler: (r: DynamicDialogRef) => r.close(true),
          closeHandler: (r: DynamicDialogRef) => r.close(false),
        });
    asked$.pipe(take(1)).subscribe((value) => {
      this.asking.set(false);
      if (this.flow.pinOnWeb && typeof value === 'string' && value) {
        this.flow.sign({ ...request, pin: value });
      } else if (!this.flow.pinOnWeb && value === true) {
        this.flow.sign(request);
      }
    });
  }

  handleCancel(): void {
    if (this.flow.phase() !== 'saving') {
      this.close('cancelled');
    }
  }

  private close(outcome: SimSignOutcome): void {
    this.ref.close(outcome);
  }
}
