import type { DocType } from '../../../category/doc-type/dto/doc-type.dto';
import { defaultListColumns, documentFieldFilters, documentFilterDefinitions, quickSearchFieldNames } from './document-list-config';

describe('Document list configuration', () => {
  it('keeps computed execution status separate from approval and uses a year selector', () => {
    const result = documentFilterDefinitions({ code: 'CUSTOM', requireApproval: 0,
      listCols: [
        { fieldKey: 'APPROVAL_STATUS', inAdvFilter: 1 },
        { fieldKey: 'EXECUTION_STATUS', inAdvFilter: 1 },
        { fieldKey: 'PLAN_YEAR', inAdvFilter: 1 },
      ],
    } as DocType);
    expect(result.map(({ fieldKey, kind }) => ({ fieldKey, kind }))).toEqual([
      { fieldKey: 'EXECUTION_STATUS', kind: 'executionStatus' },
      { fieldKey: 'PLAN_YEAR', kind: 'year' },
    ]);
    expect(documentFieldFilters(result, { EXECUTION_STATUS: { value: ' HoanThanh ' }, PLAN_YEAR: { value: '2026' } }))
      .toEqual([{ fieldKey: 'EXECUTION_STATUS', value: 'HoanThanh' }, { fieldKey: 'PLAN_YEAR', value: '2026' }]);
  });
  const config = {
    code: 'BCKQ', name: 'Báo cáo kết quả', requireApproval: 1,
    fields: [{ fieldKey: 'DOC_DATE', dataType: 'DATE' }],
    listCols: [
      { fieldKey: 'DOC_NO', isDefault: 1, sortOrder: 2, inAdvFilter: 1 },
      { fieldKey: 'DOC_DATE', isDefault: 0, sortOrder: 1, inAdvFilter: 1, filterOp: 'BETWEEN', filterLabel: 'Ngày báo cáo' },
      { fieldKey: 'OLD', isDefault: 1, status: 0, inAdvFilter: 1 },
    ],
  } as DocType;

  it('keeps a hidden date searchable without displaying it as a report column', () => {
    expect(defaultListColumns(config).map((column) => column.fieldKey)).toEqual(['DOC_NO']);
    expect(documentFilterDefinitions(config).map(({ fieldKey, kind }) => ({ fieldKey, kind }))).toEqual([
      { fieldKey: 'DOC_DATE', kind: 'range' }, { fieldKey: 'DOC_NO', kind: 'text' },
    ]);
  });

  it('sends an open-ended date range, omits blank and unconfigured inputs', () => {
    expect(documentFieldFilters(documentFilterDefinitions(config), {
      DOC_DATE: { from: '2026-10-01', to: '' }, DOC_NO: { value: '  ' }, OLD: { value: 'discard' },
    })).toEqual([{ fieldKey: 'DOC_DATE', from: '2026-10-01' }]);
  });

  it('preserves the text value and both date bounds for search and export', () => {
    expect(documentFieldFilters(documentFilterDefinitions(config), {
      DOC_DATE: { from: '2026-10-01', to: '2026-10-21' }, DOC_NO: { value: ' QĐ/12 ' },
    })).toEqual([{ fieldKey: 'DOC_DATE', from: '2026-10-01', to: '2026-10-21' }, { fieldKey: 'DOC_NO', value: 'QĐ/12' }]);
  });

  it('honors an intentionally empty default column selection', () => {
    expect(defaultListColumns({ ...config, listCols: [{ fieldKey: 'DOC_DATE', isDefault: 0 }] })).toEqual([]);
  });

  it('uses numeric inputs for a configured numeric range', () => {
    const definition = documentFilterDefinitions({ ...config,
      fields: [{ fieldKey: 'QTY', dataType: 'NUMBER' }],
      listCols: [{ fieldKey: 'QTY', inAdvFilter: 1, filterOp: 'BETWEEN' }],
    } as DocType)[0];
    expect(definition.rangeInputType).toBe('number');
    expect(documentFieldFilters([definition], { QTY: { from: '0', to: '100' } }))
      .toEqual([{ fieldKey: 'QTY', from: '0', to: '100' }]);
  });
});

describe('Document list quick search hint', () => {
  it('names the quick-search columns in order, lower-casing the first letter but keeping abbreviations', () => {
    const names = quickSearchFieldNames({
      code: 'LXK',
      listCols: [
        { fieldKey: 'QD_NO', label: 'QĐ xuất hàng', inQuickSearch: 1, sortOrder: 2 },
        { fieldKey: 'DOC_NO', label: 'Số lệnh xuất kho', inQuickSearch: 1, sortOrder: 1 },
        { fieldKey: 'DOC_DATE', label: 'Ngày lập', inQuickSearch: 0, sortOrder: 3 },
        { fieldKey: 'OLD', label: 'Số cũ', inQuickSearch: 1, status: 0, sortOrder: 4 },
        { fieldKey: 'DUP', label: 'Số lệnh xuất kho', inQuickSearch: 1, sortOrder: 5 },
      ],
    } as DocType);

    expect(names).toEqual(['số lệnh xuất kho', 'QĐ xuất hàng']);
  });

  it('falls back to the field label and is empty when nothing is configured', () => {
    expect(
      quickSearchFieldNames({
        code: 'X',
        fields: [{ fieldKey: 'DOC_NO', label: 'Số phiếu' }],
        listCols: [{ fieldKey: 'DOC_NO', inQuickSearch: 1 }],
      } as DocType),
    ).toEqual(['số phiếu']);
    expect(quickSearchFieldNames(null)).toEqual([]);
    expect(quickSearchFieldNames({ code: 'X', listCols: [{ fieldKey: 'A', label: 'A', inAdvFilter: 1 }] } as DocType)).toEqual([]);
  });
});
