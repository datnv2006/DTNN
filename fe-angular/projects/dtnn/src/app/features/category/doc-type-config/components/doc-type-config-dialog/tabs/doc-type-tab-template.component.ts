import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { CmmInputText, ToastService } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import {
  OUTPUT_FORMAT_OPTIONS,
  TEMPLATE_ENGINE_OPTIONS,
  TEMPLATE_SYSTEM_KEYS,
  TEMPLATE_SOURCE_KIND_OPTIONS,
  TRANSFORM_OPTIONS,
} from '../../../../doc-type/constants/doc-type.const';
import type { DocTemplateField, DocType } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../../../../doc-type/services/doc-type.service';
import { DocTypeConfigDraftStore, type FieldKeyOption } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-template',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    CdkScrollable,
    ConfigSelectComponent,
    ActionIconButtonComponent,
    TruncatedTextComponent,
    CmmInputText,
  ],
  templateUrl: './doc-type-tab-template.component.html',
  styleUrl: './doc-type-tab-template.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabTemplateComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly docTypeService = inject(DocTypeService);

  /** Đang đọc tệp mẫu trên MinIO. */
  readonly scanning = signal(false);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly templateEngineOptions = TEMPLATE_ENGINE_OPTIONS;
  readonly outputFormatOptions = OUTPUT_FORMAT_OPTIONS;
  readonly templateSourceKindOptions = TEMPLATE_SOURCE_KIND_OPTIONS;
  readonly transformOptions = TRANSFORM_OPTIONS;
  readonly templateSourceKindSelectOptions = translateOptions(this.translate, TEMPLATE_SOURCE_KIND_OPTIONS);
  readonly transformSelectOptions = translateOptions(this.translate, TRANSFORM_OPTIONS);

  keyOptions(): Pick<FieldKeyOption, 'value' | 'label'>[] {
    // Mẫu in có thể đọc cả khoá HEADER/SIGNATURE/SYSTEM không nằm trên form chứng từ: mọi khoá Từ điển + DOC_NO · DOC_DATE
    // · SIGNER_NAME (§4.8) nếu Từ điển chưa khai.
    const dictionary = this.store.getFieldKeyOptions().map((field) => ({ value: field.value, label: field.label }));
    const have = new Set(dictionary.map((option) => option.value));
    const extras = TEMPLATE_SYSTEM_KEYS.filter((key) => !have.has(key)).map((key) => ({
      value: key,
      label: `${key} — ${this.translate.instant('docType.templateSystemKey.' + key)}`,
    }));
    return [...dictionary, ...extras];
  }

  gridOptions(): Array<{ value: string; label: string }> {
    return (this.draft().grids || []).map((g) => ({ value: g.gridKey, label: g.gridKey }));
  }

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  patchHeader(patch: Partial<DocType>): void {
    this.store.patchHeader(patch);
  }

  add(): void {
    this.store.addTemplateField();
  }

  update(index: number, patch: Partial<DocTemplateField>): void {
    this.store.updateTemplateField(index, patch);
  }

  remove(index: number): void {
    this.store.removeTemplateField(index);
  }

  /** "Quét placeholder": đọc tệp `.docx` trên MinIO lấy các `${…}`, thêm dòng cho placeholder chưa có ánh xạ (§4.8). */
  scan(): void {
    const path = this.draft().templatePath?.trim();
    if (!path) {
      this.toastService.error(this.translate.instant('docType.template.needPathFirst'));
      return;
    }
    if (this.scanning()) {
      return;
    }
    this.scanning.set(true);
    this.docTypeService.scanTemplatePlaceholders(path).subscribe({
      next: (placeholders: string[]) => {
        this.scanning.set(false);
        const added = this.store.addScannedPlaceholders(placeholders ?? []);
        if (added > 0) {
          this.toastService.success(this.translate.instant('docType.template.scanAdded', { count: added }));
        } else {
          this.toastService.info(this.translate.instant('docType.template.scanNothing'));
        }
      },
      // AppInterceptor hiện lỗi backend (không có tệp, không phải .docx…); bảng ánh xạ giữ nguyên.
      error: () => this.scanning.set(false),
    });
  }
}
