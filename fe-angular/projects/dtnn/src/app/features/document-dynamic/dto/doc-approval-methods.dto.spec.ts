import { toApprovalMethods } from './doc-approval-methods.dto';

describe('toApprovalMethods', () => {
  it('đọc dữ liệu trần lẫn envelope {data}', () => {
    const body = {
      submitModes: ['INTERNAL', 'EXTERNAL'],
      signMethods: ['SIM', 'REMOTE'],
      defaultSignMethod: 'SIM',
      pinOnWeb: true,
    };
    expect(toApprovalMethods(body) as unknown).toEqual(body);
    expect(toApprovalMethods({ data: body }) as unknown).toEqual(body);
  });

  it('defaultSignMethod thiếu ⇒ null; không thuộc signMethods ⇒ null', () => {
    expect(toApprovalMethods({ submitModes: ['INTERNAL'], signMethods: ['SIM'] }).defaultSignMethod).toBeNull();
    expect(toApprovalMethods({ signMethods: ['SIM'], defaultSignMethod: 'REMOTE' }).defaultSignMethod).toBeNull();
  });

  it('bỏ giá trị lạ; thiếu mảng ⇒ rỗng; null ⇒ rỗng', () => {
    const m = toApprovalMethods({ submitModes: ['INTERNAL', 'X'], signMethods: 'SIM' });
    expect(m.submitModes).toEqual(['INTERNAL']);
    expect(m.signMethods).toEqual([]);
    expect(toApprovalMethods(null)).toEqual({ submitModes: [], signMethods: [], defaultSignMethod: null, pinOnWeb: false });
  });
});
