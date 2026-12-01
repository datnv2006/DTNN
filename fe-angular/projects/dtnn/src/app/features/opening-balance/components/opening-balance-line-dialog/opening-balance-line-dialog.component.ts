import { ChangeDetectionStrategy, Component, computed, ElementRef, inject, type OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputnumberComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { focusFirstInvalidControl } from '@utils/focus-form-field';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { OpeningBalanceLine, OpeningBalanceLineDialogData } from '../../opening-balance.dto';
import { buildingsUnder, childrenOf, goodsLabel, indexLocations, pathOf, sites } from '../../opening-balance.util';

/** Giới hạn số theo cột NUMBER(18,3)/(18,2) của DB. */
const NUMBER_MAX = 999_999_999_999_999;

/**
 * Popup Thêm/Sửa một dòng số dư khởi tạo: vị trí theo cascade Điểm kho → Nhà kho → Ngăn → Lô (Lô bắt buộc khi ngăn
 * đã chia lô), Mặt hàng (ĐVT tự điền), Đơn giá, Số lượng, Tích lượng kho sử dụng (m²) — chỉ hàng vật tư, bắt buộc.
 * Dòng chỉ vào danh sách trên màn; ghi DB khi bấm Lưu ở màn.
 */
@Component({
  selector: 'dtnn-opening-balance-line-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputnumberComponent,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    ValidationDirective,
  ],
  templateUrl: './opening-balance-line-dialog.component.html',
  styleUrl: './opening-balance-line-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OpeningBalanceLineDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly data = inject(DynamicDialogConfig).data as OpeningBalanceLineDialogData;

  readonly numberMax = NUMBER_MAX;
  readonly title = this.data.line ? 'openingBalance.dialog.editTitle' : 'openingBalance.dialog.addTitle';
  private readonly locations = this.data.options.locations;
  private readonly goodsById = new Map(this.data.options.goods.map((g) => [g.id, g]));

  readonly form = this.fb.group({
    siteId: [null as number | null, [Validators.required]],
    buildingId: [null as number | null, [Validators.required]],
    compartmentId: [null as number | null, [Validators.required]],
    lotId: [null as number | null],
    goodsId: [null as number | null, [Validators.required]],
    unitPrice: [null as number | null, [Validators.required, Validators.min(0)]],
    qty: [null as number | null, [Validators.required, Validators.min(0)]],
    usedArea: [null as number | null, [Validators.min(0)]],
  });

  private readonly siteId = signal<number | null>(null);
  private readonly buildingId = signal<number | null>(null);
  private readonly compartmentId = signal<number | null>(null);
  private readonly goodsId = signal<number | null>(null);

  readonly siteOptions = sites(this.locations);
  readonly buildingOptions = computed(() => buildingsUnder(this.locations, this.siteId()));
  readonly compartmentOptions = computed(() => childrenOf(this.locations, this.buildingId(), 'COMPARTMENT'));
  readonly lotOptions = computed(() => childrenOf(this.locations, this.compartmentId(), 'LOT'));
  readonly goodsOptions = this.data.options.goods.map((g) => ({ value: g.id, label: goodsLabel(g) }));
  readonly selectedGoods = computed(() => {
    const id = this.goodsId();
    return id == null ? undefined : this.goodsById.get(id);
  });
  readonly uomText = computed(() => this.selectedGoods()?.uomName || this.selectedGoods()?.uom || '');
  readonly requireArea = computed(() => this.selectedGoods()?.requireArea === true);

  constructor() {
    const c = this.form.controls;
    c.siteId.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => {
      this.siteId.set(v);
      c.buildingId.setValue(null);
    });
    c.buildingId.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => {
      this.buildingId.set(v);
      c.compartmentId.setValue(null);
    });
    c.compartmentId.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => {
      this.compartmentId.set(v);
      c.lotId.setValue(null);
      this.toggleRequired('lotId', this.lotOptions().length > 0);
    });
    c.goodsId.valueChanges.pipe(takeUntilDestroyed()).subscribe((v) => {
      this.goodsId.set(v);
      this.toggleRequired('usedArea', this.requireArea());
    });
  }

  ngOnInit(): void {
    const line = this.data.line;
    if (!line) {
      return;
    }
    const p = pathOf(indexLocations(this.locations), line.warehouseId);
    // Gán lần lượt theo cascade — mỗi cấp đổi thì xoá cấp con
    this.form.controls.siteId.setValue(p.siteId);
    this.form.controls.buildingId.setValue(p.buildingId);
    this.form.controls.compartmentId.setValue(p.compartmentId);
    this.form.patchValue({
      lotId: p.lotId,
      goodsId: line.goodsId,
      unitPrice: line.unitPrice,
      qty: line.qty,
      usedArea: line.usedArea ?? null,
    });
  }

  handleSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      focusFirstInvalidControl(this.form, this.host.nativeElement);
      return;
    }
    const v = this.form.getRawValue();
    const line: OpeningBalanceLine = {
      id: this.data.line?.id ?? null,
      warehouseId: v.lotId ?? v.compartmentId,
      goodsId: v.goodsId,
      unitPrice: v.unitPrice,
      qty: v.qty,
      usedArea: this.requireArea() ? v.usedArea : null,
    };
    this.dialogRef.close(line);
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  private toggleRequired(name: 'lotId' | 'usedArea', required: boolean): void {
    const control = this.form.controls[name];
    const validators = name === 'usedArea' ? [Validators.min(0)] : [];
    control.setValidators(required ? [Validators.required, ...validators] : validators);
    control.updateValueAndValidity({ emitEvent: false });
  }
}
