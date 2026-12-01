import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  type OnInit,
  type TemplateRef,
  ViewChild,
  inject,
} from '@angular/core';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { MaintenanceRecord, WarrantyLogDialogData } from '../../dto/maintenance.dto';

const WARRANTY_LOG_COLUMNS = (dateTemplate: TemplateRef<unknown>, textTemplate: TemplateRef<unknown>): ColumnDefinition[][] => [
  [
    { header: 'qualityMaintenance.column.goodsName', field: 'goodsName', width: '200px', customTemplate: textTemplate, index: 1 },
    { header: 'qualityMaintenance.column.providerOrg', field: 'providerOrg', width: '180px', customTemplate: textTemplate, index: 2 },
    { header: 'qualityMaintenance.column.providerAddress', field: 'providerAddress', width: '200px', customTemplate: textTemplate, index: 3 },
    {
      header: 'qualityMaintenance.field.serviceFromDate',
      field: 'serviceFromDate',
      width: '120px',
      customTemplate: dateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    {
      header: 'qualityMaintenance.field.serviceToDate',
      field: 'serviceToDate',
      width: '120px',
      customTemplate: dateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    { header: 'qualityMaintenance.column.note', field: 'note', width: '200px', customTemplate: textTemplate, index: 6 },
  ],
];

/**
 * Popup "Nhật ký bảo hành" (prototype `#modalNhatKyBaoHanh`) — CHỈ XEM.
 *
 * Không có bảng nhật ký riêng: đây là các hồ sơ bảo hành khác cùng Loại vật tư thiết bị
 * (database-design.md B9a); facade nạp sẵn dữ liệu rồi mới mở popup.
 */
@Component({
  selector: 'dtnn-warranty-log-dialog',
  standalone: true,
  imports: [CommonModule, TranslatePipe, CDTNNTableModule, CmmButtonComponent, CmmHeadingDirective],
  template: `
    <div class="warranty-log-dialog">
      <div class="warranty-log-dialog__header">
        <h4 cmmHeading class="m-0">{{ 'qualityMaintenance.logs.warrantyTitle' | translate }}</h4>
        <cmm-button type="button" [text]="true" icon="pi pi-times" ariaLabel="close" (onClick)="handleClose()"></cmm-button>
      </div>

      <!-- cdtnn-table bỏ qua emptyMessage (chỉ vẽ hình rỗng) nên câu "chưa chọn loại" phải hiện riêng -->
      @if (noCategory) {
      <p class="warranty-log-dialog__notice">{{ 'qualityMaintenance.logs.noCategory' | translate }}</p>
      } @else {
      <cdtnn-table
        [columns]="columns"
        [dataSources]="rows"
        [props]="{ isShowOrder: true, scrollable: true, paginator: false }">
      </cdtnn-table>
      }

      <div class="warranty-log-dialog__footer">
        <cmm-button type="button" severity="secondary" [label]="'common.close' | translate" (onClick)="handleClose()"></cmm-button>
      </div>

      <ng-template #dateColTemplate let-value>{{ displayDate(value) }}</ng-template>
      <ng-template #textColTemplate let-value>{{ value || '—' }}</ng-template>
    </div>
  `,
  styles: [
    `
      .warranty-log-dialog {
        padding: 1.5rem;
      }
      .warranty-log-dialog__header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        margin-bottom: 1rem;
      }
      .warranty-log-dialog__notice {
        margin: 0;
        padding: 2rem 1rem;
        text-align: center;
        color: var(--p-text-muted-color);
        border: 1px solid var(--p-content-border-color);
        border-radius: var(--p-content-border-radius);
      }
      .warranty-log-dialog__footer {
        display: flex;
        justify-content: flex-end;
        margin-top: 1rem;
      }
    `,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WarrantyLogDialogComponent implements OnInit {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = (inject(DynamicDialogConfig).data ?? {}) as Partial<WarrantyLogDialogData>;

  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;

  readonly rows: MaintenanceRecord[] = this.data.rows ?? [];
  readonly noCategory = !!this.data.noCategory;
  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = WARRANTY_LOG_COLUMNS(this.dateColTemplate, this.textColTemplate);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  handleClose(): void {
    this.dialogRef.close(null);
  }
}
