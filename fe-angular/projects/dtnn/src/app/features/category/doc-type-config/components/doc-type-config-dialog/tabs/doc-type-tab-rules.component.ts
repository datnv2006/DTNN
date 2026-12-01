import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { CmmInputText } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import {
  COMPARE_OP_OPTIONS,
  RULE_KIND_OPTIONS,
  RULE_KINDS_WITH_PARAM,
  SEVERITY_OPTIONS,
} from '../../../../doc-type/constants/doc-type.const';
import type { DocFieldRule } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore, ruleTarget } from '../../../store/doc-type-config-draft.store';
import { DocTypeApprovalPolicyEditorComponent } from './doc-type-approval-policy-editor.component';

@Component({
  selector: 'cdtnn-doc-type-tab-rules',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CdkScrollable,
    ConfigSelectComponent,
    ActionIconButtonComponent,
    TruncatedTextComponent,
    CmmInputText,
    DocTypeApprovalPolicyEditorComponent,
  ],
  templateUrl: './doc-type-tab-rules.component.html',
  styleUrl: './doc-type-tab-rules.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabRulesComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly ruleKindOptions = RULE_KIND_OPTIONS;
  readonly compareOpOptions = COMPARE_OP_OPTIONS;
  readonly severityOptions = SEVERITY_OPTIONS;
  readonly ruleKindSelectOptions = translateOptions(this.translate, RULE_KIND_OPTIONS);
  readonly severitySelectOptions = translateOptions(this.translate, SEVERITY_OPTIONS);

  /** Khoá hệ thống đang dùng trong chứng từ (trường đầu form + cột lưới). */
  readonly systemKeys = computed(() => this.store.ownFieldKeys().filter((key) => this.store.isSystemKey(key)));

  /** Khoá hệ thống còn thiếu luật Bắt buộc nhập (chứng từ cũ chưa được seed). */
  readonly missingSystemKeys = this.store.systemKeysMissingRequiredRule;

  /** Luật Bắt buộc nhập của khoá hệ thống: không đổi loại, không đổi trường, không xoá (§4.6). */
  isLocked(rule: DocFieldRule): boolean {
    return this.store.isLockedRule(rule);
  }

  addSystemRules(): void {
    this.store.ensureSystemKeyRules();
  }

  /** Khoá của chính chứng từ, dạng `KHOÁ — Nhãn` (tìm được bằng cả mã lẫn tên). */
  keyOptions(): { value: string; label: string }[] {
    return this.store.ownFieldKeyOptions();
  }

  targetOptions(): { value: string; label: string }[] {
    return this.store.ruleTargetOptions();
  }

  targetValue(rule: DocFieldRule): string {
    return ruleTarget(rule.fieldKey, rule.gridKey);
  }

  changeTarget(index: number, value: string | null | undefined): void {
    if (!value) {
      return;
    }
    const [grid, field] = value.split('::');
    this.update(index, { fieldKey: field ?? grid, gridKey: field ? grid : null });
  }

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  needsParam(rule: DocFieldRule): boolean {
    return RULE_KINDS_WITH_PARAM.has(rule.ruleKind);
  }

  isActionPolicy(rule: DocFieldRule): boolean {
    return rule.ruleKind === 'ACTION_POLICY';
  }

  needsCompare(rule: DocFieldRule): boolean {
    return rule.ruleKind === 'COMPARE';
  }

  add(): void {
    this.store.addRule();
  }

  update(index: number, patch: Partial<DocFieldRule>): void {
    this.store.updateRule(index, patch);
  }

  /**
   * Đổi Loại luật: 3 ô Tham số / Toán tử / So với trường chỉ giữ giá trị với loại dùng chúng, loại khác thì
   * xoá — không để sót giá trị cũ của loại trước gửi lên backend. Luật COMPARE mới mặc định toán tử `≥`,
   * và giá trị đó được GHI vào luật (không chỉ hiện ra trên ô chọn).
   */
  onKindChange(index: number, kind: string | null = 'REQUIRED'): void {
    const next = kind === null || kind === '' ? 'REQUIRED' : kind;
    const rule = this.draft().rules?.[index];
    const compare = next === 'COMPARE';
    this.store.updateRule(index, {
      ruleKind: next,
      ruleParam: RULE_KINDS_WITH_PARAM.has(next) || next === 'ACTION_POLICY' ? (rule?.ruleParam ?? null) : null,
      compareOp: compare ? rule?.compareOp || 'GTE' : null,
      compareField: compare ? (rule?.compareField ?? null) : null,
    });
  }

  remove(index: number): void {
    this.store.removeRule(index);
  }
}
