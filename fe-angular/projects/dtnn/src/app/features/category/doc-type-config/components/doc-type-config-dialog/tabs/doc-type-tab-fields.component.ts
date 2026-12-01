import { CdkDrag, type CdkDragDrop, CdkDragPreview, CdkDropList } from '@angular/cdk/drag-drop';
import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule, Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { CmmCheckboxComponent, CmmInputText, DIALOG_ICON_ENUM } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReorderControlsComponent } from '@components/reorder-controls/reorder-controls.component';
import { ReorderPreviewComponent } from '@components/reorder-preview/reorder-preview.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import { DialogService } from 'primeng/dynamicdialog';
import { SOURCE_KIND_OPTIONS } from '../../../../doc-field-key/constants/doc-field-key.const';
import type { DocFieldKeyDto } from '../../../../doc-field-key/dto/doc-field-key.dto';
import { DocFieldKeyService } from '../../../../doc-field-key/services/doc-field-key.service';
import { WIDGET_OPTIONS } from '../../../../doc-type/constants/doc-type.const';
import type { DocTypeField, DocTypeFieldParam } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore, type FieldKeyOption } from '../../../store/doc-type-config-draft.store';
import {
  DocFieldExpressionDialogComponent,
  type DocFieldExpressionDialogResult,
  type DocFieldExpressionKind,
} from '../../doc-field-expression-dialog/doc-field-expression-dialog.component';

@Component({
  selector: 'cdtnn-doc-type-tab-fields',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CdkDropList,
    CdkDrag,
    CdkDragPreview,
    CdkScrollable,
    ConfigSelectComponent,
    ActionIconButtonComponent,
    ReorderControlsComponent,
    ReorderPreviewComponent,
    TruncatedTextComponent,
    CmmInputText,
    CmmCheckboxComponent,
  ],
  templateUrl: './doc-type-tab-fields.component.html',
  styleUrl: './doc-type-tab-fields.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabFieldsComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);
  private readonly dialogService = inject(DialogService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly router = inject(Router);
  private readonly location = inject(Location);
  private readonly docFieldKeyService = inject(DocFieldKeyService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  /** Hằng chỉ là MẶC ĐỊNH khi AP_DOMAIN TYPE=FIELD_WIDGET chưa được seed (hoặc không tải được). */
  private readonly fallbackWidgetOptions = translateOptions(this.translate, WIDGET_OPTIONS);

  /**
   * Danh sách "Điều khiển": AP_DOMAIN TYPE=FIELD_WIDGET là nguồn chính — thêm giá trị mới ở Danh mục dùng chung là có
   * ngay, không sửa code. Server trả theo mã A→Z nên xếp lại cho quen mắt: các kiểu đã biết theo thứ tự cũ, kiểu mới
   * thêm đứng sau (A→Z).
   */
  readonly widgetSelectOptions = computed(() => {
    const configured = this.store.getWidgetOptions();
    if (!configured.length) {
      return this.fallbackWidgetOptions;
    }
    const known = WIDGET_OPTIONS.map((option) => option.value);
    const rank = (value: string): number => {
      const index = known.indexOf(value);
      return index < 0 ? known.length : index;
    };
    return [...configured].sort((a, b) => rank(a.value) - rank(b.value) || a.value.localeCompare(b.value));
  });

  /** Chế độ Xem — nhãn của kiểu ô; giá trị không còn trong danh mục (đã ngừng/xoá) thì hiện nguyên mã, không để trống. */
  widgetLabel(value: string | null | undefined): string {
    if (!value) {
      return '—';
    }
    return this.widgetSelectOptions().find((option) => option.value === value)?.label ?? value;
  }
  readonly fallbackSourceKindOptions = translateOptions(this.translate, SOURCE_KIND_OPTIONS);
  /** AP_DOMAIN TYPE=FIELD_SOURCE_KIND là nguồn chính; hằng FE là fallback khi danh mục chưa được seed. */
  readonly sourceKindOptions = this.store.getSourceKindOptions;
  readonly fieldCount = computed(() => this.draft().fields?.length ?? 0);

  /**
   * Danh sách của picker từng được dựng lại bằng `filter` ở mọi vòng change detection. Giữ nó trong
   * computed để chỉ tính lại khi danh sách trường đã chọn hoặc Từ điển trường thực sự thay đổi.
   */
  readonly freeFieldOptions = computed(() => {
    const used = new Set((this.draft().fields || []).map((field) => field.fieldKey));
    return this.store.getFieldKeyOptions().filter((field) => !used.has(field.value));
  });

  readonly sectionOptions = computed(() =>
    (this.draft().sections || [])
      .map((section) => ({ value: section.sectionCode, label: section.name || section.sectionCode })),
  );

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  readonly pickerValue = signal('');
  /**
   * Khoá của trường đang mở bảng tham số (chỉ 1 tại một thời điểm, gọn giao diện). Theo KHOÁ chứ không
   * theo STT: đổi thứ tự (↑ ↓ / kéo-thả) thì bảng tham số đi theo đúng trường của nó.
   */
  readonly expandedParamKey = signal<string | null>(null);

  /** Khoá của các trường KHÁC, hiện `KHOÁ — Nhãn` (nhãn lấy từ Từ điển trường) để dễ nhận ra khi chọn/tìm. */
  dependsOnOptions(currentKey: string): Array<{ value: string; label: string }> {
    return (this.draft().fields || [])
      .filter((f) => f.fieldKey !== currentKey)
      .map((f) => ({ value: f.fieldKey, label: this.meta(f.fieldKey)?.label ?? f.fieldKey }));
  }

  meta(fieldKey: string): FieldKeyOption | undefined {
    return this.store.fieldMeta(fieldKey);
  }

  /** Cấu hình riêng trên chứng từ được ưu tiên; Từ điển trường chỉ là giá trị mặc định. */
  effectiveSourceKind(field: DocTypeField): string {
    return String(field.sourceKind || this.meta(field.fieldKey)?.sourceKind || '').trim();
  }

  effectiveSourceRef(field: DocTypeField): string {
    const meta = this.meta(field.fieldKey);
    return String(field.sourceRef || (!field.sourceKind || field.sourceKind === meta?.sourceKind ? meta?.sourceRef : '') || '').trim();
  }

  sourceOptions(): { value: string; label: string }[] {
    return this.sourceKindOptions().length ? this.sourceKindOptions() : this.fallbackSourceKindOptions;
  }

  changeSource(index: number, sourceKind: string | null | undefined): void {
    this.update(index, { sourceKind: sourceKind || null, sourceRef: null, params: [] });
  }

  sourceKindLabel(field: DocTypeField): string {
    const sourceKind = this.effectiveSourceKind(field);
    if (!sourceKind) {
      return this.translate.instant('docType.sourceKind.none');
    }
    const configured = findOption(this.sourceKindOptions(), sourceKind);
    const fallback = findOption(this.fallbackSourceKindOptions, sourceKind);
    return this.translate.instant(configured?.label || fallback?.label || sourceKind);
  }

  supportsSourceParams(field: DocTypeField): boolean {
    return ['API', 'SQL'].includes(this.effectiveSourceKind(field).toUpperCase());
  }

  isRequired(fieldKey: string): boolean {
    return this.store.isFieldRequired(fieldKey);
  }

  /** Khoá hệ thống: luật Bắt buộc nhập bị khoá, không bỏ tick được (§4.6). */
  isRequiredLocked(fieldKey: string): boolean {
    return this.store.isSystemKey(fieldKey);
  }

  setRequired(fieldKey: string, required: boolean): void {
    this.store.setFieldRequired(fieldKey, required);
  }

  toggleParams(fieldKey: string): void {
    this.expandedParamKey.set(this.expandedParamKey() === fieldKey ? null : fieldKey);
  }

  addField(): void {
    const key = this.pickerValue();
    if (!key) {
      return;
    }
    this.store.addField(key);
    this.pickerValue.set('');
  }

  update(index: number, patch: Partial<DocTypeField>): void {
    this.store.updateField(index, patch);
  }

  openExpressionBuilder(index: number, kind: DocFieldExpressionKind): void {
    const field = this.draft().fields?.[index];
    if (!field || this.isView()) {
      return;
    }
    const configuredFields = (this.draft().fields ?? []).map((item) => ({
      ...item,
      dataType: item.dataType || this.meta(item.fieldKey)?.dataType,
      sourceKind: item.sourceKind || this.meta(item.fieldKey)?.sourceKind || null,
      sourceRef: item.sourceRef || this.meta(item.fieldKey)?.sourceRef || null,
    }));
    const ref = this.dialogService.open(DocFieldExpressionDialogComponent, {
      header: this.translate.instant(`docType.expressionBuilder.title.${kind}`, { key: field.fieldKey }),
      width: 'min(1040px, 96vw)',
      modal: true,
      closable: true,
      dismissableMask: false,
      data: {
        kind,
        value: field[kind],
        currentFieldKey: field.fieldKey,
        fields: configuredFields,
        grids: this.draft().grids ?? [],
      },
    });
    ref?.onClose.subscribe((result?: DocFieldExpressionDialogResult) => {
      if (result?.saved) {
        this.update(index, { [kind]: result.value });
      }
    });
  }

  moveUp(index: number): void {
    this.store.moveField(index, -1);
  }

  moveDown(index: number): void {
    this.store.moveField(index, 1);
  }

  /** Thả chuột sau khi kéo — cùng điểm vào `store.reorder` với ↑ ↓. */
  onDrop(event: CdkDragDrop<unknown>): void {
    this.store.reorder('fields', event.previousIndex, event.currentIndex);
  }

  /** Mở màn Từ điển trường ở tab mới để khai khoá mới mà KHÔNG mất bản nháp đang sửa ở popup này. */
  openDictionary(): void {
    const tree = this.router.createUrlTree(['/category/doc-field-key']);
    window.open(this.location.prepareExternalUrl(this.router.serializeUrl(tree)), '_blank', 'noopener');
  }

  /** Nạp lại Từ điển trường sau khi khai khoá mới ở tab kia. */
  reloadDictionary(): void {
    this.docFieldKeyService.listActive().subscribe({
      next: (fieldKeys: DocFieldKeyDto[]) => this.store.reloadFieldKeys(fieldKeys),
      // AppInterceptor hiện lỗi backend; danh sách khoá đang dùng giữ nguyên.
      error: () => undefined,
    });
  }

  remove(index: number): void {
    const field = this.draft().fields?.[index];
    if (!field) {
      return;
    }
    // Luật, lấy dữ liệu ngoài, cột danh sách, phụ thuộc đang trỏ vào trường này bị gỡ theo — nói rõ trước khi xoá.
    const impact = this.store.fieldRemovalImpact(index);
    this.feedback.confirm({
      titleKey: 'docType.confirm.removeFieldTitle',
      descriptionKey: this.translate.instant(
        impact > 0 ? 'docType.confirm.removeFieldWithRefs' : 'docType.confirm.removeField',
        { key: field.fieldKey, count: impact },
      ),
      iconType: DIALOG_ICON_ENUM.DELETE,
      btnConfirmLabel: 'common.delete',
      onConfirm: () => this.store.removeField(index),
    });
  }

  addParam(fieldIndex: number): void {
    this.store.addFieldParam(fieldIndex);
  }

  updateParam(fieldIndex: number, paramIndex: number, patch: Partial<DocTypeFieldParam>): void {
    this.store.updateFieldParam(fieldIndex, paramIndex, patch);
  }

  removeParam(fieldIndex: number, paramIndex: number): void {
    this.store.removeFieldParam(fieldIndex, paramIndex);
  }
}
