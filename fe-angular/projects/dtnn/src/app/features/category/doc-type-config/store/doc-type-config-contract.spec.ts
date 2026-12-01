import type { DocType } from '../../doc-type/dto/doc-type.dto';
import type { DocFieldKeyDto } from '../../doc-field-key/dto/doc-field-key.dto';
import { DocTypeConfigDraftStore } from './doc-type-config-draft.store';

describe('DocTypeConfig — định danh luật và nguồn tham số', () => {
  const dictionary = [{ fieldKey: 'QTY', labelVi: 'Số lượng', dataType: 'NUMBER', status: 1, isLocked: 0 }] as DocFieldKeyDto[];
  const doc = (): DocType => ({ code: 'TEST', name: 'Test', status: 1,
    fields: [{ fieldKey: 'QTY', widget: 'NUMBER', params: [{ paramName: 'state', fixedValue: 'ACTIVE' }] }],
    grids: [
      { gridKey: 'GOODS', name: 'Hàng', sourceKind: 'API', cols: ['QTY'], params: [{ paramName: 'state', fixedValue: 'ACTIVE' }] },
      { gridKey: 'WEIGH', name: 'Cân', sourceKind: 'MANUAL', cols: ['QTY'] },
    ],
    rules: [
      { fieldKey: 'QTY', ruleKind: 'REQUIRED' },
      { fieldKey: 'QTY', gridKey: 'GOODS', ruleKind: 'MAX', ruleParam: '10' },
      { fieldKey: 'QTY', gridKey: 'WEIGH', ruleKind: 'MIN', ruleParam: '0' },
    ],
  });

  it('chọn được riêng trường đầu form và hai cột trùng khoá', () => {
    const store = new DocTypeConfigDraftStore(); store.init('edit', doc(), dictionary, []);
    expect(store.ruleTargetOptions().map((o) => o.value)).toEqual(['QTY', 'GOODS::QTY', 'WEIGH::QTY']);
    store.setFieldRequired('QTY', true, 'WEIGH');
    expect(store.getDraft().rules!.filter((r) => r.ruleKind === 'REQUIRED')).toHaveSize(2);
    store.setFieldRequired('QTY', false);
    expect(store.isFieldRequired('QTY')).toBeFalse();
    expect(store.getDraft().rules!.some((r) => r.gridKey === 'WEIGH' && r.ruleKind === 'REQUIRED')).toBeTrue();
  });

  it('bỏ một cột chỉ gỡ luật của đúng lưới đó dù khoá còn ở nơi khác', () => {
    const store = new DocTypeConfigDraftStore(); store.init('edit', doc(), dictionary, []);
    store.removeGridCol(0, 0);
    expect(store.getDraft().rules!.map((r) => r.gridKey || 'HEADER')).toEqual(['HEADER', 'WEIGH']);
  });

  it('đổi mã lưới giữ luật đi theo; xoá lưới chỉ gỡ luật của lưới đó', () => {
    const store = new DocTypeConfigDraftStore(); store.init('edit', doc(), dictionary, []);
    store.updateGrid(1, { gridKey: 'NEW' });
    expect(store.getDraft().rules![2].gridKey).toBe('NEW');
    store.removeGrid(1);
    expect(store.getDraft().rules!.map((r) => r.gridKey || 'HEADER')).toEqual(['HEADER', 'GOODS']);
  });

  it('chuyển nguồn trường hoặc lưới không gửi kèm hằng số cũ; giá trị 0 vẫn là hằng số', () => {
    const store = new DocTypeConfigDraftStore(); store.init('edit', doc(), dictionary, []);
    store.updateFieldParam(0, 0, { fromFieldKey: 'QTY' });
    store.updateGridParam(0, 0, { fromFieldKey: 'QTY' });
    expect(store.getDraft().fields![0].params![0].fixedValue).toBeNull();
    expect(store.getDraft().grids![0].params![0].fixedValue).toBeNull();
    store.updateGridParam(0, 0, { fixedValue: '0' });
    expect(store.getDraft().grids![0].params![0].fromFieldKey).toBeNull();
    expect(store.getDraft().grids![0].params![0].fixedValue).toBe('0');
  });
});
