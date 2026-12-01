import { signal } from '@angular/core';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Biên bản bàn giao mẫu Lương thực · Muối (BBBGM — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/{LUONG_THUC,MUOI}/
 * 05-bien-ban-ban-giao-mau.md), cột "Người ký" của hai bảng Bên bàn giao mẫu (HANDOVER_REPS) và Bên thử nghiệm (LAB_REPS):
 * "Trong 1 bảng, mỗi Chức vụ/Chức danh chỉ 1 người được tích (tích dòng này → bỏ tích dòng khác cùng chức vụ); dòng chưa
 * có Họ tên không tích được." Khác BBLM: không tự tick người đầu tiên, không bắt buộc mỗi chức vụ có người ký.
 */
describe('DynamicDocumentWorkspaceComponent: Người ký của Biên bản bàn giao mẫu (BBBGM)', () => {
  type Row = Record<string, unknown>;

  /** Cột Người ký phụ thuộc Họ tên cùng dòng (DEPENDS_ON) và có cột ẩn nhóm "chỉ loại trừ" như cấu hình BBBGM. */
  const exclusiveCols = (gridKey: string) => [
    { gridKey, fieldKey: 'MEMBER_NAME' },
    { gridKey, fieldKey: 'MEMBER_POSITION' },
    { gridKey, fieldKey: 'MEMBER_SIGN_GROUP' },
    { gridKey, fieldKey: 'IS_SIGNER', dependsOn: 'MEMBER_NAME' },
  ];

  const handover = (name: string, position: string, group: string, tick = '0'): Row => ({
    MEMBER_NAME: name,
    MEMBER_POSITION: position,
    MEMBER_SIGN_GROUP: group,
    IS_SIGNER: tick,
  });

  /** Bên thử nghiệm nhập tay: không có vai ký ⇒ nhóm theo chữ ở cột Chức danh. */
  const lab = (name: string, position: string, tick = '0'): Row => ({ MEMBER_NAME: name, MEMBER_POSITION: position, IS_SIGNER: tick });

  function workspaceWith(grids: Array<{ gridKey: string; cols: unknown[] }>, rows: Record<string, Row[]>): any {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { code: 'BBBGM', rules: [] };
    workspace.dynamicGrids = () => grids;
    workspace.gridRows = signal(rows);
    workspace.onCellChange = jasmine.createSpy('onCellChange');
    return workspace;
  }

  describe('Bên bàn giao mẫu — mỗi chức vụ 1 người ký', () => {
    it('tick người mới ⇒ bỏ tick người cùng chức vụ, người chức vụ khác giữ nguyên', () => {
      const keeper1 = handover('Nguyễn A', 'Thủ kho', 'KEEPER', '1');
      const keeper2 = handover('Trần B', 'Thủ kho', 'KEEPER');
      const tech = handover('Lê C', 'Kỹ thuật viên bảo quản', 'PRESERV_TECH', '1');
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols: exclusiveCols('HANDOVER_REPS') }], {
        HANDOVER_REPS: [keeper1, keeper2, tech],
      });

      workspace.onCheckCellChange('HANDOVER_REPS', keeper2, 'IS_SIGNER', true);

      expect(keeper1['IS_SIGNER']).toBe('0');
      expect(tech['IS_SIGNER']).toBe('1');
      expect(workspace.onCellChange).toHaveBeenCalledWith('HANDOVER_REPS', keeper2, 'IS_SIGNER', '1');
    });

    it('cùng vai ký dù tên chức vụ viết khác ⇒ vẫn chỉ 1 người ký', () => {
      const head = handover('Nguyễn A', 'Trưởng điểm kho', 'SITE_HEAD', '1');
      const deputy = handover('Trần B', 'Phó trưởng điểm kho', 'SITE_HEAD');
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols: exclusiveCols('HANDOVER_REPS') }], {
        HANDOVER_REPS: [head, deputy],
      });

      workspace.onCheckCellChange('HANDOVER_REPS', deputy, 'IS_SIGNER', true);

      expect(head['IS_SIGNER']).toBe('0');
    });

    it('bỏ tick: không đụng dòng khác, lưu "0" để BE đếm SUM được', () => {
      const keeper1 = handover('Nguyễn A', 'Thủ kho', 'KEEPER', '1');
      const keeper2 = handover('Trần B', 'Thủ kho', 'KEEPER', '1');
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols: exclusiveCols('HANDOVER_REPS') }], {
        HANDOVER_REPS: [keeper1, keeper2],
      });

      workspace.onCheckCellChange('HANDOVER_REPS', keeper2, 'IS_SIGNER', false);

      expect(keeper1['IS_SIGNER']).toBe('1');
      expect(workspace.onCellChange).toHaveBeenCalledWith('HANDOVER_REPS', keeper2, 'IS_SIGNER', '0');
    });

    it('không tự tick ai: chức vụ chưa có người ký vẫn để trống (khác BBLM)', () => {
      const keeper = handover('Nguyễn A', 'Thủ kho', 'KEEPER');
      const tech = handover('Lê C', 'Kỹ thuật viên bảo quản', 'PRESERV_TECH');
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols: exclusiveCols('HANDOVER_REPS') }], {
        HANDOVER_REPS: [keeper, tech],
      });

      workspace.onCheckCellChange('HANDOVER_REPS', tech, 'IS_SIGNER', true);

      expect(keeper['IS_SIGNER']).toBe('0');
    });
  });

  describe('Bên thử nghiệm — Chức danh nhập tay', () => {
    it('nhóm theo Chức danh, không phân biệt hoa thường / khoảng trắng thừa', () => {
      const first = lab('Phạm D', 'Trưởng phòng', '1');
      const second = lab('Võ E', '  trưởng   PHÒNG ');
      const other = lab('Đỗ F', 'Thử nghiệm viên', '1');
      const workspace = workspaceWith([{ gridKey: 'LAB_REPS', cols: exclusiveCols('LAB_REPS') }], {
        LAB_REPS: [first, second, other],
      });

      workspace.onCheckCellChange('LAB_REPS', second, 'IS_SIGNER', true);

      expect(first['IS_SIGNER']).toBe('0');
      expect(other['IS_SIGNER']).toBe('1');
    });

    it('chỉ bỏ tick trong cùng bảng: tick ở Bên thử nghiệm không đụng Bên bàn giao mẫu', () => {
      const handoverHead = handover('Nguyễn A', 'Trưởng phòng', '', '1');
      const labHead = lab('Phạm D', 'Trưởng phòng');
      const workspace = workspaceWith(
        [
          { gridKey: 'HANDOVER_REPS', cols: exclusiveCols('HANDOVER_REPS') },
          { gridKey: 'LAB_REPS', cols: exclusiveCols('LAB_REPS') },
        ],
        { HANDOVER_REPS: [handoverHead], LAB_REPS: [labHead] },
      );

      workspace.onCheckCellChange('LAB_REPS', labHead, 'IS_SIGNER', true);

      expect(handoverHead['IS_SIGNER']).toBe('1');
    });
  });

  describe('dòng chưa có Họ tên không tick được', () => {
    const cols = exclusiveCols('HANDOVER_REPS');
    const signerCol = cols.find((c) => c.fieldKey === 'IS_SIGNER');

    it('ô Người ký khoá khi chưa có Họ tên, mở khi đã có', () => {
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols }], { HANDOVER_REPS: [] });

      expect(workspace.isCheckCellDisabled(signerCol, { MEMBER_NAME: '' })).toBeTrue();
      expect(workspace.isCheckCellDisabled(signerCol, {})).toBeTrue();
      expect(workspace.isCheckCellDisabled(signerCol, { MEMBER_NAME: 'Nguyễn A' })).toBeFalse();
    });

    it('cột không khai DEPENDS_ON, hoặc lưới không còn trên form: không khoá', () => {
      const workspace = workspaceWith([{ gridKey: 'HANDOVER_REPS', cols }], { HANDOVER_REPS: [] });

      expect(workspace.isCheckCellDisabled({ gridKey: 'HANDOVER_REPS', fieldKey: 'IS_SIGNER' }, {})).toBeFalse();
      expect(workspace.isCheckCellDisabled({ gridKey: 'KHONG_CO', fieldKey: 'IS_SIGNER', dependsOn: 'MEMBER_NAME' }, {})).toBeFalse();
    });
  });

  it('lưới không có cột nhóm và không có luật SUM ≤ 1: tick nhiều người cùng chức vụ vẫn được (giữ cách chạy cũ)', () => {
    const plainCols = [
      { gridKey: 'OTHER_REPS', fieldKey: 'MEMBER_NAME' },
      { gridKey: 'OTHER_REPS', fieldKey: 'MEMBER_POSITION' },
      { gridKey: 'OTHER_REPS', fieldKey: 'IS_SIGNER' },
    ];
    const a = lab('Nguyễn A', 'Thủ kho', '1');
    const b = lab('Trần B', 'Thủ kho');
    const workspace = workspaceWith([{ gridKey: 'OTHER_REPS', cols: plainCols }], { OTHER_REPS: [a, b] });

    workspace.onCheckCellChange('OTHER_REPS', b, 'IS_SIGNER', true);

    expect(a['IS_SIGNER']).toBe('1');
    expect(workspace.onCellChange).toHaveBeenCalledWith('OTHER_REPS', b, 'IS_SIGNER', '1');
  });
});
