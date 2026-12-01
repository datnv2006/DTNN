import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, Input, inject } from '@angular/core';
import { ControlContainer, FormGroupDirective, ReactiveFormsModule, FormsModule } from '@angular/forms';
import {
  CmmCheckboxComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmMultiselectComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  CmmTreeSelectComponent,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import {
  isMultiElementType,
  PARAM_ELEMENT_TYPE,
} from '../../../report-management/constants/report-management.const';
import { ReportParameter } from '../../../report-management/dto/report-parameter.dto';
import { ParamOptionRow } from '../../dto/report-viewer.dto';
import { buildParamOptionTree, filterParamOptionTree, ParamOptionTree } from '../../utils/param-option-tree';
import { buildParamGridColumns, ParamGridColumn } from '../../utils/param-option-grid';
import { paramValueText } from '../../utils/param-value-text';
import { TreeNode } from 'primeng/api';
import { checkedSource, parameterRules } from '../../utils/report-parameter-rules';

/** Option của `cmm-select` / `cmm-multiselect`; ô chọn dạng lưới mang thêm các ô + chuỗi tìm kiếm. */
interface SelectOption {
  label: string;
  value: unknown;
  cells?: string[];
  search?: string;
}

/** Nhãn hiển thị của một ô kết quả: null/undefined ⇒ ''; object ⇒ JSON (thay vì "[object Object]"). */
function toLabelText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  if (typeof value === 'string') {
    return value;
  }
  if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') {
    return String(value);
  }
  return JSON.stringify(value) ?? '';
}

const STATIC_PARAM_OPTIONS: Record<string, { label: string; value: string }[]> = {
  ptrangthai: [
    { label: 'Tất cả', value: 'ALL' },
    { label: 'Dự thảo', value: 'DRAFT' },
    { label: 'Chờ duyệt', value: 'PENDING' },
    { label: 'Đã duyệt', value: 'APPROVED' },
    { label: 'Từ chối', value: 'REJECTED' },
  ],
  pkybaocaotext: [
    { label: 'Tất cả', value: 'ALL' },
    { label: 'Tháng', value: 'THANG' },
    { label: 'Quý', value: 'QUY' },
    { label: 'Năm', value: 'NAM' },
  ],
  orglevel: [
    { label: 'Tất cả', value: 'ALL' },
    { label: 'Cục', value: 'CUC' },
    { label: 'Chi cục', value: 'CHI_CUC' },
    { label: 'Điểm kho', value: 'PHONG' },
    { label: 'Kho', value: 'KHO' },
  ],
};

/**
 * Một ô trên form tham số ĐỘNG của màn Xem/Xuất báo cáo.
 *
 * <p>Kiểu điều khiển do `elementType` của tham số quyết định. Component này KHÔNG tự tạo
 * `FormControl` — nó gắn vào `FormGroup` cha qua `ControlContainer` để cả form là một khối
 * Reactive Forms duy nhất.</p>
 */
@Component({
  selector: 'cdtnn-dynamic-param-field',
  standalone: true,
  imports: [
    CmmCheckboxComponent,
    CmmMultiselectComponent,
    CmmTextareaDirective,
    CommonModule,
    ReactiveFormsModule,
    FormsModule,
    TranslatePipe,
    CmmDatepickerComponent,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTreeSelectComponent,
    ValidationDirective,
  ],
  viewProviders: [{ provide: ControlContainer, useExisting: FormGroupDirective }],
  templateUrl: './dynamic-param-field.component.html',
  styleUrl: './dynamic-param-field.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DynamicParamFieldComponent {
  @Input({ required: true }) param!: ReportParameter;
  @Input() createMode = false;
  /** Option do nguồn API trả về (Selectbox / MultiSelect / RadioButton). */
  @Input() options: ParamOptionRow[] = [];

  private readonly container = inject(ControlContainer);
  /** Cây dựng lại chỉ khi mảng option đổi — dựng mỗi lần vẽ là ra nút mới, tree-select mất trạng thái mở/chọn. */
  private treeCache: { rows: ParamOptionRow[]; tree: ParamOptionTree } | null = null;
  private treeFilterCache: { tree: ParamOptionTree; query: string; roots: TreeNode[] } | null = null;
  treeSearch = '';
  /** Xem `derived()`. */
  private derivedCache: {
    param: ReportParameter;
    options: ParamOptionRow[];
    columns: ParamGridColumn[];
    selectOptions: SelectOption[];
  } | null = null;

  readonly elementTypes = PARAM_ELEMENT_TYPE;
  /** PrimeNG datepicker dùng cú pháp riêng: `dd/mm/yy` = `DD/MM/YYYY`, `mm/yy` = tháng/năm. */
  readonly dateFormat = 'dd/mm/yy';
  readonly monthFormat = 'mm/yy';
  /** Gợi ý đúng cách nhập của lịch (`dateFormat`), không phải định dạng gửi API. */
  readonly datePlaceholder = 'dd/mm/yyyy';

  get isMultiSelect(): boolean {
    return isMultiElementType(this.param.elementType);
  }

  get isRequired(): boolean {
    return this.param.required === 1 || this.createMode && !!parameterRules(this.param).requiredOnCreate;
  }

  get isDisabled(): boolean {
    const rules = parameterRules(this.param);
    const values = this.container.control?.getRawValue() as Record<string, unknown> | undefined;
    return this.param.disable === 1 || !!rules.disableWhenAny?.some((key) => checkedSource(values?.[key])) ||
      !!rules.periodParam && (!values?.[rules.periodParam] || values[rules.periodParam] === 'ALL');
  }

  get maxLength(): number | null { return parameterRules(this.param).maxLength ?? null; }
  get maxDate(): Date | undefined { return parameterRules(this.param).maxToday ? new Date() : undefined; }
  get treePlaceholder(): string | undefined { return parameterRules(this.param).emptyLabel; }
  get treeSearchIgnoreAccents(): boolean { return !!parameterRules(this.param).treeSearchIgnoreAccents; }
  get isQuarter(): boolean {
    const parent = parameterRules(this.param).periodParam;
    return !!parent && this.container.control?.get(parent)?.value === 'Q';
  }
  get quarterYear(): Date {
    const value = this.container.control?.get(this.param.hiddenName)?.value;
    return value instanceof Date ? value : new Date();
  }
  get quarterValue(): number { return Math.floor(this.quarterYear.getMonth() / 3) + 1; }
  readonly quarterOptions = [1, 2, 3, 4].map((value) => ({ value, label: `Quý ${value}` }));
  changeQuarter(value: number): void {
    this.container.control?.get(this.param.hiddenName)?.setValue(new Date(this.quarterYear.getFullYear(), (value - 1) * 3, 1));
  }
  changeQuarterYear(value: Date): void {
    if (value instanceof Date) { this.container.control?.get(this.param.hiddenName)?.setValue(new Date(value.getFullYear(), (this.quarterValue - 1) * 3, 1)); }
  }

  get showLabel(): boolean {
    return this.param.showLabel !== 0;
  }

  get controlId(): string {
    return `param-${this.param.hiddenName}`;
  }

  get isOrgUnitParam(): boolean {
    return this.param.hiddenName.replace(/[^a-zA-Z0-9]/g, '').toLowerCase() === 'orgunitid';
  }

  /** TreeSelect: cây từ nguồn dữ liệu (cột PARENT_VALUE). */
  get treeOptions(): TreeNode[] {
    const tree = this.optionTree();
    if (!this.treeSearchIgnoreAccents) {
      return tree.roots;
    }
    if (this.treeFilterCache?.tree !== tree || this.treeFilterCache.query !== this.treeSearch) {
      this.treeFilterCache = { tree, query: this.treeSearch, roots: filterParamOptionTree(tree.roots, this.treeSearch) };
    }
    return this.treeFilterCache.roots;
  }

  handleTreeSearch(event: Event): void {
    this.treeSearch = (event.target as HTMLInputElement).value;
  }

  /** Nút tương ứng giá trị đang có trên form (form giữ VALUE dạng chuỗi/số, tree-select giữ nút). */
  get treeValue(): TreeNode | null {
    const value = this.container.control?.get(this.param.hiddenName)?.value;
    return value === null || value === undefined || value === '' ? null : (this.optionTree().byKey.get(String(value)) ?? null);
  }

  handleTreeChange(node: TreeNode | null): void {
    const control = this.container.control?.get(this.param.hiddenName);
    control?.setValue(node?.key ?? null);
    control?.markAsDirty();
    control?.markAsTouched();
  }

  private optionTree(): ParamOptionTree {
    const rows = this.options ?? [];
    if (this.treeCache?.rows !== rows) {
      this.treeCache = { rows, tree: buildParamOptionTree(rows, this.param.bindingValue, this.param.bindingLabel) };
    }
    return this.treeCache.tree;
  }

  get staticOptions(): { label: string; value: string }[] | null {
    const key = this.param.hiddenName.replace(/[^a-zA-Z0-9]/g, '').toLowerCase();
    return STATIC_PARAM_OPTIONS[key] ?? null;
  }

  /**
   * Lưới cột của dropdown (Selectbox / MultiSelect) — khai ở `COLUMNS_SHOW` / `HEADERS_SHOW` /
   * `SIZE_COLUMNS_SHOW`. Rỗng ⇒ dropdown hiện một nhãn như cũ. Option tĩnh không có cột nên không áp.
   */
  get gridColumns(): ParamGridColumn[] {
    return this.staticOptions ? [] : this.derived().columns;
  }

  /** `flex` của một ô lưới: có độ rộng ⇒ cố định; không ⇒ chia đều phần còn lại. */
  gridFlex(column?: ParamGridColumn): string {
    return column?.width ? `0 0 ${column.width}` : '1 1 0';
  }

  /** Lưới: tìm theo mọi cột hiển thị (chuỗi `search`); không lưới ⇒ để PrimeNG lọc theo nhãn. */
  get gridFilterBy(): string | undefined {
    return this.gridColumns.length ? 'search' : undefined;
  }

  /** Lớp gắn vào panel dropdown — panel nằm ở body nên CSS lưới phải bám lớp này. */
  get gridPanelClass(): string | undefined {
    return this.gridColumns.length ? 'param-grid-panel' : undefined;
  }

  /**
   * Chuyển option thô của nguồn API sang dạng `cmm-select` hiểu được.
   *
   * `bindingValue` / `bindingLabel` khai tên CỘT trong kết quả API; thiếu thì lấy cột đầu tiên.
   */
  get selectOptions(): SelectOption[] {
    if (this.staticOptions) {
      return this.staticOptions;
    }
    return this.derived().options;
  }

  /**
   * Cột lưới + option, tính lại CHỈ khi tham số / mảng option đổi (store thay mảng mới, không sửa tại chỗ).
   * Không nhớ đệm thì mỗi lần rê chuột trên dropdown là dựng lại toàn bộ option và PrimeNG so sâu lại cả danh sách.
   */
  private derived(): { columns: ParamGridColumn[]; options: SelectOption[] } {
    const { param, options } = this;
    if (this.derivedCache?.param !== param || this.derivedCache.options !== options) {
      const columns = buildParamGridColumns(param.columnsShow, param.headersShow, param.sizeColumnsShow, options?.[0]);
      this.derivedCache = { param, options, columns, selectOptions: this.buildSelectOptions(columns) };
    }
    return { columns: this.derivedCache.columns, options: this.derivedCache.selectOptions };
  }

  private buildSelectOptions(columns: ParamGridColumn[]): SelectOption[] {
    const rows = this.options ?? [];
    if (!rows.length) {
      return [];
    }
    const firstRowKeys = Object.keys(rows[0]);
    const findKey = (name: string): string | undefined =>
      firstRowKeys.find((key) => key.toLowerCase() === name.toLowerCase());
    const firstKey = firstRowKeys[0];
    const isOrgUnit = this.isOrgUnitParam;
    const valueKey = this.param.bindingValue || (isOrgUnit ? findKey('ORG_UNIT_ID') : undefined) || firstKey;
    const labelKey =
      this.param.bindingLabel ||
      (isOrgUnit
        ? (findKey('FULL_PATH_NAME') ?? findKey('NAME_INDENT') ?? findKey('NAME'))
        : undefined) ||
      valueKey;
    const depthKey = isOrgUnit ? findKey('DEPTH') : undefined;
    return rows.map((row) => {
      const label = toLabelText(
        row[labelKey] ??
          (isOrgUnit
            ? row[findKey('NAME_INDENT') ?? ''] ?? row[findKey('NAME') ?? '']
            : undefined),
      );
      const depth = depthKey ? Number(row[depthKey]) : 1;
      const indentation = isOrgUnit && Number.isFinite(depth) ? '\u00a0\u00a0'.repeat(Math.max(0, depth - 1)) : '';
      const option: SelectOption = {
        label: `${indentation}${label}`,
        value: row[valueKey],
      };
      if (columns.length) {
        option.cells = columns.map((column) => paramValueText(row[column.key]));
        option.search = option.cells.join(' ');
      }
      return option;
    });
  }
}
