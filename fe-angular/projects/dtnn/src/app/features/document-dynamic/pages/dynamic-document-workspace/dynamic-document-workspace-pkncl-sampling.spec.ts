import { signal } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { DynamicDocumentWorkspaceComponent } from './dynamic-document-workspace.component';

/**
 * Phiếu kiểm nghiệm chất lượng (PKNCL — md QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/LUONG_THUC/03 dòng 53, DTNN_2026_PM-778):
 * chọn "Theo Biên bản lấy mẫu số" ⇒ ô ẩn SAMPLING_MINUTES_LOCATION_ID / SAMPLING_MINUTES_DECISION_NO được HỆ THỐNG tự điền
 * (autoFill, không phát valueChanges) ⇒ phải chép sang Địa điểm bảo quản / Số quyết định ngay lúc tự điền.
 */
describe('DynamicDocumentWorkspaceComponent: PKNCL chọn Biên bản lấy mẫu', () => {
  const labPolicy = { ruleKind: 'QUALITY_POLICY', ruleParam: JSON.stringify({ kind: 'LAB' }), status: 1 };

  function harness(rules: unknown[], locked = false) {
    const workspace: any = Object.create(DynamicDocumentWorkspaceComponent.prototype);
    const form = new FormGroup({
      SAMPLING_MINUTES_LOCATION_ID: new FormControl<unknown>(null),
      SAMPLING_MINUTES_DECISION_NO: new FormControl<unknown>(null),
      QUALITY_LOCATION_ID: new FormControl<unknown>('250'),
      DECISION_NO: new FormControl<unknown>(null),
    });
    const doc = { code: 'PKNCL', rules, fields: [] };
    workspace.renderedDoc = doc;
    workspace.getForms = () => [form];
    workspace.getRawValues = () => form.getRawValue();
    workspace.lastFieldValues = form.getRawValue();
    workspace.formLocked = signal(locked);
    workspace.formValueTick = signal(0);
    workspace.reloadDependents = jasmine.createSpy('reloadDependents');
    workspace.applyDefaultExpressions = () => undefined;
    workspace.cdr = { detectChanges: () => undefined };
    workspace.setFieldValue = jasmine.createSpy('setFieldValue').and.callFake((key: string, value: unknown) => {
      form.get(key)?.setValue(value, { emitEvent: false });
    });
    return { workspace, form, doc };
  }

  it('tự điền nút kho theo biên bản ⇒ Địa điểm bảo quản nhận lô của biên bản (phát sự kiện để nạp lại ô con)', () => {
    const { workspace, form, doc } = harness([labPolicy]);

    workspace.autoFill(doc, 'SAMPLING_MINUTES_LOCATION_ID', '243');

    expect(workspace.setFieldValue).toHaveBeenCalledWith('QUALITY_LOCATION_ID', '243');
    expect(form.get('QUALITY_LOCATION_ID')?.value).toBe('243');
  });

  it('tự điền số quyết định theo biên bản ⇒ ô Số quyết định nhận giá trị', () => {
    const { workspace, form, doc } = harness([labPolicy]);

    workspace.autoFill(doc, 'SAMPLING_MINUTES_DECISION_NO', 'E2E261014-DCGCCLT-GNV/QĐ-CCHN');

    expect(form.get('DECISION_NO')?.value).toBe('E2E261014-DCGCCLT-GNV/QĐ-CCHN');
  });

  it('ô đích đã đúng giá trị ⇒ không ghi lại (không nạp lại dây chuyền thừa)', () => {
    const { workspace, doc } = harness([labPolicy]);

    workspace.autoFill(doc, 'SAMPLING_MINUTES_LOCATION_ID', '250');

    expect(workspace.setFieldValue).not.toHaveBeenCalled();
  });

  it('màn Xem (form khoá) ⇒ không chép', () => {
    const { workspace, form, doc } = harness([labPolicy], true);

    workspace.autoFill(doc, 'SAMPLING_MINUTES_LOCATION_ID', '243');

    expect(form.get('QUALITY_LOCATION_ID')?.value).toBe('250');
  });

  it('chứng từ không phải Phiếu kiểm nghiệm ⇒ không chép', () => {
    const { workspace, form, doc } = harness([]);

    workspace.autoFill(doc, 'SAMPLING_MINUTES_LOCATION_ID', '243');

    expect(form.get('QUALITY_LOCATION_ID')?.value).toBe('250');
  });
});
