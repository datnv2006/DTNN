import { isSourceDefaultExpr } from './document-field-dependency.util';

/**
 * Bố cục lưới 12 cột cho form chứng từ động, dùng cho workspace.
 * - Section.colCount (1..3): số cột của khối.
 * - Field.colSpan: số cột mà trường chiếm trong khối.
 */

const DEFAULT_COL_COUNT = 2;
const GRID_COLUMNS = 12;

export function resolveColSpanClass(colSpan?: number, widget?: string, sectionColCount?: number): string {
  // TEXTAREA / RICHTEXT mặc định full hàng, nhưng nếu đã cấu hình colSpan thì tôn trọng cấu hình
  if (['TEXTAREA', 'RICHTEXT'].includes((widget || '').toUpperCase()) && (Number(colSpan) || 0) <= 0) {
    return 'col-span-12';
  }

  const totalCols = Number(sectionColCount) > 0 ? Number(sectionColCount) : DEFAULT_COL_COUNT;
  // Khối 1 cột: mọi trường chiếm trọn hàng
  if (totalCols === 1) {
    return 'col-span-12';
  }

  const span = Math.min(Math.max(Number(colSpan) || 1, 1), totalCols);
  return `col-span-${Math.round((GRID_COLUMNS / totalCols) * span)}`;
}

/**
 * Sắp xếp item form theo đúng thứ tự khối đã cấu hình (SORT_ORDER của section), rồi theo thứ tự
 * trường trong khối. Library `cmm-dynamic-form` gom group theo lần xuất hiện đầu tiên nên chỉ cần
 * sắp mảng là đúng thứ tự hiển thị. Group không thuộc section nào ('default') xếp cuối.
 * Giữ ổn định theo thứ tự section trả về khi `sortOrder` trùng nhau.
 */
export function sortItemsBySectionOrder<T extends { group?: string | number; order?: number }>(
  items: T[],
  sections: { sectionCode?: string; sortOrder?: number }[] | undefined,
): T[] {
  const rank = new Map<string, number>();
  (sections ?? [])
    .map((s, index) => ({ code: (s.sectionCode ?? '').trim().toUpperCase(), sort: s.sortOrder ?? 0, index }))
    .filter((s) => s.code)
    .sort((a, b) => a.sort - b.sort || a.index - b.index)
    .forEach((s, i) => {
      if (!rank.has(s.code)) {
        rank.set(s.code, i);
      }
    });

  const rankOf = (group?: string | number): number =>
    rank.get(String(group ?? '').trim().toUpperCase()) ?? Number.MAX_SAFE_INTEGER;

  return [...items].sort((a, b) => {
    const ra = rankOf(a.group);
    const rb = rankOf(b.group);
    if (ra !== rb) {
      return ra < rb ? -1 : 1;
    }
    if (a.group !== b.group) {
      return String(a.group || '').localeCompare(String(b.group || ''));
    }
    return (a.order || 0) - (b.order || 0);
  });
}

/** Nguồn danh sách chọn do backend phân giải (SQL chạy câu SELECT, API gọi điểm kết nối). AP_DOMAIN/STATIC xử lý tại FE. */
export function isRemoteOptionSource(sourceKind?: string | null): boolean {
  const kind = (sourceKind ?? '').toUpperCase();
  // SIGNER: cán bộ giữ vai ký theo kho của ô cha — backend tự tra
  return kind === 'SQL' || kind === 'API' || kind === 'SIGNER';
}

/**
 * Câu hiện khi lưới rỗng riêng của từng chứng từ (`null` = dùng câu chung). Biên bản giao nhận xuất: bảng hàng rỗng hiện
 * "Chưa khai báo hàng hóa." (bien-ban-giao-nhan.md).
 */
export function gridEmptyMessageFor(docCode: string | null | undefined, gridKey: string): string | null {
  return (docCode ?? '').trim().toUpperCase() === 'BBGN_X' && gridKey.trim().toUpperCase() === 'GOODS'
    ? 'Chưa khai báo hàng hóa.'
    : null;
}

/** Chứng từ xuất hàng mà khối đầu "Thông tin chung" không hiện tiêu đề (md: khối đầu không tên). */
const UNTITLED_INFO_SECTION_DOC_CODES: ReadonlySet<string> = new Set(['QDXH', 'LXK', 'PXK', 'BBGN_X']);
const INFO_SECTION_TITLE = 'Thông tin chung';

/**
 * Tiêu đề khối trên form: khối "Thông tin chung" của QĐ / LXK / PXK / BBGN_X xuất hàng là khối đầu KHÔNG tên ⇒ trả rỗng
 * (thư viện form chỉ vẽ tiêu đề khi nhãn khác rỗng). Chứng từ và khối khác giữ nguyên.
 */
/**
 * Khối trường có mã bắt đầu `NOTITLE_` không vẽ tiêu đề — vd thanh tổng hợp chỉ tiêu nằm ngay dưới bảng (PKTCL). Bật bằng MÃ
 * khối chứ không bằng tên trống: khi lưu cấu hình, BE điền tên = mã nếu để trống, mã thì giữ nguyên.
 */
export const UNTITLED_SECTION_PREFIX = 'NOTITLE_';

export function isUntitledSection(sectionCode: string | null | undefined): boolean {
  return (sectionCode ?? '').trim().toUpperCase().startsWith(UNTITLED_SECTION_PREFIX);
}

export function sectionTitleFor(docCode: string | null | undefined, title: string): string {
  return title === INFO_SECTION_TITLE && UNTITLED_INFO_SECTION_DOC_CODES.has((docCode ?? '').trim().toUpperCase()) ? '' : title;
}

/**
 * Chứng từ bật tự điền gợi ý cho cột lưới nhập chữ / ngày. Hiện chỉ Biên bản lấy mẫu (BBLM, BBLM_VT — chức vụ theo người được chọn ở
 * bảng thành phần, vẫn sửa được); chứng từ khác dù có cột lưới khai
 * `SOURCE_VALUE()` (vd Tên hàng của lưới GOODS ở BBGN) giữ nguyên cách chạy cũ. Thêm mã vào đây khi chứng từ khác cần.
 */
const GRID_SOURCE_SUGGEST_DOC_TYPES: ReadonlySet<string> = new Set(['BBLM', 'BBLM_VT']);

/**
 * Cột lưới nhập chữ / ngày của chứng từ trong {@link GRID_SOURCE_SUGGEST_DOC_TYPES} khai `DEFAULT_EXPR = SOURCE_VALUE()` trên
 * nguồn SQL/API: nguồn trả đúng 1 giá trị thì điền gợi ý vào ô còn trống, người dùng vẫn sửa được (vd Tên nhà thầu, Ngày kết
 * thúc nhập theo biên bản nhập đầy kho của lô). Phải khai tường minh trên cột nên cột INPUT / DATE khác không đổi cách chạy.
 */
export function isSourceSuggestCol(
  docCode: string | null | undefined,
  col: { widget?: string | null; sourceKind?: string | null; defaultExpr?: string | null },
): boolean {
  const widget = (col.widget ?? '').toUpperCase();
  return (
    GRID_SOURCE_SUGGEST_DOC_TYPES.has((docCode ?? '').trim().toUpperCase()) &&
    (widget === 'INPUT' || widget === 'DATE') &&
    isRemoteOptionSource(col.sourceKind) &&
    isSourceDefaultExpr(col.defaultExpr)
  );
}

/**
 * Ô số là NĂM (khoá `YEAR` hoặc kết thúc `_YEAR`: MFG_YEAR, PLAN_YEAR, INSPECTION_YEAR…) — hiện và nhập không có dấu ngăn
 * nghìn (2026, không phải 2.026), không có phần thập phân.
 */
export function isYearFieldKey(fieldKey?: string | null): boolean {
  return /(^|_)YEAR$/i.test((fieldKey ?? '').trim());
}

/**
 * Ô số là ĐẠI LƯỢNG (khối lượng, tiền, số bao…) ⇒ hiện dấu `.` ngăn nghìn. Không gồm năm, mã/ID (ORG_UNIT_ID, LOT_ID —
 * lưu số nhưng hiện tên), số hiệu (IE_BATCH_NO, INSPECTION_PERIOD_NO) và vị trí kho đã chọn.
 */
export function isGroupedNumberKey(fieldKey?: string | null): boolean {
  const key = (fieldKey ?? '').trim();
  return key.length > 0 && !isYearFieldKey(key) && !/(_ID|_NO|LOCATION)$/i.test(key);
}

/** Chuỗi là một số thuần (`100000`, `-12.5`) — chữ đã tra nhãn (tên Ngăn, Lô…) thì không phải. */
export function isPlainNumberText(text: string): boolean {
  return /^-?\d+(\.\d+)?$/.test(text.trim());
}

/**
 * Khoá cache danh sách chọn nguồn SQL/API của một cột lưới. Phải kèm gridKey: cùng một fieldKey
 * (vd MEMBER_NAME) có thể nằm ở nhiều lưới với câu SQL riêng của từng lưới.
 */
export function sqlColOptionKey(gridKey: string, fieldKey: string): string {
  return `SQL:${gridKey}:${fieldKey}`;
}

export type FormLayoutSegment<TItem, TGrid> =
  | { kind: 'form'; key: string; items: TItem[] }
  | { kind: 'title'; key: string; title: string; sectionCode: string; gridKeys: string[]; items: TItem[] }
  /** `blockGridKeys` rỗng = lưới đứng riêng một khối (luôn mang tên); khác rỗng = các lưới cùng khối, tên lưới hiện khi
   *  từ 2 lưới trong đó ĐANG hiện (khối gom lưới theo chế độ: mỗi lúc chỉ 1 lưới hiện thì tiêu đề khối là đủ). */
  | { kind: 'grid'; key: string; grid: TGrid; blockGridKeys: string[] };

type LayoutGrid = { gridKey: string; sortOrder?: number | null; sectionCode?: string | null; orderInSection?: number | null };
type LayoutSection = { sectionCode?: string; sortOrder?: number; name?: string; sectionName?: string };

const upper = (value: unknown): string => String(value ?? '').trim().toUpperCase();

/** Thẻ xem trước workspace chèn ngay sau ô cha — không phải trường cấu hình, không tính vào vị trí lưới. */
const PREVIEW_CARD_PREFIX = '__PREVIEW_CARD_';

type LayoutBlock<TItem, TGrid> = { code: string; sort: number; seq: number; items: TItem[]; grids: TGrid[] };

function indexSections(sections: LayoutSection[] | undefined): Map<string, LayoutSection> {
  const byCode = new Map<string, LayoutSection>();
  for (const s of sections ?? []) {
    const code = upper(s.sectionCode);
    if (code && !byCode.has(code)) {
      byCode.set(code, s);
    }
  }
  return byCode;
}

/** Gom trường theo `group`, lưới theo `sectionCode`, rồi xếp khối theo SORT_ORDER (trống = cuối, giữ thứ tự gặp). */
function groupIntoBlocks<TItem extends { group?: string | number }, TGrid extends LayoutGrid>(
  items: TItem[],
  grids: TGrid[],
  sectionByCode: Map<string, LayoutSection>,
): LayoutBlock<TItem, TGrid>[] {
  const blocks = new Map<string, LayoutBlock<TItem, TGrid>>();
  const blockOf = (code: string, sort: number | null | undefined): LayoutBlock<TItem, TGrid> => {
    let block = blocks.get(code);
    if (!block) {
      block = { code, sort: sort ?? Number.MAX_SAFE_INTEGER, seq: blocks.size, items: [], grids: [] };
      blocks.set(code, block);
    }
    return block;
  };
  for (const item of items) {
    const code = upper(item.group);
    blockOf(code, sectionByCode.get(code)?.sortOrder).items.push(item);
  }
  for (const grid of grids) {
    const code = upper(grid.sectionCode);
    // Lưới không thuộc khối nào: khối riêng mang khoá lưới, vị trí = sortOrder của lưới
    const key = code || `#GRID:${upper(grid.gridKey)}`;
    blockOf(key, code ? (grid.sortOrder ?? sectionByCode.get(code)?.sortOrder) : grid.sortOrder).grids.push(grid);
  }
  return [...blocks.values()].sort((a, b) => a.sort - b.sort || a.seq - b.seq);
}

/**
 * Bố cục form theo KHỐI (tab "Khối trên form"). Từ 29/10 một khối trộn trường + nhiều lưới (`grid.sectionCode`). Trường
 * theo thứ tự sẵn có; lưới đứng sau `orderInSection` trường đầu của khối (0 = đầu khối, trống = cuối khối). KHÔNG so với
 * `order` của trường: số đó đánh liên tục cả form.
 * - Khối chỉ có đúng 1 lưới: vẽ như cũ — thẻ lưới mang tên lưới, không tiêu đề khối.
 * - Khối chỉ có trường: như cũ, tiêu đề là nhãn nhóm của thư viện form.
 * - Khối có lưới (trộn trường, hoặc ≥2 lưới): tiêu đề khối là đoạn `title` ở đầu khối (kèm lưới + trường của khối để
 *   workspace biết khi nào ẩn), mọi trường trong khối bỏ nhãn nhóm. Tên lưới chỉ hiện khi từ 2 lưới của khối đang hiện.
 * - Khối xếp theo SORT_ORDER; lưới không thuộc khối nào xếp theo `sortOrder` của nó (trống = cuối form).
 * Đoạn trường liền nhau (kể cả khác khối) gộp chung một `form`. `items` phải là kết quả của {@link sortItemsBySectionOrder}.
 */
export function buildLayoutSegments<
  TItem extends { key?: string; group?: string | number; order?: number; groupLabel?: string },
  TGrid extends LayoutGrid,
>(items: TItem[], grids: TGrid[], sections: LayoutSection[] | undefined): FormLayoutSegment<TItem, TGrid>[] {
  const sectionByCode = indexSections(sections);
  const blocks = groupIntoBlocks(items, grids, sectionByCode);

  const segments: FormLayoutSegment<TItem, TGrid>[] = [];
  let run: TItem[] = [];
  const flushRun = (): void => {
    if (run.length) {
      segments.push({ kind: 'form', key: `form:${String(run[0].group ?? '')}:${segments.length}`, items: run });
      run = [];
    }
  };

  for (const block of blocks) {
    if (!block.items.length && block.grids.length === 1) {
      flushRun();
      segments.push({ kind: 'grid', key: `grid:${block.grids[0].gridKey}`, grid: block.grids[0], blockGridKeys: [] });
      continue;
    }
    const blockGridKeys = block.grids.map((g) => g.gridKey);
    const gridsInOrder = [...block.grids].sort(
      (a, b) => (a.orderInSection ?? Number.MAX_SAFE_INTEGER) - (b.orderInSection ?? Number.MAX_SAFE_INTEGER),
    );
    // Khối có lưới: tiêu đề khối là đoạn riêng ở đầu khối, trường trong khối bỏ nhãn nhóm — tiêu đề vẫn hiện khi mọi
    // trường bị ẩn (nhãn nhóm của thư viện form ẩn theo trường) mà lưới còn hiện, và ngược lại.
    const section = sectionByCode.get(block.code);
    const title = section?.name || section?.sectionName || '';
    let titled = false;
    if (title && block.grids.length) {
      flushRun();
      segments.push({
        kind: 'title',
        key: `title:${block.code}`,
        title,
        sectionCode: section?.sectionCode ?? block.code,
        gridKeys: block.grids.map((g) => g.gridKey),
        items: block.items,
      });
      titled = true;
    }
    let fieldIdx = 0;
    let fieldCount = 0;
    // Đẩy trường tới khi đủ `until` trường thật; thẻ xem trước đi liền ô cha nên không bị lưới chen vào giữa
    const pushFields = (until: number): void => {
      while (fieldIdx < block.items.length) {
        const item = block.items[fieldIdx];
        const isCard = String(item.key ?? '').startsWith(PREVIEW_CARD_PREFIX);
        if (!isCard && fieldCount >= until) {
          break;
        }
        run.push(titled ? { ...item, groupLabel: '' } : item);
        fieldIdx++;
        fieldCount += isCard ? 0 : 1;
      }
      if (fieldIdx > 0) {
        titled = true;
      }
    };
    for (const grid of gridsInOrder) {
      pushFields(grid.orderInSection ?? Number.MAX_SAFE_INTEGER);
      flushRun();
      titled = true;
      segments.push({ kind: 'grid', key: `grid:${grid.gridKey}`, grid, blockGridKeys });
    }
    pushFields(Number.MAX_SAFE_INTEGER);
  }
  flushRun();
  return segments;
}

/**
 * CSS lưới dùng cho component bọc `<cmm-dynamic-form>` (đặt trong `styles` của component).
 * Các @media PHẢI nằm sau rule col-span: cùng specificity + !important thì rule sau thắng.
 */
export const DOCUMENT_FORM_GRID_STYLES = `
  :host ::ng-deep .cmm-dynamic-form .cmm-form-row {
    display: grid !important;
    grid-template-columns: repeat(12, minmax(0, 1fr)) !important;
    gap: 16px 20px !important;
    align-items: start !important;
    margin-bottom: 0.5rem !important; /* như mb-2 mặc định của core */
  }

  :host ::ng-deep .cmm-dynamic-form .col-span-4 {
    grid-column: span 4 / span 4 !important;
  }
  :host ::ng-deep .cmm-dynamic-form .col-span-6 {
    grid-column: span 6 / span 6 !important;
  }
  :host ::ng-deep .cmm-dynamic-form .col-span-8 {
    grid-column: span 8 / span 8 !important;
  }
  :host ::ng-deep .cmm-dynamic-form .col-span-12 {
    grid-column: 1 / -1 !important;
  }

  @media (max-width: 1024px) {
    :host ::ng-deep .cmm-dynamic-form .col-span-4 {
      grid-column: span 6 / span 6 !important;
    }
    :host ::ng-deep .cmm-dynamic-form .col-span-8 {
      grid-column: 1 / -1 !important;
    }
  }

  @media (max-width: 640px) {
    :host ::ng-deep .cmm-dynamic-form .cmm-form-item {
      grid-column: 1 / -1 !important;
    }
  }
`;
