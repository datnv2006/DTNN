import { signal } from '@angular/core';
import { isSingleCheckRuleFor } from '../../utils/document-field-dependency.util';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Biên bản bàn giao mẫu vật tư - thiết bị (BBBGM_VT — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/VAT_TU_THIET_BI/
 * 06-Bien-ban-ban-giao-mau/06-Bien-ban-ban-giao-mau.md).
 * - Bảng "Bên giao — Đại diện Cục DTNN khu vực", cột Người ký: "Chỉ 1 người ký trong cả bảng (tick dòng này bỏ tick dòng khác);
 *   dòng chưa có Họ và tên không tick được" — cấu hình bằng luật EXPR `SUM(GRID.IS_SIGNER) <= 1`.
 * - Bảng "Bên nhận — Đại diện <Đơn vị thử nghiệm>" (MEMBERS_TEST_ORG): tên khung ghép theo ô Đơn vị thử nghiệm, chưa có thì
 *   hiện chữ dự phòng — tên lưới cấu hình `Bên nhận — Đại diện {TEST_ORG_NAME|đơn vị thử nghiệm}`.
 */
describe('Biên bản bàn giao mẫu vật tư (BBBGM_VT)', () => {
  type Row = Record<string, unknown>;

  describe('luật "chỉ 1 người ký trong cả bảng" (isSingleCheckRuleFor)', () => {
    it('nhận các cách viết tương đương của SUM(GRID.FIELD) ≤ 1, không phân biệt hoa thường và khoảng trắng', () => {
      for (const rule of [
        'SUM(MEMBERS_CUC.IS_SIGNER) <= 1',
        'SUM(MEMBERS_CUC.IS_SIGNER)<=1',
        ' sum( members_cuc . is_signer ) < 2 ',
        'SUM(MEMBERS_CUC.IS_SIGNER) = 1',
      ]) {
        expect(isSingleCheckRuleFor(rule, 'MEMBERS_CUC', 'IS_SIGNER')).withContext(rule).toBeTrue();
      }
    });

    it('chỉ áp đúng lưới và đúng cột được khai', () => {
      expect(isSingleCheckRuleFor('SUM(MEMBERS_CUC.IS_SIGNER) <= 1', 'MEMBERS_TEST_ORG', 'IS_SIGNER')).toBeFalse();
      expect(isSingleCheckRuleFor('SUM(MEMBERS_CUC.IS_SIGNER) <= 1', 'MEMBERS_CUC', 'IS_CHECKED')).toBeFalse();
    });

    it('luật khác (ngưỡng lớn hơn, ≥ 1, biểu thức lạ, rỗng) không bị hiểu nhầm là "chỉ 1 dòng"', () => {
      for (const rule of [
        'SUM(MEMBERS_CUC.IS_SIGNER) <= 2',
        'SUM(MEMBERS_CUC.IS_SIGNER) >= 1',
        'COUNT(MEMBERS_CUC.IS_SIGNER) <= 1',
        'SUM(MEMBERS_CUC) <= 1',
        '',
      ]) {
        expect(isSingleCheckRuleFor(rule, 'MEMBERS_CUC', 'IS_SIGNER')).withContext(rule).toBeFalse();
      }
      expect(isSingleCheckRuleFor(null, 'MEMBERS_CUC', 'IS_SIGNER')).toBeFalse();
    });
  });

  describe('Bên giao — tick Người ký trên form', () => {
    const giaoCols = [
      { gridKey: 'MEMBERS_CUC', fieldKey: 'MEMBER_NAME' },
      { gridKey: 'MEMBERS_CUC', fieldKey: 'MEMBER_POSITION' },
      { gridKey: 'MEMBERS_CUC', fieldKey: 'IS_SIGNER', dependsOn: 'MEMBER_NAME' },
    ];
    const person = (name: string, position: string, tick = '0'): Row => ({
      MEMBER_NAME: name,
      MEMBER_POSITION: position,
      IS_SIGNER: tick,
    });

    function workspaceWith(rules: unknown[], rows: Record<string, Row[]>): any {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.renderedDoc = { code: 'BBBGM_VT', rules };
      workspace.dynamicGrids = () => [{ gridKey: 'MEMBERS_CUC', cols: giaoCols }];
      workspace.gridRows = signal(rows);
      workspace.onCellChange = jasmine.createSpy('onCellChange');
      return workspace;
    }

    const singleRule = { ruleKind: 'EXPR', ruleParam: 'SUM(MEMBERS_CUC.IS_SIGNER) <= 1', status: 1 };

    it('tick người này ⇒ bỏ tick MỌI người khác trong bảng, kể cả khác chức vụ (khác BBBGM Lương thực · Muối)', () => {
      const a = person('Nguyễn A', 'Phó Cục trưởng', '1');
      const b = person('Trần B', 'Trưởng phòng', '1');
      const c = person('Lê C', 'Chuyên viên');
      const workspace = workspaceWith([singleRule], { MEMBERS_CUC: [a, b, c] });

      workspace.onCheckCellChange('MEMBERS_CUC', c, 'IS_SIGNER', true);

      expect(a['IS_SIGNER']).toBe('0');
      expect(b['IS_SIGNER']).toBe('0');
      expect(workspace.onCellChange).toHaveBeenCalledWith('MEMBERS_CUC', c, 'IS_SIGNER', '1');
    });

    it('bỏ tick không đụng dòng khác', () => {
      const a = person('Nguyễn A', 'Phó Cục trưởng', '1');
      const b = person('Trần B', 'Trưởng phòng', '1');
      const workspace = workspaceWith([singleRule], { MEMBERS_CUC: [a, b] });

      workspace.onCheckCellChange('MEMBERS_CUC', b, 'IS_SIGNER', false);

      expect(a['IS_SIGNER']).toBe('1');
      expect(workspace.onCellChange).toHaveBeenCalledWith('MEMBERS_CUC', b, 'IS_SIGNER', '0');
    });

    it('luật đang tắt (STATUS = 0) hoặc không phải EXPR: không bỏ tick ai', () => {
      for (const rule of [
        { ...singleRule, status: 0 },
        { ...singleRule, ruleKind: 'MAX' },
      ]) {
        const a = person('Nguyễn A', 'Phó Cục trưởng', '1');
        const b = person('Trần B', 'Trưởng phòng');
        const workspace = workspaceWith([rule], { MEMBERS_CUC: [a, b] });

        workspace.onCheckCellChange('MEMBERS_CUC', b, 'IS_SIGNER', true);

        expect(a['IS_SIGNER']).withContext(JSON.stringify(rule)).toBe('1');
      }
    });

    it('luật khai STATUS trống vẫn được coi là đang bật', () => {
      const a = person('Nguyễn A', 'Phó Cục trưởng', '1');
      const b = person('Trần B', 'Trưởng phòng');
      const workspace = workspaceWith([{ ruleKind: 'expr', ruleParam: singleRule.ruleParam }], { MEMBERS_CUC: [a, b] });

      workspace.onCheckCellChange('MEMBERS_CUC', b, 'IS_SIGNER', true);

      expect(a['IS_SIGNER']).toBe('0');
    });

    it('dòng chưa có Họ và tên: ô Người ký khoá', () => {
      const workspace = workspaceWith([singleRule], { MEMBERS_CUC: [] });
      const signerCol = giaoCols[2];

      expect(workspace.isCheckCellDisabled(signerCol, { MEMBER_NAME: '' })).toBeTrue();
      expect(workspace.isCheckCellDisabled(signerCol, { MEMBER_NAME: 'Nguyễn A' })).toBeFalse();
    });
  });

  describe('tên khung "Bên nhận — Đại diện <Đơn vị thử nghiệm>"', () => {
    const grid = { gridKey: 'MEMBERS_TEST_ORG', name: 'Bên nhận — Đại diện {TEST_ORG_NAME|đơn vị thử nghiệm}' };

    function workspaceWith(values: Record<string, unknown>, formItems: unknown[] = []): any {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.formValueTick = signal(0);
      workspace.getRawValues = () => values;
      workspace.dynamicFormConfig = signal(formItems);
      return workspace;
    }

    it('đã có Đơn vị thử nghiệm (tự điền theo hợp đồng): ghép tên đơn vị vào khung', () => {
      expect(workspaceWith({ TEST_ORG_NAME: 'Trung tâm Kỹ thuật 1' }).gridTitle(grid)).toBe(
        'Bên nhận — Đại diện Trung tâm Kỹ thuật 1',
      );
    });

    it('chưa có Đơn vị thử nghiệm (chưa chọn hợp đồng): hiện chữ dự phòng, không lộ dấu {…}', () => {
      for (const empty of [undefined, null, '']) {
        expect(workspaceWith({ TEST_ORG_NAME: empty }).gridTitle(grid)).withContext(String(empty)).toBe(
          'Bên nhận — Đại diện đơn vị thử nghiệm',
        );
      }
    });

    it('ô là ô chọn: hiện NHÃN của lựa chọn, không hiện mã', () => {
      const workspace = workspaceWith({ TEST_ORG_NAME: '42' }, [
        { key: 'TEST_ORG_NAME', options: [{ label: 'Viện Đo lường', value: 42 }] },
      ]);

      expect(workspace.gridTitle(grid)).toBe('Bên nhận — Đại diện Viện Đo lường');
    });

    it('tên không có biến hoặc lưới chưa đặt tên: giữ nguyên / dùng mã lưới', () => {
      const workspace = workspaceWith({});

      expect(workspace.gridTitle({ gridKey: 'GOODS', name: 'Vật tư - thiết bị bàn giao' })).toBe('Vật tư - thiết bị bàn giao');
      expect(workspace.gridTitle({ gridKey: 'GOODS', name: null })).toBe('GOODS');
    });
  });
});
