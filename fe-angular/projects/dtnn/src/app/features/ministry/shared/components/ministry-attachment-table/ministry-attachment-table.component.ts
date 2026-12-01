import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { FormArray, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { CmmButtonComponent, CmmInputText } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { MINISTRY_ATTACHMENT_ACCEPT, MINISTRY_FILE_CONTENT_MAX_LENGTH } from '../../ministry.const';

/** Một dòng bảng File đính kèm: `Nội dung` + tệp đã tải lên (`documentId` null = chưa chọn tệp). */
export type MinistryAttachmentRow = FormGroup<{
  content: FormControl<string>;
  documentId: FormControl<number | null>;
  fileId: FormControl<number | null>;
  fileName: FormControl<string>;
}>;

export const newAttachmentRow = (
  init: { content?: string | null; documentId?: number | null; fileId?: number | null; fileName?: string } = {},
): MinistryAttachmentRow =>
  new FormGroup({
    content: new FormControl(init.content ?? '', { nonNullable: true }),
    documentId: new FormControl<number | null>(init.documentId ?? null),
    fileId: new FormControl<number | null>(init.fileId ?? null),
    fileName: new FormControl(init.fileName ?? '', { nonNullable: true }),
  });

/**
 * Bảng File đính kèm (md): cột **Nội dung** (nhập tay) + **Tên file** (chỉ đọc + nút 📎 chọn tệp),
 * nút ＋ thêm dòng, 🗑 xoá dòng. Chỉ hiển thị — kiểm tra đuôi/dung lượng và tải lên do dialog làm
 * (qua facade) khi nhận `fileSelected`.
 */
@Component({
  selector: 'cdtnn-ministry-attachment-table',
  standalone: true,
  imports: [ReactiveFormsModule, TranslatePipe, CmmButtonComponent, CmmInputText],
  templateUrl: './ministry-attachment-table.component.html',
  styleUrl: './ministry-attachment-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryAttachmentTableComponent {
  readonly rows = input.required<FormArray<MinistryAttachmentRow>>();
  readonly readonly = input(false);
  /** Dòng đang tải tệp lên (khoá nút 📎 của dòng đó). */
  readonly uploadingRow = input<MinistryAttachmentRow | null>(null);
  /** Khoá `i18n` của màn (`ministryImport` | `ministryExport`). */
  readonly i18n = input.required<string>();

  readonly add = output<void>();
  readonly remove = output<number>();
  readonly fileSelected = output<{ index: number; file: File }>();
  readonly download = output<number>();

  readonly accept = MINISTRY_ATTACHMENT_ACCEPT;
  readonly contentMax = MINISTRY_FILE_CONTENT_MAX_LENGTH;

  handlePicked(index: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (file) {
      this.fileSelected.emit({ index, file });
    }
  }
}
