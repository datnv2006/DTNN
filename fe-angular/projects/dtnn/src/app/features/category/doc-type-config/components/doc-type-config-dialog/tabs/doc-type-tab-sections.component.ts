import { type CdkDragDrop, CdkDrag, CdkDragPreview, CdkDropList } from '@angular/cdk/drag-drop';
import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CmmCheckboxComponent, CmmInputText, DIALOG_ICON_ENUM, ToastService } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ReorderControlsComponent } from '@components/reorder-controls/reorder-controls.component';
import { ReorderPreviewComponent } from '@components/reorder-preview/reorder-preview.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import { COL_COUNT_OPTIONS, SECTION_PRESET_CODES } from '../../../../doc-type/constants/doc-type.const';
import type { DocTypeSection } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-sections',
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
  templateUrl: './doc-type-tab-sections.component.html',
  styleUrl: './doc-type-tab-sections.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabSectionsComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly colCountOptions = COL_COUNT_OPTIONS;
  readonly colCountSelectOptions = translateOptions(this.translate, COL_COUNT_OPTIONS);
  readonly sectionCount = computed(() => this.draft().sections?.length ?? 0);

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  /** Khối trộn trường + nhiều lưới (29/10): đếm cả hai. */
  contentOf(section: DocTypeSection): { fields: number; grids: number } {
    return this.store.sectionContent(section.sectionCode);
  }

  /** 7 mã khối gợi ý, ẩn mã đã dùng trong chứng từ này (§4.3). */
  readonly presetOptions = computed(() => {
    const used = new Set((this.draft().sections || []).map((s) => s.sectionCode.toUpperCase()));
    return SECTION_PRESET_CODES.filter((code) => !used.has(code)).map((code) => ({
      value: code,
      label: `${code} — ${this.translate.instant('docType.sectionPreset.' + code)}`,
    }));
  });

  readonly presetValue = signal('');

  /** Thêm khối theo mã gợi ý: mã + tên lấy từ danh sách gợi ý, mặc định Khối trường · 2 cột · không thu gọn · mở sẵn. */
  addPreset(): void {
    const code = this.presetValue();
    if (!code) {
      return;
    }
    this.addSection(code, this.translate.instant('docType.sectionPreset.' + code));
    this.presetValue.set('');
  }

  /** Khối trống: mã `SEC{n}` (chưa dùng), tên "Khối mới". */
  addBlank(): void {
    let n = (this.draft().sections || []).length + 1;
    while (this.store.isSectionCodeTaken(`SEC${n}`)) {
      n++;
    }
    this.addSection(`SEC${n}`, this.translate.instant('docType.sections.newSection'));
  }

  private addSection(sectionCode: string, name: string): void {
    this.store.addSection({
      sectionCode,
      name,
      kind: 'FIELDS',
      colCount: 2,
      collapsible: 0,
      defaultOpen: 1,
      status: 1,
    });
  }

  update(index: number, patch: Partial<DocTypeSection>): void {
    this.store.updateSection(index, patch);
  }

  /**
   * Sửa trực tiếp Mã khối: không để trống, không trùng khối khác trong chứng từ (UNIQUE). Sai thì báo và trả ô
   * về mã cũ; đúng thì trường đang gán khối này đi theo mã mới.
   */
  renameCode(index: number, input: HTMLInputElement): void {
    const current = this.draft().sections?.[index]?.sectionCode ?? '';
    const next = input.value.trim();
    if (next === current) {
      input.value = current;
      return;
    }
    if (!next) {
      input.value = current;
      return;
    }
    if (this.store.isSectionCodeTaken(next, index)) {
      input.value = current;
      this.toastService.error(this.translate.instant('docType.validation.duplicateSectionCode', { key: next }));
      return;
    }
    this.store.renameSection(index, next);
  }

  moveUp(index: number): void {
    this.store.moveSection(index, -1);
  }

  moveDown(index: number): void {
    this.store.moveSection(index, 1);
  }

  /** Thả chuột sau khi kéo — cùng điểm vào `store.reorder` với ↑ ↓. */
  onDrop(event: CdkDragDrop<unknown>): void {
    this.store.reorder('sections', event.previousIndex, event.currentIndex);
  }

  remove(index: number): void {
    const section = this.draft().sections?.[index];
    if (!section) {
      return;
    }
    const content = this.contentOf(section);
    const count = content.fields + content.grids;
    if (count === 0) {
      this.store.removeSection(index);
      return;
    }
    this.feedback.confirm({
      titleKey: 'docType.confirm.removeSectionTitle',
      descriptionKey: this.translate.instant('docType.confirm.removeSection', {
        name: section.name || section.sectionCode,
        count,
      }),
      iconType: DIALOG_ICON_ENUM.DELETE,
      btnConfirmLabel: 'common.delete',
      onConfirm: () => this.store.removeSection(index),
    });
  }
}
