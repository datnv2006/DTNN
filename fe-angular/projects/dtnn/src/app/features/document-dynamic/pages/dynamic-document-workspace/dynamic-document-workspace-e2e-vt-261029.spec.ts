import { signal } from '@angular/core';
import { FormControl } from '@angular/forms';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * E2E nhập hàng vật tư 29/10 (G2/G1): lưới nguồn nạp khi ô cha do cây điền; ô tự động phụ thuộc ô tổng tính lại;
 * Số hợp đồng md 08 không nhận chuỗi gõ dở; ô DATETIME là lịch có giờ ở cả chiều nhập.
 */
describe('DynamicDocumentWorkspaceComponent — sửa lỗi E2E nhập hàng VT 29/10', () => {
  // biome-ignore lint/suspicious/noExplicitAny: dựng thân component bằng Object.create như các spec cùng thư mục
  let ws: any;

  function base(): void {
    ws = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    ws.recordId = signal<string | null>(null);
    ws.cdr = { detectChanges: jasmine.createSpy('detectChanges') };
  }

  describe('G2 #1 — lưới nguồn SQL khi ô cha do hệ thống điền', () => {
    const goodsGrid = { gridKey: 'GOODS', sourceKind: 'SQL', sourceParams: ['CONTRACT_NO'], cols: [] };
    const memberGrid = { gridKey: 'MEMBERS', sourceKind: 'MANUAL', cols: [] };

    beforeEach(() => {
      base();
      ws.formLocked = () => false;
      ws.dynamicGrids = signal([goodsGrid, memberGrid]);
      ws.gridRows = signal<Record<string, unknown[]>>({ GOODS: [], MEMBERS: [] });
      ws.loadSourceGridRows = jasmine.createSpy('loadSourceGridRows');
    });

    it('ô cha của lưới được điền (không phải người dùng đổi) ⇒ nạp lưới đang trống', () => {
      ws.seedSourceGrids({ code: 'BBKTSL' }, 'CONTRACT_NO');
      expect(ws.loadSourceGridRows).toHaveBeenCalledOnceWith({ code: 'BBKTSL' }, goodsGrid, true);
    });

    it('ô khác không phải ô cha ⇒ không nạp', () => {
      ws.seedSourceGrids({ code: 'BBKTSL' }, 'DOC_DATE');
      expect(ws.loadSourceGridRows).not.toHaveBeenCalled();
    });

    it('lưới đã có dòng / bản đã lưu / form khoá ⇒ không nạp đè', () => {
      ws.gridRows.set({ GOODS: [{ GOODS_ID: '26' }], MEMBERS: [] });
      ws.seedSourceGrids({ code: 'BBKTSL' }, 'CONTRACT_NO');
      ws.gridRows.set({ GOODS: [], MEMBERS: [] });
      ws.recordId.set('2432');
      ws.seedSourceGrids({ code: 'BBKTSL' }, 'CONTRACT_NO');
      ws.recordId.set(null);
      ws.formLocked = () => true;
      ws.seedSourceGrids({ code: 'BBKTSL' }, 'CONTRACT_NO');
      expect(ws.loadSourceGridRows).not.toHaveBeenCalled();
    });

    it('hệ thống tự điền ô cha (đổi không xoá) ⇒ đi đường nạp lưới, người dùng đổi ⇒ sinh lại', () => {
      ws.reloadSourceGrids = jasmine.createSpy('reloadSourceGrids');
      ws.seedSourceGrids = jasmine.createSpy('seedSourceGrids');
      ws.onHeaderChangedForGrids({ code: 'BBKTSL' }, 'CONTRACT_NO', false);
      expect(ws.seedSourceGrids).toHaveBeenCalledOnceWith({ code: 'BBKTSL' }, 'CONTRACT_NO');
      ws.onHeaderChangedForGrids({ code: 'BBKTSL' }, 'CONTRACT_NO', true);
      expect(ws.reloadSourceGrids).toHaveBeenCalledOnceWith({ code: 'BBKTSL' }, 'CONTRACT_NO');
    });
  });

  describe('G2 #8 / G1-1 — BBDC Thành tiền tính lại khi Tổng SL tính từ lưới', () => {
    const amount = { fieldKey: 'AMOUNT', widget: 'LABEL', sourceKind: 'SQL', dependsOn: 'TOTAL_QTY,UNIT_PRICE' };
    const price = { fieldKey: 'UNIT_PRICE', widget: 'LABEL', sourceKind: 'SQL', dependsOn: 'CONTRACT_NO,CONTRACT_GOODS_ID' };
    const total = { fieldKey: 'TOTAL_QTY', widget: 'LABEL', defaultExpr: 'SUM(RECONCILE_LINES.ACTUAL_QTY)' };
    const doc = { code: 'BBDC', fields: [total, amount, price] };

    beforeEach(() => {
      base();
      ws.manualDefaultOverrides = new Set<string>();
      ws.syncQualityLabels = () => undefined;
      ws.syncQualitySummary = () => undefined;
      ws.values = { TOTAL_QTY: '0', AMOUNT: '0', UNIT_PRICE: '10000' };
      ws.currentValues = () => ({ ...ws.values });
      ws.gridRows = signal({ RECONCILE_LINES: [{ ACTUAL_QTY: '1000' }] });
      ws.setFieldValue = jasmine.createSpy('setFieldValue').and.callFake((k: string, v: unknown) => {
        ws.values[k] = v;
      });
      ws.isRemoteHeaderField = (f: { sourceKind?: string }) => f.sourceKind === 'SQL';
      ws.loadFieldOptions = jasmine.createSpy('loadFieldOptions');
      ws.lastFieldValues = {};
    });

    it('Tổng SL đổi 0 → 1000 ⇒ xoá Thành tiền cũ rồi nạp lại theo Tổng SL mới', () => {
      ws.applyDefaultExpressions(doc, true);
      expect(String(ws.values.TOTAL_QTY)).toBe('1000');
      expect(ws.setFieldValue).toHaveBeenCalledWith('AMOUNT', null, false);
      expect(ws.loadFieldOptions).toHaveBeenCalledOnceWith(doc, amount);
    });

    it('Tổng SL không đổi ⇒ không nạp lại', () => {
      ws.values.TOTAL_QTY = '1000';
      ws.applyDefaultExpressions(doc, true);
      expect(ws.loadFieldOptions).not.toHaveBeenCalled();
    });
  });

  describe('G2 #7 — Số hợp đồng md 08 không nhận chuỗi gõ dở', () => {
    // onVtContractBlur nhận thêm ô (item) từ 29/10 (9c80758b) — danh sách hợp đồng đọc từ chính ô đó
    const contractItem = () => ws.dynamicFormConfig()[0];
    beforeEach(() => {
      base();
      ws.dynamicFormConfig = signal([
        { key: 'CONTRACT_NO', options: [{ label: 'G2', value: 'G2-261029-VTDTHAU/HĐMB' }] },
      ]);
    });

    it('gõ dở không có trong danh sách ⇒ ô giữ giá trị cũ (trống)', () => {
      const control = new FormControl<string | null>(null);
      const input = { value: 'G2-261029-VTDTHAU' } as HTMLInputElement;
      ws.onVtContractBlur(contractItem(), control, { target: input } as unknown as Event);
      expect(control.value).toBeNull();
      expect(input.value).toBe('');
      expect(control.touched).toBeTrue();
    });

    it('gõ đúng số (khác hoa thường) ⇒ nhận số chuẩn của danh sách', () => {
      const control = new FormControl<string | null>(null);
      ws.onVtContractBlur(contractItem(), control, { target: { value: ' g2-261029-vtdthau/hđmb ' } } as unknown as Event);
      expect(control.value).toBe('G2-261029-VTDTHAU/HĐMB');
    });

    it('xoá trắng ô ⇒ ô trống', () => {
      const control = new FormControl<string | null>('G2-261029-VTDTHAU/HĐMB');
      ws.onVtContractBlur(contractItem(), control, { target: { value: '' } } as unknown as Event);
      expect(control.value).toBeNull();
    });
  });

  describe('G2 #7 — Gửi duyệt từ màn Xem (md 08) bị luật chặn ⇒ có toast', () => {
    it('form khoá: lỗi ô đầu form vẫn báo bằng toast', () => {
      base();
      ws.getFormValues = () => ({ GOODS_NAME: '' });
      ws.activeRules = () => [{ fieldKey: 'GOODS_NAME', ruleKind: 'REQUIRED', applyWhen: "STEP = 'SUBMIT'", severity: 'ERROR' }];
      ws.buildSaveData = () => ({ attrs: { GOODS_NAME: '' }, gridAttrs: {} });
      ws.docRuleContext = (attrs: Record<string, string>, gridAttrs: unknown, step: string) => ({
        attrs,
        gridAttrs,
        step,
        headerKeys: new Set(['GOODS_NAME']),
        gridFieldKeys: new Set<string>(),
        dataTypeOf: () => 'STRING',
        labelOf: () => 'Tên hàng',
        gridNameOf: () => '',
        applyWhenValues: attrs,
      });
      ws.revealRuleErrors = () => undefined;
      ws.vtUi = () => true;
      ws.formLocked = () => true;
      ws.focusFirstHeaderError = jasmine.createSpy('focusFirstHeaderError').and.returnValue(true);
      ws.toastService = { error: jasmine.createSpy('error'), warn: () => undefined };
      expect(ws.checkDocRules(true, 'SUBMIT', true)).toBeFalse();
      expect(ws.toastService.error).toHaveBeenCalled();
      expect(ws.focusFirstHeaderError).not.toHaveBeenCalled();
    });
  });

  describe('G2 #9 — ô DATETIME là lịch có giờ ở chiều nhập', () => {
    it('chiều nhập lẫn xuất đều dùng lịch có giờ; giá trị dd/mm/yyyy cũ đọc được', () => {
      base();
      for (const dir of ['import', 'export']) {
        ws.currentDirection = () => dir;
        expect(ws.usesDateTimePicker('DATETIME')).withContext(dir).toBeTrue();
        expect(ws.usesDateTimePicker('DATE')).toBeFalse();
      }
      ws.currentDirection = () => 'import';
      const date = ws.toControlValue('DATETIME', '29/10/2026 08:30') as Date;
      expect(date.getDate()).toBe(29);
      expect(date.getHours()).toBe(8);
    });
  });
});
