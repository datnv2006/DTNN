import { signal } from '@angular/core';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Biên bản lấy mẫu Lương thực · Muối (BBLM — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/{LUONG_THUC,MUOI}/04-bien-ban-lay-mau.md),
 * bảng Đại diện Điểm kho (WAREHOUSE_REPS): MỖI CHỨC VỤ 1 NGƯỜI KÝ — tick người khác cùng chức vụ thì bỏ tick người trước, chọn người
 * đầu tiên của chức vụ thì tự tick, chức vụ có người mà chưa tick thì báo "Vui lòng chọn Người ký cho chức vụ <chức vụ> ở bảng
 * <tên bảng> (mỗi chức vụ 1 người ký)." "Chức vụ" là vai ký ở cột ẩn MEMBER_SIGN_ROLE (LABEL, nguồn SQL theo Họ tên): Trưởng và
 * Phó trưởng điểm kho cùng một vai.
 */
describe('DynamicDocumentWorkspaceComponent: Người ký bảng Đại diện Điểm kho của Biên bản lấy mẫu (BBLM)', () => {
  type Row = Record<string, any>;

  const name = { gridKey: 'WAREHOUSE_REPS', fieldKey: 'MEMBER_NAME', widget: 'SELECT', sourceKind: 'SQL' };
  const position = { gridKey: 'WAREHOUSE_REPS', fieldKey: 'MEMBER_POSITION', widget: 'LABEL', sourceKind: 'SQL', dependsOn: 'MEMBER_NAME' };
  const role = { gridKey: 'WAREHOUSE_REPS', fieldKey: 'MEMBER_SIGN_ROLE', widget: 'LABEL', sourceKind: 'SQL', dependsOn: 'MEMBER_NAME' };
  const signer = { gridKey: 'WAREHOUSE_REPS', fieldKey: 'IS_SIGNER', widget: 'CHECKBOX', dependsOn: 'MEMBER_NAME' };
  const warehouseGrid = { gridKey: 'WAREHOUSE_REPS', name: '2. Đại diện Điểm kho', cols: [name, position, role, signer] };

  const member = (memberName: string, signRole: string, memberPosition: string, tick = '0'): Row => ({
    MEMBER_NAME: memberName,
    MEMBER_SIGN_ROLE: signRole,
    MEMBER_POSITION: memberPosition,
    IS_SIGNER: tick,
  });

  function workspaceWith(rows: Row[], grids: any[] = [warehouseGrid]): any {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { code: 'BBLM', rules: [] };
    workspace.dynamicGrids = () => grids;
    workspace.gridRows = signal<Record<string, Row[]>>({ WAREHOUSE_REPS: rows });
    workspace.signerDefaultPending = new WeakSet<object>();
    workspace.formLocked = () => false;
    workspace.currentValues = () => ({});
    workspace.visibleCols = (g: any) => g.cols;
    workspace.cascadeRow = jasmine.createSpy('cascadeRow');
    workspace.applyDefaultExpressions = jasmine.createSpy('applyDefaultExpressions');
    workspace.cdr = { detectChanges: () => undefined };
    workspace.isGridVisible = () => true;
    return workspace;
  }

  /** Nguồn SQL trả vai ký của người vừa chọn (1 giá trị) ⇒ điền vào cột ẩn như mọi ô LABEL. */
  function roleArrives(workspace: any, row: Row, signRole: string): void {
    const key = workspace.colCacheKey(warehouseGrid, role, workspace.colParams(warehouseGrid, role, row));
    workspace.autoFillCol(workspace.renderedDoc, warehouseGrid, role, row, key, [{ label: signRole, value: signRole }]);
  }

  describe('chọn người đầu tiên của chức vụ thì tự tick', () => {
    it('người dùng chọn Họ tên, vai ký nạp về và chức vụ chưa ai ký ⇒ tick người này', () => {
      const keeper = member('', '', '');
      const workspace = workspaceWith([keeper]);

      workspace.onCellChange('WAREHOUSE_REPS', keeper, 'MEMBER_NAME', 'Nguyễn A');
      roleArrives(workspace, keeper, 'KEEPER');

      expect(keeper['MEMBER_SIGN_ROLE']).toBe('KEEPER');
      expect(keeper['IS_SIGNER']).toBe('1');
    });

    it('chức vụ đã có người ký ⇒ người chọn thêm không được tick', () => {
      const first = member('Nguyễn A', 'KEEPER', 'Thủ kho', '1');
      const second = member('', '', '');
      const workspace = workspaceWith([first, second]);

      workspace.onCellChange('WAREHOUSE_REPS', second, 'MEMBER_NAME', 'Trần B');
      roleArrives(workspace, second, 'KEEPER');

      expect(second['IS_SIGNER']).toBe('0');
      expect(first['IS_SIGNER']).toBe('1');
    });

    it('Phó trưởng điểm kho cùng vai với Trưởng điểm kho đã ký ⇒ không tick thêm', () => {
      const head = member('Nguyễn A', 'SITE_HEAD', 'Trưởng điểm kho', '1');
      const deputy = member('', '', '');
      const workspace = workspaceWith([head, deputy]);

      workspace.onCellChange('WAREHOUSE_REPS', deputy, 'MEMBER_NAME', 'Trần B');
      roleArrives(workspace, deputy, 'SITE_HEAD');

      expect(deputy['IS_SIGNER']).toBe('0');
    });

    it('vai ký được điền mà người dùng không vừa chọn Họ tên (nạp bản ghi cũ, tự điền) ⇒ không tự tick', () => {
      const loaded = member('Nguyễn A', '', 'Thủ kho');
      const workspace = workspaceWith([loaded]);

      roleArrives(workspace, loaded, 'KEEPER');

      expect(loaded['MEMBER_SIGN_ROLE']).toBe('KEEPER');
      expect(loaded['IS_SIGNER']).toBe('0');
    });

    it('chọn Họ tên ở bảng không có cột vai ký ⇒ không đợi tự tick', () => {
      const plainGrid = { gridKey: 'OTHER_REPS', cols: [{ ...name, gridKey: 'OTHER_REPS' }, { ...signer, gridKey: 'OTHER_REPS' }] };
      const row = member('', '', '');
      const workspace = workspaceWith([row], [plainGrid]);
      workspace.gridRows.set({ OTHER_REPS: [row] });

      workspace.onCellChange('OTHER_REPS', row, 'MEMBER_NAME', 'Nguyễn A');

      expect(workspace.signerDefaultPending.has(row)).toBeFalse();
    });
  });

  describe('tick tay Người ký', () => {
    it('tick người mới ⇒ bỏ tick người cùng vai ký, người vai khác giữ nguyên (không bỏ tick cả bảng)', () => {
      const keeper1 = member('Nguyễn A', 'KEEPER', 'Thủ kho', '1');
      const keeper2 = member('Trần B', 'KEEPER', 'Thủ kho');
      const tech = member('Lê C', 'PRESERV_TECH', 'Kỹ thuật viên bảo quản', '1');
      const workspace = workspaceWith([keeper1, keeper2, tech]);
      workspace.onCellChange = jasmine.createSpy('onCellChange');

      workspace.onCheckCellChange('WAREHOUSE_REPS', keeper2, 'IS_SIGNER', true);

      expect(keeper1['IS_SIGNER']).toBe('0');
      expect(tech['IS_SIGNER']).toBe('1');
      expect(workspace.onCellChange).toHaveBeenCalledWith('WAREHOUSE_REPS', keeper2, 'IS_SIGNER', '1');
    });
  });

  describe('kiểm khi lưu: chức vụ có người mà chưa ai ký', () => {
    const asAttrs = (rows: Row[]) => ({ WAREHOUSE_REPS: rows });

    it('báo lỗi theo đúng chữ md cho từng chức vụ thiếu, tên bảng bỏ số thứ tự đầu', () => {
      const workspace = workspaceWith([]);
      workspace.gridTitle = (grid: { name: string }) => grid.name;

      const errors = workspace.signerGroupViolations(
        asAttrs([
          member('Nguyễn A', 'KEEPER', 'Thủ kho', '1'),
          member('Trần B', 'PRESERV_TECH', 'Kỹ thuật viên bảo quản'),
          member('Lê C', 'SITE_HEAD', 'Trưởng điểm kho'),
        ]),
      );

      expect(errors.map((e: any) => e.message)).toEqual([
        'Vui lòng chọn Người ký cho chức vụ Kỹ thuật viên bảo quản ở bảng Đại diện Điểm kho (mỗi chức vụ 1 người ký).',
        'Vui lòng chọn Người ký cho chức vụ Trưởng điểm kho ở bảng Đại diện Điểm kho (mỗi chức vụ 1 người ký).',
      ]);
      expect(errors.every((e: any) => e.severity === 'ERROR' && e.fieldKey === 'IS_SIGNER')).toBeTrue();
    });

    it('mỗi chức vụ đã có 1 người ký ⇒ không lỗi', () => {
      const workspace = workspaceWith([]);
      workspace.gridTitle = (grid: { name: string }) => grid.name;

      expect(
        workspace.signerGroupViolations(
          asAttrs([member('Nguyễn A', 'KEEPER', 'Thủ kho', '1'), member('Lê C', 'SITE_HEAD', 'Phó trưởng điểm kho', '1')]),
        ),
      ).toEqual([]);
    });

    it('bảng đang ẩn, hoặc bảng không có cột vai ký ⇒ không kiểm', () => {
      const missing = asAttrs([member('Trần B', 'KEEPER', 'Thủ kho')]);
      const hidden = workspaceWith([]);
      hidden.gridTitle = (grid: { name: string }) => grid.name;
      hidden.isGridVisible = () => false;
      expect(hidden.signerGroupViolations(missing)).toEqual([]);

      const plainGrid = { gridKey: 'WAREHOUSE_REPS', name: 'Đại diện Điểm kho', cols: [name, position, signer] };
      const plain = workspaceWith([], [plainGrid]);
      plain.gridTitle = (grid: { name: string }) => grid.name;
      expect(plain.signerGroupViolations(missing)).toEqual([]);
    });
  });
});
