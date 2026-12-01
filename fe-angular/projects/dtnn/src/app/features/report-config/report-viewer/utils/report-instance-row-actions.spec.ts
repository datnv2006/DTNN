import { REPORT_INSTANCE_ACTION } from '../constants/report-viewer.const';
import { ReportInstance } from '../dto/report-viewer.dto';
import { detailRowActions, instanceRowActions } from './report-instance-row-actions';

describe('report instance row actions', () => {
  const row = (extra: Partial<ReportInstance>): ReportInstance =>
    ({ reportInstanceId: 1, reportConfigId: 57, params: {}, approvalStatus: 'APPROVED', hasUnsignedFile: true, hasCurrentFile: true, ...extra }) as ReportInstance;
  const actions = (items: { action: string }[]) => items.map((item) => item.action);

  it('offers cancel on an approved report only when the backend allows it', () => {
    expect(actions(instanceRowActions(row({ canCancel: true })))).toEqual([REPORT_INSTANCE_ACTION.VIEW_DETAIL, REPORT_INSTANCE_ACTION.CANCEL]);
    expect(actions(instanceRowActions(row({ canCancel: false })))).toEqual([REPORT_INSTANCE_ACTION.VIEW_DETAIL]);
    expect(actions(instanceRowActions(row({})))).toEqual([REPORT_INSTANCE_ACTION.VIEW_DETAIL]);
  });

  it('never offers cancel outside the approved status', () => {
    expect(actions(instanceRowActions(row({ approvalStatus: 'CANCELLED', canCancel: true })))).toEqual([REPORT_INSTANCE_ACTION.VIEW_DETAIL]);
    expect(actions(instanceRowActions(row({ approvalStatus: 'PENDING', canCancel: true, canSign: false })))).toEqual([REPORT_INSTANCE_ACTION.VIEW_DETAIL]);
  });

  it('keeps the existing draft and pending actions', () => {
    expect(actions(instanceRowActions(row({ approvalStatus: 'DRAFT' })))).toEqual([
      REPORT_INSTANCE_ACTION.VIEW_DETAIL, REPORT_INSTANCE_ACTION.SUBMIT, REPORT_INSTANCE_ACTION.DELETE,
    ]);
    expect(actions(instanceRowActions(row({ approvalStatus: 'PENDING', canSign: true })))).toEqual([
      REPORT_INSTANCE_ACTION.VIEW_DETAIL, REPORT_INSTANCE_ACTION.APPROVE, REPORT_INSTANCE_ACTION.REJECT,
    ]);
  });

  it('hides delete on a draft when the report turns delete off, keeps it otherwise', () => {
    expect(actions(instanceRowActions(row({ approvalStatus: 'DRAFT' }), { delete: false }))).toEqual([
      REPORT_INSTANCE_ACTION.VIEW_DETAIL, REPORT_INSTANCE_ACTION.SUBMIT,
    ]);
    expect(actions(instanceRowActions(row({ approvalStatus: 'DRAFT' }), {}))).toContain(REPORT_INSTANCE_ACTION.DELETE);
    expect(actions(instanceRowActions(row({ approvalStatus: 'DRAFT' }), { delete: true }))).toContain(REPORT_INSTANCE_ACTION.DELETE);
  });

  it('shows cancel as a detail button but not view or delete', () => {
    expect(actions(detailRowActions(row({ canCancel: true })))).toEqual([REPORT_INSTANCE_ACTION.CANCEL]);
    expect(actions(detailRowActions(row({ approvalStatus: 'DRAFT' })))).toEqual([REPORT_INSTANCE_ACTION.SUBMIT]);
  });
});
