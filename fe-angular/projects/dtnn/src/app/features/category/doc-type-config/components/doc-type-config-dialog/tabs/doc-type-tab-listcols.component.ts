import { type CdkDragDrop, CdkDrag, CdkDragPreview, CdkDropList } from '@angular/cdk/drag-drop';
import { CdkScrollable } from '@angular/cdk/scrolling';
import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CmmCheckboxComponent, CmmInputText } from '@cdtnn-core/ui';
import { ActionIconButtonComponent } from '@components/action-icon-button/action-icon-button.component';
import { ConfigSelectComponent } from '@components/config-select/config-select.component';
import { ReorderControlsComponent } from '@components/reorder-controls/reorder-controls.component';
import { ReorderPreviewComponent } from '@components/reorder-preview/reorder-preview.component';
import { TruncatedTextComponent } from '@components/truncated-text/truncated-text.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { findOption, translateOptions } from '@utils/option-label';
import { FILTER_OP_OPTIONS, LIST_COL_CLICK_ACTION_OPTIONS } from '../../../../doc-type/constants/doc-type.const';
import type { DocTypeListCol } from '../../../../doc-type/dto/doc-type.dto';
import { DocTypeConfigDraftStore, type FieldKeyOption } from '../../../store/doc-type-config-draft.store';

@Component({
  selector: 'cdtnn-doc-type-tab-listcols',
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
  templateUrl: './doc-type-tab-listcols.component.html',
  styleUrl: './doc-type-tab-listcols.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocTypeTabListColsComponent {
  private readonly store = inject(DocTypeConfigDraftStore);
  private readonly translate = inject(TranslateService);

  readonly draft = this.store.getDraft;
  readonly isView = this.store.isView;
  readonly clickActionOptions = LIST_COL_CLICK_ACTION_OPTIONS;
  readonly filterOpOptions = FILTER_OP_OPTIONS;
  readonly clickActionSelectOptions = translateOptions(this.translate, LIST_COL_CLICK_ACTION_OPTIONS);
  readonly filterOpSelectOptions = translateOptions(this.translate, FILTER_OP_OPTIONS);
  readonly listColCount = computed(() => this.draft().listCols?.length ?? 0);

  /** Chế độ Xem — nhãn của lựa chọn hiện tại (không qua `<select disabled>`). */
  optionLabel(options: readonly { value: unknown; label: string }[], value: unknown): string {
    const found = findOption(options, value);
    return found ? this.translate.instant(found.label) : '—';
  }

  readonly pickerValue = signal('');

  defaultCount(): number {
    return (this.draft().listCols || []).filter((c) => !!c.isDefault).length;
  }

  freeOptions(): FieldKeyOption[] {
    const used = new Set((this.draft().listCols || []).map((c) => c.fieldKey));
    return this.store.listColKeyOptions().filter((f) => !used.has(f.value));
  }

  isHeaderKey(fieldKey: string): boolean {
    return this.store.fieldMeta(fieldKey)?.storage === 'HEADER';
  }

  add(): void {
    const key = this.pickerValue();
    if (!key) {
      return;
    }
    this.store.addListCol(key);
    this.pickerValue.set('');
  }

  update(index: number, patch: Partial<DocTypeListCol>): void {
    this.store.updateListCol(index, patch);
  }

  moveUp(index: number): void {
    this.store.moveListCol(index, -1);
  }

  moveDown(index: number): void {
    this.store.moveListCol(index, 1);
  }

  /** Thả chuột sau khi kéo — cùng điểm vào `store.reorder` với ↑ ↓. */
  onDrop(event: CdkDragDrop<unknown>): void {
    this.store.reorder('listCols', event.previousIndex, event.currentIndex);
  }

  remove(index: number): void {
    this.store.removeListCol(index);
  }
}
