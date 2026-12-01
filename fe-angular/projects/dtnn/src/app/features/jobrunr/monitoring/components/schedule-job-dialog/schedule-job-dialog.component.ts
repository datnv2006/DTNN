import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
} from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { IProcess, ISchedulingEntity } from '../../dto/monitoring.dto';

/** Data truyền vào popup Đặt lịch qua `CommonDialogService.openDialog()`. */
export interface ScheduleJobDialogData {
  thread: IProcess;
}

/**
 * Popup Đặt lịch chạy — mở qua `CommonDialogService` (Rule §11.10), theo khuôn
 * `ap-domain-form-dialog`. Không còn `[(visible)]`/`[thread]`/`(schedule)`: nhận `thread` qua
 * `DynamicDialogConfig.data`, đóng bằng `dialogRef.close(entity)`, huỷ trả `null`.
 *
 * Ô ngày giờ dùng `cmm-datepicker` (core ≥ 0.8.17) với `showSeconds` — bắt buộc vì `JobController`
 * parse `dd/MM/yyyy HH:mm:ss` — và `close()` cho nút "OK" tự chế ở footer.
 */
@Component({
  selector: 'cdtnn-schedule-job-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CmmButtonComponent,
    CmmDatepickerComponent,
    CmmHeadingDirective,
    CmmTextDirective,
  ],
  templateUrl: './schedule-job-dialog.component.html',
  styleUrl: './schedule-job-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ScheduleJobDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);

  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);
  private readonly dialogData = this.dialogConfig.data as ScheduleJobDialogData | undefined;
  private readonly thread: IProcess | null = this.dialogData?.thread ?? null;

  readonly form = this.fb.group({
    when: [null as Date | null, [Validators.required]],
  });

  isPastDateError = false;

  ngOnInit(): void {
    this.installUnsavedChangesGuard();
  }

  /** Cùng lý do với `add-host-dialog` — chuyển sang `CommonDialogService` làm ESC/backdrop đóng
   * được, phải tự chặn khi form còn dữ liệu. */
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

  setNow(): void {
    const now = new Date();
    // Cộng 1 phút để tránh lỗi "chọn ngày quá khứ".
    now.setMinutes(now.getMinutes() + 1);
    this.form.controls.when.setValue(now);
    // `setValue` không tự đánh dấu `dirty` — đánh dấu tay để lá chắn thoát dở dang nhận đúng.
    this.form.markAsDirty();
    this.isPastDateError = false;
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  handleSubmit(): void {
    const rawDate = this.form.controls.when.value;
    if (!rawDate) {
      this.form.controls.when.markAsTouched();
      return;
    }

    const selectedDate = new Date(rawDate);
    const now = new Date();
    if (selectedDate.getTime() <= now.getTime()) {
      this.isPastDateError = true;
      return;
    }
    this.isPastDateError = false;

    if (!this.thread) {
      return;
    }

    // JobController parse dd/MM/yyyy HH:mm:ss.
    const pad = (n: number): string => (n < 10 ? `0${n}` : `${n}`);
    const formatted = `${pad(selectedDate.getDate())}/${pad(selectedDate.getMonth() + 1)}/${selectedDate.getFullYear()} ${pad(selectedDate.getHours())}:${pad(selectedDate.getMinutes())}:${pad(selectedDate.getSeconds())}`;

    const entity: ISchedulingEntity = {
      threadId: this.thread.id,
      when: formatted,
      url: this.thread.serviceHost,
    };

    // Lưu xong đóng thẳng — form vẫn `dirty` nên phải dùng closeImmediately.
    this.closeImmediately(entity);
  }
}
