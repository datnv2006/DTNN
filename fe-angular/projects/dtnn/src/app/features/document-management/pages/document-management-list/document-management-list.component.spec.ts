import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter, Router } from '@angular/router';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateModule } from '@ngx-translate/core';
import { MessageService } from 'primeng/api';
import { DocumentManagementFacade } from '../../document-management.facade';
import { DocumentManagementService } from '../../services/document-management.service';
import { DocumentManagementStore } from '../../store/document-management.store';
import {
  FAKE_DOCUMENT_MANAGEMENT_ROWS,
  FakeDocumentManagementService,
} from '../../testing/fake-document-management.service';
import { fakeProcessOptionProvider } from '../../testing/fake-process-option.service';
import { DocumentManagementListComponent } from './document-management-list.component';

const flush = async (fixture: ComponentFixture<unknown>): Promise<void> => {
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
};

describe('DocumentManagementListComponent (gộp QDNH + QDXH)', () => {
  let fixture: ComponentFixture<DocumentManagementListComponent>;
  let cmp: DocumentManagementListComponent;
  let service: FakeDocumentManagementService;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let router: Router;

  beforeEach(async () => {
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['confirmSoftDelete', 'showLocalError']);
    await TestBed.configureTestingModule({
      imports: [DocumentManagementListComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        DocumentManagementStore,
        DocumentManagementFacade,
        { provide: DocumentManagementService, useClass: FakeDocumentManagementService },
        fakeProcessOptionProvider,
        { provide: CrudFeedbackService, useValue: feedback },
        MessageService,
        provideRouter([]),
      ],
    }).compileComponents();
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    service = TestBed.inject(DocumentManagementService) as unknown as FakeDocumentManagementService;
    fixture = TestBed.createComponent(DocumentManagementListComponent);
    cmp = fixture.componentInstance;
    await flush(fixture);
  });

  it('nạp danh sách gồm cả quyết định nhập và xuất', () => {
    expect(cmp.facade.list().map((r) => r.id)).toEqual([3, 2, 1]);
    expect(cmp.facade.totalRecords()).toBe(3);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('38/QĐ-CDTNNKV-II');
    expect(text).toContain('09/QĐ-CDTNN');
  });

  it('Loại hàng và Hình thức hiện TÊN từ danh mục, không hiện mã', () => {
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Lương thực');
    expect(text).toContain('Muối');
    expect(text).toContain('Nhập theo kế hoạch');
    expect(text).toContain('Xuất theo kế hoạch');
    expect(text).not.toContain('NHAP_DTHAU');
    expect(cmp.facade.labelOfLoaiHang('VT-CHCN')).toBe('Vật tư, thiết bị cứu hộ, cứu nạn');
    expect(cmp.facade.labelOfHinhThuc('MA_NGUNG_DUNG')).toBe('MA_NGUNG_DUNG');
  });

  it('cột Loại văn bản hiện Loại quyết định của QDNH; không còn bộ lọc Phân loại', () => {
    expect(cmp.facade.list().find((r) => r.id === 1)?.loaiQd).toBe('Quyết định nhập kho');
    expect('documentType' in cmp.filterForm.controls).toBeFalse();
    cmp.toggleAdvancedFilter();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('#filterDocumentType')).toBeNull();
  });

  it('tìm nhanh và đặt lại bộ lọc', () => {
    cmp.quickForm.controls.keyword.setValue('38/');
    cmp.handleSearch();
    expect(cmp.facade.list().map((r) => r.id)).toEqual([3]);

    cmp.handleReset();
    expect(cmp.facade.totalRecords()).toBe(3);
  });

  it('lọc theo Nhập/Xuất làm đổi danh sách Hình thức và bỏ chọn hình thức không còn hợp lệ', () => {
    expect(cmp.hinhThucFilterOptions().length).toBeGreaterThan(5);
    cmp.filterForm.controls.nhapXuat.setValue('xuat');
    expect(cmp.hinhThucFilterOptions().every((o) => o.value.startsWith('XUAT_'))).toBeTrue();

    cmp.filterForm.controls.nhapXuat.setValue('nhap');
    cmp.filterForm.controls.hinhThuc.setValue('NHAP_KHAC');
    cmp.filterForm.controls.nhapXuat.setValue('xuat');
    expect(cmp.filterForm.controls.hinhThuc.value).toBeNull();
  });

  it('chọn Loại hàng thu hẹp Hình thức (Vật tư chỉ 2 hình thức nhập)', () => {
    cmp.filterForm.controls.nhapXuat.setValue('nhap');
    cmp.filterForm.controls.loaiHang.setValue('VT-CHCN');
    expect(cmp.hinhThucFilterOptions().map((o) => o.value)).toEqual(['NHAP_DTHAU', 'NHAP_KHAC']);
  });

  it('lọc đẩy mã loại hàng / hình thức xuống BE', () => {
    cmp.filterForm.controls.loaiHang.setValue('MUOI');
    cmp.handleSearch();
    expect(cmp.facade.list().map((r) => r.id)).toEqual([2]);
  });

  it('chỉ Dự thảo chưa thực hiện mới có Sửa / Xóa', () => {
    const byId = (id: number) => FAKE_DOCUMENT_MANAGEMENT_ROWS.find((r) => r.id === id) as never;
    expect(cmp.canEdit(byId(1))).toBeTrue();
    expect(cmp.canEdit(byId(2))).toBeFalse();
  });

  it('Xem / Sửa mở trang form động theo DOC_HEADER_ID; Thêm mới đi /new', () => {
    cmp.handleView(FAKE_DOCUMENT_MANAGEMENT_ROWS[2]);
    expect(router.navigate).toHaveBeenCalledWith(['/document-management', 1]);
    cmp.handleEdit(FAKE_DOCUMENT_MANAGEMENT_ROWS[2]);
    expect(router.navigate).toHaveBeenCalledWith(['/document-management', 1, 'edit']);
    cmp.handleAdd();
    expect(router.navigate).toHaveBeenCalledWith(['/document-management', 'new']);
  });

  it('Xóa hỏi xác nhận rồi gọi API xóa của chứng từ động', () => {
    cmp.handleDelete(FAKE_DOCUMENT_MANAGEMENT_ROWS[2]);
    expect(feedback.confirmSoftDelete).toHaveBeenCalledTimes(1);

    const config = feedback.confirmSoftDelete.calls.mostRecent().args[0];
    config.delete$().subscribe();
    expect(service.deleted).toEqual([1]);
  });

  it('trạng thái Hết hiệu lực (mã do danh mục khai) hiện tên, huy hiệu xám và có trong ô lọc — không làm vỡ bảng', () => {
    expect(cmp.statusBadge('HetHieuLuc')).toBe('disabled');
    expect(cmp.statusLabelKey('HetHieuLuc')).toBe('Hết hiệu lực');
    expect(cmp.statusLabelKey('MaChuaKhaiBao')).toBe('MaChuaKhaiBao');
    expect(cmp.statusBadge('DaDuyet')).toBe('active');
    expect(cmp.statusLabelKey('DaDuyet')).toBe('documentManagement.status.daDuyet');

    const values = cmp.trangThaiOptions().map((o) => o.value);
    expect(values.slice(0, 5)).toEqual(['DuThao', 'ChoDuyet', 'DaDuyet', 'TuChoi', 'DaHuy']);
    expect(values).toContain('HetHieuLuc');
    expect(values.filter((v) => v === 'DuThao')).toHaveSize(1);
  });

  it('xuất danh sách hiện tên trạng thái của mã ngoài 5 mã cố định', () => {
    expect(cmp.facade.statusLabel('HetHieuLuc')).toBe('Hết hiệu lực');
    expect(cmp.facade.statusLabel('MaChuaKhaiBao')).toBe('MaChuaKhaiBao');
  });
});
