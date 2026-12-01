import type { ReportParameter } from '../../report-management/dto/report-parameter.dto';
import {
  createRequestParams,
  isCreateParam,
  isOrgParam,
  optionLabel,
} from './report-create-params';

const param = (hiddenName: string, extra: Partial<ReportParameter> = {}): ReportParameter =>
  ({ hiddenName, name: hiddenName, ...extra }) as ReportParameter;

describe('report-create-params', () => {
  it('Đơn vị theo cờ IS_ORG_UNIT, không theo tên', () => {
    expect(isOrgParam(param('P_DON_VI', { isOrgUnit: 1 }))).toBeTrue();
    expect(isOrgParam(param('p_OrgUnitId'))).toBeFalse();
  });

  it('isCreateParam theo PARAM_USAGE (NULL = BOTH), bỏ tham số ẩn và ORACLE_REF_CURSOR; Đơn vị nằm trong popup', () => {
    expect(isCreateParam(param('NAM'))).toBeTrue();
    expect(isCreateParam(param('NAM', { paramUsage: 'BOTH' }))).toBeTrue();
    expect(isCreateParam(param('P_SO_BAO_CAO', { paramUsage: 'CREATE' }))).toBeTrue();
    expect(isCreateParam(param('P_TRANG_THAI', { paramUsage: 'SEARCH' }))).toBeFalse();
    expect(isCreateParam(param('CHUKYBC', { hidden: 1 }))).toBeFalse();
    expect(isCreateParam(param('P_DON_VI', { isOrgUnit: 1 }))).toBeTrue();
    expect(isCreateParam(param('P_DON_VI', { isOrgUnit: 1, paramUsage: 'CREATE' }))).toBeTrue();
    expect(isCreateParam(param('ORACLE_REF_CURSOR'))).toBeFalse();
  });

  it('createRequestParams gửi null cho tham số chỉ của bộ lọc Tìm kiếm, giữ nguyên phần còn lại', () => {
    const params = [
      param('p_OrgUnitId', { isOrgUnit: 1 }),
      param('p_TIME'),
      param('p_CapDonVi', { paramUsage: 'SEARCH' }),
      param('p_NguonDL', { paramUsage: 'SEARCH' }),
      param('p_SoBaoCao', { paramUsage: 'CREATE', hidden: 1 }),
    ];
    const values = { p_OrgUnitId: 1, p_TIME: '01/01/2025', p_CapDonVi: 'BRANCH', p_NguonDL: 1, p_SoBaoCao: 'X' };

    expect(createRequestParams(params, values)).toEqual({
      p_OrgUnitId: 1,
      p_TIME: '01/01/2025',
      p_CapDonVi: null,
      p_NguonDL: null,
      p_SoBaoCao: 'X',
    });
    expect(values.p_CapDonVi).toBe('BRANCH');
  });

  it('optionLabel tra nhãn theo bindingValue/bindingLabel và bỏ khoảng thụt đầu của cây đơn vị', () => {
    const org = param('P_DON_VI', { bindingValue: 'VALUE', bindingLabel: 'LABEL' });
    const rows = [
      { VALUE: '1', LABEL: 'Cục Dự trữ Nhà nước' },
      { VALUE: '10', LABEL: '   Chi cục Dự trữ Nhà nước khu vực I' },
    ];
    expect(optionLabel(org, 10, rows)).toBe('Chi cục Dự trữ Nhà nước khu vực I');
    expect(optionLabel(org, 99, rows)).toBe('99');
    expect(optionLabel(null, 1, rows)).toBe('');
  });
});
