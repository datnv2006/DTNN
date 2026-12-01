import { computed, Injectable, signal } from '@angular/core';
import { moveItem } from '@utils/reorder';
import type { DocFieldKeyDto } from '../../doc-field-key/dto/doc-field-key.dto';
import type {
  DocFieldRule,
  DocTemplateField,
  DocType,
  DocTypeDialogMode,
  DocTypeField,
  DocTypeFieldParam,
  DocTypeGrid,
  DocTypeGridParam,
  DocTypeListCol,
  DocTypeLookup,
  DocTypeLookupMap,
  DocTypeSection,
} from '../../doc-type/dto/doc-type.dto';
import type { EndpointConfig } from '../../endpoint-config/dto/endpoint-config.dto';

/** Mẫu lưới đã dịch tên — tab "Lưới trong form" dựng từ `GRID_TEMPLATES` (tên là chữ lưu vào `DOC_TYPE_GRID.NAME`). */
export interface GridSeed {
  code: string;
  name: string;
  sourceKind: string;
  hasTotalRow: number;
  allowImportXls: number;
  cols: readonly string[];
  params: readonly DocTypeGridParam[];
}

export interface FieldKeyOption {
  value: string;
  /** Nhãn hiển thị trong ô chọn: "KEY — Nhãn". */
  label: string;
  /** Nhãn tiếng Việt thuần của Từ điển trường (DOC_FIELD_KEY.LABEL_VI) — dùng điền sẵn nhãn khi thêm trường. */
  labelVi?: string;
  dataType: string;
  isLocked: number;
  storage?: string;
  sourceKind?: string | null;
  sourceRef?: string | null;
  clickAction?: string | null;
  clickTarget?: string | null;
  showInList?: number;
}

/** Các danh sách cấu hình có nghiệp vụ thứ tự (thứ tự = vị trí trong mảng). */
/** `grids`: thứ tự lưới ở tab Lưới = thứ tự lưu (ID tăng dần) — nhiều lưới cùng vị trí trong một khối xếp theo thứ tự này. */
export type OrderedList = 'sections' | 'fields' | 'listCols' | 'grids';

const toFieldKeyOption = (f: DocFieldKeyDto): FieldKeyOption => ({
  value: f.fieldKey,
  label: `${f.fieldKey} — ${f.labelVi}`,
  labelVi: f.labelVi,
  dataType: f.dataType,
  isLocked: f.isLocked ?? 0,
  storage: f.storage,
  sourceKind: f.sourceKind,
  sourceRef: f.sourceRef,
  clickAction: f.clickAction,
  clickTarget: f.clickTarget,
  showInList: f.showInList,
});

const blankDraft = (): DocType => ({
  code: '',
  name: '',
  description: '',
  numberingRule: '',
  status: 1,
  stockEffect: 'NONE',
  stockPostOn: 'APPROVED',
  requireApproval: 0,
  templatePath: '',
  templateEngine: 'DOCX',
  outputFormat: 'PDF',
  sections: [],
  grids: [],
  fields: [],
  rules: [],
  lookups: [],
  templateFields: [],
  listCols: [],
});

/**
 * Cấu hình kiểu cũ (trước 29/10): lưới gắn khối qua khối `kind = 'GRID'` + `gridKey`. Chuyển sang `grid.sectionCode`
 * cho lưới chưa khai khối, đưa khối đó về `FIELDS` — một khối nay trộn trường + nhiều lưới.
 */
export const adoptLegacyGridSections = (d: DocType): DocType => {
  const isGridKind = (kind?: string): boolean => (kind ?? '').toUpperCase() === 'GRID';
  const sectionByGrid = new Map<string, string>();
  // Mã khối viết hoa → mã đúng của khối: lưới khai tay lệch hoa/thường vẫn khớp khi đổi tên / đếm / xoá khối
  const sectionCodes = new Map<string, string>();
  for (const s of d.sections || []) {
    sectionCodes.set(s.sectionCode.toUpperCase(), s.sectionCode);
    if (isGridKind(s.kind) && s.gridKey && !sectionByGrid.has(s.gridKey.toUpperCase())) {
      sectionByGrid.set(s.gridKey.toUpperCase(), s.sectionCode);
    }
  }
  return {
    ...d,
    sections: (d.sections || []).map((s) => (isGridKind(s.kind) ? { ...s, kind: 'FIELDS', gridKey: null } : s)),
    grids: (d.grids || []).map((g) => {
      const code = g.sectionCode
        ? (sectionCodes.get(g.sectionCode.toUpperCase()) ?? g.sectionCode)
        : sectionByGrid.get(g.gridKey.toUpperCase());
      return code === g.sectionCode || (!code && !g.sectionCode) ? g : { ...g, sectionCode: code };
    }),
  };
};

interface PruneResult {
  draft: DocType;
  /** Số mục cấu hình bị gỡ theo. */
  lost: number;
}

const ownKeysOf = (d: DocType): Set<string> => {
  const keys = new Set<string>((d.fields || []).map((f) => f.fieldKey));
  for (const grid of d.grids || []) {
    for (const col of grid.cols || []) {
      keys.add(col);
    }
  }
  return keys;
};

export const ruleTarget = (fieldKey: string, gridKey?: string | null): string =>
  gridKey ? `${gridKey}::${fieldKey}` : fieldKey;

const ownTargetsOf = (d: DocType): Set<string> => new Set([
  ...(d.fields || []).map((f) => f.fieldKey),
  ...(d.grids || []).flatMap((g) => (g.cols || []).map((key) => ruleTarget(key, g.gridKey))),
]);

/**
 * Sau khi bỏ trường / cột lưới / lưới, gỡ mọi cấu hình còn TRỎ vào khoá không còn thuộc chứng từ: luật
 * (kể cả luật COMPARE so với khoá đó), cấu hình lấy dữ liệu ngoài (trigger + ánh xạ), cột màn danh sách,
 * `DEPENDS_ON` và tham số `FROM_FIELD_KEY`. Chỉ đụng khoá VỪA MẤT (có ở `before`, không còn ở `after`), nên
 * không xoá nhầm dữ liệu cũ vốn không liên quan.
 */
const pruneReferences = (before: DocType, after: DocType): PruneResult => {
  const afterKeys = ownKeysOf(after);
  const removed = new Set([...ownKeysOf(before)].filter((key) => !afterKeys.has(key)));
  const beforeTargets = ownTargetsOf(before);
  const afterTargets = ownTargetsOf(after);

  let lost = 0;
  const gone = (key?: string | null): boolean => !!key && removed.has(key);
  const keepParams = <P extends { fromFieldKey?: string | null }>(params?: P[]): P[] | undefined =>
    params?.filter((p) => {
      const drop = gone(p.fromFieldKey);
      lost += drop ? 1 : 0;
      return !drop;
    });

  const rules = (after.rules || []).filter((r) => {
    const target = ruleTarget(r.fieldKey, r.gridKey);
    const drop = (beforeTargets.has(target) && !afterTargets.has(target))
      || gone(r.fieldKey) || (r.ruleKind === 'COMPARE' && gone(r.compareField));
    lost += drop ? 1 : 0;
    return !drop;
  });

  const lookups = (after.lookups || [])
    .filter((l) => {
      const drop = gone(l.triggerField);
      lost += drop ? 1 : 0;
      return !drop;
    })
    .map((l) => ({
      ...l,
      map: (l.map || []).filter((m) => {
        const drop = gone(m.fieldKey);
        lost += drop ? 1 : 0;
        return !drop;
      }),
    }));

  const listCols = (after.listCols || []).filter((c) => {
    const drop = gone(c.fieldKey);
    lost += drop ? 1 : 0;
    return !drop;
  });

  const fields = (after.fields || []).map((f) => {
    const dependsOn = gone(f.dependsOn) ? null : f.dependsOn;
    lost += dependsOn !== f.dependsOn ? 1 : 0;
    return { ...f, dependsOn, params: keepParams(f.params) };
  });

  const grids = (after.grids || []).map((g) => ({ ...g, params: keepParams(g.params) }));

  return { draft: { ...after, rules, lookups, listCols, fields, grids }, lost };
};

/**
 * Bản nháp đang sửa của popup cấu hình chứng từ — cung cấp riêng cho
 * `DocTypeFormDialogComponent` (mẫu `providers: [DocTypeConfigDraftStore]` ở component, không
 * phải route), 9 tab đều đọc/ghi qua đây thay vì tự giữ state riêng.
 *
 * Mirror đúng vai trò của `draft` (biến module-level) trong prototype
 * `chung-tu-detail.js`/`chung-tu-tabs.js`/`chung-tu-actions.js` — chỉ khác là dùng signal thay vì
 * mutate DOM trực tiếp.
 */
@Injectable()
export class DocTypeConfigDraftStore {
  private readonly draft = signal<DocType>(blankDraft());
  /** Bản nháp lúc mở popup (JSON) — so với bản nháp hiện tại để biết còn thay đổi chưa lưu. */
  private readonly initialSnapshot = signal(JSON.stringify(blankDraft()));
  private readonly mode = signal<DocTypeDialogMode>('add');
  private readonly fieldKeyOptions = signal<FieldKeyOption[]>([]);
  private readonly endpointOptions = signal<{ value: string; label: string }[]>([]);
  /** "Nguồn chọn" (tab Trường trên form) — nạp từ AP_DOMAIN TYPE=FIELD_SOURCE_KIND, không hardcode. */
  private readonly sourceKindOptions = signal<{ value: string; label: string }[]>([]);
  /** "Điều khiển" (tab Trường trên form) — nạp từ AP_DOMAIN TYPE=FIELD_WIDGET; rỗng = tab dùng hằng WIDGET_OPTIONS. */
  private readonly widgetOptions = signal<{ value: string; label: string }[]>([]);

  readonly getDraft = computed(() => this.draft());
  readonly getMode = computed(() => this.mode());
  readonly isView = computed(() => this.mode() === 'view');
  /** Có sửa ở BẤT KỲ tab cấu hình nào mà chưa Lưu (đóng popup sẽ bỏ bản nháp). */
  readonly isDirty = computed(() => this.initialSnapshot() !== JSON.stringify(this.draft()));
  readonly isLockField = computed(() => this.isView());
  readonly getFieldKeyOptions = computed(() => this.fieldKeyOptions());
  readonly getEndpointOptions = computed(() => this.endpointOptions());
  readonly getSourceKindOptions = computed(() => this.sourceKindOptions());
  readonly getWidgetOptions = computed(() => this.widgetOptions());

  /** Tra cứu metadata O(1); tab Trường gọi hàm này nhiều lần cho mỗi hàng khi Angular render. */
  private readonly fieldKeyOptionByValue = computed(
    () => new Map(this.fieldKeyOptions().map((option) => [option.value, option])),
  );

  /** Khoá đã dùng ở vùng đầu form + mọi cột lưới của chính chứng từ này — nguồn cho picker luật/lookup/màn danh sách. */
  readonly ownFieldKeys = computed(() => {
    const d = this.draft();
    const out = (d.fields || []).map((f) => f.fieldKey);
    (d.grids || []).forEach((g) => {
      (g.cols || []).forEach((c) => {
        if (!out.includes(c)) {
          out.push(c);
        }
      });
    });
    return out;
  });

  /**
   * `ownFieldKeys` kèm nhãn dạng `KHOÁ — Nhãn` (lấy từ Từ điển trường) — nguồn cho ô chọn khoá ở tab Luật
   * kiểm tra / Lấy dữ liệu ngoài, để tìm và nhận ra khoá bằng cả mã lẫn tên. Khoá chưa có trong từ điển
   * thì nhãn chính là khoá. `value` luôn là khoá nguyên bản.
   */
  readonly ownFieldKeyOptions = computed(() =>
    this.ownFieldKeys().map((key) => ({ value: key, label: this.fieldMeta(key)?.label ?? key })),
  );

  readonly ruleTargetOptions = computed(() => [
    ...(this.draft().fields || []).map((f) => ({ value: f.fieldKey, label: this.fieldMeta(f.fieldKey)?.label ?? f.fieldKey })),
    ...(this.draft().grids || []).flatMap((g) => (g.cols || []).map((key) => ({
      value: ruleTarget(key, g.gridKey), label: `${g.gridKey} · ${this.fieldMeta(key)?.label ?? key}`,
    }))),
  ]);

  /** Khoá cho picker "Màn danh sách": khoá của chính chứng từ + mọi khoá STORAGE=HEADER (cột cố định DOC_HEADER). */
  readonly listColKeyOptions = computed(() => {
    const own = new Set(this.ownFieldKeys());
    return this.fieldKeyOptions().filter((f) => own.has(f.value) || f.storage === 'HEADER')
      .sort((a, b) => (b.showInList || 0) - (a.showInList || 0));
  });

  init(
    mode: DocTypeDialogMode,
    editData: DocType | undefined,
    fieldKeys: DocFieldKeyDto[],
    endpoints: EndpointConfig[],
    sourceKindOptions: { value: string; label: string }[] = [],
    widgetOptions: { value: string; label: string }[] = [],
  ): void {
    this.mode.set(mode);
    this.fieldKeyOptions.set(fieldKeys.map(toFieldKeyOption));
    this.endpointOptions.set(
      endpoints.map((e) => ({ value: e.code, label: e.name ? `${e.code} — ${e.name}` : e.code })),
    );
    this.sourceKindOptions.set(sourceKindOptions);
    this.widgetOptions.set(widgetOptions);

    if (!editData) {
      this.draft.set(blankDraft());
      this.initialSnapshot.set(JSON.stringify(this.draft()));
      return;
    }

    const isCopy = mode === 'copy';
    this.draft.set(adoptLegacyGridSections({
      ...blankDraft(),
      ...editData,
      docTypeId: isCopy ? undefined : editData.docTypeId,
      code: isCopy ? '' : editData.code,
      name: isCopy ? `${editData.name} (bản sao)` : editData.name,
      sections: (editData.sections || []).map((s) => ({ ...s })),
      grids: (editData.grids || []).map((g) => ({
        ...g,
        cols: [...(g.cols || [])],
        params: (g.params || []).map((p) => ({ ...p })),
      })),
      fields: (editData.fields || []).map((f) => ({ ...f, params: (f.params || []).map((p) => ({ ...p })) })),
      rules: (editData.rules || []).map((r) => ({ ...r })),
      lookups: (editData.lookups || []).map((l) => ({ ...l, map: (l.map || []).map((m) => ({ ...m })) })),
      templateFields: (editData.templateFields || []).map((t) => ({ ...t })),
      listCols: (editData.listCols || []).map((c) => ({ ...c })),
    }));
    this.initialSnapshot.set(JSON.stringify(this.draft()));
  }

  /** Nạp lại Từ điển trường (sau khi khai khoá mới ở màn Từ điển) mà không mất bản nháp đang sửa. */
  reloadFieldKeys(fieldKeys: DocFieldKeyDto[]): void {
    this.fieldKeyOptions.set(fieldKeys.map(toFieldKeyOption));
  }

  patchHeader(patch: Partial<DocType>): void {
    this.draft.update((d) => ({ ...d, ...patch }));
  }

  /**
   * Đổi thứ tự một danh sách có nghiệp vụ sắp xếp — điểm vào DUY NHẤT cho cả nút ↑ ↓
   * (`moveSection`/`moveField`/`moveListCol` = `reorder(list, i, i ± 1)`) lẫn kéo-thả
   * (`reorder(list, previousIndex, currentIndex)`).
   *
   * Thứ tự chính là VỊ TRÍ trong mảng: backend (`DocTypeSectionSync`/`DocTypeFieldSync`/
   * `DocTypeListColSync`) đánh lại `SORT_ORDER` theo đúng vị trí gửi lên và bỏ qua `sortOrder` do
   * client gửi, nên không ghi thêm trường thứ tự nào ở đây — payload giữ nguyên hình dạng cũ.
   * Chỉ dời tham chiếu phần tử (không clone, không đụng ID/field khác).
   */
  reorder(list: OrderedList, from: number, to: number): void {
    this.draft.update((d) => {
      const items: readonly unknown[] = d[list] ?? [];
      const next = moveItem(items, from, to);
      return next === items ? d : { ...d, [list]: next };
    });
  }

  fieldMeta(fieldKey: string): FieldKeyOption | undefined {
    return this.fieldKeyOptionByValue().get(fieldKey);
  }

  /** Khoá hệ thống ({@code DOC_FIELD_KEY.IS_LOCKED = 1}): backend và các dịch vụ khác đọc thẳng nên không được thiếu giá trị. */
  isSystemKey(fieldKey: string): boolean {
    return this.fieldMeta(fieldKey)?.isLocked === 1;
  }

  /**
   * Luật `REQUIRED` của khoá hệ thống bị KHOÁ (cau-hinh-chung-tu.md §4.6): giá trị lưu ở một cột NVARCHAR2 duy nhất nên
   * DB không còn `NOT NULL` — luật này là thứ thay thế, không cho gỡ hay đổi loại.
   */
  isLockedRule(rule: DocFieldRule): boolean {
    return rule.ruleKind === 'REQUIRED' && this.isSystemKey(rule.fieldKey);
  }

  /** Khoá hệ thống đang dùng trong chứng từ mà chưa có luật `REQUIRED` đang bật. */
  readonly systemKeysMissingRequiredRule = computed(() => {
    const draft = this.draft();
    const required = new Set(
      (draft.rules || []).filter((r) => r.ruleKind === 'REQUIRED' && r.status !== 0).map((r) => ruleTarget(r.fieldKey, r.gridKey)),
    );
    return this.ruleTargetOptions().map((o) => o.value)
      .filter((target) => this.isSystemKey(target.split('::').pop() ?? '') && !required.has(target));
  });

  /** Bổ sung luật `REQUIRED` cho mọi khoá hệ thống còn thiếu (chứng từ cũ chưa có). */
  ensureSystemKeyRules(): void {
    for (const key of this.systemKeysMissingRequiredRule()) {
      const [grid, field] = key.split('::');
      this.setFieldRequired(field ?? grid, true, field ? grid : null);
    }
  }

  // ============================================================
  // SECTIONS (tab "Khối trên form")
  // ============================================================

  addSection(section: DocTypeSection): void {
    this.draft.update((d) => ({ ...d, sections: [...(d.sections || []), section] }));
  }

  updateSection(index: number, patch: Partial<DocTypeSection>): void {
    this.draft.update((d) => {
      const sections = [...(d.sections || [])];
      sections[index] = { ...sections[index], ...patch };
      return { ...d, sections };
    });
  }

  /** Đã có khối khác (không tính dòng `exceptIndex`) dùng mã này chưa — so không phân biệt hoa/thường. */
  isSectionCodeTaken(code: string, exceptIndex: number = -1): boolean {
    const wanted = code.trim().toUpperCase();
    return (this.draft().sections || []).some(
      (s, i) => i !== exceptIndex && (s.sectionCode ?? '').trim().toUpperCase() === wanted,
    );
  }

  /**
   * Đổi mã khối. Trường và lưới đang gán khối này đi THEO mã mới — nếu không chúng thành mồ côi (backend
   * chặn vì `SECTION_CODE` không còn là khối có thật).
   */
  renameSection(index: number, sectionCode: string): void {
    this.draft.update((d) => {
      const sections = [...(d.sections || [])];
      const oldCode = sections[index].sectionCode;
      sections[index] = { ...sections[index], sectionCode };
      if (oldCode === sectionCode) {
        return { ...d, sections };
      }
      const fields = (d.fields || []).map((f) => (f.sectionCode === oldCode ? { ...f, sectionCode } : f));
      const grids = (d.grids || []).map((g) => (g.sectionCode === oldCode ? { ...g, sectionCode } : g));
      return { ...d, sections, fields, grids };
    });
  }

  /** Khối nhận trường mới: khối đầu đã có trường; chưa có thì khối đầu không chứa lưới; cuối cùng là khối đầu tiên. */
  private defaultFieldSection(): string {
    const d = this.draft();
    const sections = d.sections || [];
    const withFields = sections.find((s) => (d.fields || []).some((f) => f.sectionCode === s.sectionCode));
    const withoutGrids = sections.find((s) => !(d.grids || []).some((g) => g.sectionCode === s.sectionCode));
    return (withFields ?? withoutGrids ?? sections[0])?.sectionCode || '';
  }

  /** Số trường + số lưới đang nằm trong khối. */
  sectionContent(sectionCode: string): { fields: number; grids: number } {
    const d = this.draft();
    return {
      fields: (d.fields || []).filter((f) => f.sectionCode === sectionCode).length,
      grids: (d.grids || []).filter((g) => g.sectionCode === sectionCode).length,
    };
  }

  moveSection(index: number, dir: -1 | 1): void {
    this.reorder('sections', index, index + dir);
  }

  /**
   * Xoá khối — trường mồ côi dồn sang khối đầu tiên còn lại. Lưới thì thôi thuộc khối (vẽ cuối form, mang tên riêng):
   * dồn vào khối khác là âm thầm đổi bố cục khối đó, và vị trí cũ đếm theo trường của khối đã xoá.
   */
  removeSection(index: number): void {
    this.draft.update((d) => {
      const sections = [...(d.sections || [])];
      const dead = sections[index];
      sections.splice(index, 1);
      const fallback = sections[0]?.sectionCode || '';
      const fields = (d.fields || []).map((f) =>
        f.sectionCode === dead.sectionCode ? { ...f, sectionCode: fallback } : f,
      );
      const grids = (d.grids || []).map((g) =>
        g.sectionCode === dead.sectionCode ? { ...g, sectionCode: null, sortOrder: null } : g,
      );
      return { ...d, sections, fields, grids };
    });
  }

  // ============================================================
  // FIELDS (tab "Trường trên form")
  // ============================================================

  addField(fieldKey: string): void {
    const sec0 = this.defaultFieldSection();
    const meta = this.fieldMeta(fieldKey);
    const field: DocTypeField = {
      fieldKey,
      // Nhãn lấy sẵn từ Từ điển trường; vẫn sửa riêng cho chứng từ này được ở ô "Nhãn"
      label: meta?.labelVi?.trim() || undefined,
      sectionCode: sec0,
      widget: this.autoWidget(fieldKey),
      sourceKind: meta?.sourceKind || null,
      sourceRef: meta?.sourceRef || null,
      colSpan: 1,
      status: 1,
      params: [],
    };
    this.draft.update((d) => ({ ...d, fields: [...(d.fields || []), field] }));
    this.proposeListCol(fieldKey);
    if (this.isSystemKey(fieldKey)) {
      this.setFieldRequired(fieldKey, true);
    }
  }

  private autoWidget(fieldKey: string): string {
    const meta = this.fieldMeta(fieldKey);
    if (!meta) {
      return 'INPUT';
    }
    if (meta.dataType === 'DATE') {
      return 'DATE';
    }
    if (meta.dataType === 'NUMBER') {
      return 'NUMBER';
    }
    if (meta.sourceKind) {
      return 'SELECT';
    }
    return 'INPUT';
  }

  isFieldRequired(fieldKey: string): boolean {
    return (this.draft().rules || []).some(
      (rule) => rule.fieldKey === fieldKey && !rule.gridKey && rule.ruleKind === 'REQUIRED' && rule.status !== 0,
    );
  }

  setFieldRequired(fieldKey: string, required: boolean, gridKey?: string | null): void {
    // Luật Bắt buộc nhập của khoá hệ thống bị khoá — không bỏ được (§4.6).
    if (!required && this.isSystemKey(fieldKey)) {
      return;
    }
    this.draft.update((d) => {
      const rules = [...(d.rules || [])];
      const index = rules.findIndex((rule) => rule.fieldKey === fieldKey
        && (rule.gridKey || null) === (gridKey || null) && rule.ruleKind === 'REQUIRED');
      if (required && index < 0) {
        rules.push({ fieldKey, ...(gridKey ? { gridKey } : {}), ruleKind: 'REQUIRED', severity: 'ERROR', status: 1 });
      } else if (required && index >= 0) {
        rules[index] = { ...rules[index], status: 1 };
      } else if (!required && index >= 0) {
        rules.splice(index, 1);
      }
      return { ...d, rules };
    });
  }

  updateField(index: number, patch: Partial<DocTypeField>): void {
    this.draft.update((d) => {
      const fields = [...(d.fields || [])];
      fields[index] = { ...fields[index], ...patch };
      return { ...d, fields };
    });
  }

  moveField(index: number, dir: -1 | 1): void {
    this.reorder('fields', index, index + dir);
  }

  removeField(index: number): void {
    this.draft.set(this.afterRemovingField(index).draft);
  }

  /** Số mục cấu hình (luật · lấy dữ liệu ngoài · cột danh sách · phụ thuộc/tham số) bị gỡ theo nếu bỏ trường này. */
  fieldRemovalImpact(index: number): number {
    return this.afterRemovingField(index).lost;
  }

  private afterRemovingField(index: number): PruneResult {
    const before = this.draft();
    const fields = [...(before.fields || [])];
    fields.splice(index, 1);
    return pruneReferences(before, { ...before, fields });
  }

  addFieldParam(fieldIndex: number): void {
    this.draft.update((d) => {
      const fields = [...(d.fields || [])];
      const params = [
        ...(fields[fieldIndex].params || []),
        { paramName: '', fromFieldKey: '', fixedValue: '', sortOrder: (fields[fieldIndex].params?.length || 0) + 1 },
      ];
      fields[fieldIndex] = { ...fields[fieldIndex], params };
      return { ...d, fields };
    });
  }

  updateFieldParam(fieldIndex: number, paramIndex: number, patch: Partial<DocTypeFieldParam>): void {
    this.draft.update((d) => {
      const fields = [...(d.fields || [])];
      const params = [...(fields[fieldIndex].params || [])];
      params[paramIndex] = { ...params[paramIndex], ...patch };
      if (patch.fromFieldKey) {
        params[paramIndex].fixedValue = null;
      }
      if (patch.fixedValue) {
        params[paramIndex].fromFieldKey = null;
      }
      fields[fieldIndex] = { ...fields[fieldIndex], params };
      return { ...d, fields };
    });
  }

  removeFieldParam(fieldIndex: number, paramIndex: number): void {
    this.draft.update((d) => {
      const fields = [...(d.fields || [])];
      const params = [...(fields[fieldIndex].params || [])];
      params.splice(paramIndex, 1);
      fields[fieldIndex] = { ...fields[fieldIndex], params };
      return { ...d, fields };
    });
  }

  // ============================================================
  // GRIDS (tab "Lưới trong form")
  // ============================================================

  /** Thêm lưới — từ MẪU LƯỚI (GOODS · SERIAL · WEIGH) hoặc lưới trống `GRID{n}` khi không truyền mẫu. */
  addGrid(seed?: GridSeed): void {
    const currentGrids = this.draft().grids || [];
    const usedKeys = new Set([
      ...currentGrids.map((item) => item.gridKey.toUpperCase()),
      ...(this.draft().sections || []).map((item) => item.sectionCode.toUpperCase()),
    ]);
    let gridKey: string;
    if (seed && !usedKeys.has(seed.code.toUpperCase())) {
      gridKey = seed.code;
    } else {
      let suffix = currentGrids.length + 1;
      while (usedKeys.has(`GRID${suffix}`)) {
        suffix++;
      }
      gridKey = `GRID${suffix}`;
    }
    // Cột của mẫu phải có trong Từ điển trường (backend chặn khoá không tồn tại / hết hiệu lực).
    const known = this.fieldKeyOptionByValue();
    const cols = seed ? seed.cols.filter((col) => known.size === 0 || known.has(col)) : [];
    const grid: DocTypeGrid = {
      gridKey,
      name: seed?.name ?? `Lưới ${gridKey.replace(/^GRID/, '')}`,
      allowAddRow: 1,
      allowDelRow: 1,
      allowImportXls: seed?.allowImportXls ?? 0,
      sourceKind: seed?.sourceKind ?? 'MANUAL',
      hasTotalRow: seed?.hasTotalRow ?? 0,
      status: 1,
      cols,
      params: (seed?.params ?? [])
        .filter((p) => !p.fromFieldKey || cols.includes(p.fromFieldKey))
        .map((p, i) => ({ ...p, sortOrder: i + 1 })),
    };
    // Lưới mới nằm trong khối mới của riêng nó (vẽ như cũ); đổi sang khối khác ở cột "Khối" của tab Lưới
    const section: DocTypeSection = {
      sectionCode: gridKey,
      name: grid.name,
      kind: 'FIELDS',
      colCount: 2,
      collapsible: 0,
      defaultOpen: 1,
      status: 1,
    };
    this.draft.update((d) => ({
      ...d,
      grids: [...(d.grids || []), { ...grid, sectionCode: gridKey }],
      sections: [...(d.sections || []), section],
    }));
    for (const key of cols) {
      this.proposeListCol(key);
    }
  }

  updateGrid(index: number, patch: Partial<DocTypeGrid>): void {
    this.draft.update((d) => {
      const grids = [...(d.grids || [])];
      const oldGrid = grids[index];
      grids[index] = { ...oldGrid, ...patch };
      // Đổi mã lưới: dòng ánh xạ mẫu in trỏ vào lưới cũ đi theo mã mới, không thì mất vùng lặp.
      const templateFields =
        patch.gridKey !== undefined && patch.gridKey !== oldGrid.gridKey
          ? (d.templateFields || []).map((t) => (t.gridKey === oldGrid.gridKey ? { ...t, gridKey: patch.gridKey } : t))
          : d.templateFields;
      const rules = patch.gridKey !== undefined && patch.gridKey !== oldGrid.gridKey
        ? (d.rules || []).map((r) => r.gridKey === oldGrid.gridKey ? { ...r, gridKey: patch.gridKey } : r) : d.rules;
      return { ...d, grids, templateFields, rules };
    });
  }

  /** Xoá lưới — bỏ vùng lặp của dòng mẫu in trỏ vào lưới này; khối chứa nó còn rỗng (không trường, không lưới) thì xoá theo. */
  removeGrid(index: number): void {
    this.draft.set(this.afterRemovingGrid(index).draft);
  }

  /** Số mục cấu hình bị gỡ theo nếu xoá lưới này (luật · lấy dữ liệu ngoài · cột danh sách · tham số… dùng cột của lưới). */
  gridRemovalImpact(index: number): number {
    return this.afterRemovingGrid(index).lost;
  }

  private afterRemovingGrid(index: number): PruneResult {
    const before = this.draft();
    const grids = [...(before.grids || [])];
    const { gridKey, sectionCode } = grids[index];
    grids.splice(index, 1);
    const templateFields = (before.templateFields || []).map((t) => (t.gridKey === gridKey ? { ...t, gridKey: null } : t));
    const emptied = !!sectionCode
      && !grids.some((g) => g.sectionCode === sectionCode)
      && !(before.fields || []).some((f) => f.sectionCode === sectionCode);
    const sections = emptied ? (before.sections || []).filter((s) => s.sectionCode !== sectionCode) : before.sections;
    return pruneReferences(before, { ...before, grids, templateFields, sections });
  }

  addGridCol(gridIndex: number, fieldKey: string): void {
    this.draft.update((d) => {
      const grids = [...(d.grids || [])];
      grids[gridIndex] = { ...grids[gridIndex], cols: [...(grids[gridIndex].cols || []), fieldKey] };
      return { ...d, grids };
    });
    this.proposeListCol(fieldKey);
    if (this.isSystemKey(fieldKey)) {
      this.setFieldRequired(fieldKey, true, this.draft().grids?.[gridIndex]?.gridKey);
    }
  }

  removeGridCol(gridIndex: number, colIndex: number): void {
    const before = this.draft();
    const grids = [...(before.grids || [])];
    const cols = [...(grids[gridIndex].cols || [])];
    const [removed] = cols.splice(colIndex, 1);
    // Cột đang dùng để tách bảng bị gỡ ⇒ thôi tách
    const groupByField = grids[gridIndex].groupByField === removed ? null : grids[gridIndex].groupByField;
    grids[gridIndex] = { ...grids[gridIndex], cols, groupByField };
    this.draft.set(pruneReferences(before, { ...before, grids }).draft);
  }

  addGridParam(gridIndex: number): void {
    this.draft.update((d) => {
      const grids = [...(d.grids || [])];
      const params = [
        ...(grids[gridIndex].params || []),
        { paramName: '', fromFieldKey: '', fixedValue: '', sortOrder: (grids[gridIndex].params?.length || 0) + 1 },
      ];
      grids[gridIndex] = { ...grids[gridIndex], params };
      return { ...d, grids };
    });
  }

  updateGridParam(gridIndex: number, paramIndex: number, patch: Partial<DocTypeGridParam>): void {
    this.draft.update((d) => {
      const grids = [...(d.grids || [])];
      const params = [...(grids[gridIndex].params || [])];
      params[paramIndex] = { ...params[paramIndex], ...patch };
      if (patch.fromFieldKey) {
        params[paramIndex].fixedValue = null;
      }
      if (patch.fixedValue) {
        params[paramIndex].fromFieldKey = null;
      }
      grids[gridIndex] = { ...grids[gridIndex], params };
      return { ...d, grids };
    });
  }

  removeGridParam(gridIndex: number, paramIndex: number): void {
    this.draft.update((d) => {
      const grids = [...(d.grids || [])];
      const params = [...(grids[gridIndex].params || [])];
      params.splice(paramIndex, 1);
      grids[gridIndex] = { ...grids[gridIndex], params };
      return { ...d, grids };
    });
  }

  // ============================================================
  // RULES (tab "Luật kiểm tra")
  // ============================================================

  addRule(): void {
    const [grid, field] = (this.ruleTargetOptions()[0]?.value || '').split('::');
    const rule: DocFieldRule = { fieldKey: field ?? grid, ...(field ? { gridKey: grid } : {}),
      ruleKind: 'REQUIRED', severity: 'ERROR', status: 1 };
    this.draft.update((d) => ({ ...d, rules: [...(d.rules || []), rule] }));
  }

  updateRule(index: number, patch: Partial<DocFieldRule>): void {
    this.draft.update((d) => {
      const rules = [...(d.rules || [])];
      rules[index] = { ...rules[index], ...patch };
      return { ...d, rules };
    });
  }

  removeRule(index: number): void {
    const rule = this.draft().rules?.[index];
    if (rule && this.isLockedRule(rule)) {
      return;
    }
    this.draft.update((d) => {
      const rules = [...(d.rules || [])];
      rules.splice(index, 1);
      return { ...d, rules };
    });
  }

  // ============================================================
  // LOOKUPS (tab "Lấy dữ liệu ngoài")
  // ============================================================

  addLookup(): void {
    const first = this.ownFieldKeys()[0] || '';
    const lookup: DocTypeLookup = {
      triggerField: first,
      // Để TRỐNG: điểm kết nối do người dùng tự chọn (§4.7), không đoán "điểm đầu tiên".
      endpointCode: '',
      onEditMode: 'KEEP_SNAPSHOT',
      fillMode: 'FILL_IF_EMPTY',
      status: 1,
      map: [],
    };
    this.draft.update((d) => ({ ...d, lookups: [...(d.lookups || []), lookup] }));
  }

  updateLookup(index: number, patch: Partial<DocTypeLookup>): void {
    this.draft.update((d) => {
      const lookups = [...(d.lookups || [])];
      lookups[index] = { ...lookups[index], ...patch };
      return { ...d, lookups };
    });
  }

  removeLookup(index: number): void {
    this.draft.update((d) => {
      const lookups = [...(d.lookups || [])];
      lookups.splice(index, 1);
      return { ...d, lookups };
    });
  }

  addLookupMap(lookupIndex: number): void {
    this.draft.update((d) => {
      const lookups = [...(d.lookups || [])];
      const first = this.ownFieldKeys()[0] || '';
      const map = [
        ...(lookups[lookupIndex].map || []),
        { jsonPath: `$.data.field${(lookups[lookupIndex].map?.length || 0) + 1}`, fieldKey: first, status: 1 },
      ];
      lookups[lookupIndex] = { ...lookups[lookupIndex], map };
      return { ...d, lookups };
    });
  }

  updateLookupMap(lookupIndex: number, mapIndex: number, patch: Partial<DocTypeLookupMap>): void {
    this.draft.update((d) => {
      const lookups = [...(d.lookups || [])];
      const map = [...(lookups[lookupIndex].map || [])];
      map[mapIndex] = { ...map[mapIndex], ...patch };
      lookups[lookupIndex] = { ...lookups[lookupIndex], map };
      return { ...d, lookups };
    });
  }

  removeLookupMap(lookupIndex: number, mapIndex: number): void {
    this.draft.update((d) => {
      const lookups = [...(d.lookups || [])];
      const map = [...(lookups[lookupIndex].map || [])];
      map.splice(mapIndex, 1);
      lookups[lookupIndex] = { ...lookups[lookupIndex], map };
      return { ...d, lookups };
    });
  }

  // ============================================================
  // TEMPLATE FIELDS (tab "Mẫu in")
  // ============================================================

  addTemplateField(): void {
    const field: DocTemplateField = { placeholder: '', sourceKind: 'ATTR', status: 1 };
    this.draft.update((d) => ({ ...d, templateFields: [...(d.templateFields || []), field] }));
  }

  updateTemplateField(index: number, patch: Partial<DocTemplateField>): void {
    this.draft.update((d) => {
      const templateFields = [...(d.templateFields || [])];
      templateFields[index] = { ...templateFields[index], ...patch };
      return { ...d, templateFields };
    });
  }

  removeTemplateField(index: number): void {
    this.draft.update((d) => {
      const templateFields = [...(d.templateFields || [])];
      templateFields.splice(index, 1);
      return { ...d, templateFields };
    });
  }

  /**
   * "Quét placeholder": thêm một dòng ánh xạ cho mỗi placeholder `${...}` ĐỌC TỪ TỆP MẪU mà chưa có dòng. Đoán nguồn
   * từ tên: `SIGNER_NAME` → Chữ ký; khoá `STORAGE=HEADER` (vd `DOC_NO`, `DOC_DATE`) → Cột DOC_HEADER; khoá của chứng từ →
   * Giá trị DOC_ATTR (cột của đúng một lưới thì kèm vùng lặp của lưới đó). Không đoán được thì để người dùng chọn khoá.
   * Trả về số dòng đã thêm.
   */
  addScannedPlaceholders(placeholders: readonly string[]): number {
    let added = 0;
    this.draft.update((d) => {
      const templateFields = [...(d.templateFields || [])];
      const have = new Set(templateFields.map((t) => t.placeholder));
      for (const placeholder of placeholders) {
        if (have.has(placeholder)) {
          continue;
        }
        const name = placeholder.replace(/^\$\{/, '').replace(/\}$/, '').trim();
        templateFields.push({ placeholder, ...this.guessPlaceholderSource(name, d), status: 1 });
        have.add(placeholder);
        added++;
      }
      return { ...d, templateFields };
    });
    return added;
  }

  private guessPlaceholderSource(name: string, d: DocType): Pick<DocTemplateField, 'sourceKind' | 'fieldKey' | 'gridKey'> {
    const key = name.toUpperCase();
    if (key === 'SIGNER_NAME') {
      return { sourceKind: 'SIGNATURE', fieldKey: key };
    }
    if (key === 'DOC_NO' || key === 'DOC_DATE' || this.fieldMeta(key)?.storage === 'HEADER') {
      return { sourceKind: 'HEADER', fieldKey: key };
    }
    const isHeaderField = (d.fields || []).some((f) => f.fieldKey === key);
    const grid = isHeaderField ? undefined : (d.grids || []).find((g) => (g.cols || []).includes(key));
    if (grid) {
      return { sourceKind: 'ATTR', fieldKey: key, gridKey: grid.gridKey };
    }
    if (isHeaderField || this.fieldMeta(key)) {
      return { sourceKind: 'ATTR', fieldKey: key };
    }
    return { sourceKind: 'ATTR' };
  }

  // ============================================================
  // LIST COLS (tab "Màn danh sách")
  // ============================================================

  addListCol(fieldKey: string): void {
    const meta = this.fieldMeta(fieldKey);
    const col: DocTypeListCol = {
      fieldKey,
      label: meta?.label.split(' — ')[1] || fieldKey,
      inAdvFilter: 0,
      filterOp: null,
      inQuickSearch: 0,
      isDefault: 1,
      isSortable: 1,
      widthPx: 150,
      clickAction: meta?.clickAction || null,
      clickTarget: meta?.clickTarget || null,
      status: 1,
    };
    this.draft.update((d) => ({ ...d, listCols: [...(d.listCols || []), col] }));
  }

  /** Đề xuất vào bản nháp, người cấu hình vẫn bỏ cột trước khi Lưu được. */
  private proposeListCol(fieldKey: string): void {
    if (this.fieldMeta(fieldKey)?.showInList === 1
      && !(this.draft().listCols || []).some((c) => c.fieldKey === fieldKey)) {
      this.addListCol(fieldKey);
    }
  }

  updateListCol(index: number, patch: Partial<DocTypeListCol>): void {
    this.draft.update((d) => {
      const listCols = [...(d.listCols || [])];
      listCols[index] = { ...listCols[index], ...patch };
      return { ...d, listCols };
    });
  }

  moveListCol(index: number, dir: -1 | 1): void {
    this.reorder('listCols', index, index + dir);
  }

  removeListCol(index: number): void {
    this.draft.update((d) => {
      const listCols = [...(d.listCols || [])];
      listCols.splice(index, 1);
      return { ...d, listCols };
    });
  }
}
