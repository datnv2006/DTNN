import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core';
import {
  CdtnnFileUploadComponent,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CDTNNTableModule,
  type ColumnDefinition,
} from '@cdtnn-core/ui';

/** Một serial để chọn. `usedBy` có giá trị = đã dùng ở phiếu khác (số phiếu), không chọn được. */
export interface SerialItem {
  serialNo: string;
  usedBy?: string | null;
  /** Mã / tên hàng của serial — bộ chọn không hiển thị, màn gọi dùng khi ghi dòng lưới. */
  goodsCode?: string | null;
  goodsName?: string | null;
}

/** Một dòng kết quả nhập từ file đã được kiểm tra. */
export interface SerialImportRow {
  serialNo: string;
  goodsCode?: string | null;
  compartmentCode?: string | null;
  lotCode?: string | null;
}

/** Trạng thái của danh sách serial đang mở: chưa lưu · đã lưu (khoá) · đang sửa lại bản đã lưu. */
export type SerialPickerStatus = 'new' | 'saved' | 'editing';

type SerialTab = 'single' | 'file';

/**
 * Chọn serial xuất hàng theo phiếu (xuat-hang-theo-serial.md §2): hai thẻ **Nhập đơn lẻ** (tick từng serial) và **Nhập từ
 * file** (Excel), MỖI PHIẾU CHỈ DÙNG MỘT trong hai — đã chọn serial thì thẻ file bị khoá, đã nhập file thì thẻ đơn lẻ bị khoá.
 *
 * Thành phần chỉ lo giao diện và luật khoá; việc lấy danh sách serial, kiểm tra file, ghi dữ liệu do màn gọi làm qua
 * `inputs` / `outputs`. Serial không gõ tay (BR7).
 */
@Component({
  selector: 'dtnn-serial-picker',
  standalone: true,
  imports: [
    CdtnnFileUploadComponent,
    CmmButtonComponent,
    CmmCheckboxComponent,
    CDTNNTableModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="serial-picker">
      <header class="serial-picker__head">
        <span class="serial-picker__title">{{ title() }}</span>
        <span class="serial-picker__count">{{ selected().length }} / {{ capacity() }} SERIAL</span>
      </header>

      <div class="serial-picker__tabs" role="group">
        <cmm-button
          type="button"
          size="small"
          [outlined]="true"
          [severity]="tab() === 'single' ? 'primary' : 'secondary'"
          icon="pi pi-check-square"
          label="Nhập đơn lẻ"
          [disabled]="singleTabLocked()"
          [attr.aria-pressed]="tab() === 'single'"
          (onClick)="setTab('single')"
        ></cmm-button>
        <cmm-button
          type="button"
          size="small"
          [outlined]="true"
          [severity]="tab() === 'file' ? 'primary' : 'secondary'"
          icon="pi pi-file-excel"
          label="Nhập từ file"
          [disabled]="fileTabLocked()"
          [attr.aria-pressed]="tab() === 'file'"
          (onClick)="setTab('file')"
        ></cmm-button>
      </div>

      <div class="serial-picker__actions">
        @switch (status()) {
          @case ('saved') {
            <cmm-button type="button" label="Chỉnh sửa" icon="pi pi-pencil" size="small" (onClick)="edit.emit()" />
          }
          @case ('editing') {
            <cmm-button type="button" label="Hủy" severity="secondary" size="small" (onClick)="cancelEdit.emit()" />
            <cmm-button type="button" label="Lưu" icon="pi pi-save" size="small" [disabled]="!canSave()" (onClick)="save.emit()" />
          }
          @default {
            <cmm-button type="button" label="Lưu" icon="pi pi-save" size="small" [disabled]="!canSave()" (onClick)="save.emit()" />
          }
        }
      </div>

      @if (tab() === 'single') {
        <div class="serial-picker__single">
          <div class="serial-picker__toolbar">
            <span class="serial-picker__picked">{{ selected().length }} chọn / {{ capacity() }} serial</span>
            <label class="serial-picker__all">
              <cmm-checkbox
                [binary]="true"
                [value]="allSelected()"
                [disabled]="singleDisabled() || !required()"
                (valueChange)="toggleAll($event)"
              />
              Chọn đủ số lượng theo phiếu
            </label>
          </div>

          <div class="serial-picker__grid">
            <!-- track kèm trạng thái chọn: dựng lại ô khi đổi trạng thái, vì cmm-checkbox (ngModel bất đồng bộ) có thể ghi đè dấu tick bằng giá trị cũ -->
            @for (item of serials(); track item.serialNo + ':' + isSelected(item.serialNo)) {
              <label
                class="serial-picker__chip"
                [class.serial-picker__chip--on]="isSelected(item.serialNo)"
                [class.serial-picker__chip--off]="!canToggle(item)"
                [title]="item.usedBy ? 'Đã dùng ở phiếu ' + item.usedBy : ''"
              >
                <cmm-checkbox
                  [binary]="true"
                  [value]="isSelected(item.serialNo)"
                  [disabled]="!canToggle(item)"
                  (valueChange)="$event ? select(item.serialNo) : deselect(item.serialNo)"
                />
                <span>{{ item.serialNo }}</span>
              </label>
            } @empty {
              <p class="serial-picker__empty">Không có serial nào trong vị trí kho của phiếu.</p>
            }
          </div>
        </div>
      } @else {
        <div class="serial-picker__file">
          <div class="serial-picker__file-title">Nhập dữ liệu từ file</div>
          <cdtnn-file-upload
            accept=".xlsx,.xls"
            [maxFiles]="1"
            [showTemplate]="true"
            [disabled]="fileDisabled()"
            [files]="files()"
            (filesChange)="onFilesChange($event)"
            (templateDownload)="templateDownload.emit()"
          />

          @if (importError()) {
            <div class="serial-picker__error" role="alert">{{ importError() }}</div>
          }

          <div class="serial-picker__file-foot">
            <cmm-button type="button" label="Hủy" severity="secondary" size="small" [disabled]="files().length === 0 && !hasImport()" (onClick)="clearFile()" />
            <cmm-button
              type="button"
              label="Nhập dữ liệu"
              size="small"
              [loading]="importing()"
              [disabled]="files().length === 0 || hasImport() || importing()"
              (onClick)="runImport()"
            />
          </div>

          @if (hasImport()) {
            <div class="serial-picker__result">
              <cdtnn-table
                [columns]="resultColumns"
                [dataSources]="importRows()"
                [currentPage]="0"
                [itemPerPage]="importRows().length"
                [props]="{ isShowOrder: true, paginator: false }"
              />
            </div>
          }
        </div>
      }
    </section>
  `,
  styles: [
    `
      .serial-picker {
        display: flex;
        flex-direction: column;
        gap: 0.75rem;
        padding: 1rem;
        border: 1px solid var(--p-content-border-color);
        border-radius: var(--p-content-border-radius);
        background: #fff;
      }
      .serial-picker__head {
        display: flex;
        justify-content: space-between;
        gap: 1rem;
        padding: 0.5rem 0.75rem;
        border-radius: var(--p-content-border-radius);
        background: var(--p-red-50, #fef2f2);
        color: var(--p-red-700, #b91c1c);
        font-size: 0.8125rem;
        font-weight: 700;
        text-transform: uppercase;
      }
      .serial-picker__count {
        white-space: nowrap;
      }
      .serial-picker__tabs {
        display: flex;
        gap: 0.5rem;
      }
      .serial-picker__actions {
        display: flex;
        justify-content: flex-end;
        gap: 0.5rem;
      }
      .serial-picker__toolbar {
        display: flex;
        align-items: center;
        gap: 1rem;
        padding-bottom: 0.5rem;
        font-size: 0.875rem;
      }
      .serial-picker__all {
        display: inline-flex;
        align-items: center;
        gap: 0.375rem;
        cursor: pointer;
      }
      .serial-picker__grid {
        display: grid;
        grid-template-columns: repeat(auto-fill, minmax(11rem, 1fr));
        gap: 0.5rem;
        max-height: 22rem;
        overflow: auto;
      }
      .serial-picker__chip {
        display: flex;
        align-items: center;
        gap: 0.5rem;
        padding: 0.375rem 0.625rem;
        border: 1px solid var(--p-content-border-color);
        border-radius: var(--p-content-border-radius);
        font-size: 0.8125rem;
        cursor: pointer;
      }
      .serial-picker__chip--on {
        border-color: var(--p-red-500, #ef4444);
        color: var(--p-red-600, #dc2626);
      }
      .serial-picker__chip--off {
        opacity: 0.45;
        cursor: not-allowed;
      }
      .serial-picker__empty {
        grid-column: 1 / -1;
        margin: 0;
        padding: 1rem;
        text-align: center;
        color: var(--p-text-muted-color);
      }
      .serial-picker__file {
        display: flex;
        flex-direction: column;
        gap: 0.75rem;
      }
      .serial-picker__file-title {
        font-weight: 600;
      }
      .serial-picker__file-foot {
        display: flex;
        justify-content: flex-end;
        gap: 0.5rem;
      }
      .serial-picker__error {
        padding: 0.5rem 0.75rem;
        border: 1px solid var(--p-red-300, #fca5a5);
        border-radius: var(--p-content-border-radius);
        background: var(--p-red-50, #fef2f2);
        color: var(--p-red-700, #b91c1c);
        font-size: 0.8125rem;
        white-space: pre-line;
      }
    `,
  ],
})
export class SerialPickerComponent {
  /** Dòng tiêu đề: số phiếu · tên hàng (mã) · điểm kho · nhà kho · ngăn kho · lô kho. */
  readonly title = input('');
  /** Serial có trong vị trí kho của phiếu (kể cả serial đã dùng ở phiếu khác — hiện mờ, không chọn được). */
  readonly serials = input<SerialItem[]>([]);
  /** Số lượng theo phiếu — trần số serial được chọn. `null` = chưa biết (không chặn, không có công tắc chọn đủ). */
  readonly required = input<number | null>(null);
  readonly status = input<SerialPickerStatus>('new');
  /** Serial đang chọn (từ tick hoặc từ file). */
  readonly selected = model<string[]>([]);
  /** Bảng kết quả nhập file đã qua kiểm tra; có dòng = đang dùng cách nhập từ file. */
  readonly importRows = input<SerialImportRow[]>([]);
  /** Lỗi kiểm tra file (hộp đỏ) — không nạp dòng nào. */
  readonly importError = input<string | null>(null);
  readonly importing = input(false);

  readonly importFile = output<File>();
  /** Bỏ file đang chọn — màn gọi xoá luôn bảng kết quả và serial đã nạp từ file. */
  readonly importCleared = output<void>();
  readonly templateDownload = output<void>();
  readonly save = output<void>();
  readonly edit = output<void>();
  readonly cancelEdit = output<void>();

  readonly tab = signal<SerialTab>('single');
  readonly files = model<File[]>([]);

  readonly hasImport = computed(() => this.importRows().length > 0);

  /** Cột bảng kết quả đọc file (cột STT do `isShowOrder` của bảng tự thêm). */
  protected readonly resultColumns: ColumnDefinition[][] = [
    [
      { index: 1, field: 'serialNo', header: 'Số serial' },
      { index: 2, field: 'goodsCode', header: 'Mã hàng hóa' },
      { index: 3, field: 'compartmentCode', header: 'Mã ngăn kho' },
      { index: 4, field: 'lotCode', header: 'Mã lô kho' },
    ],
  ];
  private readonly locked = computed(() => this.status() === 'saved');
  /** Cách nhập đang dùng: có file đã nạp thì là file, có tick thì là đơn lẻ, chưa có gì thì chưa chọn. */
  readonly source = computed<SerialTab | null>(() => {
    if (this.hasImport()) {
      return 'file';
    }
    return this.selected().length > 0 ? 'single' : null;
  });
  readonly capacity = computed(() => this.required() ?? this.serials().length);
  readonly singleTabLocked = computed(() => this.source() === 'file');
  readonly fileTabLocked = computed(() => this.source() === 'single');
  readonly singleDisabled = computed(() => this.locked() || this.hasImport());
  readonly fileDisabled = computed(() => this.locked() || this.source() === 'single');
  readonly canSave = computed(() => this.selected().length > 0);
  /** Chỉ có dấu tick khi đã chọn ĐỦ số lượng phiếu; tick lẻ vài serial thì để trống. */
  readonly allSelected = computed(() => {
    const required = this.required();
    return !!required && this.selected().length === required;
  });

  setTab(tab: SerialTab): void {
    if ((tab === 'single' && this.singleTabLocked()) || (tab === 'file' && this.fileTabLocked())) {
      return;
    }
    this.tab.set(tab);
  }

  isSelected(serialNo: string): boolean {
    return this.selected().includes(serialNo);
  }

  /** Ô tick được khi: không khoá, không đã dùng ở phiếu khác, và (đang chọn rồi hoặc chưa đủ số lượng). */
  canToggle(item: SerialItem): boolean {
    if (this.singleDisabled() || item.usedBy) {
      return false;
    }
    return this.isSelected(item.serialNo) || !this.atCapacity();
  }

  select(serialNo: string): void {
    if (!this.isSelected(serialNo) && !this.atCapacity()) {
      this.selected.set([...this.selected(), serialNo]);
    }
  }

  deselect(serialNo: string): void {
    this.selected.set(this.selected().filter((s) => s !== serialNo));
  }

  /** Tick = chọn đủ số lượng theo phiếu (các serial còn dùng được, theo thứ tự danh sách); bỏ tick = xoá hết lựa chọn. */
  toggleAll(checked: boolean): void {
    const required = this.required();
    if (!checked) {
      this.selected.set([]);
      return;
    }
    if (!required) {
      return;
    }
    this.selected.set(
      this.serials()
        .filter((s) => !s.usedBy)
        .slice(0, required)
        .map((s) => s.serialNo),
    );
  }

  runImport(): void {
    const file = this.files()[0];
    if (file) {
      this.importFile.emit(file);
    }
  }

  clearFile(): void {
    this.files.set([]);
    this.importCleared.emit();
  }

  /** Bỏ file bằng nút × của vùng tải lên cũng là bỏ file: xoá luôn kết quả đã nạp từ file đó. */
  onFilesChange(files: File[]): void {
    this.files.set(files);
    if (files.length === 0 && (this.hasImport() || this.importError())) {
      this.importCleared.emit();
    }
  }

  private atCapacity(): boolean {
    const required = this.required();
    return required !== null && this.selected().length >= required;
  }
}
