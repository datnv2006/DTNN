import { signal } from '@angular/core';
import { of } from 'rxjs';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

describe('DynamicDocumentWorkspaceComponent quality forms', () => {
  const policy = (kind: string) => ({ ruleKind: 'QUALITY_POLICY', ruleParam: JSON.stringify({ kind }), status: 1 });

  it('giữ ngày bàn giao cũ khi sửa, nhưng kiểm lại cửa sổ ngày nếu người dùng đổi ngày', () => {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.recordId = () => 8;
    workspace.renderedDoc = { rules: [policy('HANDOVER'), { fieldKey: 'DOC_DATE', ruleKind: 'MIN', ruleParam: 'TODAY-1', status: 1 },
      { fieldKey: 'DOC_DATE', ruleKind: 'MAX', ruleParam: 'TODAY', status: 1 }], fields: [{ fieldKey: 'DOC_DATE', value: '2026-01-01' }] };
    let date = '2026-01-01';
    workspace.getRawValues = () => ({ DOC_DATE: date });
    expect(workspace.activeRules().some((rule: any) => rule.ruleKind === 'MIN')).toBeFalse();
    expect(workspace.activeRules().some((rule: any) => rule.ruleKind === 'MAX')).toBeTrue();
    date = '2026-01-02';
    expect(workspace.activeRules().some((rule: any) => rule.ruleKind === 'MIN')).toBeTrue();
    workspace.recordId = () => null;
    date = '2026-01-01';
    expect(workspace.activeRules().some((rule: any) => rule.ruleKind === 'MIN')).toBeTrue();
  });

  it('chia nhóm quy chuẩn và giữ nguyên đối tượng dòng để sửa kết quả đúng chỉ tiêu', () => {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { rules: [policy('LAB')] };
    const first = { CRITERIA_GROUP: 'Cảm quan', CRITERIA_VALUE: '' };
    const second = { CRITERIA_GROUP: 'Kỹ thuật', CRITERIA_VALUE: '' };
    workspace.gridRows = signal({ CRITERIA: [first, second] });
    // 29/10: tách bảng theo DOC_TYPE_GRID.GROUP_BY_FIELD (PKNCL khai CRITERIA_GROUP), không còn suy từ loại LAB
    const grid = { gridKey: 'CRITERIA', groupByField: 'CRITERIA_GROUP', allowAddRow: 0 };
    const groups = workspace.displayGridGroups(grid);
    expect(groups.map((group: any) => group.title)).toEqual(['Cảm quan', 'Kỹ thuật']);
    groups[1].rows[0].CRITERIA_VALUE = '13,5';
    expect(second.CRITERIA_VALUE).toBe('13,5');
    expect(workspace.isGroupColHidden(grid, 'CRITERIA_GROUP')).toBeTrue();
    expect(workspace.displayGridGroups({ gridKey: 'CRITERIA' }).length).toBe(1);
  });

  it('báo đúng cấp kho còn thiếu dưới ô cây sau lần lưu đầu tiên', () => {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { rules: [policy('HANDOVER')] };
    workspace.ruleErrorsRevealed = true;
    workspace.formLocked = () => false;
    let values = { WAREHOUSE_ID: '9', STOREHOUSE_ID: '', LOT_ID: '' };
    workspace.getRawValues = () => values;
    expect(workspace.headerControlError({ key: 'QUALITY_LOCATION_ID' }, {})).toBe('Vui lòng chọn Kho.');
    values = { WAREHOUSE_ID: '9', STOREHOUSE_ID: '16', LOT_ID: '221' };
    expect(workspace.headerControlError({ key: 'QUALITY_LOCATION_ID' }, {})).toBeNull();
    workspace.ruleErrorsRevealed = false;
    values.LOT_ID = '';
    expect(workspace.headerControlError({ key: 'QUALITY_LOCATION_ID' }, {})).toBeNull();
  });

  it('giữ fullKey của tệp để xem lại đúng đối tượng có base path', () => {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.uploadingCells = signal(new Set());
    workspace.cdr = { detectChanges: () => undefined };
    workspace.rowKey = () => 1;
    workspace.gridRows = signal({});
    workspace.documentDynamicService = { uploadFile: () => of({ key: '2026/a.png', fullKey: 'category/2026/a.png' }) };
    const row: Record<string, any> = {};
    workspace.onGridFileSelected('ATTACH_DOC', row, 'ATTACH_FILE_NAME', [new File(['png'], 'a.png')]);
    expect(row['ATTACH_FILE_PATH']).toBe('category/2026/a.png');
  });
});
