import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CmmCheckboxComponent, CmmInputText, CmmTextareaDirective, DIALOG_ICON_ENUM } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReorderControlsComponent } from '@components/reorder-controls/reorder-controls.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TooltipModule } from 'primeng/tooltip';
import { findOption, translateOptions } from '@utils/option-label';
import { GRID_SOURCE_OPTIONS, GRID_TEMPLATES } from '../../../../doc-type/constants/doc-type.const';
import type { DocTypeGrid, DocTypeGridParam } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore, type FieldKeyOption } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-grids',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    TooltipModule,
    CdkScrollable,
    ConfigSelectComponent,
    ActionIconButtonComponent,
    TruncatedTextComponent,
    ReorderControlsComponent,
    CmmInputText,
    CmmCheckboxComponent,
    CmmTextareaDirective,
  ],
  templateUrl: './doc-type-tab-grids.component.html',
  styleUrl: './doc-type-tab-grids.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabGridsComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly gridSourceOptions = GRID_SOURCE_OPTIONS;
  readonly gridSourceSelectOptions = translateOptions(this.translate, GRID_SOURCE_OPTIONS);

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  /** Ô chọn "Thêm cột" đang gõ/đã chọn, theo từng lưới (key = index lưới). */
  readonly colPicker = signal<Record<number, string>>({});

  colOptions(gridIndex: number): FieldKeyOption[] {
    const used = new Set(this.draft().grids?.[gridIndex]?.cols || []);
    return this.store.getFieldKeyOptions().filter((f) => !used.has(f.value));
  }

  /** Khoá các trường đầu form của chứng từ, dạng `KHOÁ — Nhãn` (nhãn lấy từ Từ điển trường). */
  ownFieldOptions(): { value: string; label: string }[] {
    return (this.draft().fields || []).map((f) => ({
      value: f.fieldKey,
      label: this.store.fieldMeta(f.fieldKey)?.label ?? f.fieldKey,
    }));
  }

  fieldLabel(fieldKey: string): string {
    return this.store.fieldMeta(fieldKey)?.label || fieldKey;
  }

  /** Giá trị canh cho lựa chọn "rỗng" — p-select coi `''` là chưa chọn nên không hiện nhãn. */
  readonly none = '__NONE__';

  /** Khối có thể chứa lưới — mọi khối của chứng từ (một khối trộn trường + nhiều lưới, 29/10). */
  readonly sectionOptions = computed(() => [
    { value: this.none, label: this.translate.instant('docType.grids.noSection') },
    ...(this.draft().sections || []).map((s) => ({
      value: s.sectionCode,
      label: `${s.sectionCode} — ${s.name || s.sectionCode}`,
    })),
  ]);

  /** Vị trí lưới trong khối: 0 = đầu khối, n = sau trường thứ n của khối, rỗng = cuối khối. */
  positionOptions(grid: DocTypeGrid): { value: string; label: string }[] {
    const fields = (this.draft().fields || []).filter((f) => !!grid.sectionCode && f.sectionCode === grid.sectionCode);
    const options = [
      { value: '0', label: this.translate.instant('docType.grids.positionStart') },
      ...fields.map((f, i) => ({
        value: String(i + 1),
        label: this.translate.instant('docType.grids.positionAfter', { label: f.label || this.fieldLabel(f.fieldKey) }),
      })),
    ];
    // Vị trí đã lưu lớn hơn số trường hiện có (bớt trường sau đó) — vẫn hiện để không thành ô trống
    if (grid.sortOrder != null && grid.sortOrder > fields.length) {
      options.push({ value: String(grid.sortOrder), label: String(grid.sortOrder) });
    }
    return [...options, { value: this.none, label: this.translate.instant('docType.grids.positionEnd') }];
  }

  positionValue(grid: DocTypeGrid): string {
    return grid.sortOrder == null ? this.none : String(grid.sortOrder);
  }

  /** Cột tách lưới thành nhiều bảng con (vd CRITERIA_GROUP) — chọn trong chính các cột của lưới. */
  groupByOptions(grid: DocTypeGrid): { value: string; label: string }[] {
    return [
      { value: this.none, label: this.translate.instant('docType.grids.groupByNone') },
      ...(grid.cols || []).map((key) => ({ value: key, label: `${key} — ${this.fieldLabel(key)}` })),
    ];
  }

  /** Đổi khối thì vị trí cũ (đếm theo trường của khối cũ) hết nghĩa — đưa về cuối khối mới. */
  onSectionChange(index: number, sectionCode: string | null | undefined): void {
    this.store.updateGrid(index, { sectionCode: this.orNull(sectionCode), sortOrder: null });
  }

  onPositionChange(index: number, value: string | null | undefined): void {
    const position = this.orNull(value);
    this.store.updateGrid(index, { sortOrder: position == null ? null : Number(position) });
  }

  onGroupByChange(index: number, value: string | null | undefined): void {
    this.store.updateGrid(index, { groupByField: this.orNull(value) });
  }

  private orNull(value: string | null | undefined): string | null {
    return !value || value === this.none ? null : value;
  }

  /** Điểm kết nối cho lưới nguồn API (`SOURCE_REF` = mã điểm kết nối). */
  endpointOptions(): { value: string; label: string }[] {
    return this.store.getEndpointOptions();
  }

  /** Đổi nguồn nạp dòng thì `SOURCE_REF` cũ (mã điểm kết nối / câu SELECT) hết nghĩa — xoá để không gửi sót. */
  onSourceChange(index: number, kind: string | null | undefined): void {
    const current = this.draft().grids?.[index];
    if (!current || current.sourceKind === kind) {
      return;
    }
    this.store.updateGrid(index, { sourceKind: kind ?? 'MANUAL', sourceRef: null });
  }

  /** Gợi ý tên tham số theo nguồn: STOCK → warehouseId, API → contractNo, SQL → trùng `:tham_số` trong câu SELECT. */
  paramNameHint(sourceKind: string): string {
    if (sourceKind === 'STOCK') {
      return 'warehouseId';
    }
    return sourceKind === 'SQL' ? 'ten_tham_so' : 'contractNo';
  }

  /** Mẫu lưới (GOODS · SERIAL · WEIGH) chưa dùng trong chứng từ này. */
  readonly templateOptions = computed(() => {
    const used = new Set((this.draft().grids || []).map((g) => g.gridKey.toUpperCase()));
    return GRID_TEMPLATES.filter((t) => !used.has(t.code)).map((t) => ({
      value: t.code,
      label: `${t.code} — ${this.translate.instant('docType.gridTemplate.' + t.code)}`,
    }));
  });

  readonly templateValue = signal('');

  /** Thêm lưới theo mẫu: tự điền nguồn nạp dòng, dòng tổng, nhập Excel, cột và tham số; kèm một khối lưới. */
  addFromTemplate(): void {
    const template = GRID_TEMPLATES.find((t) => t.code === this.templateValue());
    if (!template) {
      return;
    }
    this.store.addGrid({
      code: template.code,
      name: this.translate.instant(`docType.gridTemplate.${template.code}`),
      sourceKind: template.sourceKind,
      hasTotalRow: template.hasTotalRow,
      allowImportXls: template.allowImportXls,
      cols: template.cols,
      params: template.params,
    });
    this.templateValue.set('');
  }

  /** Lưới trống `GRID{n}` — cho lưới ngoài 3 mẫu. */
  addGrid(): void {
    this.store.addGrid();
  }

  move(index: number, dir: -1 | 1): void {
    this.store.reorder('grids', index, index + dir);
  }

  update(index: number, patch: Partial<DocTypeGrid>): void {
    this.store.updateGrid(index, patch);
  }

  remove(index: number): void {
    const grid = this.draft().grids?.[index];
    if (!grid) {
      return;
    }
    // Cột của lưới mất đi thì luật / lấy dữ liệu ngoài / cột danh sách trỏ vào chúng bị gỡ theo.
    const impact = this.store.gridRemovalImpact(index);
    this.feedback.confirm({
      titleKey: 'docType.confirm.removeGridTitle',
      descriptionKey: this.translate.instant(
        impact > 0 ? 'docType.confirm.removeGridWithRefs' : 'docType.confirm.removeGrid',
        { key: grid.gridKey || grid.name, count: impact },
      ),
      iconType: DIALOG_ICON_ENUM.DELETE,
      btnConfirmLabel: 'common.delete',
      onConfirm: () => this.store.removeGrid(index),
    });
  }

  setColPicker(gridIndex: number, value: string): void {
    this.colPicker.update((m) => ({ ...m, [gridIndex]: value }));
  }

  addCol(gridIndex: number): void {
    const value = this.colPicker()[gridIndex];
    if (!value) {
      return;
    }
    this.store.addGridCol(gridIndex, value);
    this.setColPicker(gridIndex, '');
  }

  removeCol(gridIndex: number, colIndex: number): void {
    this.store.removeGridCol(gridIndex, colIndex);
  }

  addParam(gridIndex: number): void {
    this.store.addGridParam(gridIndex);
  }

  updateParam(gridIndex: number, paramIndex: number, patch: Partial<DocTypeGridParam>): void {
    this.store.updateGridParam(gridIndex, paramIndex, patch);
  }

  removeParam(gridIndex: number, paramIndex: number): void {
    this.store.removeGridParam(gridIndex, paramIndex);
  }
}
