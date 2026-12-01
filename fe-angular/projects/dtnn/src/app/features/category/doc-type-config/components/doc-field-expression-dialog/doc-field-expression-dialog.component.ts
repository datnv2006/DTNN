import { scalarText } from '@utils/scalar-text';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmInputText,
  CmmMultiselectComponent,
  CmmTextareaDirective,
} from '@cdtnn-core/ui';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import type { ApDomain } from '../../../ap-domain/dto/ap-domain.dto';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import type { DocTypeField, DocTypeGrid } from '../../../doc-type/dto/doc-type.dto';
import {
  parseVisualConditionExpression,
  serializeVisualConditionGroup,
  type VisualCondition,
  type VisualConditionCombinator,
  type VisualConditionOperator,
} from '../../../../document-dynamic/utils/doc-field-expression-builder.util';
import {
  validateConditionExpression,
  validateDefaultExpression,
  isSourceDefaultExpr,
} from '../../../../document-dynamic/utils/document-field-dependency.util';

export type DocFieldExpressionKind = 'visibleWhen' | 'readonlyWhen' | 'defaultExpr';

export interface DocFieldExpressionDialogData {
  kind: DocFieldExpressionKind;
  value?: string | null;
  currentFieldKey: string;
  fields: DocTypeField[];
  grids: DocTypeGrid[];
}

export interface DocFieldExpressionDialogResult {
  saved: true;
  value: string | null;
}

interface BuilderField {
  value: string;
  label: string;
  dataType?: string;
  sourceKind?: string | null;
  sourceRef?: string | null;
  fixedOptions?: SelectOption[];
}

interface SelectOption {
  value: string;
  label: string;
}

interface ConditionRow extends VisualCondition {
  id: number;
}

type ConditionMode = 'default' | 'constant' | 'conditional';
type EditorMode = 'visual' | 'raw';
type DefaultMode = 'none' | 'constant' | 'field' | 'source' | 'aggregate' | 'raw';
type ConstantType = 'TEXT' | 'NUMBER' | 'BOOLEAN' | 'NULL';
type AggregateFunction = 'ROW_COUNT' | 'SUM' | 'COUNT_DISTINCT' | 'FIRST_ROW';

const CONDITION_OPERATORS: VisualConditionOperator[] = ['=', '!=', 'IN', 'NOT IN'];
const AGGREGATE_RE = /^(ROW_COUNT|SUM|COUNT_DISTINCT|FIRST_ROW)\s*\(\s*([A-Z_]\w*)(?:\.([A-Z_]\w*))?\s*\)$/i;
const NUMBER_RE = /^-?\d+(?:\.\d+)?$/;
const FIELD_RE = /^[A-Za-z_]\w*$/;

const CONTEXT_FIELDS: BuilderField[] = [
  {
    value: 'MENU_CODE',
    label: '[MENU_CODE] Màn hình/menu đang mở',
    fixedOptions: [],
  },
  {
    value: 'FORM_MODE',
    label: '[FORM_MODE] Chế độ biểu mẫu',
    fixedOptions: [
      { value: 'CREATE', label: 'CREATE — Thêm mới' },
      { value: 'EDIT', label: 'EDIT — Chỉnh sửa' },
    ],
  },
  {
    value: 'ENTRY_SOURCE',
    label: '[ENTRY_SOURCE] Nguồn mở biểu mẫu',
    fixedOptions: [
      { value: 'DIRECT', label: 'DIRECT — Mở trực tiếp' },
      { value: 'QUALITY', label: 'QUALITY — Quản lý chất lượng' },
      { value: 'WORKFLOW', label: 'WORKFLOW — Mở từ quy trình' },
    ],
  },
  {
    value: 'DIRECTION',
    label: '[DIRECTION] Chiều nhập/xuất',
    fixedOptions: [
      { value: 'IMPORT', label: 'IMPORT — Nhập' },
      { value: 'EXPORT', label: 'EXPORT — Xuất' },
    ],
  },
  { value: 'PROCESS_INSTANCE_ID', label: '[PROCESS_INSTANCE_ID] Mã lượt chạy quy trình' },
  // Mã nhóm loại hàng của menu (AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE`.CODE) và danh sách mã GOODS_CATEGORY của nhóm (.VALUE).
  { value: 'CATEGORY_CODE', label: '[CATEGORY_CODE] Nhóm loại hàng đang chọn' },
  { value: 'CATEGORY_CODES', label: '[CATEGORY_CODES] Mã loại hàng của nhóm (phân cách phẩy)' },
  {
    value: 'GOODS_CLASS',
    // Từ 26/10 không còn suy theo mã loại hàng — chỉ có giá trị khi biểu mẫu có ô GOODS_CLASS.
    label: '[GOODS_CLASS] Ô Loại hàng trên biểu mẫu',
    fixedOptions: [
      { value: 'VT', label: 'VT — Vật tư' },
      { value: 'LTM', label: 'LTM — Lương thực/Muối' },
    ],
  },
  { value: 'METHOD', label: '[METHOD] Hình thức nhập/xuất' },
];

@Component({
  selector: 'cdtnn-doc-field-expression-dialog',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TranslatePipe,
    ConfigSelectComponent,
    CmmButtonComponent,
    CmmInputText,
    CmmTextareaDirective,
    CmmMultiselectComponent,
  ],
  templateUrl: './doc-field-expression-dialog.component.html',
  styleUrl: './doc-field-expression-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocFieldExpressionDialogComponent {
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly config = inject(DynamicDialogConfig);
  private readonly apDomainService = inject(ApDomainService);
  private readonly translate = inject(TranslateService);
  readonly data = this.config.data as DocFieldExpressionDialogData;
  readonly kind = this.data.kind;
  readonly rawPlaceholder = this.kind === 'defaultExpr' ? 'SUM(GRID.FIELD)' : "FIELD_KEY = 'VALUE' AND ...";
  /** Mẫu chèn nhanh TEXT: chuỗi hiển thị ghép số đếm từ lưới (vd thanh "Tổng số chỉ tiêu: n · Đạt: n"). */
  readonly textTemplateSample = "TEXT('Tổng: {COUNT_FILLED(GRID.FIELD)} · Đạt: {COUNT_IF(GRID.FIELD, 0)}')";

  private rowSequence = 0;
  readonly conditionMode = signal<ConditionMode>('default');
  readonly editorMode = signal<EditorMode>('visual');
  readonly combinator = signal<VisualConditionCombinator>('AND');
  readonly rows = signal<ConditionRow[]>([]);
  readonly rawExpression = signal((this.data.value ?? '').trim());

  readonly defaultMode = signal<DefaultMode>('none');
  readonly constantType = signal<ConstantType>('TEXT');
  readonly constantValue = signal('');
  readonly sourceFieldKey = signal('');
  readonly aggregateFunction = signal<AggregateFunction>('SUM');
  readonly aggregateGridKey = signal('');
  readonly aggregateFieldKey = signal('');

  private readonly optionCache = signal<Record<string, SelectOption[]>>({});
  private readonly loadingOptionKeys = signal<Set<string>>(new Set());

  readonly fieldDefinitions: BuilderField[] = this.buildFields();
  readonly fieldOptions = this.fieldDefinitions.map(({ value, label }) => ({ value, label }));
  readonly operatorOptions = CONDITION_OPERATORS.map((value) => ({
    value,
    label: ({ '!=': '!= — Khác', IN: 'IN — Thuộc danh sách', 'NOT IN': 'NOT IN — Không thuộc danh sách', '=': '= — Bằng' })[value],
  }));
  readonly combinatorOptions = [
    { value: 'AND' as const, label: 'TẤT CẢ điều kiện (AND)' },
    { value: 'OR' as const, label: 'MỘT TRONG các điều kiện (OR)' },
  ];
  readonly gridOptions = (this.data.grids ?? []).map((grid) => ({
    value: grid.gridKey,
    label: `[${grid.gridKey}] ${grid.name || grid.gridKey}`,
  }));
  readonly aggregateFunctionOptions = [
    { value: 'ROW_COUNT' as const, label: 'Đếm số dòng — ROW_COUNT' },
    { value: 'SUM' as const, label: 'Tính tổng — SUM' },
    { value: 'COUNT_DISTINCT' as const, label: 'Đếm giá trị khác nhau — COUNT_DISTINCT' },
    { value: 'FIRST_ROW' as const, label: 'Lấy giá trị dòng đầu — FIRST_ROW' },
  ];
  readonly constantTypeOptions = [
    { value: 'TEXT' as const, label: 'Chuỗi' },
    { value: 'NUMBER' as const, label: 'Số' },
    { value: 'BOOLEAN' as const, label: 'Đúng/Sai' },
    { value: 'NULL' as const, label: 'Rỗng (NULL)' },
  ];
  readonly booleanOptions = [
    { value: 'TRUE', label: 'TRUE — Đúng' },
    { value: 'FALSE', label: 'FALSE — Sai' },
  ];

  readonly expression = computed<string | null>(() => this.buildExpression());
  readonly validationError = computed<string | null>(() => this.validateCurrent());
  readonly preview = computed(() => this.expression() || this.translate.instant('docType.expressionBuilder.emptyExpression'));

  constructor() {
    this.initialize(this.data.value);
  }

  isConditionKind(): boolean {
    return this.kind !== 'defaultExpr';
  }

  setConditionMode(mode: ConditionMode): void {
    this.conditionMode.set(mode);
    if (mode === 'conditional' && this.rows().length === 0 && this.editorMode() === 'visual') {
      this.addCondition();
    }
  }

  setEditorMode(mode: EditorMode): void {
    if (mode === 'raw' && this.editorMode() === 'visual') {
      this.rawExpression.set(this.visualExpression());
    } else if (mode === 'visual' && this.editorMode() === 'raw') {
      const parsed = parseVisualConditionExpression(this.rawExpression());
      if (!parsed) {
        return;
      }
      this.combinator.set(parsed.combinator);
      this.rows.set(parsed.conditions.map((condition) => this.rowOf(condition)));
    }
    this.editorMode.set(mode);
  }

  addCondition(): void {
    const firstField = this.fieldOptions[0]?.value ?? '';
    const row = this.rowOf({ fieldKey: firstField, operator: '=', values: [''] });
    this.rows.update((rows) => [...rows, row]);
    this.loadValueOptions(firstField);
  }

  removeCondition(id: number): void {
    this.rows.update((rows) => rows.filter((row) => row.id !== id));
  }

  updateRow(id: number, patch: Partial<ConditionRow>): void {
    this.rows.update((rows) => rows.map((row) => row.id === id ? { ...row, ...patch } : row));
  }

  changeRowField(id: number, fieldKey: string): void {
    this.updateRow(id, { fieldKey, values: [''] });
    this.loadValueOptions(fieldKey);
  }

  changeRowOperator(id: number, operator: VisualConditionOperator): void {
    const row = this.rows().find((item) => item.id === id);
    const values = operator === 'IN' || operator === 'NOT IN'
      ? (row?.values.filter(Boolean) ?? [])
      : [row?.values[0] ?? ''];
    this.updateRow(id, { operator, values });
  }

  setSingleValue(id: number, value: unknown): void {
    this.updateRow(id, { values: [scalarText(value)] });
  }

  setMultipleValues(id: number, values: unknown[]): void {
    this.updateRow(id, { values: (values ?? []).map(scalarText) });
  }

  setCsvValues(id: number, value: string): void {
    this.updateRow(id, { values: value.split(',').map((item) => item.trim()).filter(Boolean) });
  }

  valueOptions(fieldKey: string): SelectOption[] {
    const field = this.fieldDefinitions.find((item) => item.value === fieldKey);
    return field?.fixedOptions?.length ? field.fixedOptions : (this.optionCache()[fieldKey] ?? []);
  }

  hasValueOptions(fieldKey: string): boolean {
    return this.valueOptions(fieldKey).length > 0;
  }

  isLoadingValues(fieldKey: string): boolean {
    return this.loadingOptionKeys().has(fieldKey);
  }

  aggregateColumnOptions(): SelectOption[] {
    const grid = (this.data.grids ?? []).find((item) => item.gridKey === this.aggregateGridKey());
    return (grid?.cols ?? []).map((fieldKey) => {
      const field = this.fieldDefinitions.find((item) => item.value === fieldKey);
      return { value: fieldKey, label: field?.label ?? `[${fieldKey}] ${fieldKey}` };
    });
  }

  onAggregateGridChanged(gridKey: string): void {
    this.aggregateGridKey.set(gridKey);
    const first = this.aggregateColumnOptions()[0]?.value ?? '';
    this.aggregateFieldKey.set(first);
  }

  rawChanged(value: string): void {
    this.rawExpression.set(value);
  }

  handleSave(): void {
    if (this.validationError()) {
      return;
    }
    this.dialogRef.close({ saved: true, value: this.expression() } satisfies DocFieldExpressionDialogResult);
  }

  handleCancel(): void {
    this.dialogRef.close(undefined);
  }

  private initialize(value?: string | null): void {
    const normalized = (value ?? '').trim();
    if (this.isConditionKind()) {
      const constant = this.kind === 'visibleWhen' ? 'FALSE' : 'ALWAYS';
      if (!normalized) {
        this.conditionMode.set('default');
        return;
      }
      if (normalized.toUpperCase() === constant) {
        this.conditionMode.set('constant');
        return;
      }
      this.conditionMode.set('conditional');
      const parsed = parseVisualConditionExpression(normalized);
      if (parsed) {
        this.combinator.set(parsed.combinator);
        this.rows.set(parsed.conditions.map((condition) => this.rowOf(condition)));
        for (const condition of parsed.conditions) {
          this.loadValueOptions(condition.fieldKey);
        }
      } else {
        this.editorMode.set('raw');
      }
      return;
    }
    this.initializeDefault(normalized);
  }

  private initializeDefault(expr: string): void {
    if (!expr) {
      this.defaultMode.set('none');
      return;
    }
    if (isSourceDefaultExpr(expr)) {
      this.defaultMode.set('source');
      return;
    }
    const aggregate = AGGREGATE_RE.exec(expr);
    if (aggregate) {
      this.defaultMode.set('aggregate');
      this.aggregateFunction.set(aggregate[1].toUpperCase() as AggregateFunction);
      this.aggregateGridKey.set(aggregate[2]);
      this.aggregateFieldKey.set(aggregate[3] ?? '');
      return;
    }
    if (/^'(?:[^']|'')*'$/.test(expr)) {
      this.defaultMode.set('constant');
      this.constantType.set('TEXT');
      this.constantValue.set(expr.slice(1, -1).replaceAll("''", "'"));
      return;
    }
    if (NUMBER_RE.test(expr)) {
      this.defaultMode.set('constant');
      this.constantType.set('NUMBER');
      this.constantValue.set(expr);
      return;
    }
    if (['TRUE', 'FALSE'].includes(expr.toUpperCase())) {
      this.defaultMode.set('constant');
      this.constantType.set('BOOLEAN');
      this.constantValue.set(expr.toUpperCase());
      return;
    }
    if (expr.toUpperCase() === 'NULL') {
      this.defaultMode.set('constant');
      this.constantType.set('NULL');
      return;
    }
    if (FIELD_RE.test(expr)) {
      this.defaultMode.set('field');
      this.sourceFieldKey.set(expr);
      return;
    }
    this.defaultMode.set('raw');
  }

  private buildFields(): BuilderField[] {
    const formFields = (this.data.fields ?? []).map((field) => ({
      value: field.fieldKey,
      label: `[${field.fieldKey}] ${field.label || field.fieldKey}`,
      dataType: field.dataType,
      sourceKind: field.sourceKind,
      sourceRef: field.sourceRef,
    }));
    const used = new Set(formFields.map((field) => field.value));
    return [...formFields, ...CONTEXT_FIELDS.filter((field) => !used.has(field.value))];
  }

  private rowOf(condition: VisualCondition): ConditionRow {
    return { ...condition, id: ++this.rowSequence };
  }

  private visualExpression(): string {
    return serializeVisualConditionGroup({
      combinator: this.combinator(),
      conditions: this.rows(),
    });
  }

  private buildExpression(): string | null {
    if (this.isConditionKind()) {
      if (this.conditionMode() === 'default') {
        return null;
      }
      if (this.conditionMode() === 'constant') {
        return this.kind === 'visibleWhen' ? 'FALSE' : 'ALWAYS';
      }
      return (this.editorMode() === 'raw' ? this.rawExpression() : this.visualExpression()).trim() || null;
    }
    return this.buildDefaultExpression();
  }

  private buildDefaultExpression(): string | null {
    switch (this.defaultMode()) {
      case 'none':
        return null;
      case 'field':
        return this.sourceFieldKey() || null;
      case 'source':
        return 'SOURCE_VALUE()';
      case 'aggregate': {
        const fn = this.aggregateFunction();
        const grid = this.aggregateGridKey();
        const field = this.aggregateFieldKey();
        if (!grid) {
          return null;
        }
        const target = fn === 'ROW_COUNT' ? grid : `${grid}.${field}`;
        return `${fn}(${target})`;
      }
      case 'raw':
        return this.rawExpression().trim() || null;
      case 'constant':
        return this.serializeConstant();
    }
  }

  private serializeConstant(): string {
    if (this.constantType() === 'NULL') {
      return 'NULL';
    }
    if (this.constantType() === 'BOOLEAN') {
      return this.constantValue() || 'FALSE';
    }
    const value = this.constantValue().trim();
    return this.constantType() === 'NUMBER' ? value : `'${value.replaceAll("'", "''")}'`;
  }

  private validateCurrent(): string | null {
    const expr = this.expression();
    return this.isConditionKind() ? this.validateCondition(expr) : this.validateDefault(expr);
  }

  private validateCondition(expr: string | null): string | null {
    if (this.conditionMode() !== 'conditional') {
      return null;
    }
    if (this.editorMode() === 'visual') {
      if (this.rows().length === 0) {
        return this.translate.instant('docType.expressionBuilder.errorNeedCondition');
      }
      if (this.rows().some((row) => !row.fieldKey || row.values.length === 0 || row.values.some((value) => !value.trim()))) {
        return this.translate.instant('docType.expressionBuilder.errorIncompleteCondition');
      }
    }
    return validateConditionExpression(expr, this.kind === 'readonlyWhen');
  }

  private validateDefault(expr: string | null): string | null {
    if (isSourceDefaultExpr(expr)) {
      const field = this.data.fields.find((f) => f.fieldKey === this.data.currentFieldKey);
      if (!['SQL', 'API'].includes((field?.sourceKind ?? '').toUpperCase())) {
        return this.translate.instant('docType.expressionBuilder.errorNeedSource');
      }
    }
    if (this.defaultMode() === 'constant' && this.constantType() === 'NUMBER' && !NUMBER_RE.test(this.constantValue().trim())) {
      return this.translate.instant('docType.expressionBuilder.errorNumber');
    }
    if (this.defaultMode() === 'field' && !this.sourceFieldKey()) {
      return this.translate.instant('docType.expressionBuilder.errorNeedField');
    }
    if (this.defaultMode() === 'aggregate') {
      if (!this.aggregateGridKey() || (this.aggregateFunction() !== 'ROW_COUNT' && !this.aggregateFieldKey())) {
        return this.translate.instant('docType.expressionBuilder.errorNeedAggregate');
      }
    }
    return validateDefaultExpression(expr);
  }

  private loadValueOptions(fieldKey: string): void {
    const field = this.fieldDefinitions.find((item) => item.value === fieldKey);
    if (!field || field.fixedOptions || this.optionCache()[fieldKey]) {
      return;
    }
    const kind = (field.sourceKind ?? '').toUpperCase();
    const sourceRef = field.sourceRef?.trim();
    if (kind === 'STATIC' && sourceRef) {
      this.optionCache.update((cache) => ({ ...cache, [fieldKey]: this.parseStaticOptions(sourceRef) }));
      return;
    }
    if (kind !== 'AP_DOMAIN' || !sourceRef) {
      return;
    }
    this.loadingOptionKeys.update((keys) => new Set(keys).add(fieldKey));
    this.apDomainService.getByTypeActive(sourceRef).subscribe({
      next: (rows: ApDomain[]) => {
        const options = (rows ?? []).map((row) => ({
          value: row.code,
          label: `${row.code} — ${row.name || row.value || row.code}`,
        }));
        this.optionCache.update((cache) => ({ ...cache, [fieldKey]: options }));
        this.finishLoading(fieldKey);
      },
      error: () => this.finishLoading(fieldKey),
    });
  }

  private finishLoading(fieldKey: string): void {
    this.loadingOptionKeys.update((keys) => {
      const next = new Set(keys);
      next.delete(fieldKey);
      return next;
    });
  }

  private parseStaticOptions(sourceRef: string): SelectOption[] {
    try {
      if (sourceRef.startsWith('[')) {
        const parsed = JSON.parse(sourceRef) as unknown[];
        if (Array.isArray(parsed)) {
          return parsed.map((item) => {
            if (typeof item === 'object' && item !== null) {
              const row = item as Record<string, unknown>;
              const value = scalarText(row['value'] ?? row['code']);
              return { value, label: scalarText(row['label'] ?? row['name']) || value };
            }
            return { value: scalarText(item), label: scalarText(item) };
          }).filter((option) => option.value !== '');
        }
      }
    } catch {
      return [];
    }
    return sourceRef.split(',').map((pair) => {
      const [value, label] = pair.split(':');
      return { value: (value ?? '').trim(), label: (label ?? value ?? '').trim() };
    });
  }
}
