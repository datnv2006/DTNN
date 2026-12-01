import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  type CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize, map, type Observable, of, take } from 'rxjs';
import type { SignerEditor, SignerPlan, SignerPlanSource, SignerStepPlan } from './signer-plan.dto';
import { SignerPlanApiService } from './signer-plan-api.service';

export interface SignerPlanDialogData {
  docHeaderId: number;
  /** Nguồn riêng (màn không phải chứng từ động); bỏ trống = API `business-minutes`. */
  source?: SignerPlanSource;
}

interface SignerOption {
  value: string;
  label: string;
}

/**
 * Popup "Người ký" — mở SAU popup Hình thức gửi duyệt khi chọn "Gửi duyệt trong hệ thống" (hanx 12/10, BA trao đổi
 * miệng, chưa có md/prototype). Mỗi bước điền sẵn người ký mặc định (theo vai, hoặc người tick "Người ký" ở bảng thành
 * phần); muốn thì chọn người khác ký thay (vd Thủ kho nghỉ phép). Bảng thành phần trên form KHÔNG bị sửa. Popup không
 * có dòng giải thích (hanx 12/10); dòng "Mặc định: …" chỉ hiện khi đã đổi người hoặc bước chưa có người mặc định.
 *
 * Xác nhận = lưu lựa chọn (`PUT /{id}/signers`) rồi đóng với `true`; caller mới gọi Gửi duyệt. Chuỗi hiển thị viết
 * thẳng tiếng Việt như các thông báo khác của màn chứng từ động (chưa có khoá i18n).
 */
@Component({
  selector: 'dtnn-signer-plan-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CDTNNTableModule,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmButtonComponent,
    CmmSelectComponent,
  ],
  templateUrl: './signer-plan-dialog.component.html',
  styleUrl: './signer-plan-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignerPlanDialogComponent implements OnInit {
  private readonly defaultApi = inject(SignerPlanApiService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = inject(DynamicDialogConfig<SignerPlanDialogData>).data as SignerPlanDialogData;
  private readonly api: SignerPlanSource = this.data.source ?? this.defaultApi;

  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly loadError = signal<string | null>(null);
  readonly plan = signal<SignerPlan | null>(null);
  readonly submitted = signal(false);
  readonly form = new FormGroup<Record<string, FormControl<string | null>>>({});

  @ViewChild('stepNameCol', { static: true }) private readonly stepNameCol!: TemplateRef<unknown>;
  @ViewChild('signerCol', { static: true }) private readonly signerCol!: TemplateRef<unknown>;

  /** Cột Bước ký khai bề rộng cố định (không bị ô chọn người ép xuống từng chữ), cột Người ký lấy phần còn lại. */
  columns: ColumnDefinition[][] = [];
  readonly tableProps = {
    isShowOrder: true,
    colOrderName: 'common.order',
    paginator: false,
    columnToggle: false,
    emptyMessage: 'Quy trình chưa có bước ký',
  };

  /** Lựa chọn theo bước: người giữ đúng vai của bước lên đầu, còn lại theo thứ tự BE (kho gần trước). */
  readonly optionsByStep = computed(() => {
    const plan = this.plan();
    const result: Record<string, SignerOption[]> = {};
    for (const step of plan?.steps ?? []) {
      const editors = plan?.editors ?? [];
      const sameRole = editors.filter((e) => step.signRole && e.signRole === step.signRole);
      const others = editors.filter((e) => !(step.signRole && e.signRole === step.signRole));
      result[step.stepKey] = [...sameRole, ...others].map(toOption);
    }
    return result;
  });

  ngOnInit(): void {
    this.columns = [
      [
        {
          header: 'Bước ký',
          field: 'stepName',
          width: '300px',
          customTemplate: this.stepNameCol,
          showTooltip: false,
          noEllipsis: true,
          index: 1,
        },
        {
          header: 'Người ký',
          field: 'stepKey',
          customTemplate: this.signerCol,
          showTooltip: false,
          noEllipsis: true,
          index: 2,
        },
      ],
    ];
    this.api
      .plan(this.data.docHeaderId)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (plan) => {
          for (const step of plan.steps) {
            if (step.editable) {
              this.form.addControl(step.stepKey, new FormControl(step.chosenUsername ?? step.defaultUsername));
            }
          }
          this.plan.set(plan);
        },
        error: () => this.loadError.set('Không tải được danh sách bước ký của chứng từ.'),
      });
  }

  /** Bước bắt buộc chọn: không có người mặc định (vai nhiều người giữ / không tìm ra) mà chưa chọn ai. */
  missing(step: SignerStepPlan): boolean {
    return step.editable && !this.form.controls[step.stepKey]?.value;
  }

  changed(step: SignerStepPlan): boolean {
    const value = this.form.controls[step.stepKey]?.value;
    return !!value && value.toLowerCase() !== (step.defaultUsername ?? '').toLowerCase();
  }

  defaultLabel(step: SignerStepPlan): string {
    if (step.defaultUsername) {
      return step.defaultName || step.defaultUsername;
    }
    if (step.defaultCandidates.length > 1) {
      return `Nhiều người giữ vai (${step.defaultCandidates.join(', ')}) — cần chọn`;
    }
    // `step.error` là câu lỗi kỹ thuật tiếng Anh của engine — không đưa lên popup.
    return 'Chưa tìm được người ký theo vai — cần chọn';
  }

  handleConfirm(): void {
    const plan = this.plan();
    if (!plan || this.saving()) {
      return;
    }
    this.submitted.set(true);
    if (plan.steps.some((s) => this.missing(s))) {
      return;
    }
    const signers: Record<string, string> = {};
    for (const step of plan.steps.filter((s) => s.editable)) {
      signers[step.stepKey] = this.form.controls[step.stepKey]?.value ?? '';
    }
    this.saving.set(true);
    this.api
      .save(this.data.docHeaderId, signers)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({ next: () => this.dialogRef.close(true) });
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}

function toOption(e: SignerEditor): SignerOption {
  const name = e.fullName || e.username;
  const position = e.positionName ? ` — ${e.positionName}` : '';
  const warehouse = e.warehouseName ? ` (${e.warehouseName})` : '';
  return { value: e.username, label: `${name}${position}${warehouse}` };
}

/**
 * Mở popup "Người ký" cho chứng từ đã lưu; phát `true` khi đã lưu lựa chọn, `false` khi người dùng đóng — caller chỉ
 * Gửi duyệt khi `true`.
 */
export function confirmSigners(
  dialogs: CommonDialogService,
  docHeaderId: number,
  source?: SignerPlanSource,
): Observable<boolean> {
  if (!docHeaderId) {
    return of(true);
  }
  return dialogs
    .openDialog(SignerPlanDialogComponent, { docHeaderId, source } satisfies SignerPlanDialogData, { width: '860px' })
    .pipe(
      take(1),
      map((value) => value === true),
    );
}

/**
 * Chứng từ cấu hình ký qua QLVB (DOC_TYPE.EXT_SIGN_ENDPOINT): không popup Hình thức / Người ký, chỉ hỏi xác nhận rồi
 * gửi thẳng (backend tự chọn đường theo cấu hình). Phát `true` khi người dùng đồng ý.
 */
export function confirmExtSign(dialogs: CommonDialogService, endpointName: string): Observable<boolean> {
  return dialogs
    .openDialog(DialogConfirmComponent, {
      title: 'Gửi sang hệ thống quản lý văn bản',
      description: `Chứng từ sẽ được gửi sang "${endpointName}" để ký. Hệ thống quản lý văn bản trả văn bản đã ký thì chứng từ chuyển "Đã duyệt". Tiếp tục?`,
      iconType: DIALOG_ICON_ENUM.INFO,
      btnCancelLabel: 'common.cancel',
      btnConfirmLabel: 'common.confirm',
      submitHandler: (ref: DynamicDialogRef) => ref.close(true),
      closeHandler: (ref: DynamicDialogRef) => ref.close(false),
    })
    .pipe(
      take(1),
      map((value) => value === true),
    );
}
