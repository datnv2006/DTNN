import { signal } from '@angular/core';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Dòng Tổng của lưới (E2E 30/10, BBDC 3995 cột "Số lượng theo HĐ ký" trống): cột có ô đầu form `NH_SUM_<LƯỚI>_<CỘT>`
 * không khai SUM(…) ⇒ Tổng lấy ô đó (dòng I — bien-ban-doi-chieu.md:132,139); cột khai SUM(…) vẫn cộng dòng. FE không khai
 * mã chứng từ nào.
 */
describe('DynamicDocumentWorkspaceComponent — dòng Tổng lấy ô tổng đầu form', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let workspace: any;
  let header: Record<string, unknown>;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    header = { NH_SUM_LINES_CONTRACT_QTY: '1000', TOTAL_QTY: '100' };
    workspace.formValueTick = signal(0);
    workspace.getRawValues = () => header;
    workspace.gridRows = signal({ LINES: [{ CONTRACT_QTY: '', ACTUAL_QTY: '60' }, { CONTRACT_QTY: '', ACTUAL_QTY: '40' }] });
    workspace.renderedDoc = {
      code: 'CT',
      fields: [
        { fieldKey: 'NH_SUM_LINES_CONTRACT_QTY', defaultExpr: null },
        { fieldKey: 'TOTAL_QTY', defaultExpr: 'SUM(LINES.ACTUAL_QTY)' },
        { fieldKey: 'NH_SUM_LINES_BAG_QTY', defaultExpr: 'SUM(LINES.BAG_QTY)' },
      ],
    };
  });

  it('cột có ô NH_SUM_ nguồn riêng ⇒ hiện tổng = giá trị ô đầu form, không cộng dòng', () => {
    expect(workspace.shouldShowGridTotal('LINES', 'CONTRACT_QTY')).toBeTrue();
    expect(workspace.calculateGridTotal('LINES', 'CONTRACT_QTY')).toBe(1000);
    header['NH_SUM_LINES_CONTRACT_QTY'] = '';
    expect(workspace.calculateGridTotal('LINES', 'CONTRACT_QTY')).toBe(0);
  });

  it('cột khai SUM(…) (kể cả ô NH_SUM_ khai SUM) ⇒ cộng dòng như cũ', () => {
    expect(workspace.shouldShowGridTotal('LINES', 'ACTUAL_QTY')).toBeTrue();
    expect(workspace.calculateGridTotal('LINES', 'ACTUAL_QTY')).toBe(100);
    workspace.gridRows = signal({ LINES: [{ BAG_QTY: '2' }, { BAG_QTY: '3' }] });
    expect(workspace.calculateGridTotal('LINES', 'BAG_QTY')).toBe(5);
  });

  it('cột không có ô tổng ⇒ không hiện', () => {
    expect(workspace.shouldShowGridTotal('LINES', 'QTY_INCREASE')).toBeFalse();
    expect(workspace.shouldShowGridTotal('OTHER', 'CONTRACT_QTY')).toBeFalse();
  });
});
