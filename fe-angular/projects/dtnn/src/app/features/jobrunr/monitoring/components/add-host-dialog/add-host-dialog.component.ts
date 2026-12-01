import { CommonModule } from '@angular/common';
import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import type { IAddHostRequest } from '../../dto/monitoring.dto';

/**
 * Popup Thêm phân hệ — mở qua `CommonDialogService` (Rule §11.10), theo khuôn
 * `ap-domain-form-dialog`. Không còn `[(visible)]`/`(save)`: đóng bằng `dialogRef.close(payload)`,
 * huỷ trả `null`. Gọi từ `thread-tree-panel.openAddHostDialog()`.
 */
@Component({
  selector: 'cdtnn-add-host-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CmmHeadingDirective,
    CmmInputText,
    CmmTextDirective,
    CmmButtonComponent,
    ValidationDirective,
  ],
  templateUrl: './add-host-dialog.component.html',
  styleUrl: './add-host-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AddHostDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly translate = inject(TranslateService);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);

  /**
   * Tham chiếu `close()` **gốc** — giữ trước khi bọc ở {@link installUnsavedChangesGuard}, cùng lý
   * do với `ap-domain-form-dialog` (xem comment ở đó).
   */
  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);

  readonly form = this.fb.group({
    name: ['', [Validators.required]],
    ipDomain: ['', [Validators.required]],
    port: [''],
  });

  ngOnInit(): void {
    this.installUnsavedChangesGuard();
  }

  /** Mở popup thì con trỏ vào ô đầu tiên — cùng quy ước với `ap-domain-form-dialog`. */
  ngAfterViewInit(): void {
    const el = this.host.nativeElement as HTMLElement;
    el.querySelector<HTMLElement>('#host-name')?.focus();
  }

  /**
   * Chặn ESC / bấm ra nền tối khi form còn dữ liệu chưa lưu — bù lại việc chuyển sang
   * `CommonDialogService` làm mất `[closable]="false"` của `<p-dialog>` cũ (nay ESC/backdrop
   * LUÔN đóng được, xem comment cùng tên trong `ap-domain-form-dialog.component.ts`).
   */
  private installUnsavedChangesGuard(): void {
    this.dialogRef.close = (result?: unknown): void => {
      if (!this.form.dirty) {
        this.closeImmediately(result);
        return;
      }
      this.confirmExit(result);
    };
  }

  private confirmExit(result?: unknown): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('monitoring.message.exitConfirmTitle'),
        description: this.translate.instant('monitoring.message.exitConfirmDesc'),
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

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const { name, ipDomain, port } = this.form.getRawValue();
    let serviceHost = (ipDomain || '').trim();
    if (port?.trim()) {
      serviceHost = `${serviceHost}:${port.trim()}`;
    }

    const payload: IAddHostRequest = {
      name: (name || '').trim(),
      code: (name || '').trim(),
      status: 1,
      serviceHost,
    };

    // Lưu xong đóng thẳng — form vẫn `dirty` nên phải dùng closeImmediately, không thì bị hỏi
    // "Xác nhận thoát" ngay sau khi vừa lưu thành công.
    this.closeImmediately(payload);
  }
}
