/**
 * Bước 2 của việc chuyển form phân hệ Quản lý chất lượng từ popup sang TRANG RIÊNG.
 *
 * Bước 1 (`quality-dialog-to-page.mjs`) đã đổi component form sang `@Input`/`@Output`.
 * Script này nối phần còn lại — nếu thiếu, màn hỏng lúc chạy vì facade vẫn mở bằng `openDialog`
 * trong khi component không còn đọc `DynamicDialogConfig`:
 *
 *   1. Template form: bỏ vỏ dialog (header ✕ + footer nút), thay bằng `<dtnn-quality-page-header>`
 *      có nút quay lại + cụm nút thao tác — bám khối `.detail-header` của prototype.
 *   2. Facade: bỏ `openFormDialog`, thay bằng `handleFormSaved` / `handleFormDelete`; điều hướng
 *      `openCreate`/`openView`/`openUpdate`/`backToList` đã có sẵn ở `QualityListFacade`.
 *   3. Component danh sách: `handleAdd/View/Edit` gọi điều hướng, thêm `formData()`.
 *   4. Template danh sách: bọc trong `@if (facade.viewMode() === 'list')` + nhánh trang form.
 *
 * Chạy: `node scripts/quality-dialog-to-page-wire.mjs` từ thư mục `fe-angular`.
 */
import { readFileSync, writeFileSync } from 'node:fs';

const ROOT = 'projects/dtnn/src/app/features/quality';

const SCREENS = [
  {
    name: 'maintenance',
    formHtml: `${ROOT}/maintenance/components/maintenance-form-dialog/maintenance-form-dialog.component.html`,
    formClass: 'maintenance-form-dialog',
    formSelector: 'dtnn-maintenance-form-dialog',
    facade: `${ROOT}/maintenance/maintenance.facade.ts`,
    facadeDialogImport:
      "import { MaintenanceFormDialogComponent } from './components/maintenance-form-dialog/maintenance-form-dialog.component';\n",
    listTs: `${ROOT}/maintenance/pages/maintenance-list/maintenance-list.component.ts`,
    listHtml: `${ROOT}/maintenance/pages/maintenance-list/maintenance-list.component.html`,
    listClass: 'maintenance-list',
    recordType: 'MaintenanceRecord',
    formComponentClass: 'MaintenanceFormDialogComponent',
    formImportPath: '../../components/maintenance-form-dialog/maintenance-form-dialog.component',
    i18n: 'qualityMaintenance',
    // Tab hiện hành phải đi kèm: form bảo hành khác hẳn form bảo dưỡng.
    extraFormData: "tab: (facade.activeTab() ?? 'bao-hanh') as MaintenanceTabKey,",
  },
  {
    name: 'preservation-book',
    formHtml: `${ROOT}/preservation-book/components/preservation-book-form-dialog/preservation-book-form-dialog.component.html`,
    formClass: 'preservation-book-form-dialog',
    formSelector: 'dtnn-preservation-book-form-dialog',
    facade: `${ROOT}/preservation-book/preservation-book.facade.ts`,
    facadeDialogImport:
      "import { PreservationBookFormDialogComponent } from './components/preservation-book-form-dialog/preservation-book-form-dialog.component';\n",
    listTs: `${ROOT}/preservation-book/pages/preservation-book-list/preservation-book-list.component.ts`,
    listHtml: `${ROOT}/preservation-book/pages/preservation-book-list/preservation-book-list.component.html`,
    listClass: 'preservation-book-list',
    recordType: 'PreservationBook',
    formComponentClass: 'PreservationBookFormDialogComponent',
    formImportPath: '../../components/preservation-book-form-dialog/preservation-book-form-dialog.component',
    i18n: 'qualityPreservationBook',
    extraFormData: '',
  },
  {
    name: 'warehouse-inspection',
    formHtml: `${ROOT}/warehouse-inspection/components/warehouse-inspection-form-dialog/warehouse-inspection-form-dialog.component.html`,
    formClass: 'warehouse-inspection-form-dialog',
    formSelector: 'dtnn-warehouse-inspection-form-dialog',
    facade: `${ROOT}/warehouse-inspection/warehouse-inspection.facade.ts`,
    facadeDialogImport:
      "import { WarehouseInspectionFormDialogComponent } from './components/warehouse-inspection-form-dialog/warehouse-inspection-form-dialog.component';\n",
    listTs: `${ROOT}/warehouse-inspection/pages/warehouse-inspection-list/warehouse-inspection-list.component.ts`,
    listHtml: `${ROOT}/warehouse-inspection/pages/warehouse-inspection-list/warehouse-inspection-list.component.html`,
    listClass: 'warehouse-inspection-list',
    recordType: 'WarehouseInspectionRecord',
    formComponentClass: 'WarehouseInspectionFormDialogComponent',
    formImportPath:
      '../../components/warehouse-inspection-form-dialog/warehouse-inspection-form-dialog.component',
    i18n: 'qualityWarehouseInspection',
    extraFormData: 'tab: facade.tabKey(),',
  },
  {
    name: 'inspection',
    formHtml: `${ROOT}/inspection/components/inspection-form-dialog/inspection-form-dialog.component.html`,
    formClass: 'inspection-form-dialog',
    formSelector: 'dtnn-inspection-form-dialog',
    facade: `${ROOT}/inspection/quality-inspection.facade.ts`,
    facadeDialogImport:
      "import { InspectionFormDialogComponent } from './components/inspection-form-dialog/inspection-form-dialog.component';\n",
    listTs: `${ROOT}/inspection/pages/inspection-page/inspection-page.component.ts`,
    listHtml: `${ROOT}/inspection/pages/inspection-page/inspection-page.component.html`,
    listClass: 'inspection-page',
    recordType: 'InspectionDocRow',
    formComponentClass: 'InspectionFormDialogComponent',
    formImportPath: '../../components/inspection-form-dialog/inspection-form-dialog.component',
    i18n: 'qualityInspection',
    // Catalog của tab đang mở quyết định cột/trường của form.
    extraFormData: 'docDef: facade.activeDocDef()!,',
  },
];

/** 1 — template form: vỏ dialog -> vỏ trang. */
function convertFormHtml(s, { formClass }) {
  if (s.includes('dtnn-quality-page-header')) {
    return { s, note: 'template đã chuyển' };
  }
  const headerRe = new RegExp(
    String.raw`<div class="${formClass}">\s*\n` +
      String.raw`  <div class="${formClass}__header">[\s\S]*?</div>\s*\n\s*\n` +
      String.raw`  <form ([^>]*?) class="${formClass}__body">`,
  );
  const m = s.match(headerRe);
  if (!m) {
    return { s, note: '❌ không khớp vỏ dialog' };
  }
  const pageClass = formClass.replace('-dialog', '');
  s = s.replace(
    headerRe,
    `<div class="${pageClass} p-4">
  <form ${m[1]}>
    <!-- Đầu trang: nút quay lại + tiêu đề + cụm nút thao tác (prototype \`.detail-header\`) -->
    <dtnn-quality-page-header [title]="title() | translate" (back)="handleCancel()">
      @if (isView()) {
      <cmm-button type="button" size="small" [label]="'common.delete' | translate" severity="danger" [outlined]="true"
        icon="pi pi-trash" (onClick)="handleRequestDelete()"></cmm-button>
      <cmm-button type="button" size="small" [label]="'common.edit' | translate" icon="pi pi-pencil"
        (onClick)="handleSwitchToEdit()"></cmm-button>
      } @else {
      <cmm-button type="button" size="small" [label]="'common.cancel' | translate" severity="secondary"
        [outlined]="true" (onClick)="handleCancel()"></cmm-button>
      <cmm-button type="submit" size="small" [label]="'common.save' | translate" icon="pi pi-save"
        [loading]="submitting()"></cmm-button>
      }
    </dtnn-quality-page-header>
`,
  );

  // Bỏ footer dialog (nút đã lên đầu trang).
  const footerStart = s.indexOf(`    <div class="${formClass}__footer">`);
  const formEnd = s.lastIndexOf('  </form>');
  if (footerStart > 0 && formEnd > footerStart) {
    s = s.slice(0, footerStart) + s.slice(formEnd);
  }
  s = s.split(`${formClass}__`).join(`${pageClass}__`);
  return { s, note: '✓' };
}

/** 2 — facade: bỏ openFormDialog, thêm handleFormSaved/handleFormDelete. */
function convertFacade(s, { facadeDialogImport, recordType, i18n }) {
  if (s.includes('handleFormSaved')) {
    return { s, note: 'facade đã chuyển' };
  }
  const start = s.indexOf('  openFormDialog(');
  if (start < 0) {
    return { s, note: '❌ không thấy openFormDialog' };
  }
  // Kết thúc ở dấu đóng hàm cuối cùng của khối subscribe.
  const endMark = '      });\n  }\n';
  const end = s.indexOf(endMark, start);
  if (end < 0) {
    return { s, note: '❌ không xác định được cuối openFormDialog' };
  }
  const block = `  /**
   * Kết quả lưu từ TRANG form con — quay về danh sách và nạp lại bảng.
   *
   * Prototype dùng trang riêng chứ không popup, nên ở đây không còn \`openDialog\`: điều hướng
   * \`openCreate\`/\`openView\`/\`openUpdate\`/\`backToList\` nằm ở \`QualityListFacade\`.
   */
  handleFormSaved(result: QualityDialogResult<${recordType}>): void {
    const messageKey =
      result.savedMode === 'edit' ? '${i18n}.message.updateSuccess' : '${i18n}.message.createSuccess';
    this.toastService.success(this.translate.instant(messageKey));
    this.backToList(true);
  }

  /** Bấm Xóa ngay trên trang xem chi tiết. */
  handleFormDelete(): void {
    const row = this.editingRow();
    if (row) {
      this.confirmDelete(row);
    }
  }
`;
  s = s.slice(0, start) + block + s.slice(end + endMark.length);
  s = s.replace(facadeDialogImport, '');
  return { s, note: '✓' };
}

/** 3 — component danh sách: handler mở trang + formData(). */
function convertListTs(s, { recordType, formComponentClass, formImportPath, extraFormData }) {
  if (s.includes('formData()')) {
    return { s, note: 'list đã chuyển' };
  }
  s = s.replace(/this\.facade\.openFormDialog\('add'\);/, 'this.facade.openCreate();');
  s = s.replace(
    new RegExp(String.raw`this\.facade\.openFormDialog\('view', row\);`),
    'this.facade.openView(row);',
  );
  s = s.replace(
    new RegExp(String.raw`this\.facade\.openFormDialog\('edit', row\);`),
    'this.facade.openUpdate(row);',
  );

  const anchor = '  displayDate(';
  const idx = s.indexOf(anchor);
  if (idx < 0) {
    return { s, note: '❌ không thấy chỗ chèn formData()' };
  }
  const formData = `  /**
   * Dữ liệu truyền xuống TRANG form.
   *
   * \`viewMode\` của facade là nguồn duy nhất quyết định đang thêm / sửa / xem.
   */
  formData() {
    const viewMode = this.facade.viewMode();
    return {
      mode: (viewMode === 'create' ? 'add' : viewMode === 'update' ? 'edit' : 'view') as QualityDialogMode,
      ${extraFormData}
      editData: this.facade.editingRow() ?? undefined,
    };
  }

  handleFormSaved(result: QualityDialogResult<${recordType}>): void {
    this.facade.handleFormSaved(result);
  }

`;
  s = s.slice(0, idx) + formData + s.slice(idx);

  // import component form + kiểu dùng trong formData().
  s = s.replace(
    /import \{ TranslatePipe, TranslateService \} from '@ngx-translate\/core';/,
    `import { TranslatePipe, TranslateService } from '@ngx-translate/core';\nimport { ${formComponentClass} } from '${formImportPath}';`,
  );
  if (!s.includes('QualityDialogResult')) {
    s = s.replace(
      /import type \{([^}]*)\} from '(\.\.\/)+shared\/dto\/quality-common\.dto';/,
      (m0, inner, up) => {
        const names = new Set(
          inner
            .split(',')
            .map((x) => x.trim())
            .filter(Boolean),
        );
        names.add('QualityDialogMode');
        names.add('QualityDialogResult');
        return `import type { ${[...names].sort().join(', ')} } from '${up}shared/dto/quality-common.dto';`;
      },
    );
  }
  s = s.replace(/    BulkActionBarComponent,\n  \],/, `    BulkActionBarComponent,\n    ${formComponentClass},\n  ],`);
  return { s, note: '✓' };
}

/** 4 — template danh sách: bọc @if + nhánh trang form. */
function convertListHtml(s, { listClass, formSelector }) {
  if (s.includes(`<${formSelector}`)) {
    return { s, note: 'template danh sách đã chuyển' };
  }
  const open = `<div class="${listClass} p-4">`;
  if (!s.startsWith(open)) {
    return { s, note: '❌ không khớp thẻ mở danh sách' };
  }
  const body = s.slice(open.length, s.lastIndexOf('</div>'));
  const out = `${open}
  <!-- Danh sách và trang chi tiết là 2 VÙNG THAY NHAU, không phải popup — bám prototype
       (\`#viewList\` ↔ \`#viewForm\`/\`#viewDetail\`, có nút "Quay lại danh sách"). -->
  @if (facade.viewMode() === 'list') {
${body}  } @else {
  <${formSelector}
    [data]="formData()"
    (saved)="handleFormSaved($event)"
    (cancelled)="facade.backToList()"
    (deleteRequested)="facade.handleFormDelete()"
  ></${formSelector}>
  }
</div>
`;
  return { s: out, note: '✓' };
}

for (const screen of SCREENS) {
  const steps = [
    ['form.html', screen.formHtml, convertFormHtml],
    ['facade', screen.facade, convertFacade],
    ['list.ts', screen.listTs, convertListTs],
    ['list.html', screen.listHtml, convertListHtml],
  ];
  for (const [label, path, fn] of steps) {
    const before = readFileSync(path, 'utf8');
    const { s, note } = fn(before, screen);
    if (s !== before) {
      writeFileSync(path, s, 'utf8');
    }
    console.log(`${screen.name.padEnd(22)} ${label.padEnd(10)} ${note}`);
  }
}
