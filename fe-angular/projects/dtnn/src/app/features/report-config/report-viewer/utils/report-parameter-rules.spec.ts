import { ReportParameter } from '../../report-management/dto/report-parameter.dto';
import { canCreateAtLevel, canCreateForUnits, levelOnExport, parameterDefault, parameterRules, reportViewPolicy, validateParameterRules, parameterListText } from './report-parameter-rules';

describe('quality report parameter rules', () => {
  const param = (rules: object, extra: Partial<ReportParameter> = {}): ReportParameter => ({
    name: 'Ngày ban hành', hiddenName: 'p_NgayBH', scriptOnChange: JSON.stringify({ reportParamRules: 1, ...rules }), ...extra,
  } as ReportParameter);

  it('keeps legacy reload target lists working', () => {
    expect(parameterRules(param({}, { scriptOnChange: 'p_TIME,p_OrgUnitId' }))).toEqual({});
  });

  it('requires the decision for both create and export', () => {
    const p = param({ requiredOnCreate: true, requiredOnExport: true, requiredMessage: 'Vui lòng nhập Ngày ban hành.' });
    expect(validateParameterRules([p], {}, 'create')).toBe('Vui lòng nhập Ngày ban hành.');
    expect(validateParameterRules([p], {}, 'export')).toBe('Vui lòng nhập Ngày ban hành.');
  });

  it('rejects future decisions and permits today', () => {
    const p = param({ maxToday: true });
    const tomorrow = new Date(); tomorrow.setDate(tomorrow.getDate() + 1);
    expect(validateParameterRules([p], { p_NgayBH: tomorrow }, 'export')).toContain('không được lớn hơn');
    expect(validateParameterRules([p], { p_NgayBH: new Date() }, 'export')).toBeNull();
  });

  it('restricts salt preservation to monthly and quarterly periods', () => {
    const p = param({ allowedValues: ['T', 'Q'] }, { hiddenName: 'p_CHUKYBC' });
    expect(validateParameterRules([p], { p_CHUKYBC: 'N' }, 'export')).toContain('không hợp lệ');
    expect(validateParameterRules([p], { p_CHUKYBC: 'Q' }, 'export')).toBeNull();
  });

  it('defaults expiry reports to next month across the year boundary', () => {
    expect(parameterDefault(param({ defaultExpr: 'NEXT_MONTH' }), {}, new Date(2026, 11, 28))).toEqual(new Date(2027, 0, 1));
  });

  it('defaults quarters to the previous quarter including January', () => {
    const p = param({ defaultExpr: 'PREVIOUS_PERIOD', periodParam: 'p_CHUKYBC' });
    expect(parameterDefault(p, { p_CHUKYBC: 'Q' }, new Date(2026, 0, 15))).toEqual(new Date(2025, 9, 1));
    expect(parameterDefault(p, { p_CHUKYBC: 'T' }, new Date(2026, 0, 15))).toEqual(new Date(2025, 11, 1));
  });

  it('marks expiry reports as view/export only', () => {
    expect(reportViewPolicy([param({ reportView: { viewOnly: true } })]).viewOnly).toBeTrue();
  });

  it('reads the new report-level flags and leaves them off when not configured', () => {
    const policy = reportViewPolicy([param({ reportView: { cancel: true, performerColumns: true, delete: false } })]);
    expect(policy.cancel).toBeTrue();
    expect(policy.performerColumns).toBeTrue();
    expect(policy.delete).toBeFalse();
    expect(reportViewPolicy([param({})]).cancel).toBeUndefined();
  });

  it('blocks creating below the minimum unit level and allows unknown levels for the backend to decide', () => {
    const policy = { minimumCreateLevel: 'SITE' };
    expect(canCreateAtLevel(policy, 'BUILDING')).toBeFalse();
    expect(canCreateAtLevel(policy, 'SITE')).toBeTrue();
    expect(canCreateAtLevel(policy, 'BRANCH')).toBeTrue();
    expect(canCreateAtLevel(policy, 'DEPT')).toBeTrue();
    expect(canCreateAtLevel(policy, undefined)).toBeTrue();
    expect(canCreateAtLevel({}, 'BUILDING')).toBeTrue();
  });

  it('blocks create when either the user unit or the selected unit is below the minimum level (AC-075)', () => {
    const policy = { minimumCreateLevel: 'SITE', createNotice: true };
    expect(canCreateForUnits(policy, 'SITE', 'BUILDING')).toBeFalse();
    expect(canCreateForUnits(policy, 'BUILDING', 'SITE')).toBeFalse();
    expect(canCreateForUnits(policy, 'SITE', 'SITE')).toBeTrue();
    expect(canCreateForUnits(policy, null, 'BRANCH')).toBeTrue();
    expect(canCreateForUnits({}, 'BUILDING', 'BUILDING')).toBeTrue();
  });

  it('leaves reports without createNotice on their old create flow even with a minimum level', () => {
    expect(canCreateForUnits({ minimumCreateLevel: 'SITE' }, 'BUILDING', 'BUILDING')).toBeTrue();
  });

  it('fills the unit level from the selected unit while exporting when it is All or out of range (MD chung, AC-005)', () => {
    expect(levelOnExport('ALL', 'SITE', false)).toBe('SITE');
    expect(levelOnExport(null, 'BRANCH', false)).toBe('BRANCH');
    expect(levelOnExport('BRANCH', 'SITE', false)).toBe('SITE');
  });

  it('keeps a level the user already chose below the unit, and refills it when the unit changes', () => {
    expect(levelOnExport('BUILDING', 'SITE', false)).toBeUndefined();
    expect(levelOnExport('SITE', 'SITE', false)).toBeUndefined();
    expect(levelOnExport('BUILDING', 'BRANCH', true)).toBe('BRANCH');
  });

  it('leaves the unit level alone when the unit level is unknown', () => {
    expect(levelOnExport('ALL', undefined, false)).toBeUndefined();
    expect(levelOnExport('ALL', 'XYZ', true)).toBeUndefined();
  });

  it('formats saved decision dates and years instead of showing raw wire values', () => {
    expect(parameterListText(param({}, { type: 'Date' }), { p_NgayBH: '2025-04-08' })).toBe('08/04/2025');
    expect(parameterListText(param({}, { elementType: 'YearPicker' }), { p_NgayBH: '01/01/2025' })).toBe('2025');
  });
});
