import { FormControl } from '@angular/forms';
import { signal } from '@angular/core';
import { of } from 'rxjs';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Engine form động theo cấu hình (BBKTDK 29/10, GiangTVN): ô cây tự chọn khi chỉ 1 nút chọn được, câu lỗi dưới ô cây,
 * biến trong nhãn cột lưới, màu chữ theo cột TONE, câu toast Lưu theo khoá i18n. Không khoá theo mã chứng từ nào.
 */
describe('DynamicDocumentWorkspaceComponent: engine theo cấu hình (BBKTDK)', () => {
  let workspace: any;
  let values: Record<string, unknown>;
  const doc = { code: 'BBKTDK' };
  /** Nguồn cây vị trí kho: Điểm kho là nút nhóm (SELECTABLE 0), Nhà kho chọn được. */
  const site = { value: '10', label: 'Điểm kho A', selectable: false };
  const storeA = { value: '11', label: 'Nhà kho A1', parentId: '10', selectable: true };
  const storeB = { value: '12', label: 'Nhà kho A2', parentId: '10', selectable: true };
  const treeField = (defaultExpr?: string) => ({
    fieldKey: 'QUALITY_LOCATION_ID',
    widget: 'TREESELECT',
    sourceKind: 'SQL',
    dependsOn: 'DECISION_NO?',
    defaultExpr,
  });

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    values = {};
    workspace.currentValues = () => values;
    workspace.getRawValues = () => values;
    workspace.currentGoodsGroup = () => null;
    workspace.selectedDoc = doc;
    workspace.optionRequestSeq = new Map();
    workspace.singleOptionLocked = new Set();
    workspace.recordId = signal<string | null>(null);
    workspace.cloneDraft = false;
    workspace.applyFieldOptions = jasmine.createSpy('applyFieldOptions');
    workspace.autoFill = jasmine.createSpy('autoFill');
    workspace.documentDynamicService = { getRemoteFieldOptions: jasmine.createSpy() };
  });

  const loadTree = (opts: unknown[], defaultExpr?: string) => {
    workspace.documentDynamicService.getRemoteFieldOptions.and.returnValue(of(opts));
    workspace.loadFieldOptions(doc, treeField(defaultExpr));
  };

  describe('ô cây SOURCE_VALUE() tự chọn khi chỉ còn 1 nút chọn được', () => {
    it('Điểm kho (nút nhóm) không tính ⇒ tự chọn Nhà kho duy nhất', () => {
      loadTree([site, storeA], 'SOURCE_VALUE()');
      expect(workspace.autoFill).toHaveBeenCalledOnceWith(doc, 'QUALITY_LOCATION_ID', '11');
    });

    it('còn 2 nút chọn được ⇒ để người dùng chọn', () => {
      loadTree([site, storeA, storeB], 'SOURCE_VALUE()');
      expect(workspace.autoFill).not.toHaveBeenCalled();
    });

    it('không khai SOURCE_VALUE() (vd ô kho của nhập/xuất) ⇒ giữ nguyên, không tự chọn', () => {
      loadTree([site, storeA]);
      expect(workspace.autoFill).not.toHaveBeenCalled();
    });

    it('ô cây khoá (IS_LOCKED) không khai SOURCE_VALUE() ⇒ giữ cách đếm cũ, có nút nhóm là 2 dòng nên không tự điền', () => {
      workspace.documentDynamicService.getRemoteFieldOptions.and.returnValue(of([site, storeA]));
      workspace.loadFieldOptions(doc, { ...treeField(), isLocked: 1 });
      expect(workspace.autoFill).not.toHaveBeenCalled();
    });

    it('mở bản đã lưu ⇒ không tự điền đè', () => {
      workspace.recordId.set('2494');
      loadTree([site, storeA], 'SOURCE_VALUE()');
      expect(workspace.autoFill).not.toHaveBeenCalled();
    });
  });

  describe('ô cây có luật DOC_FIELD_RULE', () => {
    const section = { sectionCode: 'S1', name: 'Thông tin chung' };

    beforeEach(() => {
      workspace.formLocked = () => false;
      workspace.visibilityContext = () => ({});
      workspace.hasRequiredRule = () => true;
      workspace.initialValue = () => null;
      workspace.formatSectionTitle = (s: string) => s;
      workspace.ruleErrorsRevealed = true;
      workspace.headerFieldRuleError = () => 'Vui lòng chọn đủ Điểm kho, Kho.';
    });

    it('gắn validator luật như ô thường ⇒ trống thì control invalid, mang câu lỗi khai trong MSG_KEY', () => {
      workspace.activeRules = () => [{ fieldKey: 'QUALITY_LOCATION_ID', ruleKind: 'REQUIRED' }];
      const item = workspace.mapTreeSelectFieldToFormItem(treeField(), section, 'TREESELECT', doc);
      expect(item.validators?.length).toBe(1);
      const control = new FormControl(null, item.validators);
      expect(control.errors).toEqual({ docRule: { message: 'Vui lòng chọn đủ Điểm kho, Kho.' } });
      expect(workspace.headerControlError({ key: 'QUALITY_LOCATION_ID' }, control)).toBe('Vui lòng chọn đủ Điểm kho, Kho.');
    });

    it('ô cây không có luật ⇒ không gắn validator', () => {
      workspace.activeRules = () => [];
      const item = workspace.mapTreeSelectFieldToFormItem(treeField(), section, 'TREESELECT', doc);
      expect(item.validators).toBeUndefined();
    });
  });

  describe('nhãn cột lưới có biến theo ô đầu form', () => {
    beforeEach(() => {
      workspace.formValueTick = signal(0);
      workspace.dynamicFormConfig = signal([
        { key: 'GOODS_CATEGORY', options: [{ value: 'Muối', label: 'Muối' }, { value: 'Gạo', label: 'Gạo' }] },
      ]);
    });
    const col = { fieldKey: 'SUCTION_TIME', label: 'Thời điểm hút khí lô/ngăn {GOODS_CATEGORY:lower|thóc (gạo)} chênh lệch' };

    it('đổi theo Loại hàng đang chọn, viết thường giữa câu', () => {
      values['GOODS_CATEGORY'] = 'Muối';
      expect(workspace.gridColLabel(col)).toBe('Thời điểm hút khí lô/ngăn muối chênh lệch');
    });

    it('chưa chọn Loại hàng ⇒ chữ dự phòng; nhãn không có biến giữ nguyên', () => {
      expect(workspace.gridColLabel(col)).toBe('Thời điểm hút khí lô/ngăn thóc (gạo) chênh lệch');
      expect(workspace.gridColLabel({ fieldKey: 'LOT_ID', label: 'Tên lô/ngăn kho' })).toBe('Tên lô/ngăn kho');
      expect(workspace.gridColLabel({ fieldKey: 'LOT_ID' })).toBe('LOT_ID');
    });

    it('giá trị người dùng nhập không chèn được thẻ HTML (câu lỗi đi vào toast [innerHTML])', () => {
      values['GOODS_CATEGORY'] = '<img src=x onerror=alert(1)>Muối';
      expect(workspace.gridColLabel(col)).toBe('Thời điểm hút khí lô/ngăn img src=x onerror=alert(1)muối chênh lệch');
      expect(workspace.gridColLabel(col)).not.toContain('<');
    });
  });

  describe('màu chữ ô lưới theo TONE của SQL nguồn', () => {
    const col = { fieldKey: 'CRITERIA_RESULT', gridKey: 'LOT_RESULT', widget: 'LABEL', sourceKind: 'SQL' };

    it('lựa chọn đang lưu có TONE ⇒ class màu; không khai TONE hoặc ô trống ⇒ rỗng', () => {
      workspace.getColOptions = () => [{ value: '1', label: 'Không đạt', tone: 'DANGER' }, { value: '2', label: 'Khác' }];
      expect(workspace.cellToneClass(col, { CRITERIA_RESULT: '1' })).toBe('text-red-600 font-semibold');
      expect(workspace.cellToneClass(col, { CRITERIA_RESULT: '2' })).toBe('');
      expect(workspace.cellToneClass(col, { CRITERIA_RESULT: '' })).toBe('');
    });
  });

  describe('câu toast Lưu theo khoá i18n documentSaved.<DOC_TYPE_CODE>', () => {
    beforeEach(() => {
      workspace.vtUi = () => false;
    });

    it('có khoá ⇒ dùng câu riêng', () => {
      workspace.translate = { instant: (k: string) => (k === 'documentSaved.BBKTDK' ? 'Đã lưu biên bản kiểm tra độ kín lô hàng' : k) };
      expect(workspace.savedDraftMessage()).toBe('Đã lưu biên bản kiểm tra độ kín lô hàng');
    });

    it('không có khoá (vd chứng từ nhập/xuất) ⇒ giữ câu chung', () => {
      workspace.selectedDoc = { code: 'PNK' };
      workspace.translate = { instant: (k: string) => k };
      expect(workspace.savedDraftMessage()).toBe('Lưu chứng từ thành công.');
    });
  });
});
