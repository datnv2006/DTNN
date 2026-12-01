import { FormControl, FormGroup } from '@angular/forms';
import { signal } from '@angular/core';
import { convertToParamMap } from '@angular/router';
import { of } from 'rxjs';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

describe('DynamicDocumentWorkspaceComponent: optional source dependencies', () => {
  let workspace: any;
  let values: Record<string, unknown>;
  const doc = { code: 'PNK' };
  const field = { fieldKey: 'GOODS_ID', widget: 'SELECT', sourceKind: 'SQL', dependsOn: 'DECISION_NO,ORDER_NO?,CONTRACT_NO?' };
  const grid = { gridKey: 'DETAIL', cols: [field, { fieldKey: 'CONTRACT_NO' }] };

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    values = { DECISION_NO: 'QD-1' };
    workspace.currentValues = () => values;
    workspace.getRawValues = () => values;
    workspace.currentGoodsGroup = () => null;
    workspace.visibleCols = (g: any) => g.cols;
    workspace.selectedDoc = doc;
    workspace.optionRequestSeq = new Map();
    workspace.gridColOptions = signal({});
    workspace.cdr = { detectChanges: jasmine.createSpy() };
    workspace.applyFieldOptions = jasmine.createSpy();
    workspace.documentDynamicService = { getRemoteFieldOptions: jasmine.createSpy().and.returnValue(of([])) };
  });

  it('loads header options before optional parents exist, includes them when filled, and omits them when cleared', () => {
    for (const order of [undefined, 'LNK-1', '']) {
      values['ORDER_NO'] = order;
      workspace.loadFieldOptions(doc, field);
      expect(workspace.documentDynamicService.getRemoteFieldOptions.calls.mostRecent().args)
        .toEqual(['PNK', 'GOODS_ID', null, order ? { DECISION_NO: 'QD-1', ORDER_NO: 'LNK-1' } : { DECISION_NO: 'QD-1' }]);
    }
  });

  it('does not request header or grid options when a required parent is missing', () => {
    values = { ORDER_NO: 'LNK-1' };
    workspace.loadFieldOptions(doc, field);
    workspace.ensureColOptions(doc, grid, field, {});
    expect(workspace.documentDynamicService.getRemoteFieldOptions).not.toHaveBeenCalled();
  });

  it('loads row-specific options with optional header and row values and uses different caches as they change', () => {
    const row: Record<string, string> = {};
    workspace.ensureColOptions(doc, grid, field, row);
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('PNK', 'GOODS_ID', 'DETAIL', { DECISION_NO: 'QD-1' });
    values['ORDER_NO'] = 'LNK-1';
    row['CONTRACT_NO'] = 'HD-1';
    workspace.ensureColOptions(doc, grid, field, row);
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('PNK', 'GOODS_ID', 'DETAIL', {
      DECISION_NO: 'QD-1', ORDER_NO: 'LNK-1', CONTRACT_NO: 'HD-1',
    });
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledTimes(2);
    expect(workspace.rowParentKeys(grid, field)).toEqual(['CONTRACT_NO']);
  });

  it('keeps ignoring hidden grid parents while requiring visible ones', () => {
    const required = { ...field, dependsOn: 'DECISION_NO,CONTRACT_NO' };
    expect(workspace.colParams(grid, required, {})).toBeNull();
    workspace.visibleCols = () => [field];
    expect(workspace.colParams(grid, required, {})).toEqual({ DECISION_NO: 'QD-1' });
  });

  it('clears row values and reloads options when an optional row parent changes or is cleared', () => {
    const row = { CONTRACT_NO: 'HD-1', GOODS_ID: '8' };
    expect(workspace.cascadeRow(doc, grid, row, 'CONTRACT_NO')).toBeTrue();
    expect(row.GOODS_ID).toBe('');
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('PNK', 'GOODS_ID', 'DETAIL', {
      DECISION_NO: 'QD-1', CONTRACT_NO: 'HD-1',
    });
    row.CONTRACT_NO = '';
    row.GOODS_ID = '9';
    workspace.cascadeRow(doc, grid, row, 'CONTRACT_NO');
    expect(row.GOODS_ID).toBe('');
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('PNK', 'GOODS_ID', 'DETAIL', { DECISION_NO: 'QD-1' });
  });

  it('clears grid children when an optional header parent changes', () => {
    const row = { GOODS_ID: '8', CONTRACT_NO: '' };
    workspace.dynamicGrids = () => [grid];
    workspace.gridRows = signal({ DETAIL: [row] });
    workspace.reloadSourceGrids = jasmine.createSpy();
    workspace.onHeaderChangedForGrids(doc, 'ORDER_NO', true);
    expect(row.GOODS_ID).toBe('');
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('PNK', 'GOODS_ID', 'DETAIL', { DECISION_NO: 'QD-1' });
  });

  it('clears and reloads a child when its optional parent changes', () => {
    values['GOODS_ID'] = '8';
    workspace.recordId = () => null;
    workspace.treeLockedKeys = new Set();
    workspace.setFieldValue = jasmine.createSpy();
    workspace.loadFieldOptions = jasmine.createSpy();
    workspace.onHeaderChangedForGrids = jasmine.createSpy();
    workspace.reloadDependents({ ...doc, fields: [field] }, 'ORDER_NO', values, true);
    expect(workspace.setFieldValue).toHaveBeenCalledWith('GOODS_ID', null);
    expect(workspace.loadFieldOptions).toHaveBeenCalledWith({ ...doc, fields: [field] }, field);
    expect(workspace.onHeaderChangedForGrids).toHaveBeenCalledWith({ ...doc, fields: [field] }, 'ORDER_NO', true);
  });
});

describe('DynamicDocumentWorkspaceComponent: cột lưới chữ / ngày gợi ý theo nguồn (SOURCE_VALUE())', () => {
  let workspace: any;
  let locked: boolean;
  let row: { LOT_ID: string; SUPPLIER_NAME: string; IMPORT_END_DATE: string; GOODS_NAME: string };
  const doc = { code: 'BBLM' };
  const lot = { fieldKey: 'LOT_ID', widget: 'SELECT', sourceKind: 'SQL' };
  const supplier = { fieldKey: 'SUPPLIER_NAME', widget: 'INPUT', sourceKind: 'SQL', dependsOn: 'LOT_ID', defaultExpr: 'SOURCE_VALUE()' };
  const endDate = { fieldKey: 'IMPORT_END_DATE', widget: 'DATE', sourceKind: 'SQL', dependsOn: 'LOT_ID', defaultExpr: 'SOURCE_VALUE()' };
  // Cột INPUT có nguồn SQL nhưng không khai SOURCE_VALUE() (vd Tên hàng của lưới GOODS ở BBGN): giữ nguyên cách chạy cũ
  const plain = { fieldKey: 'GOODS_NAME', widget: 'INPUT', sourceKind: 'SQL', dependsOn: 'LOT_ID' };
  const grid = { gridKey: 'SAMPLING_LOTS', cols: [lot, supplier, endDate, plain] };

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    locked = false;
    row = { LOT_ID: '219', SUPPLIER_NAME: '', IMPORT_END_DATE: '', GOODS_NAME: '' };
    workspace.formLocked = () => locked;
    workspace.gridRows = signal({ SAMPLING_LOTS: [row] });
    workspace.currentValues = () => ({});
    workspace.visibleCols = (g: any) => g.cols;
    workspace.cascadeRow = jasmine.createSpy();
  });

  const fill = (col: any, opts: { label: string; value: any }[]) =>
    workspace.autoFillCol(doc, grid, col, row, workspace.colCacheKey(grid, col, workspace.colParams(grid, col, row)), opts);

  it('điền Tên nhà thầu và Ngày kết thúc nhập vào ô trống khi nguồn trả đúng 1 giá trị', () => {
    fill(supplier, [{ label: 'Công ty CP Lương thực Hà Nội', value: 'Công ty CP Lương thực Hà Nội' }]);
    fill(endDate, [{ label: '2026-10-26', value: '2026-10-26' }]);

    expect(row.SUPPLIER_NAME).toBe('Công ty CP Lương thực Hà Nội');
    expect(row.IMPORT_END_DATE).toBe('2026-10-26');
  });

  it('không đè ô đã có giá trị (người dùng đã sửa hoặc bản ghi cũ)', () => {
    row.SUPPLIER_NAME = 'Nhà thầu nhập tay';

    fill(supplier, [{ label: 'Công ty khác', value: 'Công ty khác' }]);

    expect(row.SUPPLIER_NAME).toBe('Nhà thầu nhập tay');
  });

  it('chế độ Xem không điền để không hiện số liệu chưa lưu', () => {
    locked = true;

    fill(supplier, [{ label: 'Công ty A', value: 'Công ty A' }]);

    expect(row.SUPPLIER_NAME).toBe('');
  });

  it('không điền khi lô chưa có biên bản nhập đầy kho (0 lựa chọn) hoặc nguồn mơ hồ (nhiều lựa chọn)', () => {
    fill(supplier, []);
    fill(endDate, [{ label: '2026-10-01', value: '2026-10-01' }, { label: '2026-10-02', value: '2026-10-02' }]);

    expect(row.SUPPLIER_NAME).toBe('');
    expect(row.IMPORT_END_DATE).toBe('');
  });

  it('cột INPUT không khai SOURCE_VALUE() vẫn không tự điền', () => {
    fill(plain, [{ label: 'Gạo tẻ', value: 'Gạo tẻ' }]);

    expect(row.GOODS_NAME).toBe('');
  });

  it('chứng từ khác BBLM / BBLM_VT giữ nguyên cách chạy cũ: cùng cấu hình cột (SOURCE_VALUE()) nhưng không tự điền', () => {
    for (const code of ['BBGN', 'BBBGM_VT', 'PKTCL']) {
      const key = workspace.colCacheKey(grid, supplier, workspace.colParams(grid, supplier, row));

      workspace.autoFillCol({ code }, grid, supplier, row, key, [{ label: 'Công ty A', value: 'Công ty A' }]);
      workspace.autoFillCol({ code }, grid, endDate, row, key, [{ label: '2026-10-26', value: '2026-10-26' }]);

      expect(row.SUPPLIER_NAME).withContext(code).toBe('');
      expect(row.IMPORT_END_DATE).withContext(code).toBe('');
    }
  });

  it('ô cha của dòng đã đổi trong lúc chờ phản hồi thì bỏ qua danh sách cũ', () => {
    const staleKey = workspace.colCacheKey(grid, supplier, workspace.colParams(grid, supplier, row));
    row.LOT_ID = '225';

    workspace.autoFillCol(doc, grid, supplier, row, staleKey, [{ label: 'Công ty A', value: 'Công ty A' }]);

    expect(row.SUPPLIER_NAME).toBe('');
  });
});

describe('DynamicDocumentWorkspaceComponent: clone into an unsaved form', () => {
  let workspace: any;
  let source: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    source = {
      code: 'QDNH', docHeaderId: 1234, docNo: 'DEMO-261016-LT-CUC-01/2026',
      approvalStatus: 'DaDuyet', executionStatus: 'HoanThanh', canSign: true, requireApproval: 0,
      fields: [
        { fieldKey: 'DOC_NO', widget: 'SELECT', value: 'DEMO-261016-LT-CUC-01/2026' },
        { fieldKey: 'ABSTRACT', widget: 'TEXT', value: 'Original content' },
        { fieldKey: 'PLAN_YEAR', widget: 'NUMBER', value: '2026' },
        { fieldKey: 'EXEC_FINISHED_AT', widget: 'TEXT', value: '2026-10-17' },
      ],
      grids: [{ gridKey: 'DETAIL', rows: [{ GOODS_CODE: 'GAO', QUANTITY: '100' }] }],
    };
    workspace.route = { snapshot: { queryParamMap: convertToParamMap({ docCode: 'QDNH', cloneFrom: '1234' }) } };
    workspace.recordId = signal(null);
    workspace.approvalStatus = signal(null);
    workspace.executionStatus = signal(null);
    workspace.canSign = signal(false);
    workspace.approvalWarning = signal(null);
    workspace.requireApproval = signal(true);
    // onSelectDocType gán cả hai tín hiệu này trước khi dựng form; thiếu thì TypeError ném trong subscribe và buildDynamicForm không được gọi
    workspace.readOnlyRecord = signal(false);
    workspace.previewContentFields = signal([]);
    workspace.allowEditOnReject = signal(false);
    workspace.allowCancelWhilePending = signal(false);
    workspace.cancelLocked = signal(false);
    workspace.ctx = { selectedMethod: () => 'NHAP_DTHAU', direction: () => 'import' };
    workspace.currentDirection = signal('import');
    workspace.dynamicFormConfig = () => [];
    workspace.formRenderSeq = 0;
    workspace.cdr = { detectChanges: jasmine.createSpy() };
    workspace.toastService = { error: jasmine.createSpy() };
    // Câu toast Lưu tra khoá i18n documentSaved.<mã>; không khai ⇒ ngx-translate trả lại khoá
    workspace.translate = { instant: (key: string) => key };
    workspace.warnIfExecutionLocked = jasmine.createSpy();
    workspace.gridGoodsError = () => null;
    workspace.syncTreeDecision = jasmine.createSpy();
    workspace.buildDynamicForm = jasmine.createSpy();
    workspace.documentDynamicService = {
      getFormRender: jasmine.createSpy().and.returnValue(of(source)),
      clone: jasmine.createSpy(), createMinutes: jasmine.createSpy(), updateMinutes: jasmine.createSpy(),
    };
  });

  it('reads the source, retains fields and grids, and clears the original identity and workflow state', () => {
    workspace.onSelectDocType({ code: 'QDNH' });

    expect(workspace.documentDynamicService.getFormRender).toHaveBeenCalledWith('QDNH', '1234', null, null);
    const copy = workspace.buildDynamicForm.calls.mostRecent().args[0];
    expect(copy.docHeaderId).toBeUndefined();
    expect(copy.docNo).toBeUndefined();
    expect(copy.fields.map((field: any) => field.value)).toEqual(['', 'Original content', '2026', '']);
    expect(copy.grids).toEqual(source.grids);
    expect(workspace.recordId()).toBeNull();
    expect(workspace.currentDocHeaderId()).toBeNull();
    expect(workspace.approvalStatus()).toBeNull();
    expect(workspace.executionStatus()).toBeNull();
    expect(workspace.canSign()).toBeFalse();
    expect(workspace.documentDynamicService.clone).not.toHaveBeenCalled();
    expect(workspace.documentDynamicService.createMinutes).not.toHaveBeenCalled();
    expect(source.fields[0].value).toBe('DEMO-261016-LT-CUC-01/2026');
    expect(source.docHeaderId).toBe(1234);
  });

  it('does not restore the source over edits when configuration is reloaded', () => {
    workspace.onSelectDocType({ code: 'QDNH' });
    workspace.documentDynamicService.getFormRender.and.returnValue(of({ code: 'QDNH', fields: [] }));
    workspace.pendingFormValues = { ABSTRACT: 'Edited content', DOC_NO: 'NEW-QD' };
    workspace.onSelectDocType({ code: 'QDNH' }, true);
    expect(workspace.documentDynamicService.getFormRender).toHaveBeenCalledWith('QDNH', null, null, {
      method: 'NHAP_DTHAU',
      direction: 'import',
    });
    expect(workspace.pendingFormValues).toEqual({ ABSTRACT: 'Edited content', DOC_NO: 'NEW-QD' });
  });

  it('keeps reading a saved record normally after the copy is saved', () => {
    workspace.recordId.set('2000');
    workspace.documentDynamicService.getFormRender.and.returnValue(of({ code: 'QDNH', docHeaderId: 2000 }));
    workspace.onSelectDocType({ code: 'QDNH' });
    expect(workspace.documentDynamicService.getFormRender).toHaveBeenCalledWith('QDNH', '2000', null, null);
    expect(workspace.recordId()).toBe('2000');
  });

  it('Thêm mới có luật LABEL: đổi Hình thức ⇒ nạp lại form giữ dữ liệu đã nhập; bản ghi đã lưu / không luật LABEL thì không', () => {
    const doc = { code: 'PNK' };
    Object.assign(workspace, {
      selectedDoc: doc,
      loadingForm: false,
      renderedDoc: { code: 'PNK', rules: [{ ruleKind: 'LABEL', fieldKey: 'DECISION_NO' }] },
      getFormValues: () => ({ NOTE: 'đã nhập' }),
      gridRows: () => ({ GOODS: [{ GOODS_ID: '1' }] }),
      onSelectDocType: jasmine.createSpy('onSelectDocType'),
    });
    workspace.reloadLabelsForMethod();
    expect(workspace.onSelectDocType).toHaveBeenCalledOnceWith(doc, true);
    expect(workspace.pendingFormValues).toEqual({ NOTE: 'đã nhập' });
    expect(workspace.pendingGridRows).toEqual({ GOODS: [{ GOODS_ID: '1' }] });

    workspace.onSelectDocType.calls.reset();
    // Đã render đúng ngữ cảnh (Hình thức|chiều) ⇒ không nạp lại
    workspace.renderedLabelKey = 'NHAP_DTHAU|IMPORT';
    workspace.reloadLabelsForMethod();
    expect(workspace.onSelectDocType).not.toHaveBeenCalled();
    workspace.renderedLabelKey = '|';
    workspace.recordId.set('77');
    workspace.reloadLabelsForMethod();
    workspace.recordId.set(null);
    workspace.renderedDoc = { code: 'PNK', rules: [{ ruleKind: 'VISIBLE_WHEN' }] };
    workspace.reloadLabelsForMethod();
    expect(workspace.onSelectDocType).not.toHaveBeenCalled();
  });

  it('does not offer a blank copy when only the fallback schema is returned', () => {
    workspace.dynamicFormConfig = signal([]);
    workspace.documentDynamicService.getFormRender.and.returnValue(of({ code: 'QDNH', fields: [] }));
    workspace.onSelectDocType({ code: 'QDNH' });
    expect(workspace.buildDynamicForm).not.toHaveBeenCalled();
    expect(workspace.toastService.error).toHaveBeenCalled();
    expect(workspace.recordId()).toBeNull();
    expect(workspace.cloneSourceLoaded).toBeFalsy();
  });

  it('opens create from detail without carrying the original process tree or calling clone', () => {
    workspace.recordId.set('1234');
    workspace.selectedDoc = { code: 'QDNH' };
    workspace.route.snapshot.paramMap = convertToParamMap({ menuCode: 'NHAP_HANG_QT' });
    workspace.currentDirection = () => 'import';
    workspace.returnUrl = () => null;
    workspace.treeDecisionId = () => 1234;
    workspace.ctx = { selectedGoods: () => 'LT', selectedMethod: () => 'NHAP_DTHAU' };
    workspace.router = {
      createUrlTree: jasmine.createSpy().and.returnValue({ toString: () => '/copy-form' }),
      navigateByUrl: jasmine.createSpy(),
    };
    workspace.onClone();
    expect(workspace.router.createUrlTree).toHaveBeenCalledWith(['/document-dynamic/menu', 'NHAP_HANG_QT', 'create'], {
      queryParams: { docCode: 'QDNH', cloneFrom: '1234', goods: 'LT', method: 'NHAP_DTHAU' },
    });
    expect(workspace.router.navigateByUrl).toHaveBeenCalledWith('/copy-form');
    expect(workspace.documentDynamicService.clone).not.toHaveBeenCalled();
  });

  it('creates a new record only when Save is clicked, using the replacement QD and inherited grid', () => {
    workspace.onSelectDocType({ code: 'QDNH' });
    const copy = workspace.buildDynamicForm.calls.mostRecent().args[0];
    workspace.renderedDoc = copy;
    const form = new FormGroup({
      DOC_NO: new FormControl(''), ABSTRACT: new FormControl(''), PLAN_YEAR: new FormControl(''),
      EXEC_FINISHED_AT: new FormControl(''),
    });
    workspace.getForms = () => [form];
    workspace.routePhase = () => null;
    workspace.treeLockedKeys = new Set();
    workspace.syncFormData(copy, 0);
    expect(form.getRawValue()).toEqual({ DOC_NO: '', ABSTRACT: 'Original content', PLAN_YEAR: '2026', EXEC_FINISHED_AT: '' });

    workspace.loadGridColumnOptions = jasmine.createSpy();
    const grids = workspace.buildGridRows(copy, copy.grids);
    expect(grids).toEqual({ DETAIL: [{ GOODS_CODE: 'GAO', QUANTITY: '100' }] });
    form.controls.DOC_NO.setValue('NEW-QD/2026');
    workspace.getFormValues = () => form.getRawValue();
    workspace.buildSaveData = (values: unknown) => ({ attrs: values, gridAttrs: grids });
    workspace.saving = () => false;
    workspace.gridRowCountError = () => null;
    workspace.checkDocRules = () => true;
    workspace.currentDirection = () => 'import';
    workspace.route.snapshot.paramMap = convertToParamMap({ menuCode: 'NHAP_HANG_QT' });
    workspace.ctx = { selectedGoods: () => 'LT', selectedMethod: () => 'NHAP_DTHAU' };
    workspace.runAction = (request: any) => request.subscribe();
    workspace.documentDynamicService.createMinutes.and.returnValue(of({ docHeaderId: 2000 }));

    workspace.onSaveDraft();

    expect(workspace.documentDynamicService.createMinutes).toHaveBeenCalledWith(jasmine.objectContaining({
      direction: 'IMPORT', docTypeCode: 'QDNH', menuCode: 'NHAP_HANG_QT', categoryCode: 'LT', method: 'NHAP_DTHAU',
      attrs: { DOC_NO: 'NEW-QD/2026', ABSTRACT: 'Original content', PLAN_YEAR: '2026', EXEC_FINISHED_AT: '' },
      gridAttrs: grids,
    }));
    expect(workspace.documentDynamicService.updateMinutes).not.toHaveBeenCalled();
  });
});

describe('DynamicDocumentWorkspaceComponent: goods belonging to the selected decision', () => {
  let workspace: any;
  let header: Record<string, unknown>;
  let col: any;
  let grid: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    header = { DOC_NO: 'DEMO-261016-LT-CUC-01/2026', DECISION_NO: '372/QĐ-CDTKV1' };
    col = { fieldKey: 'GOODS_ID', widget: 'SELECT', sourceKind: 'SQL', dependsOn: 'DOC_NO,DECISION_NO,BRANCH_UNIT_ID' };
    grid = { gridKey: 'ALLOCATION', name: 'Phân bổ', cols: [{ fieldKey: 'BRANCH_UNIT_ID' }, col] };
    workspace.dynamicGrids = signal([grid]);
    workspace.gridRows = signal({ ALLOCATION: [{ GOODS_ID: '56', BRANCH_UNIT_ID: '6' }] });
    workspace.gridColOptions = signal({});
    workspace.currentValues = () => header;
    workspace.visibleCols = (g: any) => g.cols;
    workspace.isGridVisible = () => true;
    workspace.selectedDoc = { code: 'QDNH' };
    workspace.getFormValues = () => header;
    workspace.saving = () => false;
    workspace.gridRowCountError = () => null;
    workspace.checkDocRules = jasmine.createSpy().and.returnValue(true);
    workspace.toastService = { error: jasmine.createSpy() };
  });

  function setOptions(options: any[]): void {
    const row = workspace.gridRows().ALLOCATION[0];
    const key = workspace.colCacheKey(grid, col, workspace.colParams(grid, col, row));
    workspace.gridColOptions.update((prev: any) => ({ ...prev, [key]: options }));
  }

  it('blocks saving inherited rice 56 when the selected decision only contains salt 2', () => {
    setOptions([{ value: '2', label: 'Muối' }]);
    expect(workspace.buildMinutes()).toBeNull();
    expect(workspace.toastService.error).toHaveBeenCalledWith(jasmine.stringMatching('dòng 1.*không thuộc Số QĐ'));
    expect(workspace.checkDocRules).not.toHaveBeenCalled();
    expect(workspace.gridRows().ALLOCATION[0].GOODS_ID).toBe('56');
  });

  it('accepts a valid goods ID regardless of the numeric/string representation', () => {
    workspace.gridRows.set({ ALLOCATION: [{ GOODS_ID: '2', BRANCH_UNIT_ID: '6' }] });
    setOptions([{ value: 2, label: 'Muối' }]);
    expect(workspace.gridGoodsError()).toBeNull();
  });

  it('does not reuse the previous decision options while the new ones are loading', () => {
    setOptions([{ value: '56', label: 'Gạo' }]);
    header['DECISION_NO'] = 'NEW-QD';
    expect(workspace.gridGoodsError()).toContain('Chưa tải');
    setOptions([{ value: '2', label: 'Muối' }]);
    expect(workspace.gridGoodsError()).toContain('không thuộc Số QĐ');
  });

  it('shows only the goods returned for the current decision and branch', () => {
    setOptions([{ value: '2', label: 'Muối' }]);
    expect(workspace.getColOptions(col, 'ALLOCATION', workspace.gridRows().ALLOCATION[0]))
      .toEqual([{ value: '2', label: 'Muối' }]);
    workspace.gridRows.set({ ALLOCATION: [{ GOODS_ID: '2', BRANCH_UNIT_ID: '7' }] });
    expect(workspace.gridGoodsError()).toContain('Chưa tải');
  });

  it('allows the configured DOC_NO fallback when there is no parent decision', () => {
    header['DECISION_NO'] = '';
    expect(workspace.colParams(grid, col, workspace.gridRows().ALLOCATION[0]))
      .toEqual({ DOC_NO: 'DEMO-261016-LT-CUC-01/2026', BRANCH_UNIT_ID: '6' });
  });

  it('clears the old goods and dependent quantity and unit when the parent decision changes', () => {
    grid.cols.push(
      { fieldKey: 'DOC_QTY', widget: 'NUMBER', sourceKind: 'SQL', dependsOn: 'GOODS_ID' },
      { fieldKey: 'UOM', widget: 'LABEL', sourceKind: 'SQL', dependsOn: 'GOODS_ID' },
    );
    workspace.gridRows.set({ ALLOCATION: [{ GOODS_ID: '56', BRANCH_UNIT_ID: '6', DOC_QTY: '200', UOM: 'kg' }] });
    workspace.loadGridRemoteOptions = jasmine.createSpy();
    workspace.ensureColOptions = jasmine.createSpy();
    workspace.reloadSourceGrids = jasmine.createSpy();
    header['DECISION_NO'] = 'NEW-QD';
    workspace.onHeaderChangedForGrids(workspace.selectedDoc, 'DECISION_NO', true);
    expect(workspace.gridRows().ALLOCATION[0]).toEqual({ GOODS_ID: '', BRANCH_UNIT_ID: '6', DOC_QTY: '', UOM: '' });
    expect(workspace.loadGridRemoteOptions).toHaveBeenCalled();
  });

  it('leaves hidden grids alone and defers a potentially truncated list to backend validation', () => {
    workspace.isGridVisible = () => false;
    expect(workspace.gridGoodsError()).toBeNull();
    workspace.isGridVisible = () => true;
    setOptions(Array.from({ length: 500 }, (_, i) => ({ value: String(i + 100), label: String(i) })));
    expect(workspace.gridGoodsError()).toBeNull();
  });
});

describe('DynamicDocumentWorkspaceComponent: configured source defaults', () => {
  let workspace: any;
  let form: FormGroup;
  let recordId: string | null;
  const sourceField = {
    fieldKey: 'USER_UNIT', widget: 'SELECT', sourceKind: 'SQL', defaultExpr: 'SOURCE_VALUE()', readonlyWhen: 'ALWAYS',
  };

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    form = new FormGroup({ USER_UNIT: new FormControl(''), NOTE: new FormControl('') });
    recordId = null;
    workspace.recordId = () => recordId;
    workspace.getForms = () => [form];
    workspace.currentValues = () => ({ ...form.getRawValue(), FORM_MODE: recordId ? 'EDIT' : 'CREATE' });
    workspace.selectedDoc = { code: 'TEST_DOC' };
    workspace.optionRequestSeq = new Map();
    workspace.manualDefaultOverrides = new Set();
    workspace.singleOptionLocked = new Set();
    workspace.treeLockedKeys = new Set();
    workspace.route = { snapshot: { queryParamMap: convertToParamMap({}) } };
    workspace.lastFieldValues = {};
    workspace.formValueTick = { update: jasmine.createSpy() };
    workspace.cdr = { detectChanges: jasmine.createSpy() };
    workspace.gridRows = () => ({});
    workspace.applyFieldOptions = jasmine.createSpy();
    workspace.reloadDependents = jasmine.createSpy();
    workspace.toastService = { success: jasmine.createSpy(), warn: jasmine.createSpy() };
    workspace.dynamicFormConfig = () => [];
    workspace.documentDynamicService = {
      getRemoteFieldOptions: jasmine.createSpy().and.returnValue(of([{ label: 'Đơn vị hiện tại', value: 'UNIT-NEW' }])),
    };
  });

  it('fills a source default on create for both selection and text widgets', () => {
    for (const widget of ['SELECT', 'TEXT']) {
      form.get('USER_UNIT')?.setValue('');
      const field = { ...sourceField, widget };
      expect(workspace.isRemoteHeaderField(field)).toBeTrue();
      workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [field] }, field);
      expect(form.getRawValue().USER_UNIT).toBe('UNIT-NEW');
    }
  });

  it('passes CREATE to a configured FORM_MODE dependency and overwrites readonly prefill', () => {
    form.get('USER_UNIT')?.setValue('tree value');
    workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, { ...sourceField, dependsOn: 'FORM_MODE' });
    expect(workspace.documentDynamicService.getRemoteFieldOptions).toHaveBeenCalledWith('TEST_DOC', 'USER_UNIT', null, { FORM_MODE: 'CREATE' });
    expect(form.getRawValue().USER_UNIT).toBe('UNIT-NEW');
  });

  it('preserves inherited source defaults while cloning and refills them after the user clears a parent', () => {
    workspace.cloneDraft = true;
    form.controls['USER_UNIT'].setValue('UNIT-ORIGINAL');
    workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, sourceField);
    expect(form.getRawValue().USER_UNIT).toBe('UNIT-ORIGINAL');
    form.controls['USER_UNIT'].setValue('');
    workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, sourceField);
    expect(form.getRawValue().USER_UNIT).toBe('UNIT-NEW');
  });

  it('does not replace detail values, including empty values, with current-login source results', () => {
    recordId = '123';
    for (const stored of ['UNIT-OLD', '']) {
      form.get('USER_UNIT')?.setValue(stored);
      workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, { ...sourceField, widget: 'LABEL' });
      expect(form.getRawValue().USER_UNIT).toBe(stored);
    }
  });

  it('leaves editable defaults entered by the user and ambiguous sources untouched', () => {
    form.get('USER_UNIT')?.setValue('manual');
    workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, { ...sourceField, readonlyWhen: null });
    expect(form.getRawValue().USER_UNIT).toBe('manual');
    form.get('USER_UNIT')?.setValue('');
    workspace.documentDynamicService.getRemoteFieldOptions.and.returnValue(of([{ value: 'A' }, { value: 'B' }]));
    workspace.loadFieldOptions({ code: 'TEST_DOC', fields: [sourceField] }, sourceField);
    expect(form.getRawValue().USER_UNIT).toBe('');
  });

  it('does not let a lookup overwrite the saved snapshot or the readonly login default', () => {
    const doc = { fields: [sourceField, { fieldKey: 'NOTE', widget: 'TEXT', dataType: 'STRING' }] };
    for (const id of [null, '123']) {
      recordId = id;
      form.get('USER_UNIT')?.setValue('keep');
      workspace.applyLookupResult(doc, { triggerField: 'REFERENCE', fillMode: 'OVERWRITE' }, {
        fillMode: 'OVERWRITE', values: { USER_UNIT: 'lookup value', NOTE: 'from lookup' },
      });
      expect(form.getRawValue()).toEqual({ USER_UNIT: 'keep', NOTE: 'from lookup' });
    }
  });

  it('uses detail when opening a saved record and never substitutes a configured default for a blank', () => {
    recordId = '123';
    workspace.routePhase = () => null;
    workspace.treeLockedKeys = new Set();
    for (const stored of ['UNIT-OLD', null]) {
      workspace.pendingFormValues = { USER_UNIT: 'tree value', NOTE: 'prefill' };
      workspace.syncFormData({ fields: [{ ...sourceField, value: stored }] }, 0);
      expect(form.getRawValue()).toEqual({ USER_UNIT: stored ?? '', NOTE: 'prefill' });
    }
    expect(workspace.initialValue({ ...sourceField, value: null, defaultValue: 'current login' })).toBe('');
  });

  it('keeps source snapshots when a parent value is cleared on edit', () => {
    recordId = '123';
    form.get('USER_UNIT')?.setValue('UNIT-OLD');
    workspace.reloadDependents = DynamicDocumentWorkspaceComponent.prototype['reloadDependents'];
    workspace.loadFieldOptions = jasmine.createSpy();
    workspace.onHeaderChangedForGrids = jasmine.createSpy();
    workspace.reloadDependents({ fields: [{ ...sourceField, dependsOn: 'REFERENCE' }] }, 'REFERENCE', form.getRawValue(), true);
    expect(form.getRawValue().USER_UNIT).toBe('UNIT-OLD');
  });
});

describe('DynamicDocumentWorkspaceComponent: Loại kiểm tra, Quý, Ngày kiểm tra khóa theo thanh lọc màn QLCL', () => {
  const KIND = 'INSPECTION_KIND';
  const QUARTER = 'INSPECTION_PERIOD_NO';
  const DAY = 'INSPECTION_FROM_DATE';
  const QLCL = { entrySource: 'QUALITY', goodsGroup: 'LT' };
  let workspace: any;
  let recordId: string | null;

  /** Đặt URL đang mở của workspace (`id` có ⇒ đang sửa / xem bản ghi, không có ⇒ lập mới). */
  const open = (query: Record<string, string>, id: string | null = null): void => {
    recordId = id;
    workspace.route = { snapshot: { queryParamMap: convertToParamMap(query) } };
  };
  const locked = (): string[] => [...workspace.treeLockedKeys].sort();
  const fields = (stored: Record<string, string> = {}): any[] =>
    [KIND, QUARTER, DAY, 'NOTE'].map((fieldKey) => ({
      fieldKey, widget: fieldKey === DAY ? 'DATE' : 'TEXT', value: stored[fieldKey] ?? '',
    }));
  const newForm = (): FormGroup => new FormGroup({
    [KIND]: new FormControl(''), [QUARTER]: new FormControl(''), [DAY]: new FormControl(null), NOTE: new FormControl(''),
  });

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    recordId = null;
    workspace.recordId = () => recordId;
    workspace.treeLockedKeys = new Set();
    workspace.pendingFormValues = null;
    workspace.singleOptionLocked = new Set();
    workspace.dateCache = new Map();
    workspace.formLocked = () => false;
    workspace.currentValues = () => ({});
    workspace.applyDateCompareBounds = jasmine.createSpy();
  });

  describe('Thêm mới từ màn QLCL', () => {
    it('Định kỳ: điền sẵn Quý, khóa Loại kiểm tra và Quý', () => {
      open({ ...QLCL, inspectionKind: '2', inspectionPeriodNo: '3' });
      workspace.applyRoutePhase();
      expect(workspace.pendingFormValues).toEqual({ [KIND]: '2', [QUARTER]: '3' });
      expect(locked()).toEqual([KIND, QUARTER].sort());
    });

    it('Đột xuất: điền sẵn ngày, khóa Loại kiểm tra và Thời gian kiểm tra', () => {
      open({ ...QLCL, inspectionKind: '3', inspectionDate: '2026-10-22' });
      workspace.applyRoutePhase();
      expect(workspace.pendingFormValues).toEqual({ [KIND]: '3', [DAY]: '2026-10-22' });
      expect(locked()).toEqual([DAY, KIND].sort());
    });

    it('Loại kiểm tra không có thời gian (Trước / Sau nhập kho, Trước xuất kho): chỉ khóa Loại kiểm tra', () => {
      for (const kind of ['0', '1', '4']) {
        workspace.treeLockedKeys = new Set();
        workspace.pendingFormValues = null;
        open({ ...QLCL, inspectionKind: kind, inspectionPeriodNo: '3', inspectionDate: '2026-10-22' });
        workspace.applyRoutePhase();
        expect(workspace.pendingFormValues).toEqual({ [KIND]: kind });
        expect(locked()).toEqual([KIND]);
      }
    });

    it('Quý / ngày thiếu hoặc sai định dạng: không khóa ô thời gian (ô còn trống thì người dùng nhập được)', () => {
      const cases: Record<string, string>[] = [
        { inspectionKind: '2' }, { inspectionKind: '2', inspectionPeriodNo: '9' }, { inspectionKind: '2', inspectionPeriodNo: 'Q3' },
        { inspectionKind: '3' }, { inspectionKind: '3', inspectionDate: '22/10/2026' },
      ];
      for (const query of cases) {
        workspace.treeLockedKeys = new Set();
        workspace.pendingFormValues = null;
        open({ ...QLCL, ...query });
        workspace.applyRoutePhase();
        expect(locked()).toEqual([KIND]);
      }
    });

    it('luồng menu / cây tiến trình (chỉ có inspectionKind, không Quý / ngày) giữ hành vi cũ: chỉ khóa Loại kiểm tra', () => {
      open({ inspectionKind: '2' });
      workspace.applyRoutePhase();
      expect(workspace.pendingFormValues).toEqual({ [KIND]: '2' });
      expect(locked()).toEqual([KIND]);
    });

    it('không có inspectionKind (menu Nhập / Xuất hàng): không điền, không khóa gì', () => {
      open({ goods: 'LT', method: 'NHAP_DTHAU', inspectionPeriodNo: '3', inspectionDate: '2026-10-22' });
      workspace.applyRoutePhase();
      expect(workspace.pendingFormValues).toBeNull();
      expect(locked()).toEqual([]);
    });

    it('mở bản ghi đã lưu thì không điền / khóa theo tham số thanh lọc', () => {
      open({ ...QLCL, inspectionKind: '2', inspectionPeriodNo: '3' }, '55');
      workspace.applyRoutePhase();
      expect(workspace.pendingFormValues).toBeNull();
      expect(locked()).toEqual([]);
    });

    it('trong form: Loại kiểm tra và Quý bị khóa (chỉ đọc), ô Ngày và ô khác vẫn nhập được', () => {
      const doc = { code: 'PKNCL', fields: fields() };
      const form = newForm();
      workspace.getForms = () => [form];
      open({ ...QLCL, inspectionKind: '2', inspectionPeriodNo: '3' });
      workspace.applyRoutePhase();
      workspace.syncFormData(doc, 0);
      workspace.applyReadonlyRules(doc);

      expect(form.getRawValue()[KIND]).toBe('2');
      expect(form.getRawValue()[QUARTER]).toBe('3');
      expect(form.controls[KIND].disabled).toBeTrue();
      expect(form.controls[QUARTER].disabled).toBeTrue();
      expect(form.controls[DAY].enabled).toBeTrue();
      expect(form.controls['NOTE'].enabled).toBeTrue();
      expect(workspace.isInitiallyReadonly(doc.fields[1], false)).toBeTrue();
      expect(workspace.isInitiallyReadonly(doc.fields[2], false)).toBeFalse();
    });

    it('trong form: Đột xuất khóa Thời gian kiểm tra bằng đúng ngày của thanh lọc, Quý vẫn mở', () => {
      const doc = { code: 'PKNCL', fields: fields() };
      const form = newForm();
      workspace.getForms = () => [form];
      open({ ...QLCL, inspectionKind: '3', inspectionDate: '2026-10-22' });
      workspace.applyRoutePhase();
      workspace.syncFormData(doc, 0);
      workspace.applyReadonlyRules(doc);

      expect(form.getRawValue()[DAY]).toEqual(new Date(2026, 9, 22));
      expect(form.controls[KIND].disabled).toBeTrue();
      expect(form.controls[DAY].disabled).toBeTrue();
      expect(form.controls[QUARTER].enabled).toBeTrue();
    });

    it('cùng form mở từ menu chứng từ động (không tham số QLCL): không ô nào bị khóa', () => {
      const doc = { code: 'PKNCL', fields: fields() };
      const form = newForm();
      workspace.getForms = () => [form];
      open({ goods: 'LT', method: 'NHAP_DTHAU' });
      workspace.applyRoutePhase();
      workspace.syncFormData(doc, 0);
      workspace.applyReadonlyRules(doc);

      expect(Object.values(form.controls).every((control) => control.enabled)).toBeTrue();
      expect(doc.fields.some((f) => workspace.isInitiallyReadonly(f, false))).toBeFalse();
    });
  });

  describe('Sửa / xem bản ghi mở từ màn QLCL', () => {
    const edit = { ...QLCL, docCode: 'PKNCL', mode: 'edit' };

    it('Định kỳ: khóa Loại kiểm tra và Quý đã lưu, không khóa ô ngày trống', () => {
      open(edit, '77');
      workspace.lockInspectionOfQualityRecord({ code: 'PKNCL', fields: fields({ [KIND]: '2', [QUARTER]: '3' }) });
      expect(locked()).toEqual([KIND, QUARTER].sort());
    });

    it('Đột xuất (Muối cũng vậy): khóa Loại kiểm tra và Thời gian kiểm tra đã lưu', () => {
      open({ ...edit, goodsGroup: 'muoi' }, '77');
      workspace.lockInspectionOfQualityRecord({ code: 'PKNCL', fields: fields({ [KIND]: '3', [DAY]: '2026-10-22' }) });
      expect(locked()).toEqual([DAY, KIND].sort());
    });

    it('chỉ khóa ô đã có giá trị lưu; Loại kiểm tra chưa lưu thì không khóa gì', () => {
      open(edit, '77');
      workspace.lockInspectionOfQualityRecord({ code: 'PKNCL', fields: fields({ [KIND]: '2' }) });
      expect(locked()).toEqual([KIND]);
      workspace.treeLockedKeys = new Set();
      workspace.lockInspectionOfQualityRecord({ code: 'PKNCL', fields: fields({ [QUARTER]: '3' }) });
      expect(locked()).toEqual([]);
    });

    it('Loại kiểm tra không có thời gian: chỉ khóa Loại kiểm tra dù ô Quý / ngày có dữ liệu cũ', () => {
      open(edit, '77');
      workspace.lockInspectionOfQualityRecord({
        code: 'PKNCL', fields: fields({ [KIND]: '1', [QUARTER]: '3', [DAY]: '2026-10-22' }),
      });
      expect(locked()).toEqual([KIND]);
    });

    it('khóa Loại kiểm tra của bản ghi Vật tư - thiết bị mở từ màn QLCL (không có Quý / Thời gian kiểm tra theo Loại)', () => {
      const doc = { code: 'BBLM_VT', fields: fields({ [KIND]: '6' }) };
      open({ entrySource: 'QUALITY', goodsGroup: 'VT', mode: 'edit' }, '77');

      workspace.lockInspectionOfQualityRecord(doc);

      expect(locked()).toEqual([KIND]);
    });

    it('không khóa khi không phải luồng QLCL Lương thực / Muối / Vật tư (menu, Kho, lập mới)', () => {
      const doc = { code: 'PKNCL', fields: fields({ [KIND]: '2', [QUARTER]: '3' }) };
      const others: [Record<string, string>, string | null][] = [
        [{ docCode: 'PKNCL', mode: 'edit' }, '77'],
        [{ entrySource: 'QUALITY', docCode: 'PKNCL' }, '77'],
        [{ entrySource: 'QUALITY', goodsGroup: 'KHO' }, '77'],
        [{ entrySource: 'WORKFLOW', goodsGroup: 'LT' }, '77'],
        [edit, null],
      ];
      for (const [query, id] of others) {
        open(query, id);
        workspace.lockInspectionOfQualityRecord(doc);
        expect(locked()).toEqual([]);
      }
    });

    it('trong form sửa: Loại kiểm tra và Quý bị khóa nhưng vẫn giữ giá trị đã lưu', () => {
      const doc = { code: 'PKNCL', fields: fields({ [KIND]: '2', [QUARTER]: '3', NOTE: 'ghi chú' }) };
      const form = newForm();
      workspace.getForms = () => [form];
      open(edit, '77');
      workspace.lockInspectionOfQualityRecord(doc);
      workspace.syncFormData(doc, 0);
      workspace.applyReadonlyRules(doc);

      expect(form.controls[KIND].disabled).toBeTrue();
      expect(form.controls[QUARTER].disabled).toBeTrue();
      expect(form.controls['NOTE'].enabled).toBeTrue();
      expect(form.getRawValue()).toEqual(jasmine.objectContaining({ [KIND]: '2', [QUARTER]: '3', NOTE: 'ghi chú' }));
      expect(workspace.isInitiallyReadonly(doc.fields[0], false)).toBeTrue();
    });

    it('onSelectDocType khóa trước khi dựng form', () => {
      open(edit, '77');
      const doc = { code: 'PKNCL', docHeaderId: 77, fields: fields({ [KIND]: '3', [DAY]: '2026-10-22' }) };
      let lockedWhenBuilt: string[] = [];
      Object.assign(workspace, {
        formRenderSeq: 0,
        cdr: { detectChanges: jasmine.createSpy() },
        approvalStatus: signal(null), canSign: signal(false), approvalWarning: signal(null), requireApproval: signal(true), readOnlyRecord: signal(false),
        previewContentFields: signal([]), allowEditOnReject: signal(false), allowCancelWhilePending: signal(false),
        cancelLocked: signal(false),
        executionStatus: signal(null), dynamicFormConfig: signal([]),
        warnIfExecutionLocked: jasmine.createSpy(), syncTreeDecision: jasmine.createSpy(),
        buildDynamicForm: jasmine.createSpy().and.callFake(() => {
          lockedWhenBuilt = locked();
        }),
        documentDynamicService: { getFormRender: jasmine.createSpy().and.returnValue(of(doc)) },
      });
      workspace.onSelectDocType({ code: 'PKNCL' });
      expect(workspace.buildDynamicForm).toHaveBeenCalled();
      expect(lockedWhenBuilt).toEqual([DAY, KIND].sort());
    });
  });

  describe('URL bản ghi vừa lưu từ màn QLCL', () => {
    const urlOf = (query: Record<string, string>): Record<string, unknown> => {
      open(query);
      workspace.returnUrl = () => '/quality/docs?group=LT&tab=PKNCL';
      workspace.currentDirection = () => 'import';
      workspace.router = { createUrlTree: jasmine.createSpy().and.returnValue({ toString: () => '/record' }) };
      workspace.formUrl(77, { docCode: 'PKNCL', mode: 'edit' });
      const [commands, extras] = workspace.router.createUrlTree.calls.mostRecent().args;
      expect(commands).toEqual(['/quality/docs', 77]);
      return extras.queryParams;
    };

    it('giữ nhóm hàng cùng entrySource / returnUrl để F5 vẫn khóa các ô', () => {
      expect(urlOf({ entrySource: 'QUALITY', goodsGroup: 'muoi' })).toEqual({
        docCode: 'PKNCL', mode: 'edit', direction: 'import', entrySource: 'QUALITY',
        returnUrl: '/quality/docs?group=LT&tab=PKNCL', goodsGroup: 'MUOI',
      });
    });

    it('URL gốc không có nhóm hàng thì không thêm goodsGroup', () => {
      expect('goodsGroup' in urlOf({ entrySource: 'QUALITY' })).toBeFalse();
    });
  });
});

describe('DynamicDocumentWorkspaceComponent: nhúng vào trang host (Quản lý văn bản)', () => {
  let workspace: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.location = { replaceState: jasmine.createSpy('replaceState') };
    workspace.route = { snapshot: { paramMap: convertToParamMap({ menuCode: 'ROUTE_MENU' }), queryParamMap: convertToParamMap({}) } };
  });

  it('chạy theo route: đồng bộ URL; nhúng: bỏ qua vì URL thuộc về host', () => {
    workspace.syncUrl('/document-dynamic/menu/X/1');
    expect(workspace.location.replaceState).toHaveBeenCalledWith('/document-dynamic/menu/X/1');

    workspace.location.replaceState.calls.reset();
    workspace.embedded = true;
    workspace.syncUrl('/document-dynamic/menu/X/1');
    expect(workspace.location.replaceState).not.toHaveBeenCalled();
  });

  it('mã menu: input của host ưu tiên hơn param route', () => {
    expect(workspace.activeMenuCode()).toBe('ROUTE_MENU');
    workspace.menuCodeInput = 'NHAP_HANG_QT';
    expect(workspace.activeMenuCode()).toBe('NHAP_HANG_QT');
  });

  describe('payload tạo mới', () => {
    beforeEach(() => {
      workspace.selectedDoc = { code: 'QDNH' };
      workspace.getFormValues = () => ({ ABSTRACT: 'x' });
      workspace.saving = () => false;
      workspace.gridRowCountError = () => null;
      workspace.gridGoodsError = () => null;
      workspace.checkDocRules = () => true;
      workspace.buildSaveData = (values: unknown) => ({ attrs: values, gridAttrs: {} });
      workspace.currentDocHeaderId = () => null;
      workspace.currentDirection = () => 'import';
      workspace.ctx = { selectedGoods: () => 'LT', selectedMethod: () => 'NHAP_DTHAU' };
      workspace.toastService = { error: jasmine.createSpy('error') };
      workspace.route = { snapshot: { paramMap: convertToParamMap({}) } };
    });

    it('mang menu của host cùng loại hàng + hình thức dù route không có menuCode', () => {
      workspace.menuCodeInput = 'NHAP_HANG_QT';
      let payload: unknown;
      workspace.buildMinutes().subscribe((p: unknown) => (payload = p));

      expect(payload).toEqual(
        jasmine.objectContaining({
          direction: 'IMPORT',
          docTypeCode: 'QDNH',
          menuCode: 'NHAP_HANG_QT',
          categoryCode: 'LT',
          method: 'NHAP_DTHAU',
        }),
      );
    });

    it('saveGuard của host chặn lưu và báo lỗi, không dựng payload', () => {
      workspace.saveGuard = () => 'Vui lòng nhập đầy đủ các trường bắt buộc.';

      expect(workspace.buildMinutes()).toBeNull();
      expect(workspace.toastService.error).toHaveBeenCalledWith('Vui lòng nhập đầy đủ các trường bắt buộc.');
    });

    it('saveGuard trả null thì cho lưu', () => {
      workspace.saveGuard = () => null;
      expect(workspace.buildMinutes()).not.toBeNull();
    });
  });

  describe('host đổi ngữ cảnh sau khi form đã dựng', () => {
    let doc: any;

    beforeEach(() => {
      doc = { code: 'QDNH', fields: [] };
      workspace.ctx = { selectedGoods: signal('LT'), selectedMethod: signal('NHAP_DTHAU') };
      workspace.embedded = true;
      workspace.selectedDoc = doc;
      workspace.dynamicFormConfig = () => [{}];
      workspace.currentValues = () => ({ METHOD: 'NHAP_KHAC' });
      workspace.reloadDependents = jasmine.createSpy('reloadDependents');
    });

    it('đổi Hình thức: ghi vào ngữ cảnh và nạp lại các ô DEPENDS_ON METHOD (xoá giá trị con)', () => {
      workspace.methodInput = 'NHAP_KHAC';

      expect(workspace.ctx.selectedMethod()).toBe('NHAP_KHAC');
      expect(workspace.reloadDependents).toHaveBeenCalledWith(doc, 'METHOD', { METHOD: 'NHAP_KHAC' }, true);
    });

    it('đổi Loại hàng: nạp lại các ô phụ thuộc ngữ cảnh loại hàng', () => {
      workspace.goodsInput = 'MUOI';

      expect(workspace.ctx.selectedGoods()).toBe('MUOI');
      const keys = workspace.reloadDependents.calls.allArgs().map((args: unknown[]) => args[1]);
      expect(keys).toEqual(['CATEGORY_CODE', 'CATEGORY_CODES', 'GOODS_GROUP']);
    });

    it('giá trị không đổi hoặc form chưa dựng thì không nạp lại', () => {
      workspace.methodInput = 'NHAP_DTHAU';
      expect(workspace.reloadDependents).not.toHaveBeenCalled();

      workspace.dynamicFormConfig = () => [];
      workspace.methodInput = 'NHAP_KHAC';
      expect(workspace.reloadDependents).not.toHaveBeenCalled();
    });

    it('không nhúng (màn theo route) thì không tự nạp lại', () => {
      workspace.embedded = false;
      workspace.methodInput = 'NHAP_KHAC';
      expect(workspace.reloadDependents).not.toHaveBeenCalled();
    });

    it('chuỗi trống coi như chưa chọn (null)', () => {
      workspace.methodInput = '';
      expect(workspace.ctx.selectedMethod()).toBeNull();
    });
  });

  it('hasUnsavedChanges: ô đầu form dirty hoặc lưới đã sửa', () => {
    workspace.gridTouched = false;
    workspace.getForms = () => [{ dirty: false }];
    expect(workspace.hasUnsavedChanges()).toBeFalse();

    workspace.getForms = () => [{ dirty: false }, { dirty: true }];
    expect(workspace.hasUnsavedChanges()).toBeTrue();

    workspace.getForms = () => [{ dirty: false }];
    workspace.gridTouched = true;
    expect(workspace.hasUnsavedChanges()).toBeTrue();
  });

  it('modeInput=view mở ở chế độ Xem; edit giữ mặc định', () => {
    workspace.forceView = signal(false);
    workspace.modeInput = 'edit';
    expect(workspace.forceView()).toBeFalse();
    workspace.modeInput = 'view';
    expect(workspace.forceView()).toBeTrue();
  });

  describe('sau khi lưu thành công', () => {
    let emitted: unknown[];

    beforeEach(() => {
      emitted = [];
      workspace.selectedDoc = { code: 'QDNH' };
      workspace.saving = signal(false);
      workspace.toastService = { success: jasmine.createSpy('success'), warn: jasmine.createSpy('warn') };
      workspace.getFormValues = () => ({});
      workspace.forceEdit = signal(false);
      workspace.forceView = signal(false);
      workspace.recordId = signal(null);
      workspace.treeAddNodeId = null;
      workspace.currentDocHeaderId = () => null;
      workspace.formUrl = () => '/u';
      workspace.recordUrl = () => '/u';
      workspace.onSelectDocType = jasmine.createSpy('onSelectDocType');
      workspace.saved = { emit: (value: unknown) => emitted.push(value) };
    });

    it('phát sự kiện saved, không đụng URL của host, rồi nạp lại form', () => {
      workspace.embedded = true;
      workspace.runAction(of({ docHeaderId: 5, docNo: 'N' }), 'ok', true);

      expect(emitted).toEqual([{ docHeaderId: 5, viewMode: true }]);
      expect(workspace.location.replaceState).not.toHaveBeenCalled();
      expect(workspace.onSelectDocType).toHaveBeenCalledWith(workspace.selectedDoc, true);
    });

    it('Lưu ở lại chế độ Sửa thì viewMode=false', () => {
      workspace.embedded = true;
      workspace.runAction(of({ docHeaderId: 6 }), 'ok', false);
      expect(emitted).toEqual([{ docHeaderId: 6, viewMode: false }]);
    });

    it('màn theo route vẫn tự đồng bộ URL như trước', () => {
      workspace.runAction(of({ docHeaderId: 7 }), 'ok', true);
      expect(workspace.location.replaceState).toHaveBeenCalledWith('/u');
    });
  });
});

describe('DynamicDocumentWorkspaceComponent: ngữ cảnh CATEGORY_CODE / CATEGORY_CODES', () => {
  const build = (selected: string | null, codes: string[], routeGroup: string | null): Record<string, unknown> => {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.getRawValues = () => ({});
    workspace.route = { snapshot: { queryParamMap: convertToParamMap({}) } };
    workspace.routeProcessInstanceId = () => null;
    workspace.activeMenuCode = () => 'MENU_T';
    workspace.recordId = () => null;
    workspace.currentDirection = () => 'import';
    workspace.currentGoodsGroup = () => routeGroup;
    workspace.ctx = {
      selectedGoods: signal(selected),
      selectedMethod: signal('M_A'),
      selectedCategoryCodes: signal(codes),
    };
    return workspace.currentValues();
  };

  it('nhóm đang chọn: CATEGORY_CODE = mã nhóm, CATEGORY_CODES = VALUE của nhóm nối phẩy; không còn GOODS_CLASS', () => {
    const values = build('G2', ['C2', 'C3'], null);
    expect(values['CATEGORY_CODE']).toBe('G2');
    expect(values['CATEGORY_CODES']).toBe('C2,C3');
    expect('GOODS_CLASS' in values).toBeFalse();
  });

  it('chỉ có ?goodsGroup= (không chọn nhóm): cả hai khoá = mã nhóm của route, GOODS_GROUP giữ nguyên', () => {
    const values = build(null, [], 'LTX');
    expect(values['CATEGORY_CODE']).toBe('LTX');
    expect(values['CATEGORY_CODES']).toBe('LTX');
    expect(values['GOODS_GROUP']).toBe('LTX');
    expect('GOODS_CLASS' in values).toBeFalse();
  });

  it('menu không khai nhóm hàng: không có CATEGORY_CODE / CATEGORY_CODES (trục NULL)', () => {
    const values = build(null, [], null);
    expect(values['CATEGORY_CODE']).toBeUndefined();
    expect(values['CATEGORY_CODES']).toBeUndefined();
  });
});

describe('DynamicDocumentWorkspaceComponent: ô cây theo SELECTABLE / ô lưới theo READONLY_WHEN', () => {
  let workspace: any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
  });

  it('toTreeNodes: selectable=false khoá nút cha, nút khác (kể cả không khai) vẫn chọn được', () => {
    const nodes = workspace.toTreeNodes([
      { value: 'CC', label: 'Chi cục', parentId: null, selectable: false },
      { value: 'NK', label: 'Nhà kho', parentId: 'CC', selectable: true },
      { value: 'NK2', label: 'Nhà kho 2', parentId: 'CC' },
    ]);
    expect(nodes).toHaveSize(1);
    expect(nodes[0].selectable).toBe(false);
    expect(nodes[0].leaf).toBe(false);
    expect(nodes[0].children).toHaveSize(2);
    expect(nodes[0].children[0].selectable).toBeUndefined();
    expect(nodes[0].children[1].selectable).toBeUndefined();
  });

  it('toTreeNodes: danh sách phẳng cũng mang selectable=false', () => {
    const nodes = workspace.toTreeNodes([
      { value: 'A', label: 'A', selectable: false },
      { value: 'B', label: 'B' },
    ]);
    expect(nodes[0].selectable).toBe(false);
    expect(nodes[1].selectable).toBeUndefined();
  });

  it('isGridCellReadonly: ALWAYS, điều kiện theo đầu form và theo cột cùng dòng', () => {
    workspace.currentValues = () => ({ STATUS: 'APPROVED' });
    expect(workspace.isGridCellReadonly({ readonlyWhen: 'ALWAYS' }, {})).toBeTrue();
    expect(workspace.isGridCellReadonly({ readonlyWhen: null }, {})).toBeFalse();
    expect(workspace.isGridCellReadonly({}, {})).toBeFalse();
    expect(workspace.isGridCellReadonly({ readonlyWhen: "STATUS != 'DRAFT'" }, {})).toBeTrue();
    expect(workspace.isGridCellReadonly({ readonlyWhen: "STATUS != 'DRAFT'" }, { STATUS: 'DRAFT' })).toBeFalse();
    expect(workspace.isGridCellReadonly({ readonlyWhen: "LINE_TYPE = 'AUTO'" }, { LINE_TYPE: 'AUTO' })).toBeTrue();
  });
});

describe('DynamicDocumentWorkspaceComponent: đổi Loại hàng / Hình thức ở chi tiết bản ghi đã lưu', () => {
  let workspace: any;
  let router: { navigate: jasmine.Spy };
  let dialog: { openDialog: jasmine.Spy };
  let dirty: boolean;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    router = { navigate: jasmine.createSpy('navigate').and.resolveTo(true) };
    dialog = { openDialog: jasmine.createSpy('openDialog').and.returnValue(of(undefined)) };
    dirty = false;
    workspace.router = router;
    workspace.dialogService = dialog;
    workspace.embedded = false;
    workspace.recordId = signal<string | null>('77');
    workspace.menuCodeInput = 'XUAT_HANG';
    workspace.hasUnsavedChanges = () => dirty;
    workspace.ctx = {
      selectGoods: jasmine.createSpy('selectGoods'),
      selectMethod: jasmine.createSpy('selectMethod'),
      selectedGoods: () => 'LT',
    };
  });

  it('đổi Loại hàng: về danh sách của menu với Loại hàng mới, không chọn sẵn Hình thức, không đổi cây tại chỗ', () => {
    workspace.onContextGoodsChange('MUOI');

    expect(router.navigate).toHaveBeenCalledWith(['/document-dynamic/menu', 'XUAT_HANG'], { queryParams: { goods: 'MUOI' } });
    expect(workspace.ctx.selectGoods).not.toHaveBeenCalled();
  });

  it('đổi Hình thức: về danh sách với Loại hàng hiện tại + Hình thức mới', () => {
    workspace.onContextMethodChange('XUAT_TIEU_HUY');

    expect(router.navigate).toHaveBeenCalledWith(['/document-dynamic/menu', 'XUAT_HANG'], {
      queryParams: { goods: 'LT', method: 'XUAT_TIEU_HUY' },
    });
    expect(workspace.ctx.selectMethod).not.toHaveBeenCalled();
  });

  it('đang sửa dở (có thay đổi chưa lưu): hỏi xác nhận, chỉ về danh sách khi đồng ý', () => {
    dirty = true;

    workspace.onContextMethodChange('XUAT_TIEU_HUY');

    expect(router.navigate).not.toHaveBeenCalled();
    const config = dialog.openDialog.calls.mostRecent().args[1];
    config.submitHandler({ close: jasmine.createSpy('close') });
    expect(router.navigate).toHaveBeenCalledTimes(1);
    const closeSpy = jasmine.createSpy('close');
    config.closeHandler({ close: closeSpy });
    expect(closeSpy).toHaveBeenCalledWith(false);
    expect(router.navigate).toHaveBeenCalledTimes(1);
  });

  it('lập mới (chưa có bản ghi) hoặc nhúng vào trang host: giữ hành vi cũ, đổi tại chỗ', () => {
    workspace.recordId.set(null);
    workspace.onContextGoodsChange('MUOI');
    workspace.onContextMethodChange('X');
    expect(workspace.ctx.selectGoods).toHaveBeenCalledWith('MUOI');
    expect(workspace.ctx.selectMethod).toHaveBeenCalledWith('X');

    workspace.recordId.set('77');
    workspace.embedded = true;
    workspace.onContextGoodsChange('LT');
    expect(workspace.ctx.selectGoods).toHaveBeenCalledWith('LT');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('không phải lá menu động (không có mã menu): giữ hành vi cũ', () => {
    workspace.menuCodeInput = null;
    workspace.route = { snapshot: { paramMap: { get: () => null } } };

    workspace.onContextGoodsChange('MUOI');

    expect(workspace.ctx.selectGoods).toHaveBeenCalledWith('MUOI');
    expect(router.navigate).not.toHaveBeenCalled();
  });
});

describe('DynamicDocumentWorkspaceComponent: ô cây nhiều lựa chọn theo SELECT_GROUP / MSG_KEY câu nguyên văn', () => {
  let workspace: any;
  const options = [
    { value: 'KHO1', label: 'Điểm kho 1', selectable: false },
    { value: 'A', label: 'Ngăn A', parentId: 'KHO1', selectGroup: 'KHO1' },
    { value: 'B', label: 'Ngăn B', parentId: 'KHO1', selectGroup: 'KHO1' },
    { value: 'KHO2', label: 'Điểm kho 2', selectable: false },
    { value: 'C', label: 'Ngăn C', parentId: 'KHO2', selectGroup: 'KHO2' },
  ];
  const item = (opts: any[] = options): any => ({
    key: 'F',
    props: { selectionMode: 'checkbox', options: opts },
  });
  const nodeOf = (it: any, key: string) => workspace.findTreeNodeByKey(workspace.getTreeOptions(it), key);
  const pick = (it: any, ctrl: any, keys: string[]) =>
    workspace.onTreeSelectChange(it, ctrl, keys.map((k) => nodeOf(it, k)));

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.lastFieldValues = {};
    workspace.formValueTick = { update: () => undefined };
    workspace.cdr = { detectChanges: () => undefined };
  });

  it('tick nút khác nhóm ⇒ bỏ lựa chọn cũ, chỉ giữ nhóm vừa tick', () => {
    const it = item();
    const ctrl = new FormControl<string[]>(['A', 'B']);
    pick(it, ctrl, ['A', 'B', 'C']);
    expect(ctrl.value).toEqual(['C']);
  });

  it('tick thêm nút CÙNG nhóm ⇒ giữ nguyên các nút đã chọn', () => {
    const it = item([...options, { value: 'D', label: 'Ngăn D', parentId: 'KHO1', selectGroup: 'KHO1' }]);
    const ctrl = new FormControl<string[]>(['A']);
    pick(it, ctrl, ['A', 'B']);
    expect(ctrl.value).toEqual(['A', 'B']);
  });

  it('không nút nào có selectGroup ⇒ hành vi cũ (chọn lẫn thoải mái)', () => {
    const it = item(options.map(({ selectGroup, ...o }) => o));
    const ctrl = new FormControl<string[]>(['A']);
    pick(it, ctrl, ['A', 'C']);
    expect(ctrl.value).toEqual(['A', 'C']);
    expect(workspace.hasTreeSelectGroup(it)).toBeFalse();
  });

  it('toTreeNodes giữ selectGroup trong node.data', () => {
    expect(nodeOf(item(), 'A').data.selectGroup).toBe('KHO1');
  });

  it('hiển thị "<tên nhóm> — <mục đã chọn>" khi có selectGroup; không nhóm ⇒ danh sách phẩy cũ', () => {
    const it = item();
    expect(workspace.hasTreeSelectGroup(it)).toBeTrue();
    expect(workspace.getTreeSelectDisplay(it, ['A', 'B'])).toBe('Điểm kho 1 — Ngăn A, Ngăn B');
    expect(workspace.getTreeGroupDisplay(it, [])).toBeNull();
    const plain = item(options.map(({ selectGroup, ...o }) => o));
    expect(workspace.getTreeSelectDisplay(plain, ['A', 'B'])).toBe('Ngăn A, Ngăn B');
  });

  it('cây dựng sẵn lúc nạp options (treeNodes + _lastOptionsRef, không qua getTreeOptions) vẫn nhận ra có nhóm', () => {
    const it = item();
    const nodes = workspace.toTreeNodes(it.props.options, false);
    it.props = { ...it.props, _lastOptionsRef: it.props.options, treeNodes: nodes, _hasSelectGroup: undefined };
    expect(workspace.hasTreeSelectGroup(it)).toBeTrue();
  });

  it('translateRuleMessage: có khoảng trắng ⇒ câu nguyên văn, {0} = tên trường', () => {
    workspace.translate = { instant: jasmine.createSpy('instant') };
    expect(workspace.translateRuleMessage(' {0} phải cùng một điểm kho ', 'Ngăn')).toBe('Ngăn phải cùng một điểm kho');
    expect(workspace.translate.instant).not.toHaveBeenCalled();
  });

  it('translateRuleMessage: khoá không khoảng trắng chưa có bản dịch ⇒ null, có bản dịch ⇒ dùng bản dịch', () => {
    workspace.translate = { instant: (k: string) => (k === 'rule.ok' ? 'Đã dịch' : k) };
    expect(workspace.translateRuleMessage('rule.missing', 'X')).toBeNull();
    expect(workspace.translateRuleMessage('rule.ok', 'X')).toBe('Đã dịch');
  });
});

describe('DynamicDocumentWorkspaceComponent: openTreeStep — khoá Số HĐ / Số QĐ của biên bản QLCL lập từ cây', () => {
  let workspace: any;
  const docType = { code: 'PKTCL', name: 'Phiếu kiểm tra chất lượng' } as any;
  const baseTarget = {
    nodeId: 'n1', stepKey: 'sp_PKTCL', label: 'Phiếu', recordId: null, mode: 'add', prefill: {}, locked: false,
  } as any;

  beforeEach(() => {
    workspace = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    workspace.treeRestoreNode = { set: jasmine.createSpy() };
    workspace.forceView = { set: jasmine.createSpy() };
    workspace.forceEdit = { set: jasmine.createSpy() };
    workspace.recordId = { set: jasmine.createSpy() };
    workspace.treeLockedKeys = new Set(['CU']);
    workspace.syncUrl = jasmine.createSpy();
    workspace.formUrl = () => '/u';
    workspace.onSelectDocType = jasmine.createSpy();
    workspace.openBlankForm = jasmine.createSpy();
  });

  it('xem bản đã lưu: không điền sẵn (giữ số đã lưu), khoá đúng các ô cây yêu cầu', () => {
    workspace.openTreeStep({
      docType,
      target: { ...baseTarget, mode: 'view', recordId: '7', lockedFields: ['DECISION_NO', 'CONTRACT_NO'] },
    });

    expect([...workspace.treeLockedKeys].sort()).toEqual(['CONTRACT_NO', 'DECISION_NO']);
    expect(workspace.pendingFormValues).toBeNull();
    expect(workspace.forceView.set).toHaveBeenCalledWith(true);
  });

  it('xem chứng từ không thuộc QLCL (không có ô khoá): bỏ khoá của lần mở trước', () => {
    workspace.openTreeStep({ docType, target: { ...baseTarget, mode: 'view', recordId: '7', lockedFields: [] } });

    expect([...workspace.treeLockedKeys]).toEqual([]);
  });

  it('thêm mới: điền sẵn theo cây và chuyển danh sách ô khoá cho form trắng', () => {
    const prefill = { DECISION_NO: 'QD-1', CONTRACT_NO: 'HD-1' };
    workspace.openTreeStep({
      docType,
      target: { ...baseTarget, prefill, lockedFields: ['DECISION_NO', 'CONTRACT_NO'], addNodeId: 'sp' },
    });

    expect(workspace.pendingFormValues).toEqual(prefill);
    expect(workspace.openBlankForm).toHaveBeenCalledWith(docType, 'sp', ['DECISION_NO', 'CONTRACT_NO']);
  });
});
