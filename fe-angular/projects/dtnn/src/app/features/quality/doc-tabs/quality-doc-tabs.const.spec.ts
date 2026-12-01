import { isQualityDocEditable } from './pages/quality-doc-tabs/quality-doc-tabs.const';
import {
  adHocDateRange,
  currentQuarter,
  defaultInspectionFilter,
  inspectionFilterFromQuery,
  inspectionFilterToQuery,
  isQualityInspectionKind,
  normalizeAdHocDate,
  parseIsoDate,
  inspectionFilterForProfile,
  needsInspectionPeriod,
  parseQuarterParam,
  QUALITY_DOC_SCREENS,
  QUALITY_LTM_TABS_BY_KIND,
  QUALITY_VT_TABS_BY_KIND,
  type QualityDocTab,
  qlclTabDomainType,
  qualityAddQueryParams,
  qualityExcludedApprovalStatuses,
  qualityInspectionSearchParams,
  qualityQuickPlaceholderKey,
  qualityTabGroup,
  qualityTabsForInspectionKind,
  toIsoDate,
  toQualityDocTabs,
  toQualityInspectionKinds,
  toQualityMilestones,
} from './quality-doc-tabs.const';

describe('quality-doc-tabs', () => {
  it('tên loại AP_DOMAIN theo nhóm: QLCL_TAB_{mã}', () => {
    expect(qlclTabDomainType('LTM')).toBe('QLCL_TAB_LTM');
    // Lương thực và Muối là 2 nút nhưng dùng CHUNG bộ tab QLCL_TAB_LTM; Vật tư có bộ riêng
    expect(QUALITY_DOC_SCREENS.KTCL.groups.map((g) => g.code)).toEqual(['LT', 'MUOI', 'VT']);
    expect(QUALITY_DOC_SCREENS.KTCL.groups.map((g) => qlclTabDomainType(qualityTabGroup(g)))).toEqual([
      'QLCL_TAB_LTM',
      'QLCL_TAB_LTM',
      'QLCL_TAB_VT',
    ]);
    expect(QUALITY_DOC_SCREENS.KHO.groups.map((g) => qlclTabDomainType(g.code))).toEqual(['QLCL_TAB_KHO']);
  });

  it('chỉ nút Lương thực / Muối lọc theo loại hàng; Vật tư và Kho không lọc', () => {
    expect(QUALITY_DOC_SCREENS.KTCL.groups.map((g) => g.goodsGroup)).toEqual(['LT', 'MUOI', undefined]);
    expect(QUALITY_DOC_SCREENS.KHO.groups.map((g) => g.goodsGroup)).toEqual([undefined]);
  });

  it('Thêm mới truyền nhóm hàng của nút đang chọn để form biết Lương thực hay Muối ngay từ đầu', () => {
    const [lt, muoi, vt] = QUALITY_DOC_SCREENS.KTCL.groups;
    expect(qualityAddQueryParams('PKTCL', lt, '/qlcl')).toEqual({
      docCode: 'PKTCL',
      direction: 'import',
      returnUrl: '/qlcl',
      entrySource: 'QUALITY',
      goodsGroup: 'LT',
    });
    expect(qualityAddQueryParams('PKTCL', muoi, '/qlcl')['goodsGroup']).toBe('MUOI');
    // Vật tư - thiết bị và Kho gửi mã nhóm của chính chúng (như lúc mở xem / sửa)
    expect(qualityAddQueryParams('PKTCL_VT', vt, '/qlcl')['goodsGroup']).toBe('VT');
    expect(qualityAddQueryParams('BBKTHK', QUALITY_DOC_SCREENS.KHO.groups[0], '/qlcl')['goodsGroup']).toBe('KHO');
    expect('goodsGroup' in qualityAddQueryParams('PKTCL', undefined, '/qlcl')).toBeFalse();
  });

  it('xếp tab theo VALUE (số), không theo CODE như API trả', () => {
    const tabs = toQualityDocTabs([
      { code: 'PKTCL', name: 'Phiếu kiểm tra chất lượng', value: '2' },
      { code: 'BBBGHSO', name: 'Biên bản bàn giao hồ sơ', value: '1' },
      { code: 'BBLM', name: 'Biên bản lấy mẫu', value: '10' },
    ]);
    expect(tabs.map((t) => t.docTypeCode)).toEqual(['BBBGHSO', 'PKTCL', 'BBLM']);
    expect(tabs[0].label).toBe('Biên bản bàn giao hồ sơ');
  });

  it('VALUE trống/không phải số xuống cuối; cùng thứ tự thì theo CODE; thiếu tên dùng CODE', () => {
    const tabs = toQualityDocTabs([
      { code: 'ZZ', name: null, value: null },
      { code: 'BB', name: 'B', value: 'abc' },
      { code: 'AA', name: 'A', value: '1' },
      { code: ' ', name: 'rỗng', value: '0' },
    ]);
    expect(tabs.map((t) => t.docTypeCode)).toEqual(['AA', 'BB', 'ZZ']);
    expect(tabs[2].label).toBe('ZZ');
  });

  it('chỉ Dự thảo sửa/xóa được — Từ chối, Chờ duyệt, Đã duyệt khóa', () => {
    expect(isQualityDocEditable('DuThao')).toBe(true);
    expect(isQualityDocEditable(null)).toBe(true);
    expect(isQualityDocEditable('TuChoi')).toBe(false);
    expect(isQualityDocEditable('ChoDuyet')).toBe(false);
    expect(isQualityDocEditable('DaDuyet')).toBe(false);
  });
});

describe('quality-doc-tabs — thanh lọc Loại kiểm tra (MD Tổng quan §1.1, §3.1)', () => {
  const tab = (docTypeCode: string): QualityDocTab => ({ docTypeCode, label: `Tab ${docTypeCode}` });
  /** `AP_DOMAIN QLCL_TAB_LTM` theo thứ tự VALUE 1..8. */
  const ltm = ['BBBGHSO', 'BBLM', 'BBBGM', 'PKTCL', 'BBNDK_CL', 'BBKTNK_CL', 'BBKTDK', 'PKNCL'].map(tab);
  const codes = (tabs: QualityDocTab[]): string[] => tabs.map((t) => t.docTypeCode);

  it('Lương thực, Muối và Vật tư - thiết bị có thanh lọc; màn Kiểm tra kho thì không', () => {
    expect(QUALITY_DOC_SCREENS.KTCL.groups.map((g) => !!g.inspectionFilter)).toEqual([true, true, true]);
    expect(QUALITY_DOC_SCREENS.KTCL.groups.map((g) => g.inspectionProfile ?? 'LTM')).toEqual(['LTM', 'LTM', 'VT']);
    expect(QUALITY_DOC_SCREENS.KHO.groups.map((g) => !!g.inspectionFilter)).toEqual([false]);
  });

  describe('dải tab theo Loại kiểm tra', () => {
    it('đúng thứ tự §3.1 cho 5 Loại kiểm tra', () => {
      expect(codes(qualityTabsForInspectionKind(ltm, '0'))).toEqual(['BBBGHSO', 'BBLM', 'BBBGM', 'PKTCL']);
      expect(codes(qualityTabsForInspectionKind(ltm, '1'))).toEqual([
        'BBNDK_CL',
        'BBKTNK_CL',
        'BBKTDK',
        'BBLM',
        'BBBGM',
        'PKNCL',
      ]);
      for (const kind of ['2', '3', '4']) {
        expect(codes(qualityTabsForInspectionKind(ltm, kind))).toEqual(['BBLM', 'BBBGM', 'PKNCL']);
      }
    });

    it('PKNCL: tab cuối của Sau khi nhập kho, tab thứ 3 của Định kỳ / Đột xuất / Trước khi xuất kho', () => {
      expect(codes(qualityTabsForInspectionKind(ltm, '1')).at(-1)).toBe('PKNCL');
      for (const kind of ['2', '3', '4']) {
        expect(codes(qualityTabsForInspectionKind(ltm, kind))[2]).toBe('PKNCL');
      }
    });

    it('Phiếu kiểm tra chất lượng (PKTCL) và Bàn giao hồ sơ chỉ thuộc Trước khi nhập kho', () => {
      for (const [kind, list] of Object.entries(QUALITY_LTM_TABS_BY_KIND)) {
        expect(list.includes('PKTCL')).toBe(kind === '0');
        expect(list.includes('BBBGHSO')).toBe(kind === '0');
      }
    });

    it('lấy nhãn từ tab AP_DOMAIN; tab AP_DOMAIN không khai (đã tắt) thì bỏ khỏi dải', () => {
      const withoutBbktdk = ltm.filter((t) => t.docTypeCode !== 'BBKTDK');
      expect(codes(qualityTabsForInspectionKind(withoutBbktdk, '1'))).toEqual([
        'BBNDK_CL',
        'BBKTNK_CL',
        'BBLM',
        'BBBGM',
        'PKNCL',
      ]);
      expect(qualityTabsForInspectionKind(ltm, '2')[0].label).toBe('Tab BBLM');
    });

    it('chưa chọn / mã lạ ⇒ không có tab nào', () => {
      expect(qualityTabsForInspectionKind(ltm, null)).toEqual([]);
      expect(qualityTabsForInspectionKind(ltm, undefined)).toEqual([]);
      expect(qualityTabsForInspectionKind(ltm, '')).toEqual([]);
      expect(qualityTabsForInspectionKind(ltm, '5')).toEqual([]);
      expect(qualityTabsForInspectionKind(ltm, 'toString')).toEqual([]);
    });
  });

  describe('Loại kiểm tra hợp lệ và danh sách chọn', () => {
    it('chỉ mã 0..4', () => {
      for (const kind of ['0', '1', '2', '3', '4']) {
        expect(isQualityInspectionKind(kind)).toBe(true);
      }
      for (const kind of ['5', '9', '', ' ', 'Q', null, undefined, 'constructor']) {
        expect(isQualityInspectionKind(kind)).toBe(false);
      }
    });

    it('AP_DOMAIN INSPECTION_KIND_LT: bỏ mã 5 (Sau khi xuất kho), nhãn lấy ở AP_DOMAIN, xếp theo mã', () => {
      const options = toQualityInspectionKinds([
        { code: '4', name: 'Trước khi xuất kho' },
        { code: '5', name: 'Sau khi xuất kho' },
        { code: '0', name: 'Trước khi nhập kho' },
        { code: '1', name: 'Sau khi nhập kho' },
        { code: '2', name: 'Định kỳ' },
        { code: '3', name: 'Đột xuất' },
      ]);

      expect(options.map((o) => o.value)).toEqual(['0', '1', '2', '3', '4']);
      expect(options.map((o) => o.label)).toEqual([
        'Trước khi nhập kho',
        'Sau khi nhập kho',
        'Định kỳ',
        'Đột xuất',
        'Trước khi xuất kho',
      ]);
    });

    it('AP_DOMAIN chỉ còn một số loại hiệu lực thì chỉ hiện các loại đó', () => {
      expect(toQualityInspectionKinds([{ code: '1', name: 'Sau khi nhập kho' }]).map((o) => o.value)).toEqual(['1']);
    });

    it('AP_DOMAIN trống / lỗi ⇒ vẫn đủ 5 loại với nhãn i18n dự phòng', () => {
      for (const rows of [[], null, undefined]) {
        const options = toQualityInspectionKinds(rows);
        expect(options.map((o) => o.value)).toEqual(['0', '1', '2', '3', '4']);
        expect(options.every((o) => !o.label && o.labelKey.startsWith('qualityDocTabs.inspection.kind.'))).toBeTrue();
      }
    });
  });

  describe('Quý', () => {
    it('quý theo tháng của ngày', () => {
      expect(currentQuarter(new Date(2026, 0, 1))).toBe(1);
      expect(currentQuarter(new Date(2026, 2, 31))).toBe(1);
      expect(currentQuarter(new Date(2026, 3, 1))).toBe(2);
      expect(currentQuarter(new Date(2026, 9, 22))).toBe(4);
      expect(currentQuarter(new Date(2026, 11, 31))).toBe(4);
    });

    it('tham số lktDk: Q1..Q4 (không phân biệt hoa/thường, nhận cả 1..4); sai / thiếu ⇒ quý hiện tại', () => {
      const now = new Date(2026, 9, 22);
      expect(parseQuarterParam('Q1', now)).toBe(1);
      expect(parseQuarterParam('q3', now)).toBe(3);
      expect(parseQuarterParam('2', now)).toBe(2);
      expect(parseQuarterParam('Q5', now)).toBe(4);
      expect(parseQuarterParam('Q0', now)).toBe(4);
      expect(parseQuarterParam('abc', now)).toBe(4);
      expect(parseQuarterParam(null, now)).toBe(4);
    });
  });

  describe('Ngày kiểm tra (Đột xuất): chỉ hôm nay / hôm qua', () => {
    const now = new Date(2026, 9, 22, 15, 30);

    it('ngày theo giờ máy, không lệch qua UTC', () => {
      expect(toIsoDate(new Date(2026, 0, 5, 0, 0, 1))).toBe('2026-01-05');
      expect(toIsoDate(new Date(2026, 11, 31, 23, 59, 59))).toBe('2026-12-31');
    });

    it('khoảng chọn: hôm qua → hôm nay', () => {
      const { min, max } = adHocDateRange(now);
      expect(toIsoDate(min)).toBe('2026-10-21');
      expect(toIsoDate(max)).toBe('2026-10-22');
      // Qua ranh giới tháng
      expect(toIsoDate(adHocDateRange(new Date(2026, 10, 1)).min)).toBe('2026-10-31');
    });

    it('parseIsoDate: chỉ nhận yyyy-MM-dd đúng ngày có thật', () => {
      expect(toIsoDate(parseIsoDate('2026-10-22') as Date)).toBe('2026-10-22');
      for (const bad of ['2026-02-30', '2026-13-01', '22/10/2026', '2026-1-1', '', null, undefined]) {
        expect(parseIsoDate(bad)).toBeNull();
      }
    });

    it('lktNgay: hôm nay / hôm qua được giữ; ngày khác, ngày tương lai hoặc sai ⇒ hôm nay', () => {
      expect(normalizeAdHocDate('2026-10-22', now)).toBe('2026-10-22');
      expect(normalizeAdHocDate('2026-10-21', now)).toBe('2026-10-21');
      expect(normalizeAdHocDate('2026-10-20', now)).toBe('2026-10-22');
      expect(normalizeAdHocDate('2026-10-23', now)).toBe('2026-10-22');
      expect(normalizeAdHocDate('xyz', now)).toBe('2026-10-22');
      expect(normalizeAdHocDate(null, now)).toBe('2026-10-22');
    });
  });

  describe('trạng thái thanh lọc', () => {
    const now = new Date(2026, 9, 22);
    const query = (params: Record<string, string>) => ({ get: (name: string) => params[name] ?? null });

    it('mặc định theo Loại: Định kỳ ⇒ quý hiện tại, Đột xuất ⇒ hôm nay, còn lại không có', () => {
      expect(defaultInspectionFilter(null, now)).toEqual({ kind: null, quarter: null, date: null });
      expect(defaultInspectionFilter('1', now)).toEqual({ kind: '1', quarter: null, date: null });
      expect(defaultInspectionFilter('2', now)).toEqual({ kind: '2', quarter: 4, date: null });
      expect(defaultInspectionFilter('3', now)).toEqual({ kind: '3', quarter: null, date: '2026-10-22' });
      expect(defaultInspectionFilter('7', now)).toEqual({ kind: null, quarter: null, date: null });
    });

    it('đọc từ URL lkt / lktDk / lktNgay; Loại kiểm tra lạ ⇒ chưa chọn', () => {
      expect(inspectionFilterFromQuery(query({}), now)).toEqual({ kind: null, quarter: null, date: null });
      expect(inspectionFilterFromQuery(query({ lkt: '2', lktDk: 'Q2' }), now)).toEqual({
        kind: '2',
        quarter: 2,
        date: null,
      });
      expect(inspectionFilterFromQuery(query({ lkt: '3', lktNgay: '2026-10-21' }), now)).toEqual({
        kind: '3',
        quarter: null,
        date: '2026-10-21',
      });
      expect(inspectionFilterFromQuery(query({ lkt: '3', lktNgay: '2026-09-01' }), now).date).toBe('2026-10-22');
      expect(inspectionFilterFromQuery(query({ lkt: '1', lktDk: 'Q3', lktNgay: '2026-10-21' }), now)).toEqual({
        kind: '1',
        quarter: null,
        date: null,
      });
      expect(inspectionFilterFromQuery(query({ lkt: '99' }), now).kind).toBeNull();
    });

    it('ghi ra URL: chỉ giữ tham số có nghĩa với Loại kiểm tra, còn lại null để xóa khỏi URL', () => {
      expect(inspectionFilterToQuery({ kind: null, quarter: null, date: null })).toEqual({
        lkt: null,
        lktDk: null,
        lktNgay: null,
      });
      expect(inspectionFilterToQuery({ kind: '2', quarter: 3, date: '2026-10-22' })).toEqual({
        lkt: '2',
        lktDk: 'Q3',
        lktNgay: null,
      });
      expect(inspectionFilterToQuery({ kind: '3', quarter: 3, date: '2026-10-22' })).toEqual({
        lkt: '3',
        lktDk: null,
        lktNgay: '2026-10-22',
      });
      expect(inspectionFilterToQuery({ kind: '4', quarter: 1, date: '2026-10-22' })).toEqual({
        lkt: '4',
        lktDk: null,
        lktNgay: null,
      });
    });
  });

  describe('điều kiện gửi BE', () => {
    it('Loại kiểm tra; Định kỳ thêm Quý; Đột xuất thêm Ngày kiểm tra', () => {
      expect(qualityInspectionSearchParams({ kind: '1', quarter: null, date: null }, 'PKNCL')).toEqual({
        inspectionKind: '1',
      });
      expect(qualityInspectionSearchParams({ kind: '2', quarter: 3, date: null }, 'PKNCL')).toEqual({
        inspectionKind: '2',
        inspectionPeriodNo: '3',
      });
      expect(qualityInspectionSearchParams({ kind: '3', quarter: null, date: '2026-10-22' }, 'PKNCL')).toEqual({
        inspectionKind: '3',
        inspectionDate: '2026-10-22',
      });
      expect(qualityInspectionSearchParams({ kind: '4', quarter: 2, date: '2026-10-22' }, 'PKNCL')).toEqual({
        inspectionKind: '4',
      });
    });

    it('không có thanh lọc (Vật tư, Kho) hoặc chưa chọn Loại kiểm tra ⇒ không lọc', () => {
      expect(qualityInspectionSearchParams(null, 'PKNCL')).toEqual({});
      expect(qualityInspectionSearchParams({ kind: null, quarter: null, date: null }, 'PKNCL')).toEqual({});
      expect(qualityInspectionSearchParams({ kind: '9', quarter: null, date: null }, 'PKNCL')).toEqual({});
    });

    it('Biên bản kiểm tra độ kín lô hàng không lọc theo Loại kiểm tra', () => {
      expect(qualityInspectionSearchParams({ kind: '1', quarter: null, date: null }, 'BBKTDK')).toEqual({});
    });
  });

  describe('ẩn bản Đã hủy (MD Tổng quan §1.3)', () => {
    it('Kiểm tra chất lượng: mọi tab loại trừ Đã hủy', () => {
      for (const code of ['BBBGHSO', 'PKNCL', 'BBKTKT']) {
        expect(qualityExcludedApprovalStatuses(QUALITY_DOC_SCREENS.KTCL, code)).toEqual(['DaHuy']);
      }
    });

    it('Quy trình kiểm tra kho: chỉ Biên bản bàn giao kho ẩn Đã hủy, Biên bản nghiệm thu bảo quản vẫn hiện', () => {
      expect(qualityExcludedApprovalStatuses(QUALITY_DOC_SCREENS.KHO, 'BBBGK')).toEqual(['DaHuy']);
      expect(qualityExcludedApprovalStatuses(QUALITY_DOC_SCREENS.KHO, 'BBNTBQ')).toEqual([]);
    });

    it('màn không khai gì thì không loại', () => {
      expect(qualityExcludedApprovalStatuses({}, 'PKNCL')).toEqual([]);
    });
  });

  describe('Thêm mới mang Loại kiểm tra', () => {
    const [lt] = QUALITY_DOC_SCREENS.KTCL.groups;

    it('Loại kiểm tra → inspectionKind; Định kỳ kèm Quý; Đột xuất kèm Ngày', () => {
      expect(qualityAddQueryParams('PKNCL', lt, '/qlcl', { kind: '1', quarter: null, date: null })).toEqual({
        docCode: 'PKNCL',
        direction: 'import',
        returnUrl: '/qlcl',
        entrySource: 'QUALITY',
        goodsGroup: 'LT',
        inspectionKind: '1',
      });
      expect(
        qualityAddQueryParams('PKNCL', lt, '/qlcl', { kind: '2', quarter: 3, date: null })['inspectionPeriodNo'],
      ).toBe('3');
      expect(
        qualityAddQueryParams('PKNCL', lt, '/qlcl', { kind: '3', quarter: null, date: '2026-10-22' })['inspectionDate'],
      ).toBe('2026-10-22');
    });

    it('Quý / Ngày không đi kèm Loại kiểm tra khác; không có thanh lọc thì không có khóa nào', () => {
      const params = qualityAddQueryParams('PKNCL', lt, '/qlcl', { kind: '4', quarter: 3, date: '2026-10-22' });
      expect('inspectionPeriodNo' in params).toBeFalse();
      expect('inspectionDate' in params).toBeFalse();
      const none = qualityAddQueryParams('PKTCL_VT', undefined, '/qlcl', null);
      expect('inspectionKind' in none).toBeFalse();
    });
  });

  describe('placeholder ô tìm nhanh', () => {
    it('Bàn giao hồ sơ: theo số biên bản; Phiếu kiểm nghiệm: theo số phiếu; tab khác giữ câu chung', () => {
      expect(qualityQuickPlaceholderKey('BBBGHSO')).toBe('qualityDocTabs.quickPlaceholderDoc');
      expect(qualityQuickPlaceholderKey('PKNCL')).toBe('qualityDocTabs.quickPlaceholderVoucher');
      expect(qualityQuickPlaceholderKey('BBBGK')).toBe('qualityDocTabs.quickPlaceholder');
      expect(qualityQuickPlaceholderKey(null)).toBe('qualityDocTabs.quickPlaceholder');
      expect(qualityQuickPlaceholderKey('constructor')).toBe('qualityDocTabs.quickPlaceholder');
    });
  });
});

describe('quality-doc-tabs — Loại kiểm tra Vật tư - thiết bị (MD Tổng quan §1.1, §3.2)', () => {
  const tab = (docTypeCode: string): QualityDocTab => ({ docTypeCode, label: `Tab ${docTypeCode}` });
  /** `AP_DOMAIN QLCL_TAB_VT` thật (VALUE 1..7) — KQNT, PKTCL_VT đã tắt nên không có. */
  const vt = ['BBKTKT', 'BBKTSL', 'BBKTNQ', 'BBLDVH', 'BBLM_VT', 'BBBGM_VT', 'BBTGN_VT', 'BBKTCTCL'].map(tab);
  const codes = (tabs: QualityDocTab[]): string[] => tabs.map((t) => t.docTypeCode);

  it('5 Loại kiểm tra của Vật tư theo thứ tự MD: Trước nhập · Sau nhập tạm · Định kỳ · Đột xuất · Trước xuất', () => {
    const rows = ['0', '2', '3', '4', '6', '7'].map((code) => ({ code, name: `Loại ${code}` }));

    expect(toQualityInspectionKinds(rows, 'VT').map((k) => k.value)).toEqual(['0', '6', '2', '3', '4']);
    // AP_DOMAIN trống ⇒ vẫn đủ 5 loại với nhãn i18n dự phòng (kể cả mã 6)
    expect(toQualityInspectionKinds([], 'VT').map((k) => k.labelKey)).toEqual([
      'qualityDocTabs.inspection.kind.0',
      'qualityDocTabs.inspection.kind.6',
      'qualityDocTabs.inspection.kind.2',
      'qualityDocTabs.inspection.kind.3',
      'qualityDocTabs.inspection.kind.4',
    ]);
  });

  it('mã Loại kiểm tra hợp lệ theo bộ: Vật tư có 6 mà không có 1, 7; Lương thực, Muối có 1 mà không có 6', () => {
    for (const kind of ['0', '2', '3', '4', '6']) {
      expect(isQualityInspectionKind(kind, 'VT')).toBeTrue();
    }
    for (const kind of ['1', '5', '7', '', null, undefined]) {
      expect(isQualityInspectionKind(kind, 'VT')).toBeFalse();
    }
    expect(isQualityInspectionKind('6')).toBeFalse();
    expect(isQualityInspectionKind('1')).toBeTrue();
  });

  describe('dải tab theo Loại kiểm tra', () => {
    it('đúng thứ tự §3.2; Biên bản kiểm tra số lượng hàng hóa (BBKTSL) ngay sau BBKTKT', () => {
      expect(codes(qualityTabsForInspectionKind(vt, '0', 'VT'))).toEqual([
        'BBKTKT',
        'BBKTSL',
        'BBLM_VT',
        'BBBGM_VT',
        'BBKTNQ',
        'BBLDVH',
      ]);
      // AP_DOMAIN chưa có tab BBKTSL (DB cũ) ⇒ dải tab như trước, không lỗi
      expect(codes(qualityTabsForInspectionKind(vt.filter((t) => t.docTypeCode !== 'BBKTSL'), '0', 'VT'))).toEqual([
        'BBKTKT',
        'BBLM_VT',
        'BBBGM_VT',
        'BBKTNQ',
        'BBLDVH',
      ]);
      expect(codes(qualityTabsForInspectionKind(vt, '6', 'VT'))).toEqual(['BBTGN_VT', 'BBKTCTCL']);
      for (const kind of ['2', '3', '4']) {
        expect(codes(qualityTabsForInspectionKind(vt, kind, 'VT'))).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
      }
    });

    it('chưa chọn, mã của Lương thực (1) hoặc mã lạ (7) ⇒ không tab', () => {
      for (const kind of [null, undefined, '', '1', '5', '7', '9']) {
        expect(qualityTabsForInspectionKind(vt, kind, 'VT')).toEqual([]);
      }
    });

    it('tab khai trong bảng mà AP_DOMAIN không có thì bỏ', () => {
      expect(codes(qualityTabsForInspectionKind(vt.filter((t) => t.docTypeCode !== 'BBBGM_VT'), '2', 'VT'))).toEqual([
        'BBLM_VT',
        'BBKTNQ',
        'BBLDVH',
      ]);
    });

    it('bảng tab Vật tư không có tab của Lương thực, Muối', () => {
      const all = Object.values(QUALITY_VT_TABS_BY_KIND).flat();
      expect(all.some((code) => ['BBLM', 'BBBGM', 'PKNCL', 'PKTCL'].includes(code))).toBeFalse();
    });
  });

  describe('Quý / Ngày kiểm tra', () => {
    const now = new Date(2026, 9, 27);

    it('Vật tư: Định kỳ không có mặc định (phải chọn Mốc), Đột xuất không có Ngày kiểm tra', () => {
      expect(defaultInspectionFilter('2', now, 'VT')).toEqual({ kind: '2', quarter: null, date: null });
      expect(defaultInspectionFilter('3', now, 'VT')).toEqual({ kind: '3', quarter: null, date: null });
      expect(defaultInspectionFilter('2', now)).toEqual({ kind: '2', quarter: 4, date: null });
    });

    it('Mốc định kỳ trên URL (lktDk=1..3), Quý (Q3) hay mã lạ ⇒ chưa chọn; ghi lại URL dạng số', () => {
      const query = (lktDk: string | null) => ({
        get: (name: string) => ({ lkt: '2', lktDk, lktNgay: '2026-10-27' })[name as 'lkt' | 'lktDk' | 'lktNgay'] ?? null,
      });
      expect(inspectionFilterFromQuery(query('2'), now, 'VT')).toEqual({ kind: '2', quarter: 2, date: null });
      for (const bad of ['Q3', '0', '4', 'x', null]) {
        expect(inspectionFilterFromQuery(query(bad), now, 'VT')).toEqual({ kind: '2', quarter: null, date: null });
      }
      expect(inspectionFilterToQuery({ kind: '2', quarter: 3, date: null }, 'VT')).toEqual({ lkt: '2', lktDk: '3', lktNgay: null });
      expect(inspectionFilterToQuery({ kind: '2', quarter: 3, date: null })).toEqual({ lkt: '2', lktDk: 'Q3', lktNgay: null });
      expect(inspectionFilterToQuery({ kind: '4', quarter: null, date: null }, 'VT')).toEqual({ lkt: '4', lktDk: null, lktNgay: null });
    });

    it('cần Mốc: chỉ Vật tư chọn Định kỳ mà chưa có mốc', () => {
      expect(needsInspectionPeriod({ kind: '2', quarter: null, date: null }, 'VT')).toBeTrue();
      expect(needsInspectionPeriod({ kind: '2', quarter: 1, date: null }, 'VT')).toBeFalse();
      expect(needsInspectionPeriod({ kind: '3', quarter: null, date: null }, 'VT')).toBeFalse();
      expect(needsInspectionPeriod({ kind: '2', quarter: null, date: null }, 'LTM')).toBeFalse();
    });

    it('nhãn Mốc: đủ 3 mốc theo thứ tự MD; AP_DOMAIN thiếu mốc nào thì bỏ mốc đó', () => {
      expect(toQualityMilestones([]).map((m) => m.value)).toEqual([1, 2, 3]);
      expect(toQualityMilestones([]).map((m) => m.labelKey)).toEqual([
        'qualityDocTabs.inspection.milestone.1',
        'qualityDocTabs.inspection.milestone.2',
        'qualityDocTabs.inspection.milestone.3',
      ]);
      const rows = [{ code: '3', name: 'C' }, { code: '1', name: 'A' }];
      expect(toQualityMilestones(rows).map((m) => [m.value, m.label])).toEqual([[1, 'A'], [3, 'C']]);
    });

    it('Loại kiểm tra 6 giữ được trên URL của Vật tư nhưng bị bỏ ở Lương thực, Muối', () => {
      expect(inspectionFilterToQuery({ kind: '6', quarter: null, date: null }, 'VT')['lkt']).toBe('6');
      expect(inspectionFilterToQuery({ kind: '6', quarter: null, date: null })['lkt']).toBeNull();
      expect(inspectionFilterFromQuery({ get: (n: string) => (n === 'lkt' ? '6' : null) }, now).kind).toBeNull();
    });

    it('đổi nhóm: loại không thuộc bộ mới ⇒ chưa chọn; thuộc cả hai bộ ⇒ giữ, Quý / Ngày theo bộ mới', () => {
      const ltFiltered = { kind: '1', quarter: null, date: null };
      expect(inspectionFilterForProfile(ltFiltered, 'VT', now)).toEqual({ kind: null, quarter: null, date: null });
      expect(inspectionFilterForProfile({ kind: '6', quarter: null, date: null }, 'LTM', now)).toEqual({ kind: null, quarter: null, date: null });
      expect(inspectionFilterForProfile({ kind: '2', quarter: 3, date: null }, 'VT', now)).toEqual({ kind: '2', quarter: null, date: null });
      expect(inspectionFilterForProfile({ kind: '2', quarter: 2, date: null }, 'LTM', now)).toEqual({ kind: '2', quarter: 4, date: null });
      expect(inspectionFilterForProfile({ kind: '4', quarter: null, date: null }, 'VT', now).kind).toBe('4');
    });
  });

  describe('điều kiện lọc gửi BE', () => {
    it('gửi Loại kiểm tra; Biên bản đối chiếu các chỉ tiêu chất lượng không lọc theo Loại', () => {
      const filter = { kind: '6', quarter: null, date: null };

      expect(qualityInspectionSearchParams(filter, 'BBTGN_VT', 'VT')).toEqual({ inspectionKind: '6' });
      expect(qualityInspectionSearchParams(filter, 'BBKTCTCL', 'VT')).toEqual({});
    });

    it('Định kỳ Vật tư gửi thêm Mốc (inspectionPeriodNo), Đột xuất không gửi ngày', () => {
      expect(qualityInspectionSearchParams({ kind: '2', quarter: 2, date: null }, 'BBLM_VT', 'VT')).toEqual({
        inspectionKind: '2',
        inspectionPeriodNo: '2',
      });
      expect(qualityInspectionSearchParams({ kind: '3', quarter: null, date: null }, 'BBLM_VT', 'VT')).toEqual({ inspectionKind: '3' });
    });

    it('chưa chọn hoặc mã của Lương thực (1) ⇒ không điều kiện', () => {
      expect(qualityInspectionSearchParams({ kind: null, quarter: null, date: null }, 'BBLM_VT', 'VT')).toEqual({});
      expect(qualityInspectionSearchParams({ kind: '1', quarter: null, date: null }, 'BBLM_VT', 'VT')).toEqual({});
    });
  });

  it('Thêm mới từ Vật tư mang Loại kiểm tra để form điền sẵn và khóa', () => {
    const params = qualityAddQueryParams('BBLM_VT', { code: 'VT' }, '/qlcl', { kind: '6', quarter: null, date: null });

    expect(params['inspectionKind']).toBe('6');
    expect(params['goodsGroup']).toBe('VT');
    expect('inspectionPeriodNo' in params).toBeFalse();
    expect('inspectionDate' in params).toBeFalse();
  });
});

describe('quality-doc-tabs — gợi ý ô tìm nhanh theo md', () => {
  it('Biên bản lấy mẫu Lương thực, Muối và 7 biên bản Vật tư - thiết bị: "Tìm theo số biên bản, tên hàng"', () => {
    expect(qualityQuickPlaceholderKey('PKTCL')).toBe('qualityDocTabs.quickPlaceholderVoucher');
    for (const code of ['BBBGHSO', 'BBLM', 'BBKTKT', 'BBKTSL', 'BBKTNQ', 'BBLDVH', 'BBLM_VT', 'BBBGM_VT', 'BBTGN_VT', 'BBKTCTCL']) {
      expect(qualityQuickPlaceholderKey(code)).toBe('qualityDocTabs.quickPlaceholderDoc');
    }
  });
});
