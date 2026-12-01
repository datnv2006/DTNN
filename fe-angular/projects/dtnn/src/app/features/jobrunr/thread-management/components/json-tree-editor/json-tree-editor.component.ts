import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  computed,
  ElementRef,
  forwardRef,
  Input,
  inject,
  signal,
  ViewChild,
} from '@angular/core';
import { ControlValueAccessor, FormsModule, NG_VALUE_ACCESSOR } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmInputText,
  CmmTextareaDirective,
  CmmTooltipDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

export interface JsonNodeEntry {
  key: string;
  value: unknown;
  type: 'string' | 'number' | 'boolean' | 'object' | 'array' | 'null';
  isEditing?: boolean;
}

@Component({
  selector: 'cdtnn-json-tree-editor',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmInputText,
    CmmTextareaDirective,
    CmmTooltipDirective,
  ],
  templateUrl: './json-tree-editor.component.html',
  styleUrl: './json-tree-editor.component.scss',
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => JsonTreeEditorComponent),
      multi: true,
    },
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JsonTreeEditorComponent implements ControlValueAccessor {
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly translate = inject(TranslateService);

  @Input() rootName = 'params';
  @Input() readonly = false;

  @ViewChild('keyInputRef') keyInputRef?: ElementRef<HTMLInputElement>;

  readonly isExpanded = signal(true);
  readonly showAddKeyDialog = signal(false);
  readonly newKeyName = signal('');
  readonly rawMode = signal(false);
  readonly copied = signal(false);
  readonly copyTooltip = computed(() =>
    this.copied()
      ? this.translate.instant('threadManagement.jsonEditor.copied')
      : this.translate.instant('threadManagement.jsonEditor.copyToClipboard'),
  );

  // Internal data representation
  dataObject: Record<string, unknown> = {};
  rawJsonString = '{}';

  // Subtree expansion map for nested objects
  readonly subtreeExpanded = signal<Record<string, boolean>>({});

  // Active key being edited
  readonly editingKey = signal<string | null>(null);
  readonly editValueInput = signal<string>('');

  private onChange: (value: string) => void = () => {
    /* noop: ghi đè thật trong registerOnChange() */
  };
  private onTouched: () => void = () => {
    /* noop: ghi đè thật trong registerOnTouched() */
  };

  writeValue(value: unknown): void {
    if (typeof value === 'string') {
      this.rawJsonString = value?.trim() ? value : '{}';
      try {
        const parsed = JSON.parse(this.rawJsonString);
        this.dataObject = typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed) ? parsed : {};
      } catch {
        this.dataObject = {};
      }
    } else if (typeof value === 'object' && value !== null && !Array.isArray(value)) {
      this.dataObject = { ...(value as Record<string, unknown>) };
      this.rawJsonString = JSON.stringify(this.dataObject, null, 2);
    } else {
      this.dataObject = {};
      this.rawJsonString = '{}';
    }
    this.cdr.markForCheck();
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState?(isDisabled: boolean): void {
    this.readonly = isDisabled;
    this.cdr.markForCheck();
  }

  get entries(): JsonNodeEntry[] {
    return Object.entries(this.dataObject).map(([key, value]) => ({
      key,
      value,
      type: this.detectType(value),
    }));
  }

  get itemCount(): number {
    return Object.keys(this.dataObject).length;
  }

  get itemText(): string {
    const key = this.itemCount === 1 ? 'threadManagement.jsonEditor.item' : 'threadManagement.jsonEditor.items';
    return `${this.itemCount} ${this.translate.instant(key)}`;
  }

  detectType(val: unknown): 'string' | 'number' | 'boolean' | 'object' | 'array' | 'null' {
    if (val === null) {
      return 'null';
    }
    if (Array.isArray(val)) {
      return 'array';
    }
    const t = typeof val;
    if (t === 'string') {
      return 'string';
    }
    if (t === 'number') {
      return 'number';
    }
    if (t === 'boolean') {
      return 'boolean';
    }
    if (t === 'object') {
      return 'object';
    }
    return 'string';
  }

  toggleExpand(): void {
    this.isExpanded.update((v) => !v);
  }

  toggleSubtree(key: string): void {
    this.subtreeExpanded.update((map) => ({
      ...map,
      [key]: !map[key],
    }));
  }

  isSubtreeOpen(key: string): boolean {
    return !!this.subtreeExpanded()[key];
  }

  openAddKeyPopup(event?: Event): void {
    if (this.readonly) {
      return;
    }
    if (event) {
      event.stopPropagation();
    }
    this.newKeyName.set('');
    this.showAddKeyDialog.set(true);
    setTimeout(() => {
      this.keyInputRef?.nativeElement?.focus();
    }, 50);
  }

  closeAddKeyPopup(): void {
    this.showAddKeyDialog.set(false);
    this.newKeyName.set('');
  }

  confirmAddKey(): void {
    const key = this.newKeyName().trim();
    if (!key) {
      this.keyInputRef?.nativeElement?.focus();
      return;
    }

    if (!Object.hasOwn(this.dataObject, key)) {
      this.dataObject = {
        ...this.dataObject,
        [key]: null,
      };
      this.isExpanded.set(true);
      this.emitChanges();
    }
    this.closeAddKeyPopup();
  }

  removeKey(key: string, event?: Event): void {
    if (this.readonly) {
      return;
    }
    if (event) {
      event.stopPropagation();
    }
    const next = { ...this.dataObject };
    delete next[key];
    this.dataObject = next;
    this.emitChanges();
  }

  startEditValue(key: string, currentValue: unknown): void {
    if (this.readonly) {
      return;
    }
    this.editingKey.set(key);
    this.editValueInput.set(this.toEditText(currentValue));
  }

  /** Chuyển giá trị JSON thành chuỗi hiển thị trong ô sửa; object/array giữ dạng JSON. */
  private toEditText(value: unknown): string {
    if (value === null || value === undefined) {
      return '';
    }
    if (typeof value === 'string') {
      return value;
    }
    if (typeof value === 'number' || typeof value === 'boolean') {
      return String(value);
    }
    return JSON.stringify(value) ?? '';
  }

  saveEditValue(key: string): void {
    if (this.editingKey() !== key) {
      return;
    }
    const rawVal = this.editValueInput().trim();

    let parsedVal: unknown = rawVal;
    if (rawVal === 'true') {
      parsedVal = true;
    } else if (rawVal === 'false') {
      parsedVal = false;
    } else if (rawVal === 'null') {
      parsedVal = null;
    } else if (!Number.isNaN(Number(rawVal)) && rawVal !== '') {
      parsedVal = Number(rawVal);
    } else {
      try {
        if ((rawVal.startsWith('{') && rawVal.endsWith('}')) || (rawVal.startsWith('[') && rawVal.endsWith(']'))) {
          parsedVal = JSON.parse(rawVal);
        }
      } catch {
        parsedVal = rawVal;
      }
    }

    this.dataObject = {
      ...this.dataObject,
      [key]: parsedVal,
    };
    this.editingKey.set(null);
    this.emitChanges();
  }

  cancelEditValue(): void {
    this.editingKey.set(null);
  }

  copyToClipboard(event?: Event): void {
    if (event) {
      event.stopPropagation();
    }
    const str = JSON.stringify(this.dataObject, null, 2);
    if (navigator?.clipboard) {
      navigator.clipboard.writeText(str).then(() => {
        this.copied.set(true);
        this.cdr.markForCheck();
        setTimeout(() => {
          this.copied.set(false);
          this.cdr.markForCheck();
        }, 1500);
      });
    }
  }

  toggleRawMode(): void {
    if (this.rawMode()) {
      try {
        const parsed = JSON.parse(this.rawJsonString);
        this.dataObject = typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed) ? parsed : {};
      } catch {
        // keep old data if invalid
      }
    } else {
      this.rawJsonString = JSON.stringify(this.dataObject, null, 2);
    }
    this.rawMode.update((v) => !v);
    this.emitChanges();
  }

  onRawStringChange(value: string): void {
    this.rawJsonString = value;
    try {
      const parsed = JSON.parse(value);
      if (typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed)) {
        this.dataObject = parsed;
        this.onChange(JSON.stringify(this.dataObject));
      }
    } catch {
      this.onChange(value);
    }
  }

  private emitChanges(): void {
    this.rawJsonString = JSON.stringify(this.dataObject, null, 2);
    this.onChange(JSON.stringify(this.dataObject));
    this.onTouched();
    this.cdr.markForCheck();
  }
}
