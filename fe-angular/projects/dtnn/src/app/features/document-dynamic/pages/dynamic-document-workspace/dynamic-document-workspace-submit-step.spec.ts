import { signal } from '@angular/core';
import { convertToParamMap } from '@angular/router';
import { of } from 'rxjs';
import type { DocFieldRule } from '@features/category/doc-type/dto/doc-type.dto';
import en from '../../../../../../public/translate/en.json';
import vi from '../../../../../../public/translate/vi.json';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Luật chỉ áp dụng khi GỬI DUYỆT (PKNCL E09 / E10): FE tính biến `STEP` của APPLY_WHEN — `SAVE` ở Lưu / Lưu nháp,
 * `SUBMIT` ở "Lưu và gửi duyệt" và nút "Gửi duyệt" — cùng BE (`DocFieldValidationService.validate` / `validateForSubmit`).
 */
describe('DynamicDocumentWorkspaceComponent: luật chỉ áp dụng khi gửi duyệt (STEP)', () => {
  const SUBMIT_STANDARD = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'STANDARD'";
  const SUBMIT_CONTRACT = "STEP = 'SUBMIT' AND CRITERIA_BASIS = 'CONTRACT'";
  const MSG = 'businessMinutes.validation.pkncl.submit';
  const COLUMNS = ['CRITERIA_NAME', 'CRITERIA_VALUE', 'CRITERIA_RESULT'];

  const standardResult: DocFieldRule = {
    fieldKey: 'CRITERIA_VALUE', gridKey: 'CRITERIA', ruleKind: 'REQUIRED', applyWhen: SUBMIT_STANDARD, msgKey: `${MSG}.standardResultRequired`,
  };
  const contractRows: DocFieldRule[] = ['CRITERIA_SENSORY', 'CRITERIA_TECH'].flatMap((gridKey) =>
    COLUMNS.map((fieldKey) => ({
      fieldKey, gridKey, ruleKind: 'REQUIRED', applyWhen: SUBMIT_CONTRACT, msgKey: `${MSG}.contractRowIncomplete`,
    })),
  );
  const contractMinOne: DocFieldRule = {
    fieldKey: 'CRITERIA_BASIS',
    ruleKind: 'EXPR',
    ruleParam: 'ROW_COUNT(CRITERIA_SENSORY) + ROW_COUNT(CRITERIA_TECH) >= 1',
    applyWhen: SUBMIT_CONTRACT,
    msgKey: `${MSG}.contractMinOne`,
  };
  const alwaysRequiredNote: DocFieldRule = { fieldKey: 'NOTE', ruleKind: 'REQUIRED', msgKey: 'k.unknown' };
  const PKNCL_RULES = [standardResult, ...contractRows, contractMinOne];

  const gridDef = (gridKey: string, name: string) => ({
    gridKey, name, cols: COLUMNS.map((fieldKey) => ({ fieldKey, label: fieldKey })),
  });
  const GRIDS = [gridDef('CRITERIA', 'Quy chuẩn'), gridDef('CRITERIA_SENSORY', 'Cảm quan'), gridDef('CRITERIA_TECH', 'Kỹ thuật')];

  /** Tra khóa i18n theo đường dẫn chấm trong bộ từ điển thật của FE (như ngx-translate); không có ⇒ trả lại khóa. */
  const translator = (dict: object) => ({
    instant: (key: string): string => {
      const hit = key.split('.').reduce<any>((node, part) => node?.[part], dict);
      return typeof hit === 'string' ? hit : key;
    },
  });

  let workspace: any;
  let gridAttrs: Record<string, Record<string, string>[]>;
  let header: Record<string, string>;

  function open(rules: DocFieldRule[], dict: object = vi): void {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.renderedDoc = { code: 'PKNCL', fields: [{ fieldKey: 'CRITERIA_BASIS' }, { fieldKey: 'NOTE' }], rules };
    workspace.selectedDoc = { code: 'PKNCL' };
    workspace.dynamicGrids = signal(GRIDS);
    workspace.gridTitle = (grid: { name: string }) => grid.name;
    workspace.currentValues = () => ({ ...header });
    workspace.getFormValues = () => header;
    workspace.buildSaveData = () => ({ attrs: { ...header }, gridAttrs });
    workspace.getForms = () => [];
    workspace.cdr = { markForCheck: jasmine.createSpy() };
    workspace.toastService = { error: jasmine.createSpy('error'), warn: jasmine.createSpy('warn') };
    workspace.translate = translator(dict);
    workspace.saving = () => false;
    workspace.gridRowCountError = () => null;
    workspace.gridGoodsError = () => null;
    workspace.currentDocHeaderId = () => null;
    workspace.currentDirection = () => 'import';
    workspace.route = { snapshot: { paramMap: convertToParamMap({}) } };
    workspace.ctx = { selectedGoods: () => null, selectedMethod: () => null };
    workspace.documentDynamicService = {
      createMinutes: jasmine.createSpy('createMinutes').and.returnValue(of({ docHeaderId: 9 })),
      updateMinutes: jasmine.createSpy('updateMinutes').and.returnValue(of({ docHeaderId: 9 })),
    };
    workspace.runAction = (request: any, _message: string, _toView: boolean, afterSaved?: (saved: any) => void) =>
      request.subscribe((saved: any) => afterSaved?.(saved));
    workspace.startSubmit = jasmine.createSpy('startSubmit');
  }

  /** Phiếu Quy chuẩn: một dòng thiếu Kết quả thực tế. */
  const standardMissingResult = (): void => {
    header = { CRITERIA_BASIS: 'STANDARD', NOTE: 'x' };
    gridAttrs = { CRITERIA: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_VALUE: '', CRITERIA_RESULT: '' }] };
  };
  const standardComplete = (): void => {
    header = { CRITERIA_BASIS: 'STANDARD', NOTE: 'x' };
    gridAttrs = { CRITERIA: [{ CRITERIA_NAME: 'Độ ẩm', CRITERIA_VALUE: '13', CRITERIA_RESULT: 'Đạt' }] };
  };
  const contractMissingColumn = (): void => {
    header = { CRITERIA_BASIS: 'CONTRACT', NOTE: 'x' };
    gridAttrs = { CRITERIA_SENSORY: [{ CRITERIA_NAME: 'Màu sắc', CRITERIA_VALUE: '', CRITERIA_RESULT: 'Đạt' }], CRITERIA_TECH: [] };
  };

  const VI_STANDARD = 'Vui lòng nhập đầy đủ Kết quả thực tế cho tất cả chỉ tiêu trước khi gửi duyệt.';
  const VI_ROW = 'Vui lòng nhập đầy đủ Chỉ tiêu, Kết quả thực tế và Đánh giá cho tất cả chỉ tiêu trước khi gửi duyệt.';

  describe('Lưu / Lưu nháp (STEP = SAVE)', () => {
    it('Quy chuẩn thiếu Kết quả thực tế vẫn lưu được', () => {
      open(PKNCL_RULES);
      standardMissingResult();
      workspace.onSaveDraft();
      expect(workspace.documentDynamicService.createMinutes).toHaveBeenCalledTimes(1);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('Hợp đồng dòng thiếu cột và chưa có chỉ tiêu nào vẫn lưu được', () => {
      open(PKNCL_RULES);
      contractMissingColumn();
      workspace.onSaveDraft();
      header = { CRITERIA_BASIS: 'CONTRACT', NOTE: 'x' };
      gridAttrs = { CRITERIA_SENSORY: [], CRITERIA_TECH: [] };
      workspace.onSaveDraft();
      expect(workspace.documentDynamicService.createMinutes).toHaveBeenCalledTimes(2);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('luật không nhắc STEP vẫn chặn Lưu như trước', () => {
      open([...PKNCL_RULES, alwaysRequiredNote]);
      standardMissingResult();
      header = { CRITERIA_BASIS: 'STANDARD', NOTE: '' };
      workspace.onSaveDraft();
      expect(workspace.documentDynamicService.createMinutes).not.toHaveBeenCalled();
      expect(workspace.toastService.error).toHaveBeenCalledTimes(1);
    });
  });

  describe('Lưu và gửi duyệt (STEP = SUBMIT)', () => {
    it('Quy chuẩn thiếu Kết quả thực tế: không lưu, không mở luồng gửi duyệt, báo đúng câu MD', () => {
      open(PKNCL_RULES);
      standardMissingResult();
      workspace.onSaveAndSubmit();
      expect(workspace.documentDynamicService.createMinutes).not.toHaveBeenCalled();
      expect(workspace.startSubmit).not.toHaveBeenCalled();
      expect(workspace.toastService.error).toHaveBeenCalledOnceWith(VI_STANDARD);
    });

    it('báo bằng bản dịch tiếng Anh khi từ điển là en', () => {
      open(PKNCL_RULES, en);
      standardMissingResult();
      workspace.onSaveAndSubmit();
      expect(workspace.toastService.error).toHaveBeenCalledOnceWith(
        'Please enter the Actual result for all criteria before submitting for approval.',
      );
    });

    it('Hợp đồng dòng thiếu cột: không lưu, báo đúng câu MD', () => {
      open(PKNCL_RULES);
      contractMissingColumn();
      workspace.onSaveAndSubmit();
      expect(workspace.documentDynamicService.createMinutes).not.toHaveBeenCalled();
      expect(workspace.toastService.error).toHaveBeenCalledOnceWith(VI_ROW);
    });

    it('đủ dữ liệu thì lưu rồi mở luồng gửi duyệt với id vừa lưu', () => {
      open(PKNCL_RULES);
      standardComplete();
      workspace.onSaveAndSubmit();
      expect(workspace.documentDynamicService.createMinutes).toHaveBeenCalledTimes(1);
      expect(workspace.startSubmit).toHaveBeenCalledOnceWith(9);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('Hợp đồng chưa có chỉ tiêu nào: luật EXPR cộng hai hàm chỉ BE kiểm, FE không chặn', () => {
      open(PKNCL_RULES);
      header = { CRITERIA_BASIS: 'CONTRACT', NOTE: 'x' };
      gridAttrs = { CRITERIA_SENSORY: [], CRITERIA_TECH: [] };
      workspace.onSaveAndSubmit();
      expect(workspace.toastService.error).not.toHaveBeenCalled();
      expect(workspace.documentDynamicService.createMinutes).toHaveBeenCalledTimes(1);
    });
  });

  describe('nút Gửi duyệt trên bản đã lưu (STEP = SUBMIT)', () => {
    it('Quy chuẩn thiếu Kết quả thực tế: chặn trước popup trình ký, báo đúng câu MD', () => {
      open(PKNCL_RULES);
      standardMissingResult();
      workspace.currentDocHeaderId = () => 7;
      workspace.onSubmitRecord();
      expect(workspace.startSubmit).not.toHaveBeenCalled();
      expect(workspace.toastService.error).toHaveBeenCalledOnceWith(VI_STANDARD);
    });

    it('đủ dữ liệu thì mở luồng gửi duyệt với id đang mở', () => {
      open(PKNCL_RULES);
      standardComplete();
      workspace.currentDocHeaderId = () => 7;
      workspace.onSubmitRecord();
      expect(workspace.startSubmit).toHaveBeenCalledOnceWith(7);
    });

    it('chỉ kiểm luật có STEP: luật khác (vd ô bắt buộc không điều kiện) vẫn do BE kiểm như trước', () => {
      open([...PKNCL_RULES, alwaysRequiredNote]);
      standardComplete();
      header = { CRITERIA_BASIS: 'STANDARD', NOTE: '' };
      workspace.currentDocHeaderId = () => 7;
      workspace.onSubmitRecord();
      expect(workspace.startSubmit).toHaveBeenCalledOnceWith(7);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });

    it('loại chứng từ không có luật STEP: hành vi cũ, không kiểm gì ở FE', () => {
      open([alwaysRequiredNote]);
      header = { CRITERIA_BASIS: 'STANDARD', NOTE: '' };
      gridAttrs = {};
      workspace.currentDocHeaderId = () => 7;
      workspace.onSubmitRecord();
      expect(workspace.startSubmit).toHaveBeenCalledOnceWith(7);
      expect(workspace.toastService.error).not.toHaveBeenCalled();
    });
  });

  describe('bộ từ điển FE có đủ 3 khóa MSG_KEY mới, cùng chữ với BE', () => {
    it('vi và en tra được khóa nào cũng ra chữ khác chính khóa', () => {
      for (const dict of [vi, en]) {
        const { instant } = translator(dict);
        for (const tail of ['standardResultRequired', 'contractMinOne', 'contractRowIncomplete']) {
          expect(instant(`${MSG}.${tail}`)).not.toBe(`${MSG}.${tail}`);
        }
      }
    });
  });
});
