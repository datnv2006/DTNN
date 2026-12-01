import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  type OnInit,
  type TemplateRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { MaintenanceRecord } from '../../dto/maintenance.dto';
import { MaintenanceService } from '../../services/maintenance.service';
import { printWarrantyDocument } from './warranty-print.util';

/**
 * Modal "Chi tiết bảo hành thiết bị: {mã}" (prototype `#modalTraCuuBhDetail`) — CHỈ XEM.
 *
 * Gồm 3 khối thông tin:
 * 1. THÔNG TIN THIẾT BỊ / VẬT TƯ
 * 2. THÔNG TIN BẢO HÀNH CHI TIẾT
 * 3. LỊCH SỬ BẢO HÀNH (bảng sub-table đọc từ `GET /{id}/service-logs`)
 *
 * Footer: Nút Đóng · Nút In phiếu bảo hành.
 */
@Component({
  selector: 'dtnn-warranty-detail-dialog',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmTextDirective,
    CDTNNTableModule,
  ],
  providers: [MaintenanceService],
  templateUrl: './warranty-detail-dialog.component.html',
  styleUrl: './warranty-detail-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WarrantyDetailDialogComponent implements OnInit {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly config = inject(DynamicDialogConfig);
  private readonly service = inject(MaintenanceService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  readonly item: MaintenanceRecord = (this.config.data?.row ?? {}) as MaintenanceRecord;
  readonly serviceLogs = signal<MaintenanceRecord[]>([]);
  readonly loadingLogs = signal<boolean>(false);

  readonly logDateCol = viewChild<TemplateRef<unknown>>('logDateCol');
  readonly logContentCol = viewChild<TemplateRef<unknown>>('logContentCol');
  readonly logProviderCol = viewChild<TemplateRef<unknown>>('logProviderCol');
  readonly logResultCol = viewChild<TemplateRef<unknown>>('logResultCol');

  readonly historyColumns = computed<ColumnDefinition[][]>(() => [
    [
      {
        header: 'qualityMaintenance.warrantyLookup.dialog.historyTable.date',
        field: 'serviceFromDate',
        width: '140px',
        customTemplate: this.logDateCol(),
        thClassName: 'text-center',
        tdClassName: 'text-center',
        index: 1,
      },
      {
        header: 'qualityMaintenance.warrantyLookup.dialog.historyTable.content',
        field: 'resultDesc',
        customTemplate: this.logContentCol(),
        index: 2,
      },
      {
        header: 'qualityMaintenance.warrantyLookup.dialog.historyTable.provider',
        field: 'providerOrg',
        customTemplate: this.logProviderCol(),
        index: 3,
      },
      {
        header: 'qualityMaintenance.warrantyLookup.dialog.historyTable.result',
        field: 'acceptanceResult',
        width: '160px',
        customTemplate: this.logResultCol(),
        thClassName: 'text-center',
        tdClassName: 'text-center',
        index: 4,
      },
    ],
  ]);

  get displayCode(): string {
    return this.item.equipmentCode || this.item.serialNo || (this.item.id ? String(this.item.id) : '');
  }

  get composedEquipmentName(): string {
    const name = this.item.goodsName || this.item.goodsCategoryName || '—';
    const code = this.item.equipmentCode ? ` (${this.item.equipmentCode})` : '';
    const year = this.item.manufactureYear || '—';
    const origin = this.item.origin || '—';
    const yearLabel = this.translate.instant('qualityMaintenance.warrantyLookup.equipmentYear');
    const originLabel = this.translate.instant('qualityMaintenance.warrantyLookup.equipmentOrigin');
    return `${name}${code} - ${yearLabel} ${year} - ${originLabel} ${origin}`;
  }

  ngOnInit(): void {
    this.loadServiceLogs();
  }

  private loadServiceLogs(): void {
    if (!this.item.id) {
      return;
    }
    this.loadingLogs.set(true);
    this.service
      .serviceLogs(this.item.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (logs: MaintenanceRecord[]) => {
          this.serviceLogs.set(logs ?? []);
          this.loadingLogs.set(false);
        },
        error: () => {
          this.serviceLogs.set([]);
          this.loadingLogs.set(false);
        },
      });
  }

  warrantyTypeLabel(type?: string | null): string {
    if (!type) {
      return '—';
    }
    if (type === 'PERIODIC') {
      return this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.periodic');
    }
    if (type === 'INCIDENT') {
      return this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.incident');
    }
    if (type === 'REPAIR') {
      return this.translate.instant('qualityMaintenance.warrantyLookup.warrantyTypeText.repair');
    }
    return type;
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  handleClose(): void {
    this.dialogRef.close(null);
  }

  handlePrint(): void {
    printWarrantyDocument({
      item: this.item,
      serviceLogs: this.serviceLogs(),
      composedEquipmentName: this.composedEquipmentName,
      displayCode: this.displayCode,
      warrantyTypeLabel: (type) => this.warrantyTypeLabel(type),
    });
  }
}
