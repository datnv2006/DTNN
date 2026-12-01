import { signal } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { of } from 'rxjs';
import { QUALITY_INSPECTION_TIMES_NOTICE, QUALITY_LOCATION_FULL_MESSAGE } from '../../utils/quality-document-policy.util';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Phiếu kiểm tra chất lượng Lương thực · Muối (PKTCL — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/{LUONG_THUC,MUOI}/
 * 02-phieu-kiem-tra-chat-luong.md). PKTCL không có QUALITY_POLICY loại LAB nhưng dùng chung hai hành vi form của Phiếu
 * kiểm nghiệm: ô Lần kiểm tra chỉ nhận chữ số, và hỏi xác nhận khi đổi "Chỉ số chất lượng theo" lúc đã nhập chỉ tiêu.
 */
describe('DynamicDocumentWorkspaceComponent: Phiếu kiểm tra chất lượng (PKTCL)', () => {
  const labPolicy = { ruleKind: 'QUALITY_POLICY', ruleParam: JSON.stringify({ kind: 'LAB' }), status: 1 };

  interface Harness {
    workspace: any;
    values: Record<string, unknown>;
    dirty: Set<string>;
  }

  /** Workspace tối thiểu để chạy `onFormValuesChanged`: các bước phụ thuộc/lookup sau khối chất lượng được thay bằng hàm rỗng. */
  function harness(code: string, rules: unknown[] = [], initial: Record<string, unknown> = {}): Harness {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    const values: Record<string, unknown> = { ...initial };
    const dirty = new Set<string>();
    workspace.renderedDoc = { code, rules, fields: [] };
    workspace.getRawValues = () => ({ ...values });
    workspace.lastFieldValues = { ...initial };
    workspace.isFieldDirty = (key: string) => dirty.has(key);
    workspace.setFieldValue = jasmine.createSpy('setFieldValue').and.callFake((key: string, value: unknown) => {
      values[key] = value;
    });
    workspace.toastService = { warn: jasmine.createSpy('warn') };
    workspace.formNotice = signal<string | null>(null);
    workspace.flagInvalidField = jasmine.createSpy('flagInvalidField');
    workspace.gridRows = signal<Record<string, Array<Record<string, unknown>>>>({});
    workspace.dialogService = { openDialog: jasmine.createSpy('openDialog').and.returnValue(of(undefined)) };
    workspace.manualDefaultOverrides = new Set<string>();
    workspace.reloadDependents = () => undefined;
    workspace.scheduleLookups = () => undefined;
    workspace.revalidateRuleDependents = () => undefined;
    workspace.applyDefaultExpressions = () => undefined;
    workspace.applyReadonlyRules = () => undefined;
    workspace.formValueTick = signal(0);
    workspace.cdr = { detectChanges: () => undefined };
    return { workspace, values, dirty };
  }

  describe('ô Lần kiểm tra chỉ nhận chữ số', () => {
    it('gõ có chữ: bỏ ký tự lạ, hiện dải thông báo đầu form và viền đỏ ô — không bật toast', () => {
      const { workspace, values, dirty } = harness('PKTCL');
      values['INSPECTION_TIMES'] = '1a2';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(workspace.setFieldValue).toHaveBeenCalledWith('INSPECTION_TIMES', '12', false);
      expect(values['INSPECTION_TIMES']).toBe('12');
      expect(workspace.formNotice()).toBe(QUALITY_INSPECTION_TIMES_NOTICE);
      expect(workspace.flagInvalidField).toHaveBeenCalledWith('INSPECTION_TIMES');
      expect(workspace.toastService.warn).not.toHaveBeenCalled();
    });

    it('gõ lại đúng (chỉ chữ số): dải thông báo tự mất, không sửa giá trị', () => {
      const { workspace, values, dirty } = harness('PKTCL');
      workspace.formNotice.set(QUALITY_INSPECTION_TIMES_NOTICE);
      values['INSPECTION_TIMES'] = '12';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(workspace.formNotice()).toBeNull();
      expect(workspace.setFieldValue).not.toHaveBeenCalledWith('INSPECTION_TIMES', jasmine.anything(), false);
      expect(workspace.flagInvalidField).not.toHaveBeenCalled();
    });

    it('gõ đúng nhưng dải đang hiện thông báo khác: không xoá thông báo của chỗ khác', () => {
      const { workspace, values, dirty } = harness('PKTCL');
      workspace.formNotice.set('Thông báo khác');
      values['INSPECTION_TIMES'] = '3';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(workspace.formNotice()).toBe('Thông báo khác');
    });

    it('cắt còn tối đa 3 chữ số', () => {
      const { workspace, values, dirty } = harness('PKTCL');
      values['INSPECTION_TIMES'] = '12345';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(values['INSPECTION_TIMES']).toBe('123');
      expect(workspace.formNotice()).toBe(QUALITY_INSPECTION_TIMES_NOTICE);
    });

    it('giá trị do nạp bản ghi / tự điền (ô không dirty): không đụng tới', () => {
      const { workspace, values } = harness('PKTCL');
      values['INSPECTION_TIMES'] = '1a2';

      workspace.onFormValuesChanged();

      expect(values['INSPECTION_TIMES']).toBe('1a2');
      expect(workspace.formNotice()).toBeNull();
      expect(workspace.flagInvalidField).not.toHaveBeenCalled();
    });

    it('Phiếu kiểm nghiệm (QUALITY_POLICY LAB) vẫn báo bằng toast, không dùng dải thông báo', () => {
      const { workspace, values, dirty } = harness('PKNCL', [labPolicy]);
      values['INSPECTION_TIMES'] = 'x1';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(values['INSPECTION_TIMES']).toBe('1');
      expect(workspace.toastService.warn).toHaveBeenCalledWith(QUALITY_INSPECTION_TIMES_NOTICE);
      expect(workspace.formNotice()).toBeNull();
      expect(workspace.flagInvalidField).not.toHaveBeenCalled();
    });

    it('chứng từ khác (BBLM) không áp luật chữ số', () => {
      const { workspace, values, dirty } = harness('BBLM');
      values['INSPECTION_TIMES'] = '1a2';
      dirty.add('INSPECTION_TIMES');

      workspace.onFormValuesChanged();

      expect(values['INSPECTION_TIMES']).toBe('1a2');
      expect(workspace.formNotice()).toBeNull();
    });
  });

  describe('đổi "Chỉ số chất lượng theo" khi đã nhập chỉ tiêu', () => {
    function withEnteredCriteria(): Harness {
      const h = harness('PKTCL', [], { CRITERIA_BASIS: 'STANDARD' });
      h.values['CRITERIA_BASIS'] = 'CONTRACT';
      h.dirty.add('CRITERIA_BASIS');
      h.workspace.gridRows.set({ CRITERIA: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_RESULT: '0' }] });
      return h;
    }

    it('giữ lựa chọn cũ và hỏi xác nhận trước khi xoá chỉ tiêu', () => {
      const { workspace, values } = withEnteredCriteria();

      workspace.onFormValuesChanged();

      expect(values['CRITERIA_BASIS']).toBe('STANDARD');
      expect(workspace.dialogService.openDialog).toHaveBeenCalledTimes(1);
      const config = workspace.dialogService.openDialog.calls.mostRecent().args[1];
      expect(config.title).toBe('Đổi nguồn chỉ số chất lượng');
      expect(config.description).toBe('Đổi nguồn chỉ số chất lượng sẽ xóa các chỉ tiêu/kết quả đã nhập. Tiếp tục?');
    });

    it('Tiếp tục: xoá chỉ tiêu cả 3 lưới, xoá kết luận tay rồi mới áp nguồn mới', () => {
      const { workspace, values } = withEnteredCriteria();
      workspace.onFormValuesChanged();
      const config = workspace.dialogService.openDialog.calls.mostRecent().args[1];
      const ref = { close: jasmine.createSpy('close') };

      config.submitHandler(ref);

      expect(ref.close).toHaveBeenCalledWith(true);
      expect(workspace.gridRows()).toEqual(
        jasmine.objectContaining({ CRITERIA: [], CRITERIA_SENSORY: [{}], CRITERIA_TECH: [{}] }),
      );
      expect(workspace.setFieldValue).toHaveBeenCalledWith('CONCLUSION_MANUAL', '', false);
      expect(values['CRITERIA_BASIS']).toBe('CONTRACT');
    });

    it('Hủy: giữ nguyên nguồn cũ và chỉ tiêu đã nhập', () => {
      const { workspace, values } = withEnteredCriteria();
      workspace.onFormValuesChanged();
      const config = workspace.dialogService.openDialog.calls.mostRecent().args[1];
      const ref = { close: jasmine.createSpy('close') };

      config.closeHandler(ref);

      expect(ref.close).toHaveBeenCalledWith(false);
      expect(values['CRITERIA_BASIS']).toBe('STANDARD');
      expect(workspace.gridRows()['CRITERIA']).toHaveSize(1);
    });

    it('chưa nhập chỉ tiêu nào: đổi luôn, không hỏi', () => {
      const { workspace, values, dirty } = harness('PKTCL', [], { CRITERIA_BASIS: 'STANDARD' });
      values['CRITERIA_BASIS'] = 'CONTRACT';
      dirty.add('CRITERIA_BASIS');
      workspace.gridRows.set({ CRITERIA_SENSORY: [{}], CRITERIA_TECH: [{ UOM: '%' }] });

      workspace.onFormValuesChanged();

      expect(workspace.dialogService.openDialog).not.toHaveBeenCalled();
      expect(values['CRITERIA_BASIS']).toBe('CONTRACT');
    });

    it('chọn nguồn lần đầu (trước đó trống): không hỏi', () => {
      const { workspace, values, dirty } = harness('PKTCL', [], { CRITERIA_BASIS: '' });
      values['CRITERIA_BASIS'] = 'STANDARD';
      dirty.add('CRITERIA_BASIS');
      workspace.gridRows.set({ CRITERIA: [{ CRITERIA_VALUE: '13' }] });

      workspace.onFormValuesChanged();

      expect(workspace.dialogService.openDialog).not.toHaveBeenCalled();
    });

    it('đổi do nạp/tự điền (ô không dirty): không hỏi', () => {
      const { workspace, values } = harness('PKTCL', [], { CRITERIA_BASIS: 'STANDARD' });
      values['CRITERIA_BASIS'] = 'CONTRACT';
      workspace.gridRows.set({ CRITERIA: [{ CRITERIA_NAME: 'Độ ẩm' }] });

      workspace.onFormValuesChanged();

      expect(workspace.dialogService.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('thanh tổng hợp và dòng gợi ý', () => {
    // 29/10: không còn thanh tổng hợp viết sẵn (kể cả PKNCL) — PKTCL/PKNCL khai ô LABEL CRITERIA_SUMMARY TEXT/COUNT_IF trong khối
    it('không còn thanh tổng hợp viết sẵn trong workspace', () => {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      expect(workspace.qualitySummaryText).toBeUndefined();
      expect(workspace.qualitySummaryVisible).toBeUndefined();
    });

    it('gợi ý chọn Số hợp đồng / vị trí kho: chỉ khi Quy chuẩn mà bảng chỉ tiêu còn trống', () => {
      const { workspace, values } = harness('PKTCL');
      values['CRITERIA_BASIS'] = 'STANDARD';
      workspace.gridRows.set({ CRITERIA: [] });
      expect(workspace.qualityStandardEmptyHint()).toBeTrue();

      workspace.gridRows.set({ CRITERIA: [{ CRITERIA_GROUP: 'Cảm quan' }] });
      expect(workspace.qualityStandardEmptyHint()).toBeFalse();

      values['CRITERIA_BASIS'] = 'CONTRACT';
      workspace.gridRows.set({ CRITERIA: [] });
      expect(workspace.qualityStandardEmptyHint()).toBeFalse();
    });
  });

  describe('Validate khi Lưu (md 02 dòng 96)', () => {
    const requiredContract = { fieldKey: 'CONTRACT_NO', ruleKind: 'REQUIRED', msgKey: 'Vui lòng nhập: {0}', status: 1 };
    const fullLocation = { WAREHOUSE_ID: '9', STOREHOUSE_ID: '16', COMPARTMENT_ID: '218', LOT_ID: '219' };

    /** Workspace tối thiểu để chạy `checkDocRules`: form trống chỉ có ô Số hợp đồng bắt buộc + ô Địa điểm bảo quản. */
    function saveHarness(code: string, raw: Record<string, unknown>): any {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.renderedDoc = { code, rules: [requiredContract], fields: [] };
      workspace.selectedDoc = workspace.renderedDoc;
      workspace.getRawValues = () => ({ ...raw });
      workspace.getFormValues = () => ({ ...raw });
      workspace.activeRules = () => [requiredContract];
      workspace.buildSaveData = () => ({ attrs: { CONTRACT_NO: '' }, gridAttrs: {} });
      workspace.docRuleContext = () => ({
        attrs: { CONTRACT_NO: '' },
        gridAttrs: {},
        headerKeys: new Set(['CONTRACT_NO', 'QUALITY_LOCATION_ID']),
        gridFieldKeys: new Set<string>(),
        dataTypeOf: () => undefined,
        labelOf: () => 'Số hợp đồng',
        gridNameOf: (g: string) => g,
        applyWhenValues: {},
        translateMessage: (key: string, label: string) => key.split('{0}').join(label),
      });
      workspace.signerGroupViolations = () => [];
      workspace.dynamicFormConfig = signal([{ key: 'QUALITY_LOCATION_ID' }, { key: 'CONTRACT_NO' }]);
      workspace.revealRuleErrors = jasmine.createSpy('revealRuleErrors');
      workspace.focusFirstHeaderError = jasmine.createSpy('focusFirstHeaderError').and.returnValue(true);
      workspace.formLocked = () => false;
      workspace.toastService = { error: jasmine.createSpy('error'), warn: jasmine.createSpy('warn') };
      return workspace;
    }

    it('Địa điểm bảo quản chưa đủ 4 cấp: chỉ báo ô này, chặn trước mọi kiểm tra khác, không toast', () => {
      const workspace = saveHarness('PKTCL', { WAREHOUSE_ID: '9', STOREHOUSE_ID: '16', LOT_ID: '219' });

      expect(workspace.checkDocRules(false)).toBeFalse();

      const expected = [{ severity: 'ERROR', fieldKey: 'QUALITY_LOCATION_ID', message: QUALITY_LOCATION_FULL_MESSAGE }];
      expect(workspace.revealRuleErrors).toHaveBeenCalledWith(expected);
      expect(workspace.focusFirstHeaderError).toHaveBeenCalledWith(expected);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('đủ 4 cấp: báo các ô còn lại dưới ô ("Vui lòng nhập: <tên trường>"), không toast', () => {
      const workspace = saveHarness('PKTCL', fullLocation);

      expect(workspace.checkDocRules(false)).toBeFalse();

      const errors = workspace.revealRuleErrors.calls.mostRecent().args[0];
      expect(errors.map((e: any) => [e.fieldKey, e.message])).toEqual([['CONTRACT_NO', 'Vui lòng nhập: Số hợp đồng']]);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('chứng từ khác (BBLM) giữ cách cũ: không chặn theo vị trí kho, báo bằng toast', () => {
      const workspace = saveHarness('BBLM', {});
      workspace.vtUi = () => false;

      expect(workspace.checkDocRules(false)).toBeFalse();

      expect(workspace.revealRuleErrors.calls.mostRecent().args[0][0].fieldKey).toBe('CONTRACT_NO');
      expect(workspace.focusFirstHeaderError).not.toHaveBeenCalled();
      expect(workspace.toastService.error).toHaveBeenCalledWith('Vui lòng nhập: Số hợp đồng');
    });

    it('dòng lỗi dưới ô Địa điểm bảo quản theo 4 cấp, mất khi đã chọn đủ', () => {
      const raw: Record<string, unknown> = { WAREHOUSE_ID: '9' };
      const workspace = saveHarness('PKTCL', raw);
      workspace.getRawValues = () => ({ ...raw });
      workspace.ruleErrorsRevealed = true;
      const item = { key: 'QUALITY_LOCATION_ID' };

      expect(workspace.headerControlError(item, new FormControl(null))).toBe(QUALITY_LOCATION_FULL_MESSAGE);

      Object.assign(raw, fullLocation);
      expect(workspace.headerControlError(item, new FormControl('219'))).toBeNull();
    });

    it('ô tự điền bắt buộc: báo lỗi dưới ô (control khoá) chỉ khi lượt Lưu đã chạm tới ô', () => {
      const workspace = saveHarness('PKTCL', fullLocation);
      workspace.ruleErrorsRevealed = true;
      workspace.lockedFieldTemplate = {};
      workspace.headerFieldRuleError = (key: string) => `Vui lòng nhập: ${key}`;
      const item = { key: 'SUPPLIER_NAME', formControlTemplate: workspace.lockedFieldTemplate };
      const control = new FormControl({ value: '', disabled: true });

      expect(workspace.headerControlError(item, control)).toBeNull();

      control.markAsTouched();
      expect(workspace.headerControlError(item, control)).toBe('Vui lòng nhập: SUPPLIER_NAME');
    });

    it('ô tự điền có luật REQUIRED của PKTCL dùng template riêng; ô không bắt buộc / chứng từ khác giữ nguyên', () => {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.lockedFieldTemplate = { name: 'locked' };
      workspace.isVtContractSearch = () => false;
      const rules = [{ fieldKey: 'SUPPLIER_NAME', ruleKind: 'REQUIRED', status: 1 }];
      const pktcl = { code: 'PKTCL', rules };

      expect(workspace.customControlTemplate({ fieldKey: 'SUPPLIER_NAME' }, false, true, pktcl)).toBe(
        workspace.lockedFieldTemplate,
      );
      expect(workspace.customControlTemplate({ fieldKey: 'GOODS_NAME' }, false, true, pktcl)).toBeNull();
      expect(workspace.customControlTemplate({ fieldKey: 'SUPPLIER_NAME' }, false, true, { code: 'BBLM', rules })).toBeNull();
    });
  });

  describe('khung chỉ tiêu Hợp đồng luôn có 1 dòng trống (md 02 dòng 81, TC_QLCL_PKTCL_0107)', () => {
    const grids = ['CRITERIA', 'CRITERIA_SENSORY', 'CRITERIA_TECH', 'DOSSIER_DOC'].map((gridKey) => ({
      gridKey,
      cols: [{ fieldKey: 'CRITERIA_NAME' }, { fieldKey: 'PKNCL_ROW_DONE', defaultExpr: '0' }],
    }));

    function gridHarness(code: string): any {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.renderedDoc = { code, rules: [], fields: [] };
      workspace.formLocked = () => false;
      workspace.recordId = signal<string | null>(null);
      workspace.currentDirection = signal('import');
      workspace.loadGridColumnOptions = () => undefined;
      workspace.currentValues = () => ({});
      workspace.gridRows = signal<Record<string, any[]>>({});
      workspace.dynamicGrids = signal(grids);
      workspace.pendingGridRows = null;
      workspace.applyDefaultExpressions = () => undefined;
      workspace.cdr = { detectChanges: () => undefined };
      return workspace;
    }

    it('Thêm mới: Chỉ tiêu cảm quan và Chỉ tiêu kỹ thuật mỗi khung có sẵn 1 dòng trống, lưới khác giữ 0 dòng', () => {
      const workspace = gridHarness('PKTCL');

      const rows = workspace.buildGridRows(workspace.renderedDoc, grids);

      expect(rows['CRITERIA_SENSORY']).toEqual([{ CRITERIA_NAME: '', PKNCL_ROW_DONE: 0 }]);
      expect(rows['CRITERIA_TECH']).toHaveSize(1);
      expect(rows['CRITERIA']).toEqual([]);
      expect(rows['DOSSIER_DOC']).toEqual([]);
    });

    it('xoá dòng cuối cùng: khung còn lại 1 dòng trống', () => {
      const workspace = gridHarness('PKTCL');
      const only = { CRITERIA_NAME: 'Màu sắc' };
      workspace.gridRows.set({ CRITERIA_TECH: [only] });

      workspace.deleteGridRow('CRITERIA_TECH', only);

      expect(workspace.gridRows()['CRITERIA_TECH']).toEqual([{ CRITERIA_NAME: '', PKNCL_ROW_DONE: 0 }]);
    });

    it('chứng từ khác (BBLM) không tự dựng dòng trống', () => {
      const workspace = gridHarness('BBLM');

      expect(workspace.buildGridRows(workspace.renderedDoc, grids)['CRITERIA_TECH']).toEqual([]);
    });
  });

  describe('viền đỏ ô lỗi', () => {
    it('gắn lỗi digitsOnly và đánh dấu đã chạm, giữ các lỗi sẵn có', () => {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      const control = new FormControl('12');
      control.setErrors({ required: true });
      workspace.getForms = () => [new FormGroup({ OTHER: new FormControl('') }), new FormGroup({ INSPECTION_TIMES: control })];

      workspace.flagInvalidField('INSPECTION_TIMES');

      expect(control.errors).toEqual({ required: true, digitsOnly: true });
      expect(control.touched).toBeTrue();
    });

    it('không có ô trên form: bỏ qua, không lỗi', () => {
      const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
      workspace.getForms = () => [new FormGroup({ OTHER: new FormControl('') })];

      expect(() => workspace.flagInvalidField('INSPECTION_TIMES')).not.toThrow();
    });
  });
});
