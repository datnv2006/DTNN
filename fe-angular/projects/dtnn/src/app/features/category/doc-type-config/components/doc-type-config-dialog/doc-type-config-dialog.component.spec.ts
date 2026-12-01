import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import type { DocFieldKeyDto } from '../../../doc-field-key/dto/doc-field-key.dto';
import { DocFieldKeyService } from '../../../doc-field-key/services/doc-field-key.service';
import type { DocType } from '../../../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../../../doc-type/services/doc-type.service';
import type { EndpointConfig } from '../../../endpoint-config/dto/endpoint-config.dto';
import { EndpointConfigService } from '../../../endpoint-config/services/endpoint-config.service';
import { DocTypeConfigDialogComponent } from './doc-type-config-dialog.component';

/**
 * Popup Cấu hình chứng từ (cau-hinh-chung-tu.md §4, §5).
 *
 * Khóa 2 luật: (1) tab "Thông tin chung" CHỈ ĐỌC — Lưu cấu hình chỉ gửi phần cấu hình, không kiểm tra hay
 * ghi lại form của tab đó (trước đây chứng từ thiếu Nguyên tắc sinh số bị chặn im lặng, và request mang theo
 * Tên/Mô tả/Nguyên tắc sinh số/Trạng thái nên backend ghi đè); (2) ô "Điểm kết nối" của tab Lấy dữ liệu ngoài
 * nhận cả điểm nội bộ lẫn bên thứ 3, không nhận điểm gửi đi.
 */
describe('DocTypeConfigDialogComponent — Lưu cấu hình', () => {
  let fixture: ComponentFixture<DocTypeConfigDialogComponent>;
  let component: DocTypeConfigDialogComponent;
  let service: jasmine.SpyObj<DocTypeService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  const endpoint = (code: string, endpointType: string): EndpointConfig =>
    ({ id: 1, code, name: code, endpointType, baseUrl: 'http://x', httpMethod: 'GET', retry: 0, active: 1 }) as EndpointConfig;

  const endpoints = [
    endpoint('CONTRACT_INTERNAL', 'INTERNAL_LOOKUP'),
    endpoint('CONTRACT_PARTNER', 'EXTERNAL_LOOKUP'),
    endpoint('QLVB_SEND', 'EXTERNAL_SEND'),
  ];

  // Chứng từ KHÔNG có Nguyên tắc sinh số và tên dài hơn 100 ký tự — hai thứ từng làm form tab 1 "invalid".
  const editData = (): DocType => ({
    docTypeId: 7,
    code: 'PNK',
    name: 'T'.repeat(150),
    description: 'Mô tả',
    numberingRule: '',
    status: 1,
    stockEffect: 'IN',
    stockPostOn: 'APPROVED',
    requireApproval: 1,
    templatePath: 'minio://dtnn-template/pnk.docx',
    sections: [{ sectionCode: 'BASIS', name: 'Căn cứ', kind: 'FIELDS' }],
    fields: [],
    listCols: [],
  });

  const setup = async (mode: 'edit' | 'view' = 'edit'): Promise<void> => {
    service = jasmine.createSpyObj<DocTypeService>('DocTypeService', [
      'activeApDomains',
      'update',
      'updateConfig',
      'create',
    ]);
    service.activeApDomains.and.returnValue(of([]));
    service.updateConfig.and.returnValue(of(editData()));

    const fieldKeys = jasmine.createSpyObj<DocFieldKeyService>('DocFieldKeyService', ['listActive']);
    fieldKeys.listActive.and.returnValue(of([] as DocFieldKeyDto[]));

    const endpointService = jasmine.createSpyObj<EndpointConfigService>('EndpointConfigService', ['active']);
    endpointService.active.and.returnValue(of(endpoints));

    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

    await TestBed.resetTestingModule()
      .configureTestingModule({
        imports: [DocTypeConfigDialogComponent, NoopAnimationsModule, TranslateModule.forRoot()],
        providers: [
          { provide: DocTypeService, useValue: service },
          { provide: DocFieldKeyService, useValue: fieldKeys },
          { provide: EndpointConfigService, useValue: endpointService },
          { provide: DynamicDialogRef, useValue: dialogRef },
          { provide: DynamicDialogConfig, useValue: { data: { mode, editData: editData(), statusOptions: [] } } },
          {
            provide: ToastService,
            useValue: jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'warn', 'info']),
          },
        ],
      })
      .compileComponents();

    fixture = TestBed.createComponent(DocTypeConfigDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  };

  it('Điểm kết nối: nhận điểm nội bộ + bên thứ 3, bỏ điểm gửi đi', async () => {
    await setup();

    expect(component.store.getEndpointOptions().map((option) => option.value)).toEqual([
      'CONTRACT_INTERNAL',
      'CONTRACT_PARTNER',
    ]);
  });

  it('Lưu cấu hình: gọi updateConfig, KHÔNG gọi update/create (không đi đường cập nhật thông tin chung)', async () => {
    await setup();

    component.handleSubmit();

    expect(service.updateConfig).toHaveBeenCalledTimes(1);
    expect(service.update).not.toHaveBeenCalled();
    expect(service.create).not.toHaveBeenCalled();
  });

  it('Lưu cấu hình: payload KHÔNG mang Mã/Tên/Mô tả/Nguyên tắc sinh số/Trạng thái, chỉ mang phần cấu hình', async () => {
    await setup();

    component.handleSubmit();

    const payload = service.updateConfig.calls.mostRecent().args[0] as unknown as Record<string, unknown>;
    for (const key of ['code', 'name', 'description', 'numberingRule', 'status']) {
      expect(Object.keys(payload)).not.toContain(key);
    }
    expect(payload['docTypeId']).toBe(7);
    expect(payload['stockEffect']).toBe('IN');
    expect(payload['requireApproval']).toBe(1);
    expect(payload['templatePath']).toBe('minio://dtnn-template/pnk.docx');
    expect(payload['sections']).toEqual([{ sectionCode: 'BASIS', name: 'Căn cứ', kind: 'FIELDS' }]);
  });

  it('chứng từ thiếu Nguyên tắc sinh số / tên quá 100 ký tự vẫn Lưu được — tab 1 chỉ đọc nên không chặn', async () => {
    await setup();

    component.handleSubmit();

    expect(service.updateConfig).toHaveBeenCalledTimes(1);
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
  });

  it('backend từ chối: giữ popup mở với bản nháp, mở lại nút Lưu', async () => {
    await setup();
    service.updateConfig.and.returnValue(throwError(() => ({ status: 400 })));

    component.handleSubmit();

    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(component.submitting()).toBe(false);
  });

  it('chế độ Xem: Lưu chỉ đóng popup, không gọi API', async () => {
    await setup('view');

    component.handleSubmit();

    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(null);
  });

  it('cấu hình lấy dữ liệu ngoài chưa chọn điểm kết nối: chặn lưu và chuyển sang tab Lấy dữ liệu ngoài', async () => {
    await setup();
    component.store.addLookup(); // điểm kết nối để trống, người dùng chưa chọn

    component.handleSubmit();

    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(component.activeTab()).toBe('lkp');
  });

  it('luật COMPARE thiếu toán tử hoặc trường so sánh: chặn lưu và chuyển sang tab Luật kiểm tra', async () => {
    await setup();
    component.store.patchHeader({ rules: [{ fieldKey: 'A', ruleKind: 'COMPARE' }] });

    component.handleSubmit();

    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(component.activeTab()).toBe('rul');
  });

  it('đóng popup khi chưa sửa gì ở tab nào: đóng thẳng, không hỏi', async () => {
    await setup();

    component.handleCancel();

    expect(dialogRef.close).toHaveBeenCalledOnceWith(null);
  });
  it('placeholder mẫu in bị trùng: chặn lưu và chuyển sang tab Mẫu in', async () => {
    await setup();
    component.store.patchHeader({
      templateFields: [
        { placeholder: '${SO}', sourceKind: 'ATTR' },
        { placeholder: '${SO}', sourceKind: 'ATTR' },
      ],
    });

    component.handleSubmit();

    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(component.activeTab()).toBe('tpl');
  });

  it('tham số có tên mà không có "Lấy từ trường" lẫn hằng số: chặn lưu và chuyển sang tab Trường', async () => {
    await setup();
    component.store.patchHeader({
      fields: [{ fieldKey: 'SHELF_ID', widget: 'SELECT', params: [{ paramName: 'parentId' }] }],
    });

    component.handleSubmit();

    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(component.activeTab()).toBe('fld');
  });

  it('tham số có cả hai nguồn bị chặn trước khi gửi API', async () => {
    await setup();
    component.store.patchHeader({ fields: [{ fieldKey: 'QTY', widget: 'SELECT', params: [
      { paramName: 'parentId', fromFieldKey: 'QTY', fixedValue: 'ACTIVE' },
    ] }] });
    component.handleSubmit();
    expect(service.updateConfig).not.toHaveBeenCalled();
    expect(component.activeTab()).toBe('fld');
  });

  it('chip đếm trên tab: khối · trường · lưới · luật · lấy dữ liệu · mẫu in, cập nhật khi thêm/bớt; tab khác không có chip', async () => {
    await setup();

    expect(component.tabCount('sec')).toBe(1); // BASIS
    expect(component.tabCount('fld')).toBe(0);
    expect(component.tabCount('gen')).toBeNull();
    expect(component.tabCount('beh')).toBeNull();
    expect(component.tabCount('lst')).toBeNull();

    component.store.addRule();
    component.store.addLookup();
    component.store.addGrid();
    component.store.addTemplateField();

    expect(component.tabCount('rul')).toBe(1);
    expect(component.tabCount('lkp')).toBe(1);
    expect(component.tabCount('grd')).toBe(1);
    expect(component.tabCount('tpl')).toBe(1);
    expect(component.tabCount('sec')).toBe(2); // thêm lưới tự tạo khối lưới

    fixture.detectChanges();
    const chips = Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('.doc-type-form-dialog__tab-count'));
    expect(chips.map((chip) => chip.textContent?.trim())).toEqual(['2', '0', '1', '1', '1', '1']);
  });

});
