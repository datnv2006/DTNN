import { CommonModule } from '@angular/common';
import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextareaDirective,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { focusFirstInvalidControl, focusFormControl, isAlreadyExistsError } from '@utils/focus-form-field';
import { requiredNoWhitespace } from '@utils/required-no-whitespace.validator';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { AP_DOMAIN_MAX_LENGTH, AP_DOMAIN_STATUS } from '../../constants/ap-domain.const';
import { ApDomainDialogMode, ApDomainFormDialogData, ApDomainRequest } from '../../dto/ap-domain.dto';
import { ApDomainService } from '../../services/ap-domain.service';

/** Tiêu đề popup theo chế độ — khớp prototype `DanhMucDungChung.DETAIL_TITLES`. */
const DIALOG_TITLE_KEYS = {
  add: 'apDomain.form.addTitle',
  edit: 'apDomain.form.editTitle',
  view: 'apDomain.form.viewTitle',
  copy: 'apDomain.form.copyTitle',
} as const;

@Component({
  selector: 'cdtnn-ap-domain-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextareaDirective,
    CmmButtonComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './ap-domain-form-dialog.component.html',
  styleUrl: './ap-domain-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApDomainFormDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly service = inject(ApDomainService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);

  /**
   * Tham chiếu `close()` **gốc** — giữ trước khi bọc ở {@link installUnsavedChangesGuard}.
   * Mọi lối đóng có chủ đích (lưu xong, người dùng đã xác nhận thoát) gọi cái
   * này để không bị hộp xác nhận hỏi lại.
   */
  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);

  private readonly dialogData = this.dialogConfig.data as ApDomainFormDialogData | undefined;

  /**
   * Chế độ của popup — **cố định cả vòng đời**. Trước 2026-09-23 đây là signal vì chế độ Xem có
   * nút "Sửa" chuyển sang sửa ngay tại chỗ; nút đó đã bỏ (Xem chỉ còn "Đóng") nên không còn gì
   * đổi chế độ nữa. Muốn sửa thì mở lại từ cột Thao tác của lưới.
   */
  readonly mode: ApDomainDialogMode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';
  /** Chế độ xem: toàn form readonly (`danh-muc-dung-chung.md` §Validation). */
  readonly isView = this.mode === 'view';

  readonly maxLength = AP_DOMAIN_MAX_LENGTH;
  readonly submitting = signal(false);

  readonly title = DIALOG_TITLE_KEYS[this.mode];

  /**
   * `type` + `code` khoá ở chế độ **sửa** (Rule §8) — lấy giá trị bằng `getRawValue()`.
   *
   * Không chỉ là quy ước giao diện: backend `ApDomainServiceImpl.updateApDomain` chỉ set lại
   * `name` / `value` / `status`, **bỏ qua** `type` / `code` gửi lên. Cho sửa 2 ô đó thì người dùng
   * bấm Lưu xong thấy giá trị cũ quay về mà không có lỗi nào.
   *
   * `value` (Giá trị) **bắt buộc** theo `danh-muc-dung-chung.md` §Validation + prototype
   * `validateDetailForm()`. Cột DB nullable nên backend không chặn — FE là chốt duy nhất.
   *
   * `description` (Mô tả) **không** bắt buộc — đúng cột "Bắt buộc = —" của biểu mẫu.
   *
   * 4 ô bắt buộc kèm `requiredNoWhitespace` (Quy định chung #32): `Validators.required` cho qua
   * `"   "`, service cắt thành `''` rồi backend mới chặn — lỗi ra toast, con trỏ không về ô lỗi.
   *
   * `status` **không còn ô nhập** từ 2026-09-23 nhưng vẫn giữ control để `getRawValue()` gửi lên
   * API: thêm mới = `ACTIVE`, sửa = giá trị cũ của bản ghi (xem {@link applyInitialData}). Bỏ hẳn
   * control thì payload thiếu `status`, mà `AP_DOMAIN.STATUS` là cột `NOT NULL`.
   */
  readonly form = this.fb.group({
    type: [{ value: '', disabled: this.isKeyLocked() }, [Validators.required, requiredNoWhitespace]],
    code: [{ value: '', disabled: this.isKeyLocked() }, [Validators.required, requiredNoWhitespace]],
    name: [{ value: '', disabled: this.isView }, [Validators.required, requiredNoWhitespace]],
    value: [{ value: '', disabled: this.isView }, [Validators.required, requiredNoWhitespace]],
    description: [{ value: '', disabled: this.isView }],
    status: [AP_DOMAIN_STATUS.ACTIVE as number | null],
  });

  ngOnInit(): void {
    this.applyInitialData();
    this.installUnsavedChangesGuard();
  }

  /**
   * Quy định chung #40 — mở popup là con trỏ vào ô nhập ĐẦU TIÊN còn sửa được: Thêm mới / Nhân bản
   * vào *Loại tham số*, Sửa vào *Tên tham số* (Loại + Mã đã khoá). Chế độ Xem khoá hết nên bỏ qua.
   *
   * Trước 20/10 chỉ áp cho Thêm mới (chốt 23/09); hanx đổi 20/10 theo đúng Quy định chung #40,
   * khớp 2 màn anh em `goods-category` / `goods-attribute` (đặt `cmmAutoFocus` ở mọi chế độ sửa được).
   *
   * Đặt ở `ngAfterViewInit` vì cần DOM đã dựng xong.
   *
   * KHÔNG phải tranh chấp với PrimeNG: `p-dialog.onAfterEnter()` có gọi `focus()` lấy phần tử
   * focus được ĐẦU TIÊN trong nội dung (ở đây là nút **×** trên header, không phải ô nhập), qua
   * `setTimeout(150ms)` chạy ngoài Angular. Nhưng `CommonDialogService.commonConfig` đặt
   * `focusOnShow: false` và spread **sau cùng** nên nhánh đó không bao giờ chạy.
   *
   * ⚠️ Mở popup bằng `DialogService` gốc thay vì `CommonDialogService` là mất lá chắn đó: PrimeNG
   * sẽ cướp focus về nút × sau 150ms, muộn hơn `ngAfterViewInit`, và **không có gì báo lỗi**.
   */
  ngAfterViewInit(): void {
    if (this.isView) {
      return;
    }
    const key = Object.keys(this.form.controls).find((name) => this.form.get(name)?.enabled);
    if (key) {
      focusFormControl(this.host.nativeElement, key);
    }
  }

  /**
   * Chặn đóng popup khi còn dữ liệu nhập dở — hỏi "Xác nhận thoát" trước.
   *
   * Bọc thẳng `DynamicDialogRef.close()` chứ **không** chỉ chặn trong `handleCancel()`: nút Hủy
   * và icon × đi qua `handleCancel()`, nhưng **ESC** và **bấm ra nền tối** thì PrimeNG gọi
   * `DynamicDialog.hide()` -> `dialogRef.close()` thẳng, không qua component. Chặn mỗi
   * `handleCancel()` là hai lối kia vẫn đóng im lặng, mất trắng dữ liệu đang nhập.
   *
   * Cũng không tắt được từ chỗ gọi: `CommonDialogService.openDialog()` spread `commonConfig`
   * (`closeOnEscape: true`) **sau** config truyền vào, nên mọi `closeOnEscape`/`dismissableMask`
   * đặt ở facade đều bị ghi đè.
   */
  private installUnsavedChangesGuard(): void {
    this.dialogRef.close = (result?: unknown) => {
      if (!this.hasUnsavedChanges()) {
        this.closeImmediately(result);
        return;
      }
      this.confirmExit(result);
    };
  }

  /** Chế độ Xem không sửa được gì nên không bao giờ coi là dở dang. */
  private hasUnsavedChanges(): boolean {
    return !this.isView && this.form.dirty;
  }

  /**
   * Hộp "Xác nhận thoát" — dùng `DialogConfirmComponent` dùng chung, không tự dựng popup riêng
   * (Rule §11.7). Đóng hộp xác nhận **trước** rồi mới đóng popup form: đóng ngược lại là con
   * còn treo trên stack dialog của PrimeNG.
   */
  private confirmExit(result?: unknown): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('apDomain.message.exitConfirmTitle'),
        description: this.translate.instant('apDomain.message.exitConfirmDesc'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.closeImmediately(result);
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  /** Trường khoá (`type`/`code`) bị khoá ở chế độ Sửa và Xem. */
  private isKeyLocked(): boolean {
    return this.mode === 'edit' || this.isView;
  }

  private applyInitialData(): void {
    const editData = this.editData;
    if (!editData) {
      return;
    }
    const isCopy = this.mode === 'copy';
    this.form.patchValue({
      type: editData.type,
      // Nhân bản: giữ Loại, xoá Mã để người dùng nhập mã mới (UNIQUE(TYPE, CODE)).
      code: isCopy ? '' : editData.code,
      name: editData.name,
      value: editData.value ?? '',
      description: editData.description ?? '',
      // Form không có ô Trạng thái: sửa/xem mang lại đúng giá trị cũ, nhân bản thì Hiệu lực.
      status: isCopy ? AP_DOMAIN_STATUS.ACTIVE : editData.status,
    });
  }

  handleSubmit(): void {
    if (this.isView) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }
    const raw = this.form.getRawValue();
    const payload: ApDomainRequest = {
      type: raw.type ?? '',
      code: raw.code ?? '',
      name: raw.name ?? '',
      value: raw.value ?? undefined,
      description: raw.description ?? undefined,
      status: raw.status ?? AP_DOMAIN_STATUS.ACTIVE,
    };
    this.submitting.set(true);
    const request =
      this.isEdit && this.editData
        ? this.service.update({ ...payload, id: this.editData.id })
        : this.service.create(payload);
    request.subscribe({
      next: (record) => {
        this.submitting.set(false);
        // Lưu xong form vẫn `dirty` -> phải đóng thẳng, không thì bị hỏi "Xác nhận thoát".
        this.closeImmediately({ record, savedMode: this.mode });
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        // Quy định chung #34: trùng (Loại, Mã) — toast do interceptor hiện, con trỏ về ô Mã để sửa.
        // Chế độ Sửa khoá Mã nên lỗi này không xảy ra; `focusFormControl` bỏ qua ô disabled.
        if (isAlreadyExistsError(error)) {
          focusFormControl(this.host.nativeElement, 'code');
        }
      },
    });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }
}
