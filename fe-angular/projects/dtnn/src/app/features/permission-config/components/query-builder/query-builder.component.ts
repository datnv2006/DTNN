import { CommonModule } from '@angular/common';
import { Component, forwardRef, Input, inject, OnInit } from '@angular/core';
import {
  ControlValueAccessor,
  FormArray,
  FormBuilder,
  FormGroup,
  NG_VALUE_ACCESSOR,
  ReactiveFormsModule,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
} from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';
import type {
  Combinator,
  RuleCondition,
  RuleGroup,
  RuleJsonStructure,
  RuleOperator,
} from '../../dto/permission-rule.dto';
import { type PermissionDomainOption, PermissionDomainService } from '../../services/permission-domain.service';

/** inUserScope: giá trị là tham chiếu TÊN_VIEW.CỘT — cùng định dạng backend chấp nhận (DataPermissionRuleServiceImpl) */
const REFERENCE_PATTERN = /^[A-Za-z]\w*\.[A-Za-z]\w*$/;

/**
 * Query Builder Component - MVP Version
 * Hỗ trợ xây dựng rule JSON dạng visual thay vì nhập thô
 */
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

export interface FieldOption {
  value: string;
  label: string;
  dataType?: string; // 'VARCHAR' | 'NUMBER' | 'TIMESTAMP' | 'DATE' | 'BOOLEAN' | etc.
}

@Component({
  selector: 'dtnn-query-builder',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CmmButtonComponent,
    CmmDatepickerComponent,
    CmmSelectComponent,
    CmmInputText,
    CmmTextDirective,
  ],
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => QueryBuilderComponent),
      multi: true,
    },
  ],
  templateUrl: './query-builder.component.html',
})
export class QueryBuilderComponent implements ControlValueAccessor, OnInit {
  @Input() entityName: string | null = null;
  @Input() set availableFields(value: FieldOption[] | null) {
    this.fieldOptions = value ?? [];
    this.clearUnknownFields();
  }

  /** Cột của bảng đang chọn (API entity-columns) */
  fieldOptions: FieldOption[] = [];

  form!: FormGroup;

  private readonly domainService = inject(PermissionDomainService);

  // Các danh sách dưới đây lấy từ AP_DOMAIN (DP_RULE_*) — sửa nhãn/bật tắt tại Danh mục dùng chung
  operatorOptions: PermissionDomainOption<RuleOperator>[] = [];
  combinatorOptions: PermissionDomainOption<Combinator>[] = [];
  /** Toán tử không nhập giá trị */
  private noValueOperators: RuleOperator[] = [];
  /** Toán tử dùng được cho cột DATE/TIMESTAMP */
  private dateOperators: RuleOperator[] = [];

  // ControlValueAccessor callbacks - intentionally empty until registerOnChange/registerOnTouched called
  private onChange: (value: string) => void = () => {
    /* noop */
  };
  private onTouched: () => void = () => {
    /* noop */
  };

  constructor(private readonly fb: FormBuilder) {}

  /** Cột ngày chỉ có toán tử trong DP_RULE_OPERATOR_DATE (BE chặn LIKE/IN trên cột ngày) */
  operatorOptionsFor(fieldValue: string | null): PermissionDomainOption<RuleOperator>[] {
    if (fieldValue && this.isDateField(fieldValue)) {
      return this.operatorOptions.filter((opt) => this.dateOperators.includes(opt.value));
    }
    return this.operatorOptions;
  }

  ngOnInit(): void {
    this.initForm();
    forkJoin({
      operators: this.domainService.getOperators(),
      combinators: this.domainService.getCombinators(),
      noValue: this.domainService.getNoValueOperators(),
      date: this.domainService.getDateOperators(),
    }).subscribe(({ operators, combinators, noValue, date }) => {
      this.operatorOptions = operators;
      this.combinatorOptions = combinators;
      this.noValueOperators = noValue;
      this.dateOperators = date;
      // Dòng đã nạp trước khi có danh sách (vd mở Sửa) -> kiểm lại validator phụ thuộc toán tử
      for (const c of this.rules.controls) {
        c.get('value')?.updateValueAndValidity({ emitEvent: false });
      }
    });
  }

  private initForm(): void {
    this.form = this.fb.group({
      combinator: ['and', Validators.required],
      rules: this.fb.array([]),
    });

    // Emit value khi form thay đổi
    this.form.valueChanges.subscribe(() => {
      this.emitValue();
    });
  }

  get rules(): FormArray {
    return this.form.get('rules') as FormArray;
  }

  /**
   * Thêm condition mới
   */
  addCondition(): void {
    // Mặc định '=' nếu AP_DOMAIN còn bật, không thì lấy toán tử đầu tiên
    const defaultOperator = this.operatorOptions.some((opt) => opt.value === '=') ? '=' : this.operatorOptions[0]?.value;
    const conditionGroup = this.fb.group({
      field: ['', Validators.required],
      operator: [defaultOperator ?? null, Validators.required],
      value: [''],
    });

    this.watchField(conditionGroup);
    this.rules.push(conditionGroup);
  }

  /** Đổi cột -> sửa toán tử/giá trị không hợp với kiểu cột mới, rồi cập nhật validation */
  private watchField(conditionGroup: FormGroup): void {
    conditionGroup.get('field')?.valueChanges.subscribe((fieldValue: string | null) => {
      if (!fieldValue) {
        return;
      }
      const operatorControl = conditionGroup.get('operator');
      const allowed = this.operatorOptionsFor(fieldValue).map((opt) => opt.value);
      if (!allowed.includes(operatorControl?.value as RuleOperator)) {
        operatorControl?.setValue(allowed[0]);
      }
      this.syncValueKind(conditionGroup);
      this.updateValueValidation(conditionGroup, fieldValue);
    });
    // Toán tử quyết định kiểu giá trị (inUserScope = TÊN_VIEW.CỘT, Rỗng/Không rỗng không cần) -> dựng lại validator
    conditionGroup.get('operator')?.valueChanges.subscribe(() => {
      this.syncValueKind(conditionGroup);
      this.updateValueValidation(conditionGroup, conditionGroup.get('field')?.value ?? '');
    });
  }

  /** Ô chọn ngày giữ Date, ô khác giữ chuỗi/số -> đổi giữa 2 loại thì xoá giá trị cũ */
  private syncValueKind(conditionGroup: FormGroup): void {
    const valueControl = conditionGroup.get('value');
    const datePicker = this.usesDatePicker(conditionGroup.get('field')?.value, conditionGroup.get('operator')?.value);
    if (valueControl && datePicker !== (valueControl.value instanceof Date)) {
      valueControl.setValue(datePicker ? null : '', { emitEvent: false });
    }
  }

  /** Cột ngày dùng ô chọn ngày, trừ toán tử tham chiếu (giá trị là TÊN_VIEW.CỘT) */
  usesDatePicker(fieldValue: string, operator: RuleOperator): boolean {
    return this.isDateField(fieldValue) && !this.isReferenceOperator(operator);
  }

  /**
   * Update validation cho value field dựa trên dataType
   */
  private updateValueValidation(conditionGroup: FormGroup, fieldValue: string): void {
    const valueControl = conditionGroup.get('value');
    if (!valueControl) {
      return;
    }

    // Clear validators hiện tại
    valueControl.clearValidators();

    // inUserScope: giá trị là chuỗi TÊN_VIEW.CỘT, không áp validator số/ngày theo kiểu của trường
    if (this.isReferenceOperator(conditionGroup.get('operator')?.value)) {
      valueControl.setValidators([Validators.pattern(REFERENCE_PATTERN)]);
      valueControl.updateValueAndValidity();
      return;
    }

    const dataType = this.getFieldDataType(fieldValue);

    if (
      dataType?.includes('NUMBER') ||
      dataType?.includes('INT') ||
      dataType?.includes('DECIMAL') ||
      dataType?.includes('FLOAT')
    ) {
      // Validate số: -?\d+(\.\d+)?
      // ✓ Match: -123, 0, 45.67, -89.01
      // ✗ Reject: "", "abc", "123abc", không allow khoảng trắng
      valueControl.setValidators([Validators.pattern(/^-?\d+(\.\d+)?$/)]);
    } else if (dataType?.includes('DATE') || dataType?.includes('TIMESTAMP')) {
      // Ô chọn ngày trả Date; toán tử Rỗng/Không rỗng không hiện ô nên required không chặn
      valueControl.setValidators([this.dateValidator()]);
    }

    valueControl.updateValueAndValidity();
  }

  /** Validator ô chọn ngày: bắt buộc khi toán tử cần giá trị, giá trị phải là Date hợp lệ */
  private dateValidator(): ValidatorFn {
    return (control) => {
      const operator = control.parent?.get('operator')?.value as RuleOperator;
      if (!this.needsValue(operator)) {
        return null;
      }
      const v = control.value;
      if (v === null || v === undefined || v === '') {
        return { required: true };
      }
      return v instanceof Date && !Number.isNaN(v.getTime()) ? null : { invalidDate: true };
    };
  }

  /** Date -> yyyy-MM-dd theo giờ máy (không dùng toISOString vì đổi sang UTC lệch 1 ngày) */
  private toIsoDate(date: Date): string {
    const mm = String(date.getMonth() + 1).padStart(2, '0');
    const dd = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${mm}-${dd}`;
  }

  private fromIsoDate(value: string): Date {
    const [y, m, d] = value.split('-').map(Number);
    return new Date(y, m - 1, d);
  }

  /**
   * Xóa condition
   */
  removeCondition(index: number): void {
    this.rules.removeAt(index);
  }

  /**
   * Check xem operator có cần value hay không
   */
  needsValue(operator: RuleOperator): boolean {
    return !this.noValueOperators.includes(operator);
  }

  /**
   * Check xem operator có hỗ trợ list value không
   */
  isListOperator(operator: RuleOperator): boolean {
    return ['in', 'notIn', 'intree'].includes(operator);
  }

  /**
   * Check xem operator có nhận giá trị là tham chiếu TÊN_VIEW.CỘT không (inUserScope)
   */
  isReferenceOperator(operator: RuleOperator): boolean {
    return operator === 'inUserScope';
  }

  /**
   * Lấy kiểu dữ liệu của field được chọn
   */
  getFieldDataType(fieldValue: string): string | null {
    const field = this.fieldOptions.find((f) => f.value === fieldValue);
    return field?.dataType?.toUpperCase() ?? null;
  }

  /**
   * Check xem field có phải kiểu số không
   * Hỗ trợ: NUMBER, INT, DECIMAL, FLOAT
   */
  isNumberField(fieldValue: string): boolean {
    const dataType = this.getFieldDataType(fieldValue);
    if (!dataType) {
      return false;
    }
    return (
      dataType.includes('NUMBER') ||
      dataType.includes('INT') ||
      dataType.includes('DECIMAL') ||
      dataType.includes('FLOAT')
    );
  }

  /**
   * Check xem field có phải kiểu ngày tháng không
   * Hỗ trợ: DATE, TIMESTAMP
   */
  isDateField(fieldValue: string): boolean {
    const dataType = this.getFieldDataType(fieldValue);
    if (!dataType) {
      return false;
    }
    return dataType.includes('DATE') || dataType.includes('TIMESTAMP');
  }

  /**
   * Check xem field có phải kiểu boolean không
   * Hỗ trợ: BOOLEAN, BOOL
   */
  isBooleanField(fieldValue: string): boolean {
    const dataType = this.getFieldDataType(fieldValue);
    if (!dataType) {
      return false;
    }
    return dataType.includes('BOOLEAN') || dataType.includes('BOOL');
  }

  /**
   * Emit giá trị JSON string
   */
  /** Rule cũ lưu cột bảng không có -> xoá trống để validate bắt buộc chặn Lưu, không gửi cột sai về BE */
  private clearUnknownFields(): void {
    // Chưa có form hoặc chưa tải xong danh sách cột -> chưa đủ căn cứ để xoá
    if (!this.form || this.fieldOptions.length === 0) {
      return;
    }
    const known = new Set(this.fieldOptions.map((f) => f.value));
    this.rules.controls.forEach((condition) => {
      const fieldControl = condition.get('field');
      if (fieldControl?.value && !known.has(fieldControl.value)) {
        fieldControl.setValue(null);
        fieldControl.markAsDirty();
        fieldControl.markAsTouched();
      }
    });
  }

  /**
   * Emit giá trị JSON string
   */
  private emitValue(): void {
    if (!this.form.valid) {
      this.onChange('');
      return;
    }

    try {
      const ruleStructure = this.buildRuleStructure();
      const jsonString = JSON.stringify(ruleStructure, null, 2);
      this.onChange(jsonString);
      this.onTouched();
    } catch (error) {
      // Không emit nếu build rule fail (không expect, nhưng xử lý an toàn)
      console.error('Failed to emit rule structure:', error);
      this.onChange('');
    }
  }

  /**
   * Build RuleJsonStructure từ form
   */
  private buildRuleStructure(): RuleJsonStructure {
    const formValue = this.form.value;

    const rules: RuleCondition[] = formValue.rules.map(
      (rule: { field: string; operator: RuleOperator; value: string | number | Date }) => {
        const condition: RuleCondition = {
          field: rule.field,
          operator: rule.operator,
          value: this.parseValue(rule.value, rule.operator),
        };
        return condition;
      },
    );

    return {
      combinator: formValue.combinator as Combinator,
      rules: rules,
    };
  }

  /**
   * Parse value dựa theo operator và dataType
   * - Xử lý khoảng trắng: trim() để phát hiện input rỗng trước khi parse số
   * - Number("   ") = 0 → phải trim() trước để phát hiện empty string
   * - Dynamic variable ${...} được giữ nguyên
   */
  private parseValue(value: string | number | Date | null | undefined, operator: RuleOperator): string | number | null {
    // Toán tử không cần value (AP_DOMAIN DP_RULE_OPERATOR_NO_VALUE: isNull, isNotNull, inPermittedWarehouse...)
    if (!this.needsValue(operator)) {
      return null;
    }

    // inUserScope: luôn là chuỗi TÊN_VIEW.CỘT, không ép sang số
    if (this.isReferenceOperator(operator)) {
      return typeof value === 'string' && value.trim() !== '' ? value.trim() : null;
    }

    // Ô chọn ngày -> yyyy-MM-dd (BE gắn valueType=date theo kiểu cột)
    if (value instanceof Date) {
      return this.toIsoDate(value);
    }

    // List operators (in, notIn, intree) - giữ nguyên chuỗi CSV hoặc array
    if (this.isListOperator(operator)) {
      return value ?? null;
    }

    if (typeof value === 'string') {
      return this.parseStringValue(value);
    }

    // Số (type number) - giữ nguyên
    if (typeof value === 'number' && !Number.isNaN(value)) {
      return value;
    }

    // Kiểu không rõ → return null an toàn
    return null;
  }

  private parseStringValue(value: string): string | number | null {
    // Dynamic variables - giữ nguyên
    if (value.startsWith('${') && value.endsWith('}')) {
      return value;
    }

    // Xử lý string: trim() trước, check empty, rồi parse số
    const trimmed = value.trim();
    // Empty string sau trim → return null để backend validate bắt buộc
    if (trimmed === '') {
      return null;
    }
    // Cố gắng parse sang number
    const numValue = Number(trimmed);
    if (!Number.isNaN(numValue)) {
      return numValue;
    }
    // Không parse được → giữ nguyên string
    return trimmed;
  }

  // ========== ControlValueAccessor Implementation ==========

  writeValue(value: string): void {
    if (!value) {
      this.initForm();
      return;
    }

    try {
      const parsed: RuleJsonStructure = JSON.parse(value);
      this.populateForm(parsed);
    } catch (error) {
      console.error('Invalid JSON structure:', error);
      this.initForm();
    }
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  // Chữ ký do ControlValueAccessor quy định — không tách được thành 2 hàm
  setDisabledState(isDisabled: boolean): void {
    if (isDisabled) { // NOSONAR typescript:S2301
      this.form.disable();
    } else {
      this.form.enable();
    }
  }

  /**
   * Reset form về trạng thái ban đầu (combinator=and, rules=[])
   * Gọi khi entity thay đổi để xóa điều kiện của bảng cũ
   */
  reset(): void {
    this.rules.clear();
    this.form.patchValue({ combinator: 'and' });
    this.emitValue();
  }

  /**
   * Public method để parent component gọi khi entity thay đổi
   */
  resetQueryBuilder(): void {
    this.reset();
  }

  /**
   * Populate form từ JSON structure
   */
  private populateForm(structure: RuleJsonStructure): void {
    this.form.patchValue({
      combinator: structure.combinator,
    });

    this.rules.clear();

    if (structure.rules && Array.isArray(structure.rules)) {
      structure.rules.forEach((rule: RuleCondition | RuleGroup) => {
        // MVP: chỉ hỗ trợ flat conditions, chưa hỗ trợ nested groups
        if (!this.isRuleGroup(rule)) {
          // Rule ngày BE lưu valueType=date + chuỗi yyyy-MM-dd -> đổi về Date cho ô chọn ngày
          const isDateValue = rule.valueType === 'date' && typeof rule.value === 'string' && ISO_DATE.test(rule.value);
          const conditionGroup = this.fb.group({
            field: [rule.field, Validators.required],
            operator: [rule.operator, Validators.required],
            value: [isDateValue ? this.fromIsoDate(rule.value as string) : rule.value],
          });
          this.watchField(conditionGroup);
          this.rules.push(conditionGroup);
        }
      });
    }
    this.clearUnknownFields();
  }

  /**
   * Check xem rule có phải là group không
   */
  private isRuleGroup(rule: RuleCondition | RuleGroup): rule is RuleGroup {
    return rule && typeof rule === 'object' && 'combinator' in rule && 'rules' in rule;
  }
}
