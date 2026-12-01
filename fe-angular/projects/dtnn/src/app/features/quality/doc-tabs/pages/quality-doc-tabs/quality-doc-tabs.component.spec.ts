import { ChangeDetectorRef } from '@angular/core';
import { fakeAsync, TestBed, tick } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { DocTypeConfigChangeService } from '@features/category/doc-type/services/doc-type-config-change.service';
import type { DocHeaderSearchParams } from '@features/document-dynamic/dto/document-dynamic.dto';
import { DocumentListActionsService } from '@features/document-dynamic/services/document-list-actions.service';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { TranslateService } from '@ngx-translate/core';
import { EMPTY, of } from 'rxjs';
import {
  currentQuarter,
  type QualityDocTab,
  toIsoDate,
  toQualityInspectionKinds,
  toQualityMilestones,
} from '../../quality-doc-tabs.const';
import { QualityDocTabsService } from '../../services/quality-doc-tabs.service';
import { QualityDocTabsComponent } from './quality-doc-tabs.component';

/**
 * Thanh lọc Loại kiểm tra / Quý / Ngày kiểm tra + dải tab theo Loại kiểm tra của màn Kiểm tra chất lượng
 * (MD Tổng quan §1.1, §3.1) và việc ẩn bản Đã hủy (§1.3). Kiểm tra lớp component (không vẽ template): dựng bằng
 * `TestBed.inject`, nạp bằng stub dịch vụ rồi xem trạng thái + điều kiện gửi BE.
 */
describe('QualityDocTabsComponent — thanh lọc Loại kiểm tra', () => {
  const tab = (docTypeCode: string): QualityDocTab => ({ docTypeCode, label: docTypeCode });
  /** `AP_DOMAIN QLCL_TAB_LTM` thật (VALUE 1..8) — BBTLDKT đã tắt nên không có. */
  const LTM_TABS = ['BBBGHSO', 'BBLM', 'BBBGM', 'PKTCL', 'BBNDK_CL', 'BBKTNK_CL', 'BBKTDK', 'PKNCL'].map(tab);
  /** `AP_DOMAIN QLCL_TAB_VT` thật (VALUE 1..7). */
  const VT_TABS = ['BBKTKT', 'BBKTNQ', 'BBLDVH', 'BBLM_VT', 'BBBGM_VT', 'BBTGN_VT', 'BBKTCTCL'].map(tab);
  const KHO_TABS = ['BBBGK', 'BBNTBQ'].map(tab);

  let router: jasmine.SpyObj<Router>;
  let documents: jasmine.SpyObj<DocumentDynamicService>;
  let tabsService: jasmine.SpyObj<QualityDocTabsService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;
  let searchCallsBefore = 0;
  const now = new Date();

  function setup(query: Record<string, string> = {}, screen: 'KTCL' | 'KHO' = 'KTCL', docType: any = { fields: [], listCols: [] }): QualityDocTabsComponent {
    // Một ca có thể dựng nhiều lần (so sánh các URL khác nhau) nên luôn bắt đầu từ module test sạch.
    TestBed.resetTestingModule();
    router = jasmine.createSpyObj<Router>('Router', ['navigate'], { url: '/quality/inspection' });
    router.navigate.and.resolveTo(true);
    documents = jasmine.createSpyObj<DocumentDynamicService>('DocumentDynamicService', [
      'searchDocuments',
      'getRefLinks',
      'getRemoteFieldOptions',
      'deleteDocument',
    ]);
    documents.deleteDocument.and.returnValue(of(undefined));
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(undefined) as never);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success']);
    documents.searchDocuments.and.returnValue(of({ content: [], totalElements: 0 }) as never);
    documents.getRefLinks.and.returnValue(of([]));
    documents.getRemoteFieldOptions.and.returnValue(of([]));
    tabsService = jasmine.createSpyObj<QualityDocTabsService>('QualityDocTabsService', [
      'tabs',
      'inspectionKinds',
      'inspectionMilestones',
    ]);
    tabsService.inspectionMilestones.and.returnValue(of(toQualityMilestones([])));
    tabsService.tabs.and.callFake((group: string) =>
      of(group === 'LTM' ? LTM_TABS : group === 'VT' ? VT_TABS : KHO_TABS),
    );
    tabsService.inspectionKinds.and.callFake((profile = 'LTM') => of(toQualityInspectionKinds([], profile)));

    TestBed.configureTestingModule({
      providers: [
        QualityDocTabsComponent,
        { provide: ActivatedRoute, useValue: { snapshot: { data: { screen }, queryParamMap: convertToParamMap(query) } } },
        { provide: Router, useValue: router },
        { provide: QualityDocTabsService, useValue: tabsService },
        { provide: DocumentDynamicService, useValue: documents },
        { provide: DocumentListActionsService, useValue: {} },
        {
          provide: DocTypeService,
          useValue: { getDocTypeByCode: () => of(docType as DocType) },
        },
        { provide: DocTypeConfigChangeService, useValue: { changes$: EMPTY } },
        { provide: ApDomainService, useValue: { getByTypeActive: () => of([]) } },
        { provide: ChangeDetectorRef, useValue: { markForCheck: () => undefined } },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    const component = TestBed.inject(QualityDocTabsComponent);
    component.ngOnInit();
    return component;
  }

  const codes = (c: QualityDocTabsComponent): string[] => c.tabs().map((t) => t.docTypeCode);
  const lastSearch = (): DocHeaderSearchParams =>
    documents.searchDocuments.calls.mostRecent().args[0] as DocHeaderSearchParams;
  const lastQuery = (): Record<string, unknown> =>
    (router.navigate.calls.mostRecent().args[1] as { queryParams: Record<string, unknown> }).queryParams;

  it('quay lại giữ lọc nâng cao, trang, số dòng và sắp xếp ngay trong request đầu tiên', () => {
    const c = setup({ lkt: '0', tab: 'BBBGHSO', p: '2', ps: '20', sf: 'docNo', sd: 'ASC',
      af: JSON.stringify({ f_SUPPLIER_NAME: 'kinh bac', f_APPROVAL_STATUS: 'DaDuyet' }) }, 'KTCL', {
      fields: [], listCols: [
        { fieldKey: 'SUPPLIER_NAME', label: 'Nhà cung cấp', inAdvFilter: 1, filterOp: 'LIKE', status: 1 },
        { fieldKey: 'APPROVAL_STATUS', label: 'Trạng thái', inAdvFilter: 1, filterOp: 'EQ', status: 1 },
      ],
    });
    expect(documents.searchDocuments).toHaveBeenCalledTimes(1);
    expect(c.filterForm.getRawValue()).toEqual({ f_SUPPLIER_NAME: 'kinh bac', f_APPROVAL_STATUS: 'DaDuyet' });
    expect(lastSearch()).toEqual(jasmine.objectContaining({ page: 2, pageSize: 20, sortField: 'docNo', sortDirection: 'ASC' }));
    expect(lastSearch().fieldFilters).toHaveSize(2);
    c.handleResetFilter();
    expect(lastQuery()['af']).toBeNull();
  });

  describe('chưa chọn Loại kiểm tra', () => {
    it('ẩn dải tab + danh sách, bật cảnh báo, không gọi tải danh sách', () => {
      const c = setup();

      expect(c.inspectionEnabled()).toBeTrue();
      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
      expect(c.activeTab()).toBeNull();
      expect(documents.searchDocuments).not.toHaveBeenCalled();
      // AP_DOMAIN có tab nhưng chưa chọn Loại kiểm tra: không được báo "chưa khai tab"
      expect(c.missingDomainType()).toBeNull();
    });

    it('Loại kiểm tra lạ trên URL coi như chưa chọn', () => {
      const c = setup({ lkt: '9' });

      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
    });

    it('Loại kiểm tra 5 (Sau khi xuất kho) không thuộc Lương thực, Muối nên coi như chưa chọn', () => {
      expect(setup({ lkt: '5' }).needsInspectionKind()).toBeTrue();
    });
  });

  describe('dải tab theo Loại kiểm tra (MD Tổng quan §3.1)', () => {
    it('Trước khi nhập kho: BBBGHSO · BBLM · BBBGM · PKTCL, tab đầu được chọn', () => {
      const c = setup({ lkt: '0' });

      expect(codes(c)).toEqual(['BBBGHSO', 'BBLM', 'BBBGM', 'PKTCL']);
      expect(c.activeTab()).toBe('BBBGHSO');
      expect(c.needsInspectionKind()).toBeFalse();
    });

    it('Sau khi nhập kho: 6 tab, PKNCL là tab cuối', () => {
      const c = setup({ lkt: '1' });

      expect(codes(c)).toEqual(['BBNDK_CL', 'BBKTNK_CL', 'BBKTDK', 'BBLM', 'BBBGM', 'PKNCL']);
    });

    for (const kind of ['2', '3', '4']) {
      it(`Loại kiểm tra ${kind}: chỉ 3 tab BBLM · BBBGM · PKNCL, PKNCL thứ 3`, () => {
        expect(codes(setup({ lkt: kind }))).toEqual(['BBLM', 'BBBGM', 'PKNCL']);
      });
    }

    it('mở tab đặt sẵn trên URL nếu tab đó thuộc dải của Loại kiểm tra; không thuộc thì về tab đầu', () => {
      expect(setup({ lkt: '1', tab: 'PKNCL' }).activeTab()).toBe('PKNCL');
      expect(setup({ lkt: '2', tab: 'BBBGHSO' }).activeTab()).toBe('BBLM');
    });

    it('đổi Loại kiểm tra: dải tab đổi theo, tab đầu của loại mới được chọn và danh sách tải lại', () => {
      const c = setup({ lkt: '0' });
      documents.searchDocuments.calls.reset();

      c.inspectionForm.controls.kind.setValue('1');

      expect(codes(c)).toEqual(['BBNDK_CL', 'BBKTNK_CL', 'BBKTDK', 'BBLM', 'BBBGM', 'PKNCL']);
      expect(c.activeTab()).toBe('BBNDK_CL');
      expect(documents.searchDocuments).toHaveBeenCalledTimes(1);
      expect(lastSearch().docTypeCode).toBe('BBNDK_CL');
      expect(lastSearch().inspectionKind).toBe('1');
    });

    it('bỏ chọn Loại kiểm tra (-- Chọn loại kiểm tra --): lại ẩn dải tab + danh sách', () => {
      const c = setup({ lkt: '1' });

      c.inspectionForm.controls.kind.setValue(null);

      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
      expect(c.activeTab()).toBeNull();
      expect(lastQuery()['lkt']).toBeNull();
    });

    it('đổi từ Định kỳ sang Đột xuất (cùng tab đầu BBLM): giữ tab, tải lại danh sách theo ngày', () => {
      const c = setup({ lkt: '2' });
      documents.searchDocuments.calls.reset();

      c.inspectionForm.controls.kind.setValue('3');

      expect(c.activeTab()).toBe('BBLM');
      expect(documents.searchDocuments).toHaveBeenCalledTimes(1);
      expect(lastSearch().inspectionKind).toBe('3');
      expect(lastSearch().inspectionPeriodNo).toBeUndefined();
      expect(lastSearch().inspectionDate).toBe(toIsoDate(now));
    });
  });

  describe('điều kiện lọc gửi BE', () => {
    it('Sau khi nhập kho: inspectionKind + goodsGroup LT, loại trừ Đã hủy, không gửi Quý/Ngày', () => {
      setup({ lkt: '1' });

      expect(lastSearch()).toEqual(
        jasmine.objectContaining({
          direction: 'IMPORT',
          docTypeCode: 'BBNDK_CL',
          goodsGroup: 'LT',
          inspectionKind: '1',
          excludeApprovalStatuses: ['DaHuy'],
        }),
      );
      expect(lastSearch().inspectionPeriodNo).toBeUndefined();
      expect(lastSearch().inspectionDate).toBeUndefined();
    });

    it('Định kỳ: Quý mặc định là quý hiện tại; đổi Quý chỉ tải lại danh sách, giữ tab', () => {
      const c = setup({ lkt: '2' });
      expect(c.inspection().quarter).toBe(currentQuarter(now));
      expect(c.inspectionForm.controls.quarter.value).toBe(currentQuarter(now));
      expect(lastSearch().inspectionPeriodNo).toBe(String(currentQuarter(now)));

      documents.searchDocuments.calls.reset();
      const other = currentQuarter(now) === 4 ? 1 : currentQuarter(now) + 1;
      c.inspectionForm.controls.quarter.setValue(other);

      expect(c.activeTab()).toBe('BBLM');
      expect(documents.searchDocuments).toHaveBeenCalledTimes(1);
      expect(lastSearch().inspectionPeriodNo).toBe(String(other));
      expect(lastQuery()['lktDk']).toBe(`Q${other}`);
    });

    it('Định kỳ: quý trên URL (Q3) được dùng', () => {
      const c = setup({ lkt: '2', lktDk: 'Q3' });

      expect(c.inspection().quarter).toBe(3);
      expect(lastSearch().inspectionPeriodNo).toBe('3');
    });

    it('Đột xuất: ngày mặc định hôm nay; ngày trên URL ngoài hôm nay/hôm qua bị đưa về hôm nay', () => {
      const today = toIsoDate(now);
      expect(setup({ lkt: '3' }).inspection().date).toBe(today);
      expect(lastSearch().inspectionDate).toBe(today);
      expect(setup({ lkt: '3', lktNgay: '2020-01-01' }).inspection().date).toBe(today);
      expect(setup({ lkt: '3', lktNgay: 'abc' }).inspection().date).toBe(today);
    });

    it('Đột xuất: hôm qua được giữ; chọn ngày ngoài khoảng ở ô ngày thì đưa về hôm nay', () => {
      const yesterday = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1);
      const c = setup({ lkt: '3', lktNgay: toIsoDate(yesterday) });
      expect(c.inspection().date).toBe(toIsoDate(yesterday));
      expect(lastSearch().inspectionDate).toBe(toIsoDate(yesterday));

      c.inspectionForm.controls.date.setValue(new Date(2020, 0, 1));

      expect(c.inspection().date).toBe(toIsoDate(now));
      expect(lastSearch().inspectionDate).toBe(toIsoDate(now));
    });

    it('Quý và Ngày không có nghĩa ở Loại kiểm tra khác: không gửi, không giữ trên URL', () => {
      const c = setup({ lkt: '4', lktDk: 'Q2', lktNgay: '2026-10-22' });

      expect(lastSearch().inspectionKind).toBe('4');
      expect(lastSearch().inspectionPeriodNo).toBeUndefined();
      expect(lastSearch().inspectionDate).toBeUndefined();
      expect(c.inspection().quarter).toBeNull();
      expect(lastQuery()['lktDk']).toBeNull();
      expect(lastQuery()['lktNgay']).toBeNull();
    });

    it('tab Biên bản kiểm tra độ kín lô hàng không lọc theo Loại kiểm tra (form không có ô này)', () => {
      const c = setup({ lkt: '1' });

      c.selectTab('BBKTDK');

      expect(lastSearch().docTypeCode).toBe('BBKTDK');
      expect(lastSearch().inspectionKind).toBeUndefined();
      expect(lastSearch().goodsGroup).toBe('LT');
      expect(lastSearch().excludeApprovalStatuses).toEqual(['DaHuy']);
    });

    it('xuất danh sách dùng cùng điều kiện với danh sách (cùng hàm dựng điều kiện)', () => {
      const c = setup({ lkt: '2', lktDk: 'Q4' });
      const listParams = lastSearch();
      const exportList = jasmine.createSpy('exportList').and.returnValue(of(true));
      (TestBed.inject(DocumentListActionsService) as unknown as { exportList: unknown }).exportList = exportList;

      c.handleExport();

      expect(exportList).toHaveBeenCalledTimes(1);
      const exported = exportList.calls.mostRecent().args[0] as DocHeaderSearchParams;
      expect(exported.inspectionKind).toBe(listParams.inspectionKind);
      expect(exported.inspectionPeriodNo).toBe(listParams.inspectionPeriodNo);
      expect(exported.excludeApprovalStatuses).toEqual(listParams.excludeApprovalStatuses);
    });
  });

  describe('nút Loại hàng', () => {
    it('Lương thực → Muối: giữ Loại kiểm tra, gửi goodsGroup MUOI, tab đầu của Loại đó', () => {
      const c = setup({ lkt: '1' });

      c.selectGroup('MUOI');

      expect(c.inspection().kind).toBe('1');
      expect(c.activeTab()).toBe('BBNDK_CL');
      expect(lastSearch().goodsGroup).toBe('MUOI');
      expect(lastSearch().inspectionKind).toBe('1');
      expect(lastQuery()['lkt']).toBe('1');
    });

    it('Lương thực → Vật tư: Loại kiểm tra chỉ có ở Lương thực (Sau khi nhập kho) ⇒ chưa chọn, ẩn tab + danh sách', () => {
      const c = setup({ lkt: '1' });
      searchCallsBefore = documents.searchDocuments.calls.count();

      c.selectGroup('VT');

      expect(c.inspectionEnabled()).toBeTrue();
      expect(c.inspection().kind).toBeNull();
      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
      expect(c.activeTab()).toBeNull();
      expect(documents.searchDocuments.calls.count()).toBe(searchCallsBefore);
      expect(lastQuery()['lkt']).toBeNull();
    });

    it('Lương thực → Vật tư: Loại kiểm tra có ở cả hai (Trước khi xuất kho) ⇒ giữ, tab theo §3.2, không gửi goodsGroup', () => {
      const c = setup({ lkt: '4' });

      c.selectGroup('VT');

      expect(c.inspection().kind).toBe('4');
      expect(codes(c)).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
      expect(c.activeTab()).toBe('BBLM_VT');
      expect(lastSearch().inspectionKind).toBe('4');
      expect(lastSearch().goodsGroup).toBeUndefined();
      expect(lastQuery()['lkt']).toBe('4');
    });

    it('Vật tư → Lương thực: Sau khi nhập tạm (chỉ có ở Vật tư) ⇒ chưa chọn', () => {
      const c = setup({ group: 'VT', lkt: '6' });

      c.selectGroup('LT');

      expect(c.inspection().kind).toBeNull();
      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
      expect(lastQuery()['lkt']).toBeNull();
    });

    it('Vật tư → Lương thực: Định kỳ giữ, Quý về quý hiện tại', () => {
      const c = setup({ group: 'VT', lkt: '2' });

      c.selectGroup('LT');

      expect(c.inspection()).toEqual({ kind: '2', quarter: currentQuarter(now), date: null });
      expect(c.showPeriod()).toBeTrue();
      expect(c.isMilestonePeriod()).toBeFalse();
    });

    it('Vật tư - thiết bị cũng không hiện bản Đã hủy (MD Tổng quan §1.3)', () => {
      setup({ lkt: '0' }).selectGroup('VT');

      expect(lastSearch().excludeApprovalStatuses).toEqual(['DaHuy']);
    });
  });

  describe('Vật tư - thiết bị (MD Tổng quan §1.1, §3.2)', () => {
    it('chưa chọn Loại kiểm tra: ẩn dải tab + danh sách, bật cảnh báo, không gọi tải danh sách', () => {
      const c = setup({ group: 'VT' });

      expect(c.inspectionEnabled()).toBeTrue();
      expect(c.needsInspectionKind()).toBeTrue();
      expect(c.tabs()).toEqual([]);
      expect(c.activeTab()).toBeNull();
      expect(documents.searchDocuments).not.toHaveBeenCalled();
      expect(c.missingDomainType()).toBeNull();
    });

    it('5 lựa chọn Loại kiểm tra theo thứ tự MD (Sau khi nhập tạm đứng thứ 2)', () => {
      const c = setup({ group: 'VT' });

      expect(c.inspectionKindOptions().map((o) => o.value)).toEqual(['0', '6', '2', '3', '4']);
    });

    it('Loại kiểm tra của Lương thực (1, 5) hoặc mã 7 trên URL coi như chưa chọn', () => {
      for (const lkt of ['1', '5', '7', '9']) {
        expect(setup({ group: 'VT', lkt }).needsInspectionKind()).toBeTrue();
      }
    });

    it('Trước khi nhập kho: dải tab §3.2, tab đầu, lọc theo Loại kiểm tra, không gửi goodsGroup', () => {
      const c = setup({ group: 'VT', lkt: '0' });

      expect(c.needsInspectionKind()).toBeFalse();
      expect(codes(c)).toEqual(['BBKTKT', 'BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
      expect(c.activeTab()).toBe('BBKTKT');
      expect(lastSearch().docTypeCode).toBe('BBKTKT');
      expect(lastSearch().inspectionKind).toBe('0');
      expect(lastSearch().goodsGroup).toBeUndefined();
    });

    it('Sau khi nhập tạm: chỉ Biên bản tạm giao - nhận + đối chiếu chỉ tiêu; đối chiếu chỉ tiêu không lọc Loại', () => {
      const c = setup({ group: 'VT', lkt: '6' });

      expect(codes(c)).toEqual(['BBTGN_VT', 'BBKTCTCL']);
      expect(lastSearch().inspectionKind).toBe('6');

      c.selectTab('BBKTCTCL');

      expect(lastSearch().docTypeCode).toBe('BBKTCTCL');
      expect(lastSearch().inspectionKind).toBeUndefined();
    });

    it('Đột xuất: không có ô Ngày kiểm tra, không gửi ngày, URL không mang lktNgay', () => {
      const c = setup({ group: 'VT', lkt: '3', lktNgay: toIsoDate(now) });

      expect(c.showPeriod()).toBeFalse();
      expect(c.showAdHocDate()).toBeFalse();
      expect(c.inspection()).toEqual({ kind: '3', quarter: null, date: null });
      expect(codes(c)).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
      expect(lastSearch().inspectionKind).toBe('3');
      expect(lastSearch().inspectionDate).toBeUndefined();
      expect(lastQuery()['lktNgay']).toBeNull();
    });

    describe('Mốc định kỳ (MD Tổng quan §1.1)', () => {
      it('Định kỳ chưa chọn mốc: ẩn dải tab + danh sách, cảnh báo riêng, không gọi tải danh sách', () => {
        const c = setup({ group: 'VT', lkt: '2' });

        expect(c.showPeriod()).toBeTrue();
        expect(c.isMilestonePeriod()).toBeTrue();
        expect(c.needsInspectionKind()).toBeFalse();
        expect(c.needsPeriod()).toBeTrue();
        expect(c.tabs()).toEqual([]);
        expect(c.activeTab()).toBeNull();
        expect(documents.searchDocuments).not.toHaveBeenCalled();
        expect(c.missingDomainType()).toBeNull();
      });

      it('3 lựa chọn mốc theo thứ tự MD', () => {
        const c = setup({ group: 'VT', lkt: '2' });

        expect(c.periodOptions().map((o) => o.value)).toEqual([1, 2, 3]);
      });

      it('mốc trên URL (lktDk=2): dải tab Định kỳ, lọc theo Loại + mốc, URL giữ lktDk', () => {
        const c = setup({ group: 'VT', lkt: '2', lktDk: '2' });

        expect(c.needsPeriod()).toBeFalse();
        expect(c.inspection()).toEqual({ kind: '2', quarter: 2, date: null });
        expect(codes(c)).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
        expect(lastSearch().inspectionKind).toBe('2');
        expect(lastSearch().inspectionPeriodNo).toBe('2');
        expect(lastQuery()['lktDk']).toBe('2');
      });

      it('mốc ngoài 1..3 hoặc dạng Quý (Q3) trên URL coi như chưa chọn', () => {
        for (const lktDk of ['0', '4', 'Q3', 'x']) {
          expect(setup({ group: 'VT', lkt: '2', lktDk }).needsPeriod()).toBeTrue();
        }
      });

      it('chọn mốc từ chưa chọn: dải tab hiện, tab đầu được chọn, danh sách tải', () => {
        const c = setup({ group: 'VT', lkt: '2' });

        c.handleInspectionQuarterChange(3);

        expect(c.needsPeriod()).toBeFalse();
        expect(codes(c)).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
        expect(c.activeTab()).toBe('BBLM_VT');
        expect(lastSearch().inspectionPeriodNo).toBe('3');
        expect(lastQuery()['lktDk']).toBe('3');
      });

      it('đổi mốc đang có: giữ tab đang xem, chỉ tải lại danh sách theo mốc mới', () => {
        const c = setup({ group: 'VT', lkt: '2', lktDk: '1' });
        c.selectTab('BBKTNQ');

        c.handleInspectionQuarterChange(2);

        expect(c.activeTab()).toBe('BBKTNQ');
        expect(lastSearch().docTypeCode).toBe('BBKTNQ');
        expect(lastSearch().inspectionPeriodNo).toBe('2');
      });

      it('xóa mốc: lại ẩn dải tab + danh sách (không tự về mốc mặc định như Quý)', () => {
        const c = setup({ group: 'VT', lkt: '2', lktDk: '1' });

        c.handleInspectionQuarterChange(null);

        expect(c.inspection().quarter).toBeNull();
        expect(c.needsPeriod()).toBeTrue();
        expect(c.tabs()).toEqual([]);
        expect(c.activeTab()).toBeNull();
      });

      it('đổi sang Loại khác Định kỳ: không còn cần mốc', () => {
        const c = setup({ group: 'VT', lkt: '2' });

        c.handleInspectionKindChange('4');

        expect(c.needsPeriod()).toBeFalse();
        expect(c.showPeriod()).toBeFalse();
        expect(codes(c)).toEqual(['BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']);
        expect(lastSearch().inspectionPeriodNo).toBeUndefined();
      });

      it('Lương thực (Quý 3) → Vật tư: Quý không đổi thành mốc, phải chọn mốc', () => {
        const c = setup({ lkt: '2', lktDk: 'Q3' });

        c.selectGroup('VT');

        expect(c.inspection()).toEqual({ kind: '2', quarter: null, date: null });
        expect(c.needsPeriod()).toBeTrue();
        expect(c.tabs()).toEqual([]);
      });

      it('Vật tư (mốc 2) → Lương thực: mốc không đổi thành Quý, về quý hiện tại', () => {
        const c = setup({ group: 'VT', lkt: '2', lktDk: '2' });

        c.selectGroup('LT');

        expect(c.inspection()).toEqual({ kind: '2', quarter: currentQuarter(now), date: null });
        expect(lastSearch().inspectionPeriodNo).toBe(String(currentQuarter(now)));
      });

      it('Thêm mới Định kỳ mang mốc để form điền sẵn và khóa', () => {
        const c = setup({ group: 'VT', lkt: '2', lktDk: '3' });

        c.handleAdd();

        const [, extras] = router.navigate.calls.mostRecent().args as [unknown, { queryParams: Record<string, string> }];
        expect(extras.queryParams).toEqual(
          jasmine.objectContaining({ docCode: 'BBLM_VT', goodsGroup: 'VT', inspectionKind: '2', inspectionPeriodNo: '3' }),
        );
      });
    });

    it('chọn Loại kiểm tra ở thanh lọc: dải tab đổi theo, tab đầu được chọn, danh sách tải lại', () => {
      const c = setup({ group: 'VT' });

      c.handleInspectionKindChange('6');

      expect(codes(c)).toEqual(['BBTGN_VT', 'BBKTCTCL']);
      expect(c.activeTab()).toBe('BBTGN_VT');
      expect(lastSearch().inspectionKind).toBe('6');
      expect(lastQuery()['lkt']).toBe('6');
    });

    it('Thêm mới mang Loại kiểm tra để form điền sẵn và khóa; không có Quý / ngày', () => {
      const c = setup({ group: 'VT', lkt: '6' });

      c.handleAdd();

      const [, extras] = router.navigate.calls.mostRecent().args as [unknown, { queryParams: Record<string, string> }];
      expect(extras.queryParams).toEqual(
        jasmine.objectContaining({ docCode: 'BBTGN_VT', goodsGroup: 'VT', inspectionKind: '6', entrySource: 'QUALITY' }),
      );
      expect('inspectionPeriodNo' in extras.queryParams).toBeFalse();
      expect('inspectionDate' in extras.queryParams).toBeFalse();
    });

    it('chỉ nạp nhãn Loại kiểm tra của bộ Vật tư khi mở Vật tư; màn Kiểm tra kho không nạp bộ nào', () => {
      setup({ group: 'VT' });
      const profiles = tabsService.inspectionKinds.calls.allArgs().map((a) => a[0]);
      expect(profiles).toContain('VT');
      expect(profiles).toContain('LTM');

      setup({}, 'KHO');
      expect(tabsService.inspectionKinds).not.toHaveBeenCalled();
    });
  });

  describe('ô tìm nhanh', () => {
    it('tìm ngay khi gõ (sau 300ms), không tìm khi nội dung chưa đổi', fakeAsync(() => {
      const c = setup({ group: 'VT', lkt: '0' });
      const before = documents.searchDocuments.calls.count();

      c.quickForm.controls.keyword.setValue('máy phát');
      tick(299);
      expect(documents.searchDocuments.calls.count()).toBe(before);
      tick(1);

      expect(documents.searchDocuments.calls.count()).toBe(before + 1);
      expect(lastSearch().keyword).toBe('máy phát');
      expect(lastSearch().page).toBe(1);

      c.quickForm.controls.keyword.setValue('máy phát ');
      tick(300);
      expect(documents.searchDocuments.calls.count()).toBe(before + 1);
    }));

    it('gõ liên tục chỉ tìm 1 lần; xóa trống thì tìm lại không điều kiện', fakeAsync(() => {
      const c = setup({ group: 'VT', lkt: '0' });
      const before = documents.searchDocuments.calls.count();

      for (const text of ['m', 'má', 'máy']) {
        c.quickForm.controls.keyword.setValue(text);
        tick(100);
      }
      tick(300);
      expect(documents.searchDocuments.calls.count()).toBe(before + 1);
      expect(lastSearch().keyword).toBe('máy');

      c.quickForm.controls.keyword.setValue('');
      tick(300);
      expect(documents.searchDocuments.calls.count()).toBe(before + 2);
      expect(lastSearch().keyword).toBeUndefined();
    }));

    it('đổi tab xóa ô tìm nhanh mà không tìm thêm một lần', fakeAsync(() => {
      const c = setup({ group: 'VT', lkt: '0' });
      c.quickForm.controls.keyword.setValue('abc');
      tick(300);
      const before = documents.searchDocuments.calls.count();

      c.selectTab('BBLM_VT');
      tick(300);

      expect(c.quickForm.controls.keyword.value).toBe('');
      expect(documents.searchDocuments.calls.count()).toBe(before + 1);
      expect(lastSearch().keyword).toBeUndefined();
    }));

    it('gợi ý "Tìm theo số biên bản, tên hàng" cho 7 tab Vật tư - thiết bị', () => {
      const c = setup({ group: 'VT', lkt: '0' });

      for (const code of ['BBKTKT', 'BBLM_VT', 'BBBGM_VT', 'BBKTNQ', 'BBLDVH']) {
        c.selectTab(code);
        expect(c.quickPlaceholderKey()).toBe('qualityDocTabs.quickPlaceholderDoc');
      }
    });
  });

  describe('chọn hàng loạt + xóa', () => {
    const rows = [
      { docHeaderId: 1, docNo: 'A-1', approvalStatus: 'DuThao' },
      { docHeaderId: 2, docNo: 'A-2', approvalStatus: 'ChoDuyet' },
      { docHeaderId: 3, docNo: 'A-3', approvalStatus: 'DaDuyet' },
      { docHeaderId: 4, docNo: 'A-4', approvalStatus: 'DuThao' },
    ];

    function setupWithRows(): QualityDocTabsComponent {
      const c = setup({ group: 'VT', lkt: '0' });
      documents.searchDocuments.and.returnValue(of({ content: rows, totalElements: rows.length }) as never);
      c.handleSearch();
      return c;
    }

    it('chỉ dòng Dự thảo tích chọn được (cờ disabled của bảng)', () => {
      const c = setupWithRows();

      expect(c.tableRows().map((r) => [r.docHeaderId, r.disabled])).toEqual([
        [1, false],
        [2, true],
        [3, true],
        [4, false],
      ]);
    });

    it('chọn tất cả: chỉ giữ dòng Dự thảo; đổi trang / tìm / đổi tab thì bỏ chọn', () => {
      const c = setupWithRows();

      c.handleSelectionChange(c.tableRows() as never);
      expect(c.selectedRows().map((r) => r.docHeaderId)).toEqual([1, 4]);

      c.handleSearch();
      expect(c.selectedRows()).toEqual([]);
    });

    it('Xóa hàng loạt: popup xác nhận đúng chữ md, đồng ý thì xóa từng bản ghi, báo thành công, bỏ chọn, tải lại', () => {
      const c = setupWithRows();
      c.handleSelectionChange([rows[0], rows[3]] as never);
      const before = documents.searchDocuments.calls.count();

      c.handleBulkAction('delete');

      const config = dialog.openDialog.calls.mostRecent().args[1] as {
        description: string;
        submitHandler: (ref: { close: (ok: boolean) => void }) => void;
      };
      expect(config.description).toBe('qualityDocTabs.message.bulkDeleteConfirm');
      expect(documents.deleteDocument).not.toHaveBeenCalled();

      const ref = { close: jasmine.createSpy('close') };
      config.submitHandler(ref);

      expect(documents.deleteDocument.calls.allArgs()).toEqual([[1], [4]]);
      expect(ref.close).toHaveBeenCalledWith(true);
      expect(toast.success).toHaveBeenCalledWith('qualityDocTabs.message.bulkDeleteSuccess');
      expect(c.selectedRows()).toEqual([]);
      expect(documents.searchDocuments.calls.count()).toBe(before + 1);
    });

    it('chưa chọn dòng nào thì Xóa không mở popup', () => {
      const c = setupWithRows();

      c.handleBulkAction('delete');

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('Thêm mới', () => {
    it('mang theo Loại kiểm tra để form điền sẵn; Định kỳ kèm Quý', () => {
      const c = setup({ lkt: '2', lktDk: 'Q3' });

      c.handleAdd();

      const [, extras] = router.navigate.calls.mostRecent().args as [unknown, { queryParams: Record<string, string> }];
      expect(extras.queryParams).toEqual(
        jasmine.objectContaining({
          docCode: 'BBLM',
          goodsGroup: 'LT',
          inspectionKind: '2',
          inspectionPeriodNo: '3',
        }),
      );
    });
  });

  describe('màn Quy trình kiểm tra kho', () => {
    it('không có thanh lọc; ẩn Đã hủy chỉ ở Biên bản bàn giao kho, Biên bản nghiệm thu bảo quản vẫn hiện', () => {
      const c = setup({}, 'KHO');

      expect(c.inspectionEnabled()).toBeFalse();
      expect(c.needsInspectionKind()).toBeFalse();
      expect(codes(c)).toEqual(['BBBGK', 'BBNTBQ']);
      expect(lastSearch().excludeApprovalStatuses).toEqual(['DaHuy']);

      c.selectTab('BBNTBQ');

      expect(lastSearch().docTypeCode).toBe('BBNTBQ');
      expect(lastSearch().excludeApprovalStatuses).toEqual([]);
      expect(lastSearch().inspectionKind).toBeUndefined();
    });
  });
});
