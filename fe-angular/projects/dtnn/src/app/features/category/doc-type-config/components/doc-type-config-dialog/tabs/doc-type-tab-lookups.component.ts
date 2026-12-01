import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { CmmInputText } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import { FILL_MODE_OPTIONS, LOOKUP_MAP_TRANSFORM_OPTIONS, ON_EDIT_MODE_OPTIONS } from '../../../../doc-type/constants/doc-type.const';
import type { DocTypeLookup, DocTypeLookupMap } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-lookups',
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
  templateUrl: './doc-type-tab-lookups.component.html',
  styleUrl: './doc-type-tab-lookups.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabLookupsComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly onEditModeOptions = ON_EDIT_MODE_OPTIONS;
  readonly fillModeOptions = FILL_MODE_OPTIONS;
  readonly onEditModeSelectOptions = translateOptions(this.translate, ON_EDIT_MODE_OPTIONS);
  readonly fillModeSelectOptions = translateOptions(this.translate, FILL_MODE_OPTIONS);
  readonly transformOptions = LOOKUP_MAP_TRANSFORM_OPTIONS;
  readonly transformSelectOptions = translateOptions(this.translate, LOOKUP_MAP_TRANSFORM_OPTIONS);

  /** Khoá của chính chứng từ, dạng `KHOÁ — Nhãn` (tìm được bằng cả mã lẫn tên). */
  keyOptions(): { value: string; label: string }[] {
    return this.store.ownFieldKeyOptions();
  }

  endpointOptions(): { value: string; label: string }[] {
    return this.store.getEndpointOptions();
  }

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  add(): void {
    this.store.addLookup();
  }

  update(index: number, patch: Partial<DocTypeLookup>): void {
    this.store.updateLookup(index, patch);
  }

  remove(index: number): void {
    this.store.removeLookup(index);
  }

  addMap(lookupIndex: number): void {
    this.store.addLookupMap(lookupIndex);
  }

  updateMap(lookupIndex: number, mapIndex: number, patch: Partial<DocTypeLookupMap>): void {
    this.store.updateLookupMap(lookupIndex, mapIndex, patch);
  }

  removeMap(lookupIndex: number, mapIndex: number): void {
    this.store.removeLookupMap(lookupIndex, mapIndex);
  }
}
