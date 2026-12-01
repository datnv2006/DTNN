import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, type OnInit, type TemplateRef, ViewChild } from '@angular/core';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { auditActionMeta } from '../../constants/audit-log.const';
import type { AuditLogDetail } from '../../dto/audit-log.dto';

/**
 * Popup chi tiết một lượt thay đổi: diff TỪNG CỘT old -> new (Mongo `column_log`).
 *
 * Mở qua `CommonDialogService.openDialog(...)` nên nhận dữ liệu bằng `DynamicDialogConfig.data`.
 */
@Component({
  selector: 'log-audit-log-detail-dialog',
  standalone: true,
  imports: [CommonModule, TranslateModule, CDTNNTableModule, CmmTextDirective, CmmHeadingDirective, CmmButtonComponent],
  templateUrl: './audit-log-detail-dialog.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditLogDetailDialogComponent implements OnInit {
  private readonly config = inject(DynamicDialogConfig);
  private readonly ref = inject(DynamicDialogRef);

  /**
   * `| undefined` là SỰ THẬT chứ không phải phòng xa: `config.data?.detail` có thể không có
   * (dialog mở thiếu tham số). Khai non-null rồi dùng `detail?.` trong template thì Angular báo
   * NG8107 "bỏ `?.` đi được" — làm theo là template nổ runtime đúng lúc dữ liệu thiếu.
   */
  readonly detail: AuditLogDetail | undefined = this.config.data?.detail;

  /** Tên app đã tra sẵn ở facade (fallback mã thô, null thì hiện dấu gạch). */
  readonly appName: string = this.config.data?.appName ?? '—';

  /** Khoá i18n Thêm mới / Cập nhật / Xoá — cùng nguồn với badge trên lưới, không hiện mã thô. */
  readonly actionLabel = auditActionMeta(this.detail?.actionType).label;

  /** Giá trị cũ/mới có thể là JSON dài — xuống dòng tự do, không cắt `…`. */
  @ViewChild('valueTemplate', { static: true }) valueTemplate!: TemplateRef<unknown>;

  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = [
      [
        { header: 'auditLog.detail.columnName', field: 'columnName', width: '200px', index: 1 },
        { header: 'auditLog.detail.oldValue', field: 'oldValue', customTemplate: this.valueTemplate, noEllipsis: true, index: 2 },
        { header: 'auditLog.detail.newValue', field: 'newValue', customTemplate: this.valueTemplate, noEllipsis: true, index: 3 },
      ],
    ];
  }

  /** `formatDate(value, withTime)` — tham so 2 la CO/KHONG kem gio. */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  /** null/rỗng hiện dấu gạch để phân biệt với chuỗi rỗng thật. */
  display(value: string | null): string {
    return value === null || value === undefined || value === '' ? '—' : value;
  }

  close(): void {
    this.ref.close();
  }
}
