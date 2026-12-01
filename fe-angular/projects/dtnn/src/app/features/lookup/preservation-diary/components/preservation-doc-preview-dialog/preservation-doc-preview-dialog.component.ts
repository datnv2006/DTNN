import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CmmButtonComponent, CmmHeadingDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { getDocFormCode, getDocSignRoles } from '../../constants/preservation-diary.const';
import type { PreservationDocPreviewData } from '../../dto/preservation-diary.dto';

@Component({
  selector: 'dtnn-preservation-doc-preview-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CmmButtonComponent, CmmHeadingDirective],
  templateUrl: './preservation-doc-preview-dialog.component.html',
  styleUrl: './preservation-doc-preview-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationDocPreviewDialogComponent {
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);

  readonly data = this.dialogConfig.data as PreservationDocPreviewData;

  readonly doc = computed(() => this.data?.doc);
  readonly lot = computed(() => this.data?.lot);

  readonly signRoles = computed(() => {
    const d = this.doc();
    if (d?.signRoles?.length) {
      return d.signRoles;
    }
    return getDocSignRoles(d?.docType ?? '');
  });

  readonly formCode = computed(() => {
    const d = this.doc();
    return d?.formCode || getDocFormCode(d?.docType ?? '');
  });

  readonly dateParts = computed(() => {
    const dateStr = this.doc()?.docDate;
    if (!dateStr) {
      return { day: '.....', month: '.....', year: '.......' };
    }
    const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(dateStr);
    return m ? { day: m[3], month: m[2], year: m[1] } : { day: '.....', month: '.....', year: '.......' };
  });

  formatDisplayDate(val?: string | null): string {
    return formatDate(val, false) || '—';
  }

  handlePrint(): void {
    const body = document.body;
    body.classList.add('is-printing-doc');
    try {
      window.print();
    } finally {
      body.classList.remove('is-printing-doc');
    }
  }

  handleClose(): void {
    this.dialogRef.close(null);
  }
}
