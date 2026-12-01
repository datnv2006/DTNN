import { DocTypeConfigDraftStore } from './doc-type-config-draft.store';

describe('SHOW_IN_LIST đề xuất trong bản nháp cấu hình', () => {
  it('thêm mẫu lưới cũng đề xuất các cột được đánh dấu', () => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', { code: 'TEST', name: 'Test', status: 1, fields: [], listCols: [] },
      [{ fieldKey: 'QTY', labelVi: 'Lượng', dataType: 'NUMBER', storage: 'ATTR', showInList: 1 }], []);
    store.addGrid({ code: 'GOODS', name: 'Hàng', sourceKind: 'MANUAL', cols: ['QTY'],
      params: [], allowImportXls: 0, hasTotalRow: 0 });
    expect(store.getDraft().listCols?.map((c) => c.fieldKey)).toEqual(['QTY']);
  });

  it('thêm trường đề xuất cột có nhãn/hành động từ từ điển, không nhân đôi khi thêm cùng khóa vào lưới', () => {
    const store = new DocTypeConfigDraftStore();
    store.init('edit', { code: 'TEST', name: 'Test', status: 1, fields: [], listCols: [],
      grids: [{ gridKey: 'GOODS', name: 'Hàng', sourceKind: 'MANUAL', cols: [] }],
    }, [{ fieldKey: 'QTY', labelVi: 'Lượng', dataType: 'NUMBER', storage: 'ATTR',
      showInList: 1, clickAction: 'DOC_DETAIL' }], []);
    store.addField('QTY'); store.addGridCol(0, 'QTY');
    expect(store.getDraft().listCols?.map((c) => c.fieldKey)).toEqual(['QTY']);
    expect(store.getDraft().listCols?.[0].label).toBe('Lượng');
    expect(store.getDraft().listCols?.[0].clickAction).toBe('DOC_DETAIL');
    store.removeListCol(0);
    expect(store.getDraft().listCols).toEqual([]);
  });
});
