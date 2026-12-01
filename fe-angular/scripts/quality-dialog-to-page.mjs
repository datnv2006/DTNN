/**
 * Chuyển form của phân hệ Quản lý chất lượng từ **popup** sang **trang riêng**.
 *
 * Prototype dùng trang riêng cho mọi form thêm/sửa/xem (`#viewList` ↔ `#viewForm`/`#viewDetail`,
 * có nút "Quay lại danh sách"); popup chỉ dành cho hộp xác nhận, ký số, gửi duyệt và vài lưới con.
 * Bản dựng đầu làm sai chỗ này nên script gỡ phần vỏ dialog của từng component form.
 *
 * Phép chuyển (mechanical, giống hệt nhau ở mọi màn):
 *   1. Bỏ `DynamicDialogConfig` / `DynamicDialogRef`.
 *   2. `dialogConfig.data` -> `@Input() data`, và 3 `@Output` saved/cancelled/deleteRequested.
 *   3. Bỏ `disabled: this.initialMode === 'view'` khỏi lúc dựng form — `@Input` chỉ có giá trị SAU
 *      constructor, khai sẵn thì ở chế độ Xem mọi ô vẫn mở. Trạng thái khóa áp trong `ngOnInit`.
 *   4. `dialogRef.close(...)` -> emit tương ứng.
 *
 * Chạy: `node scripts/quality-dialog-to-page.mjs` từ thư mục `fe-angular`.
 * Chạy lại an toàn: file đã chuyển thì bỏ qua.
 */
import { readFileSync, writeFileSync } from 'node:fs';

const ROOT = 'projects/dtnn/src/app/features/quality';

/** Mỗi màn: file form, kiểu dữ liệu vào, kiểu bản ghi, và các control luôn khóa. */
const TARGETS = [
  {
    file: `${ROOT}/maintenance/components/maintenance-form-dialog/maintenance-form-dialog.component.ts`,
    dataType: 'MaintenanceFormDialogData',
    recordType: 'MaintenanceRecord',
    recordImport: "import type { MaintenanceRecord } from '../../dto/maintenance.dto';",
    alwaysLocked: [],
  },
  {
    file: `${ROOT}/preservation-book/components/preservation-book-form-dialog/preservation-book-form-dialog.component.ts`,
    dataType: 'PreservationBookFormDialogData',
    recordType: 'PreservationBook',
    recordImport: "import type { PreservationBook } from '../../dto/preservation-book.dto';",
    // Số sổ do backend sinh theo vị trí lưu kho.
    alwaysLocked: ['bookNo'],
  },
  {
    file: `${ROOT}/warehouse-inspection/components/warehouse-inspection-form-dialog/warehouse-inspection-form-dialog.component.ts`,
    dataType: 'WarehouseInspectionFormDialogData',
    recordType: 'WarehouseInspectionRecord',
    recordImport: "import type { WarehouseInspectionRecord } from '../../dto/warehouse-inspection.dto';",
    alwaysLocked: [],
  },
  {
    file: `${ROOT}/inspection/components/inspection-form-dialog/inspection-form-dialog.component.ts`,
    dataType: 'InspectionFormDialogData',
    recordType: 'InspectionDocRow',
    recordImport: "import type { InspectionDocRow } from '../../dto/quality-inspection.dto';",
    alwaysLocked: [],
  },
];

function convert({ file, dataType, recordType, recordImport, alwaysLocked }) {
  let src = readFileSync(file, 'utf8');
  if (!src.includes('DynamicDialogRef')) {
    return `${file}: đã chuyển trước đó, bỏ qua`;
  }

  // 1 + 2 — vỏ dialog -> @Input/@Output.
  src = src.replace(
    "import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';\n",
    '',
  );
  src = src.replace(
    /import \{([^}]*)\} from '@angular\/core';/,
    (_m, inner) => {
      const names = new Set(
        inner
          .split(',')
          .map((x) => x.trim())
          .filter(Boolean),
      );
      names.add('EventEmitter');
      names.add('Input');
      names.add('Output');
      return `import {\n  ${[...names].sort().join(',\n  ')},\n} from '@angular/core';`;
    },
  );

  const shell = new RegExp(
    String.raw`  private readonly dialogConfig = inject\(DynamicDialogConfig\);\s*\n` +
      String.raw`  private readonly dialogRef = inject\(DynamicDialogRef\);\s*\n\s*\n` +
      String.raw`  private readonly dialogData = this\.dialogConfig\.data as ${dataType}(?: \| undefined)?;\s*\n` +
      String.raw`  private readonly initialMode: QualityDialogMode = this\.dialogData\?\.mode \?\? 'add';\s*\n\s*\n` +
      String.raw`  readonly mode = signal<QualityDialogMode>\(this\.initialMode\);`,
  );
  if (!shell.test(src)) {
    return `${file}: ❌ KHÔNG khớp khối dialog — cần sửa tay`;
  }
  src = src.replace(
    shell,
    `  /** Dữ liệu màn truyền vào — chế độ và bản ghi đang mở. */
  @Input({ required: true }) data!: ${dataType};

  /** Lưu xong — màn cha quay về danh sách và nạp lại bảng. */
  @Output() readonly saved = new EventEmitter<QualityDialogResult<${recordType}>>();
  /** Bấm Hủy / Quay lại danh sách. */
  @Output() readonly cancelled = new EventEmitter<void>();
  /** Bấm Xóa ở trang xem chi tiết. */
  @Output() readonly deleteRequested = new EventEmitter<void>();

  private initialMode: QualityDialogMode = 'add';

  readonly mode = signal<QualityDialogMode>('add');`,
  );

  // `readonly editData = this.dialogData?.editData;` -> field gán trong ngOnInit.
  src = src.replace(
    /  readonly editData = this\.dialogData\?\.editData;/,
    `  editData?: ${recordType};`,
  );
  src = src.replace(/this\.dialogData\?\./g, 'this.data?.');

  // 3 — bỏ disabled lúc dựng form.
  src = src.replace(
    /\{\s*value:\s*([\s\S]*?),\s*disabled:\s*this\.initialMode === 'view'\s*\}/g,
    (_m, value) => value.trim(),
  );

  // ngOnInit: nhận input trước rồi mới dựng state.
  const locked = alwaysLocked.map((k) => `'${k}'`).join(', ');
  src = src.replace(
    /  ngOnInit\(\): void \{\n/,
    `  ngOnInit(): void {
    this.initialMode = this.data?.mode ?? 'add';
    this.mode.set(this.initialMode);
    this.editData = this.data?.editData;
    this.applyModeToForm();

`,
  );

  // 4 — close(...) -> emit.
  src = src.replace(
    /this\.dialogRef\.close\(\{ deleteRequested: true \}\);/g,
    'this.deleteRequested.emit();',
  );
  src = src.replace(
    /this\.dialogRef\.close\(\{ record, savedMode: this\.mode\(\) \}\);/g,
    'this.saved.emit({ record, savedMode: this.mode() });',
  );
  src = src.replace(/this\.dialogRef\.close\(null\);/g, 'this.cancelled.emit();');

  // Chuyển Xem -> Sửa dùng chung applyModeToForm.
  src = src.replace(
    /  handleSwitchToEdit\(\): void \{\n    this\.mode\.set\('edit'\);\n    this\.form\.enable\(\{ emitEvent: false \}\);\n(?:    \/\/[^\n]*\n)*(?:    this\.form\.get\('[^']+'\)\?\.disable\(\{ emitEvent: false \}\);\n)*  \}/,
    `  /** Từ trang XEM chuyển sang SỬA tại chỗ — không quay về danh sách (giống prototype). */
  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
  }

  /**
   * Áp trạng thái khóa ô theo chế độ.
   *
   * Gọi trong \`ngOnInit\` chứ không khai \`disabled\` lúc dựng form: \`@Input\` chỉ có giá trị SAU khi
   * constructor chạy xong, khai sẵn thì ở chế độ Xem mọi ô vẫn mở.
   */
  private applyModeToForm(): void {
    const alwaysLocked = new Set<string>([${locked}]);
    if (this.mode() === 'view') {
      this.form.disable({ emitEvent: false });
      return;
    }
    this.form.enable({ emitEvent: false });
    for (const key of alwaysLocked) {
      this.form.get(key)?.disable({ emitEvent: false });
    }
  }`,
  );

  // Kiểu kết quả trả về cho @Output.
  if (!src.includes('QualityDialogResult')) {
    src = src.replace(
      recordImport,
      `${recordImport}\nimport type { QualityDialogResult } from '../../../shared/dto/quality-common.dto';`,
    );
  }

  writeFileSync(file, src, 'utf8');
  const left = (src.match(/dialogRef|dialogConfig|dialogData/g) ?? []).length;
  return `${file}: ✓ chuyển xong${left ? ` (còn ${left} chỗ phải sửa tay)` : ''}`;
}

for (const target of TARGETS) {
  console.log(convert(target));
}
