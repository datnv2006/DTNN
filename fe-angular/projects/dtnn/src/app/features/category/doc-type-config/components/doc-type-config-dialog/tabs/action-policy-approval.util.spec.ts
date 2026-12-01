import { defaultChoices, readApprovalPolicy, writeApprovalPolicy } from './action-policy-approval.util';

describe('action-policy-approval.util', () => {
  it('đọc: rỗng ⇒ chưa khai; JSON hỏng ⇒ null', () => {
    expect(readApprovalPolicy('')).toEqual({ methods: [], defaultMethod: '' });
    expect(readApprovalPolicy('{"approvalMethods":["SIM","EXTERNAL"],"defaultApprovalMethod":"SIM"}')).toEqual({
      methods: ['SIM', 'EXTERNAL'],
      defaultMethod: 'SIM',
    });
    expect(readApprovalPolicy('{oops')).toBeNull();
    expect(readApprovalPolicy('[1]')).toBeNull();
  });

  it('ghi: giữ khoá khác, sắp theo bảng chuẩn', () => {
    const out = writeApprovalPolicy('{"editRejected":true}', ['EXTERNAL', 'SIM'], 'SIM');
    expect(JSON.parse(out)).toEqual({
      editRejected: true,
      approvalMethods: ['SIM', 'EXTERNAL'],
      defaultApprovalMethod: 'SIM',
    });
  });

  it('ghi: Mặc định trống / ngoài danh sách / là EXTERNAL ⇒ tự lấy hình thức ký đầu tiên còn tick', () => {
    expect(JSON.parse(writeApprovalPolicy('', ['SIM'], 'REMOTE'))).toEqual({
      approvalMethods: ['SIM'],
      defaultApprovalMethod: 'SIM',
    });
    expect(JSON.parse(writeApprovalPolicy('', ['SIM', 'EXTERNAL'], 'EXTERNAL'))).toEqual({
      approvalMethods: ['SIM', 'EXTERNAL'],
      defaultApprovalMethod: 'SIM',
    });
    expect(JSON.parse(writeApprovalPolicy('', ['EXTERNAL', 'REMOTE', 'SIM'], ''))).toEqual({
      approvalMethods: ['SIM', 'REMOTE', 'EXTERNAL'],
      defaultApprovalMethod: 'SIM',
    });
  });

  it('ghi: bỏ tick đúng hình thức đang là Mặc định ⇒ mặc định chuyển sang hình thức còn lại', () => {
    const param = '{"approvalMethods":["SIM","REMOTE"],"defaultApprovalMethod":"SIM"}';
    expect(JSON.parse(writeApprovalPolicy(param, ['REMOTE'], 'SIM'))).toEqual({
      approvalMethods: ['REMOTE'],
      defaultApprovalMethod: 'REMOTE',
    });
  });

  it('ghi: chỉ tick EXTERNAL ⇒ không có Mặc định', () => {
    expect(JSON.parse(writeApprovalPolicy('', ['EXTERNAL'], ''))).toEqual({ approvalMethods: ['EXTERNAL'] });
  });

  it('ghi: bỏ hết tick ⇒ bỏ cả 2 khoá, giữ khoá khác', () => {
    const param = '{"approvalMethods":["SIM"],"defaultApprovalMethod":"SIM","readOnlyRecord":true}';
    expect(JSON.parse(writeApprovalPolicy(param, [], ''))).toEqual({ readOnlyRecord: true });
  });

  it('Mặc định chỉ chọn trong hình thức ký trong hệ thống', () => {
    expect(defaultChoices(['SIM', 'EXTERNAL', 'REMOTE'])).toEqual(['SIM', 'REMOTE']);
  });
});
