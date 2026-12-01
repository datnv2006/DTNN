import { signal } from '@angular/core';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Biên bản lấy mẫu vật tư thiết bị (BBLM_VT — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/VAT_TU_THIET_BI/05-Bien-ban-lay-mau/
 * 05-Bien-ban-lay-mau.md, THÀNH PHẦN LẤY MẪU), cấu hình theo seed 261026-bblm-vt-chuc-vu-ben-nhan-md:
 * - Chức vụ (MEMBER_POSITION) của bảng Đại diện bên nhập hàng (MEMBERS_WAREHOUSE) và Đại diện bên nhận (MEMBERS): "Textbox, tự điền theo
 *   người được chọn, sửa được" — ô INPUT, nguồn SQL theo Họ tên, DEFAULT_EXPR = SOURCE_VALUE(): nguồn trả đúng 1 chức vụ thì điền gợi ý
 *   vào ô còn trống.
 * - Người ký (cột cuối mỗi bảng): "Mỗi bảng chỉ tick được 1 người (tick dòng khác thì dòng cũ tự bỏ); dòng chưa có Họ và tên không
 *   tick được" — luật EXPR `SUM(<bảng>.IS_SIGNER) <= 1` của từng bảng.
 */
describe('DynamicDocumentWorkspaceComponent: Biên bản lấy mẫu vật tư (BBLM_VT)', () => {
  type Row = Record<string, any>;

  const gridOf = (gridKey: string) => {
    const name = { gridKey, fieldKey: 'MEMBER_NAME', widget: 'SELECT', sourceKind: 'SQL' };
    const position = {
      gridKey,
      fieldKey: 'MEMBER_POSITION',
      widget: 'INPUT',
      sourceKind: 'SQL',
      dependsOn: 'MEMBER_NAME',
      defaultExpr: 'SOURCE_VALUE()',
    };
    const signer = { gridKey, fieldKey: 'IS_SIGNER', widget: 'CHECKBOX', dependsOn: 'MEMBER_NAME' };
    return { gridKey, cols: [name, position, signer], position, signer };
  };
  const nhapHang = gridOf('MEMBERS_WAREHOUSE');
  const benNhan = gridOf('MEMBERS');

  function workspaceWith(code: string, rows: Record<string, Row[]>, rules: unknown[] = []): any {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { code, rules };
    workspace.dynamicGrids = () => [nhapHang, benNhan];
    workspace.gridRows = signal(rows);
    workspace.formLocked = () => false;
    workspace.currentValues = () => ({});
    workspace.visibleCols = (g: any) => g.cols;
    workspace.cascadeRow = jasmine.createSpy('cascadeRow');
    workspace.onCellChange = jasmine.createSpy('onCellChange');
    return workspace;
  }

  /** Nguồn SQL Chức vụ (theo Họ tên của dòng) trả về `opts`. */
  function positionArrives(workspace: any, grid: ReturnType<typeof gridOf>, row: Row, opts: { label: string; value: any }[]): void {
    const key = workspace.colCacheKey(grid, grid.position, workspace.colParams(grid, grid.position, row));
    workspace.autoFillCol(workspace.renderedDoc, grid, grid.position, row, key, opts);
  }

  describe('Chức vụ tự điền theo người được chọn, vẫn sửa được', () => {
    it('cả hai bảng: nguồn trả đúng 1 chức vụ ⇒ điền vào ô Chức vụ đang trống', () => {
      const a = { MEMBER_NAME: 'nguyenvana', MEMBER_POSITION: '' };
      const b = { MEMBER_NAME: 'Trần Thị B', MEMBER_POSITION: '' };
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [a], MEMBERS: [b] });

      positionArrives(workspace, nhapHang, a, [{ label: 'Thủ kho', value: 'Thủ kho' }]);
      positionArrives(workspace, benNhan, b, [{ label: 'Kỹ thuật viên bảo quản', value: 'Kỹ thuật viên bảo quản' }]);

      expect(a.MEMBER_POSITION).toBe('Thủ kho');
      expect(b.MEMBER_POSITION).toBe('Kỹ thuật viên bảo quản');
    });

    it('người dùng đã gõ Chức vụ ⇒ giữ nguyên, không ghi đè', () => {
      const a = { MEMBER_NAME: 'nguyenvana', MEMBER_POSITION: 'Phó Thủ kho' };
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [a] });

      positionArrives(workspace, nhapHang, a, [{ label: 'Thủ kho', value: 'Thủ kho' }]);

      expect(a.MEMBER_POSITION).toBe('Phó Thủ kho');
    });

    it('trùng họ tên, nguồn trả nhiều chức vụ ⇒ không đoán, để trống cho người dùng nhập', () => {
      const b = { MEMBER_NAME: 'Nguyễn Văn A', MEMBER_POSITION: '' };
      const workspace = workspaceWith('BBLM_VT', { MEMBERS: [b] });

      positionArrives(workspace, benNhan, b, [
        { label: 'Thủ kho', value: 'Thủ kho' },
        { label: 'Kế toán', value: 'Kế toán' },
      ]);

      expect(b.MEMBER_POSITION).toBe('');
    });

    it('chế độ Xem (form khoá) ⇒ không điền số liệu chưa lưu', () => {
      const a = { MEMBER_NAME: 'nguyenvana', MEMBER_POSITION: '' };
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [a] });
      workspace.formLocked = () => true;

      positionArrives(workspace, nhapHang, a, [{ label: 'Thủ kho', value: 'Thủ kho' }]);

      expect(a.MEMBER_POSITION).toBe('');
    });

    it('Họ tên của dòng đã đổi trong lúc chờ nguồn ⇒ bỏ kết quả cũ', () => {
      const a = { MEMBER_NAME: 'nguyenvana', MEMBER_POSITION: '' };
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [a] });
      const staleKey = workspace.colCacheKey(nhapHang, nhapHang.position, workspace.colParams(nhapHang, nhapHang.position, a));
      a.MEMBER_NAME = 'tranthib';

      workspace.autoFillCol(workspace.renderedDoc, nhapHang, nhapHang.position, a, staleKey, [{ label: 'Thủ kho', value: 'Thủ kho' }]);

      expect(a.MEMBER_POSITION).toBe('');
    });

    it('cùng cấu hình cột nhưng ở chứng từ chưa bật gợi ý (BBKTNQ) ⇒ không tự điền', () => {
      const a = { MEMBER_NAME: 'nguyenvana', MEMBER_POSITION: '' };
      const workspace = workspaceWith('BBKTNQ', { MEMBERS_WAREHOUSE: [a] });

      positionArrives(workspace, nhapHang, a, [{ label: 'Thủ kho', value: 'Thủ kho' }]);

      expect(a.MEMBER_POSITION).toBe('');
    });
  });

  describe('Người ký: mỗi bảng chỉ 1 người, các bảng độc lập', () => {
    const rules = [
      { ruleKind: 'EXPR', ruleParam: 'SUM(MEMBERS_WAREHOUSE.IS_SIGNER) <= 1', status: 1 },
      { ruleKind: 'EXPR', ruleParam: 'SUM(MEMBERS.IS_SIGNER) <= 1', status: 1 },
    ];
    const person = (name: string, tick = '0'): Row => ({ MEMBER_NAME: name, MEMBER_POSITION: '', IS_SIGNER: tick });

    it('tick dòng khác trong bảng ⇒ dòng cũ tự bỏ; người ký của bảng kia giữ nguyên', () => {
      const w1 = person('nguyenvana', '1');
      const w2 = person('tranthib');
      const n1 = person('Lê Văn C', '1');
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [w1, w2], MEMBERS: [n1] }, rules);

      workspace.onCheckCellChange('MEMBERS_WAREHOUSE', w2, 'IS_SIGNER', true);

      expect(w1['IS_SIGNER']).toBe('0');
      expect(n1['IS_SIGNER']).toBe('1');
      expect(workspace.onCellChange).toHaveBeenCalledWith('MEMBERS_WAREHOUSE', w2, 'IS_SIGNER', '1');
    });

    it('bảng Đại diện bên nhận cũng chỉ 1 người ký', () => {
      const n1 = person('Lê Văn C', '1');
      const n2 = person('Phạm Thị D');
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [], MEMBERS: [n1, n2] }, rules);

      workspace.onCheckCellChange('MEMBERS', n2, 'IS_SIGNER', true);

      expect(n1['IS_SIGNER']).toBe('0');
    });

    it('dòng chưa có Họ và tên: ô Người ký khoá', () => {
      const workspace = workspaceWith('BBLM_VT', { MEMBERS_WAREHOUSE: [] }, rules);

      expect(workspace.isCheckCellDisabled(nhapHang.signer, { MEMBER_NAME: '' })).toBeTrue();
      expect(workspace.isCheckCellDisabled(nhapHang.signer, { MEMBER_NAME: 'nguyenvana' })).toBeFalse();
    });
  });
});
