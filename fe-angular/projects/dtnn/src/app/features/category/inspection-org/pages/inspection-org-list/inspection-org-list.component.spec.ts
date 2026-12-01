import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { InspectionOrgDto } from '../../dto/inspection-org.dto';
import { InspectionOrgFacade } from '../../inspection-org.facade';
import { InspectionOrgListComponent } from './inspection-org-list.component';

const rows: InspectionOrgDto[] = [
  {
    id: 1,
    taxCode: '0100108456',
    name: 'Công ty CP Giám định Vinacontrol',
    orgTypes: ['GiamDinh'],
    representative: 'Nguyễn Văn Hùng',
    representativeIdNo: '001087012345',
    province: 'Hải Phòng',
    ward: 'Phường Ngô Quyền',
    address: '80 Phạm Minh Đức',
    phone: '0225.3836.814',
    registrationNo: '1024/GCN-TĐC',
    registrationEffectiveDate: '2022-01-15',
    foundedDate: '1957-03-04',
    status: 1,
  },
  { ...({} as InspectionOrgDto), id: 2, taxCode: '0801023456', name: 'NAFIQAD 1', orgTypes: [], status: 0 },
];

describe('InspectionOrgListComponent', () => {
  let fixture: ComponentFixture<InspectionOrgListComponent>;
  let component: InspectionOrgListComponent;
  let facade: jasmine.SpyObj<InspectionOrgFacade> & Record<string, unknown>;

  beforeEach(() => {
    facade = Object.assign(
      jasmine.createSpyObj<InspectionOrgFacade>('InspectionOrgFacade', [
        'init',
        'destroy',
        'search',
        'resetFilter',
        'changeSort',
        'changePage',
        'fetchList',
        'openFormDialog',
        'openImportDialog',
        'exportExcel',
        'confirmDelete',
        'formatOrgTypes',
        'formatDate',
      ]),
      {
        list: signal(rows),
        totalRecords: signal(2),
        loading: signal(false),
        currentPage: signal(1),
        pageSize: signal(10),
        orgTypeOptions: signal([{ value: 'GiamDinh', label: 'Giám định' }]),
        statusOptions: signal([{ value: 1, label: 'Hiệu lực' }]),
        provinceOptions: signal([{ value: 'Hải Phòng', label: 'Hải Phòng', code: 'HAI_PHONG' }]),
        wardOptions: signal([]),
        slowResponse: signal(false),
        exporting: signal(false),
      },
    ) as unknown as typeof facade;
    facade.formatOrgTypes.and.callFake((codes) => (codes?.length ? 'Giám định' : '—'));
    facade.formatDate.and.callFake((d) => d ?? '—');

    TestBed.configureTestingModule({
      imports: [InspectionOrgListComponent, TranslateModule.forRoot(), NoopAnimationsModule],
      providers: [{ provide: InspectionOrgFacade, useValue: facade }],
    });
    fixture = TestBed.createComponent(InspectionOrgListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  const el = () => fixture.nativeElement as HTMLElement;

  it('khởi tạo: nạp dữ liệu qua facade.init()', () => {
    expect(facade.init).toHaveBeenCalledTimes(1);
  });

  it('chỉ dùng component core: hai thẻ cmm-card (Tìm kiếm, Bảng) + bảng cdtnn-table + phân trang', () => {
    expect(el().querySelectorAll('cmm-card')).toHaveSize(2);
    expect(el().querySelector('cdtnn-table')).not.toBeNull();
    expect(el().querySelector('cdtnn-paginator')).not.toBeNull();
    expect(el().querySelector('cmm-search-input')).not.toBeNull();
  });

  it('bảng có STT + 17 cột + Thao tác, và đủ số dòng', () => {
    const heads = el().querySelectorAll('cdtnn-table thead th').length;
    // STT + 17 cột nghiệp vụ + Thao tác (+ ô chọn cột của core nếu bật).
    expect(heads).toBeGreaterThanOrEqual(19);
    expect(el().querySelectorAll('cdtnn-table tbody tr')).toHaveSize(2);
  });

  it('dòng Hết hiệu lực: chỉ còn nút Xem trong cột Thao tác', () => {
    const rowsEl = el().querySelectorAll('cdtnn-table tbody tr');
    const actionsOf = (i: number) => rowsEl[i].querySelectorAll('cdtnn-row-actions button').length;
    expect(actionsOf(1)).toBeLessThan(actionsOf(0));
  });

  it('thẻ Bảng có đủ 3 nút: Nhập từ file, Xuất danh sách, Thêm mới', () => {
    const labels = Array.from(el().querySelectorAll('cmm-card:nth-of-type(2) cmm-button'))
      .map((b) => (b.textContent ?? '').trim())
      .filter(Boolean);
    expect(labels).toEqual(
      jasmine.arrayContaining(['inspectionOrg.action.import', 'inspectionOrg.action.export', 'inspectionOrg.action.add']),
    );
  });

  it('Lọc nâng cao mặc định đóng; bấm thì mở với đủ ô lọc và nút Tìm kiếm + Làm mới', () => {
    expect(el().querySelector('form[ng-reflect-form]')).toBeNull();
    expect(el().querySelector('#io-filter-shortName')).toBeNull();

    component.toggleAdvFilter();
    fixture.detectChanges();

    expect(el().querySelector('#io-filter-shortName')).not.toBeNull();
    expect(el().querySelector('input#io-filter-ward')).toBeNull();   // Phường/Xã là ô chọn, không phải ô gõ tay
    expect(el().querySelectorAll('cmm-datepicker')).toHaveSize(8);  // 4 trường ngày × (Từ | Đến)
    expect(el().querySelectorAll('cmm-divider')).toHaveSize(1);
    expect(el().querySelector('button[type="submit"]')).not.toBeNull();
  });

  it('Làm mới chỉ xóa lọc nâng cao, GIỮ ô tìm nhanh, rồi tìm lại', () => {
    component.handleQuickSearchChange('vina');
    component.filterForm.patchValue({ shortName: 'abc', status: 1 });

    component.handleReset();

    expect(component.quickSearchText()).toBe('vina');
    expect(component.filterForm.controls.shortName.value).toBe('');
    expect(component.filterForm.controls.status.value).toBeNull();
    const criteria = facade.search.calls.mostRecent().args[0];
    expect(criteria.keyword).toBe('vina');
    expect(criteria.shortName).toBeUndefined();
    expect(criteria.status).toBeUndefined();
  });

  it('Tìm kiếm gửi ngày dạng yyyy-MM-dd và bỏ các ô trống', () => {
    component.filterForm.patchValue({
      registrationEffectiveFrom: new Date(2022, 0, 15),
      registrationEffectiveTo: new Date(2023, 3, 12),
      orgType: 'GiamDinh',
    });

    component.handleSearch();

    const criteria = facade.search.calls.mostRecent().args[0];
    expect(criteria.registrationEffectiveFrom).toBe('2022-01-15');
    expect(criteria.registrationEffectiveTo).toBe('2023-04-12');
    expect(criteria.orgType).toBe('GiamDinh');
    expect(criteria.foundedFrom).toBeUndefined();
    expect(criteria.representative).toBeUndefined();
  });

  it('rời màn thì facade.destroy() được gọi (xóa điều kiện lọc cũ)', () => {
    fixture.destroy();
    expect(facade.destroy).toHaveBeenCalled();
  });

  it('chọn tỉnh trong bộ lọc thì bỏ phường/xã không còn thuộc tỉnh đó', () => {
    component.filterForm.controls.ward.setValue('Phường Ngô Quyền');
    component.filterForm.controls.province.setValue('Hải Phòng');
    // danh mục phường/xã rỗng → không có phường/xã nào hợp lệ → bị bỏ chọn
    expect(component.filterForm.controls.ward.value).toBeNull();
  });
});
