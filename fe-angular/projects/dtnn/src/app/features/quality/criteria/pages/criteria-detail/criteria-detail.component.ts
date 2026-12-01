import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  EventEmitter,
  Input,
  type OnChanges,
  Output,
  type SimpleChanges,
  computed,
  inject,
  signal,
} from '@angular/core';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { QualityPageHeaderComponent } from '../../../shared/components/quality-page-header/quality-page-header.component';
import {
  QUALITY_STATUS,
  getApplyScopeLabel,
} from '../../../shared/constants/quality-common.const';
import {
  brokenRateApplies,
  criteriaDisplayCode,
  joinPreservationMethods,
  riceTypeApplies,
} from '../../constants/quality-criteria.const';
import type { QualityCriteriaItem, QualityCriteriaSet } from '../../dto/quality-criteria.dto';
import { QualityCriteriaService } from '../../services/quality-criteria.service';
import { QUALITY_CRITERIA_ITEM_COLUMNS } from '../criteria-list/criteria-list.const';

/**
 * TRANG **Xem chi tiết bộ chỉ tiêu** (prototype `#viewDetail`) — HOÀN TOÀN chỉ đọc.
 *
 * Tách khỏi `CriteriaFormComponent` thay vì dùng lại form ở chế độ `disabled`: trang xem của
 * prototype là các ô chữ (`.view-value`) chứ không phải input xám, và nó còn có thêm khối "Chỉ tiêu
 * chất lượng theo nhóm" mà form không có. Nhét cả hai vai vào một component là chuỗi `@if (isView())`
 * chạy dọc template. Màn Xem KHÔNG hiển thị Tài liệu đính kèm ở cả hai màn (md 12/10 và 21/10).
 *
 * Bộ đã hết hiệu lực: ẩn cả [Chỉnh sửa] và [Xóa] — chỉ xem, đúng `isBoChiTieuLocked()` của mockup.
 */
@Component({
  selector: 'dtnn-criteria-detail',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CmmButtonComponent,
    CDTNNTableModule,
    StatusBadgeDirective,
    QualityPageHeaderComponent,
  ],
  templateUrl: './criteria-detail.component.html',
  styleUrl: './criteria-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CriteriaDetailComponent implements OnChanges {
  private readonly service = inject(QualityCriteriaService);

  /** Bản ghi đang xem; `null` khi facade còn đang nạp lại từ server. */
  @Input() record: QualityCriteriaSet | null = null;
  /** `true` = màn Chỉ tiêu kho (hiện Hình thức bảo quản, ẩn Loại hạt/Tỉ lệ tấm). */
  @Input() warehouseScope = false;

  @Output() readonly back = new EventEmitter<void>();
  @Output() readonly editRequested = new EventEmitter<void>();
  @Output() readonly deleteRequested = new EventEmitter<void>();

  readonly items = signal<QualityCriteriaItem[]>([]);
  readonly itemsLoading = signal(false);

  itemColumns: ColumnDefinition[][] = [];

  readonly editable = computed(() => this.record?.status === QUALITY_STATUS.ACTIVE);
  /** Cặp Loại hạt/Tỉ lệ tấm chỉ hiện khi bộ thực sự có khai — tránh 2 ô "—" thừa. */
  readonly showRiceType = computed(
    () => !this.warehouseScope && riceTypeApplies(this.record?.goodsName) && !!this.record?.riceType,
  );
  readonly showBrokenRate = computed(
    () => this.showRiceType() && brokenRateApplies(this.record?.goodsName) && !!this.record?.brokenRate,
  );

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['warehouseScope'] || !this.itemColumns.length) {
      // Trang xem không có cột Thao tác — `readOnly = true`.
      this.itemColumns = QUALITY_CRITERIA_ITEM_COLUMNS({}, this.warehouseScope, true);
    }
    const previousId = (changes['record']?.previousValue as QualityCriteriaSet | null)?.id;
    const currentId = this.record?.id;
    // Facade nạp lại bản ghi sau khi mở trang, `record` đổi tham chiếu nhưng vẫn cùng id — tải lại
    // lưới chỉ tiêu lúc đó là 2 lần gọi API cho cùng một bộ.
    if (currentId && currentId !== previousId) {
      this.loadDetail(currentId);
    }
  }

  private loadDetail(criteriaSetId: number): void {
    this.itemsLoading.set(true);
    this.service.items(criteriaSetId).subscribe({
      next: (rows) => {
        this.items.set(rows);
        this.itemsLoading.set(false);
      },
      error: () => {
        this.items.set([]);
        this.itemsLoading.set(false);
      },
    });
  }

  /** "Mã bộ chỉ tiêu" hiển thị: Mã hàng DTQG của tên hàng (md 12/10 và 21/10); bộ cũ chưa gắn hàng hiện mã nội bộ. */
  displayCode(): string {
    return (this.record ? criteriaDisplayCode(this.record) : '').trim() || '—';
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  displayApplyScope(value?: string | null): string {
    return getApplyScopeLabel(value) || '—';
  }

  displayMethods(value?: string[] | null): string {
    return joinPreservationMethods(value) || '—';
  }

  displayText(value?: string | null): string {
    return (value ?? '').trim() || '—';
  }

  get activeStatus(): number {
    return QUALITY_STATUS.ACTIVE;
  }
}
