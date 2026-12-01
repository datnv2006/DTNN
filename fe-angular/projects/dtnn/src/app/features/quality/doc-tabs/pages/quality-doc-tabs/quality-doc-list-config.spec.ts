import type { TemplateRef } from '@angular/core';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import {
  buildFilterDefs,
  effectiveClickAction,
  filterControlNames,
  hiddenFieldKeys,
  isColumnSortable,
  isGroupedNumberColumn,
  isNumberColumn,
  refLinkKey,
  resolveClickUrl,
  sortPropOf,
  toFieldFilters,
  visibleListCols,
} from './quality-doc-list-config';
import { QUALITY_DOC_LIST_COLUMNS, type QualityDocColumnTemplates } from './quality-doc-tabs.const';

type Cfg = Pick<DocType, 'fields' | 'listCols'>;
const cfg = (value: unknown): Cfg => value as Cfg;

describe('IS_DEFAULT — cột ẩn lúc mở màn', () => {
  it('cột IS_DEFAULT=0 bị ẩn', () => {
    const cols = visibleListCols(
      cfg({
        listCols: [
          { fieldKey: 'DOC_NO', isDefault: 1, sortOrder: 1 },
          { fieldKey: 'GOODS_NAME', isDefault: 0, sortOrder: 2 },
        ],
      }),
    );
    expect([...hiddenFieldKeys(cols)]).toEqual(['GOODS_NAME']);
  });

  it('mọi cột đều IS_DEFAULT=0 ⇒ không ẩn cột nào (tránh lưới trắng)', () => {
    const cols = visibleListCols(cfg({ listCols: [{ fieldKey: 'A', isDefault: 0 }, { fieldKey: 'B', isDefault: 0 }] }));
    expect(hiddenFieldKeys(cols).size).toBe(0);
  });
});

describe('IS_SORTABLE — sắp xếp', () => {
  it('chỉ khoá DOC_HEADER mới sắp xếp được', () => {
    expect(sortPropOf('CONTRACT_NO')).toBe('contractNo');
    expect(sortPropOf('docNo')).toBe('docNo');
    expect(sortPropOf('GOODS_NAME')).toBeNull();
    expect(sortPropOf(undefined)).toBeNull();
  });

  it('cột phải bật IS_SORTABLE và là khoá sắp xếp được', () => {
    expect(isColumnSortable({ fieldKey: 'CONTRACT_NO', isSortable: 1 })).toBeTrue();
    expect(isColumnSortable({ fieldKey: 'CONTRACT_NO', isSortable: 0 })).toBeFalse();
    expect(isColumnSortable({ fieldKey: 'GOODS_NAME', isSortable: 1 })).toBeFalse();
  });
});

describe('IN_ADV_FILTER — ô lọc nâng cao', () => {
  const docType = cfg({
    fields: [
      { fieldKey: 'DOC_NO', label: 'Số chứng từ', widget: 'LABEL' },
      { fieldKey: 'HANDOVER_TIME', label: 'Thời gian bàn giao', widget: 'DATE' },
      { fieldKey: 'SAMPLING_ROUND', label: 'Đợt', widget: 'NUMBER' },
      { fieldKey: 'GROUP', label: 'Nhóm', widget: 'SELECT', sourceKind: 'AP_DOMAIN', sourceRef: 'GOODS_CLASS' },
    ],
    listCols: [
      { fieldKey: 'HANDOVER_TIME', sortOrder: 1, inAdvFilter: 1, filterOp: 'BETWEEN', filterSortOrder: 9 },
      { fieldKey: 'DOC_NO', sortOrder: 2, inAdvFilter: 1, filterOp: 'LIKE', filterSortOrder: 1, filterLabel: 'Số BB' },
      { fieldKey: 'APPROVAL_STATUS', sortOrder: 3, inAdvFilter: 1, filterOp: 'EQ', label: 'Trạng thái duyệt', filterSortOrder: 2 },
      { fieldKey: 'SAMPLING_ROUND', sortOrder: 4, inAdvFilter: 1, filterOp: null, filterSortOrder: 3 },
      { fieldKey: 'GROUP', sortOrder: 5, inAdvFilter: 1, filterOp: 'IN', filterSortOrder: 4 },
      { fieldKey: 'IGNORED', sortOrder: 6, inAdvFilter: 0 },
      { fieldKey: 'OFF', sortOrder: 7, inAdvFilter: 1, status: 0 },
    ],
  });

  it('xếp theo FILTER_SORT_ORDER, nhãn FILTER_LABEL → LABEL → nhãn trường; bỏ cột không lọc / hết hiệu lực', () => {
    const defs = buildFilterDefs(docType);
    expect(defs.map((d) => d.fieldKey)).toEqual(['DOC_NO', 'APPROVAL_STATUS', 'SAMPLING_ROUND', 'GROUP', 'HANDOVER_TIME']);
    expect(defs.map((d) => d.label)).toEqual(['Số BB', 'Trạng thái duyệt', 'Đợt', 'Nhóm', 'Thời gian bàn giao']);
  });

  it('kiểu ô theo trường và toán tử theo FILTER_OP', () => {
    const byKey = Object.fromEntries(buildFilterDefs(docType).map((d) => [d.fieldKey, d]));
    expect(byKey['DOC_NO']).toEqual(jasmine.objectContaining({ kind: 'text', op: 'LIKE' }));
    expect(byKey['APPROVAL_STATUS']).toEqual(jasmine.objectContaining({ kind: 'select', op: 'EQ', optionSource: 'status' }));
    expect(byKey['SAMPLING_ROUND']).toEqual(jasmine.objectContaining({ kind: 'number', op: 'EQ' })); // FILTER_OP trống ⇒ EQ cho ô số
    expect(byKey['GROUP']).toEqual(jasmine.objectContaining({ kind: 'select', op: 'IN', multiple: true, optionSource: 'ap-domain', sourceRef: 'GOODS_CLASS' }));
    expect(byKey['HANDOVER_TIME']).toEqual(jasmine.objectContaining({ kind: 'date', op: 'BETWEEN' }));
  });

  it('BETWEEN có hai ô Từ/Đến trong FormGroup', () => {
    expect(filterControlNames(buildFilterDefs(docType))).toEqual([
      'f_DOC_NO',
      'f_APPROVAL_STATUS',
      'f_SAMPLING_ROUND',
      'f_GROUP',
      'f_HANDOVER_TIME_from',
      'f_HANDOVER_TIME_to',
    ]);
  });

  it('giá trị form → fieldFilters: bỏ ô trống, Date → yyyy-MM-dd, IN → values', () => {
    const defs = buildFilterDefs(docType);
    const filters = toFieldFilters(defs, {
      f_DOC_NO: ' BBLM ',
      f_APPROVAL_STATUS: 'DaDuyet',
      f_SAMPLING_ROUND: '',
      f_GROUP: ['LTM', 'VT'],
      f_HANDOVER_TIME_from: new Date(2026, 9, 1),
      f_HANDOVER_TIME_to: null,
    });
    expect(filters).toEqual([
      { fieldKey: 'DOC_NO', value: 'BBLM' },
      { fieldKey: 'APPROVAL_STATUS', value: 'DaDuyet' },
      { fieldKey: 'GROUP', values: ['LTM', 'VT'] },
      { fieldKey: 'HANDOVER_TIME', from: '2026-10-01' },
    ]);
  });

  it('không có ô nào có giá trị ⇒ danh sách rỗng', () => {
    expect(toFieldFilters(buildFilterDefs(docType), {})).toEqual([]);
  });
});

describe('CLICK_ACTION — bấm vào ô', () => {
  it('DOC_NO để trống ⇒ DOC_DETAIL; cột khác để trống ⇒ không bấm được', () => {
    expect(effectiveClickAction({ fieldKey: 'DOC_NO', clickAction: null })).toBe('DOC_DETAIL');
    expect(effectiveClickAction({ fieldKey: 'GOODS_NAME', clickAction: null })).toBeNull();
  });

  it('DOC_DETAIL, URL, REF_DOC chạy được; PROCESS, CATALOG, TAB, DOWNLOAD ⇒ chữ thường', () => {
    expect(effectiveClickAction({ fieldKey: 'X', clickAction: 'doc_detail' })).toBe('DOC_DETAIL');
    expect(effectiveClickAction({ fieldKey: 'X', clickAction: 'URL' })).toBe('URL');
    expect(effectiveClickAction({ fieldKey: 'ORDER_NO', clickAction: 'REF_DOC' })).toBe('REF_DOC');
    expect(effectiveClickAction({ fieldKey: 'DOC_NO', clickAction: 'PROCESS' })).toBeNull();
    expect(effectiveClickAction({ fieldKey: 'X', clickAction: 'DOWNLOAD' })).toBeNull();
  });

  it('URL: thay {FIELD_KEY} bằng giá trị đã mã hoá; thiếu giá trị hoặc không phải http(s)/đường dẫn gốc ⇒ null', () => {
    const val = (k: string): string => ({ DOC_NO: 'A/B 1', EMPTY: '' })[k] ?? '';
    expect(resolveClickUrl('/viewer?no={DOC_NO}', val)).toBe('/viewer?no=A%2FB%201');
    expect(resolveClickUrl('https://example.com/{DOC_NO}', val)).toBe('https://example.com/A%2FB%201');
    expect(resolveClickUrl('/x/{EMPTY}', val)).toBeNull();
    expect(resolveClickUrl('javascript:alert({DOC_NO})', val)).toBeNull();
    expect(resolveClickUrl('//evil.com/{DOC_NO}', val)).toBeNull();
    expect(resolveClickUrl('', val)).toBeNull();
  });
});

describe('QUALITY_DOC_LIST_COLUMNS — gắn cấu hình vào cột', () => {
  const tpl = (name: string) => ({ name }) as unknown as TemplateRef<unknown>;
  const templates: QualityDocColumnTemplates = {
    docNo: tpl('docNo'),
    date: tpl('date'),
    status: tpl('status'),
    action: tpl('action'),
    attr: tpl('attr'),
  };

  it('ẩn cột IS_DEFAULT=0, bật sắp xếp cho khoá DOC_HEADER, giữ CLICK_ACTION/CLICK_TARGET', () => {
    const cols = QUALITY_DOC_LIST_COLUMNS(
      templates,
      cfg({
        listCols: [
          { fieldKey: 'DOC_NO', sortOrder: 1, isDefault: 1, isSortable: 1 },
          { fieldKey: 'CONTRACT_NO', sortOrder: 2, isDefault: 1, isSortable: 1 },
          { fieldKey: 'ORDER_NO', sortOrder: 3, isDefault: 0, isSortable: 1, clickAction: 'REF_DOC', clickTarget: 'ORDER' },
          { fieldKey: 'GOODS_NAME', sortOrder: 4, isDefault: 1, isSortable: 1 },
        ],
      }),
    )[0];

    const byKey = Object.fromEntries(cols.slice(0, 4).map((c) => [c['fieldKey'], c]));
    expect(byKey['DOC_NO']['isShowSort']).toBeTrue();
    expect(byKey['DOC_NO'].customTemplate).toBe(templates.docNo);
    expect(byKey['CONTRACT_NO']['isShowSort']).toBeTrue();
    expect(byKey['GOODS_NAME']['isShowSort']).toBeUndefined(); // khoá DOC_ATTR không sắp xếp được
    expect(byKey['ORDER_NO'].hidden).toBeTrue();
    expect(byKey['ORDER_NO']['clickAction']).toBe('REF_DOC');
    expect(byKey['ORDER_NO']['clickTarget']).toBe('ORDER');
  });
});

describe('Hiển thị giá trị ô', () => {
  const docType = cfg({
    fields: [
      { fieldKey: 'INSPECTION_KIND', widget: 'LABEL', dataType: 'CODE' },
      { fieldKey: 'WAREHOUSE_ID', widget: 'SELECT', dataType: 'STRING', sourceKind: null },
      { fieldKey: 'CONTRACT_NO', widget: 'SELECT', dataType: 'STRING', sourceKind: 'SQL', sourceRef: 'SELECT 1' },
      { fieldKey: 'DOC_QTY', widget: 'LABEL', dataType: 'NUMBER' },
      { fieldKey: 'INSPECTED_QTY', widget: 'NUMBER', dataType: undefined },
      { fieldKey: 'GOODS_NAME', widget: 'LABEL', dataType: 'STRING' },
      { fieldKey: 'PLAN_YEAR', widget: 'NUMBER', dataType: 'NUMBER' },
    ],
  });

  it('cột số theo dataType hoặc widget NUMBER', () => {
    expect(isNumberColumn(docType, 'DOC_QTY')).toBeTrue();
    expect(isNumberColumn(docType, 'INSPECTED_QTY')).toBeTrue();
    expect(isNumberColumn(docType, 'GOODS_NAME')).toBeFalse();
  });

  it('cột năm: vẫn là cột số (căn phải) nhưng không ngăn nghìn — 2026, không phải 2.026', () => {
    expect(isNumberColumn(docType, 'PLAN_YEAR')).toBeTrue();
    expect(isGroupedNumberColumn(docType, 'PLAN_YEAR')).toBeFalse();
    expect(isGroupedNumberColumn(docType, 'DOC_QTY')).toBeTrue();
    expect(isGroupedNumberColumn(docType, 'GOODS_NAME')).toBeFalse();
  });
});

describe('refLinkKey', () => {
  it('ghép chứng từ nguồn với vai (không phân biệt hoa/thường, bỏ khoảng trắng)', () => {
    expect(refLinkKey(10, ' order ')).toBe('10|ORDER');
    expect(refLinkKey(10, 'ORDER')).toBe(refLinkKey(10, 'order'));
    expect(refLinkKey(null, undefined)).toBe('|');
  });
});
