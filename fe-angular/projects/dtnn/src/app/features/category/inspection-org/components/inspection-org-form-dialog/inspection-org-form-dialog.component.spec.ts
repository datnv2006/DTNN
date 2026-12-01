import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { ApDomainService } from '../../../ap-domain/services/ap-domain.service';
import { InspectionOrgDialogMode, InspectionOrgDto } from '../../dto/inspection-org.dto';
import { InspectionOrgService } from '../../services/inspection-org.service';
import { InspectionOrgFormDialogComponent } from './inspection-org-form-dialog.component';

const orgTypeOptions = [
  { value: 'ThuNghiem', label: 'Thử nghiệm' },
  { value: 'GiamDinh', label: 'Giám định' },
  { value: 'Khac', label: 'Khác' },
];
const provinceOptions = [
  { value: 'Hà Nội', label: 'Hà Nội', code: 'HA_NOI' },
  { value: 'Hải Phòng', label: 'Hải Phòng', code: 'HAI_PHONG' },
];
const wardOptions = [
  { value: 'Phường Ba Đình', label: 'Phường Ba Đình', provinceCode: 'HA_NOI' },
  { value: 'Phường Hoàn Kiếm', label: 'Phường Hoàn Kiếm', provinceCode: 'HA_NOI' },
  { value: 'Phường Ngô Quyền', label: 'Phường Ngô Quyền', provinceCode: 'HAI_PHONG' },
];

const record: InspectionOrgDto = {
  id: 5,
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
};

describe('InspectionOrgFormDialogComponent', () => {
  let fixture: ComponentFixture<InspectionOrgFormDialogComponent>;
  let component: InspectionOrgFormDialogComponent;
  let service: jasmine.SpyObj<InspectionOrgService>;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  function create(mode: InspectionOrgDialogMode, editData?: InspectionOrgDto, data: object = {}): void {
    TestBed.configureTestingModule({
      imports: [InspectionOrgFormDialogComponent, TranslateModule.forRoot(), NoopAnimationsModule],
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        {
          provide: DynamicDialogConfig,
          useValue: { data: { mode, editData, orgTypeOptions, provinceOptions, wardOptions, ...data } },
        },
        { provide: InspectionOrgService, useValue: service },
        { provide: ApDomainService, useValue: { getByTypeActive: () => of([]) } },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
      ],
    });
    fixture = TestBed.createComponent(InspectionOrgFormDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  /** Điền đủ 12 trường bắt buộc (cho form Thêm mới). */
  function fillRequired(): void {
    component.form.patchValue({
      taxCode: '0300768428',
      name: 'Công ty C',
      orgTypes: ['ThuNghiem'],
      representative: 'Trần Thị Mai',
      representativeIdNo: '001087012319',
      province: 'Hà Nội',
      address: '1 Phố Huế',
      phone: '024.38251234',
      registrationNo: '2088/GCN',
      registrationEffectiveDate: new Date(2022, 3, 12),
      foundedDate: new Date(1990, 0, 1),
    });
    fixture.detectChanges();
    component.form.controls.ward.setValue('Phường Ba Đình');
  }

  const saveButtonDisabled = (): boolean => {
    const submit = fixture.nativeElement.querySelector('cmm-button[type="submit"]') as HTMLElement | null;
    return submit?.querySelector('button')?.disabled ?? true;
  };

  beforeEach(() => {
    service = jasmine.createSpyObj<InspectionOrgService>('InspectionOrgService', ['create', 'update', 'uploadFile', 'downloadFile']);
    service.create.and.callFake((d) => of({ ...d, id: 99 }));
    service.update.and.callFake((d) => of(d));
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
  });

  describe('Thêm mới', () => {
    beforeEach(() => create('create'));

    it('mở ra thì form trống, Lưu chưa bật (chưa có thay đổi)', () => {
      expect(component.changed()).toBeFalse();
      expect(saveButtonDisabled()).toBeTrue();
    });

    it('Lưu chỉ bật khi form đã thay đổi, và tắt lại khi trả về đúng như lúc mở', () => {
      component.form.controls.name.setValue('Tên mới');
      fixture.detectChanges();
      expect(component.changed()).toBeTrue();
      expect(saveButtonDisabled()).toBeFalse();

      component.form.controls.name.setValue('');
      fixture.detectChanges();
      expect(component.changed()).toBeFalse();
      expect(saveButtonDisabled()).toBeTrue();
    });

    it('thêm dòng tài liệu cũng tính là thay đổi, và bảng đính kèm nhận dòng mới', () => {
      expect(component.attachmentRows()).toHaveSize(0);
      component.addAttachmentRow();
      expect(component.changed()).toBeTrue();
      expect(component.attachmentRows()).toHaveSize(1);
    });

    it('xóa dòng tài liệu cập nhật cả FormArray lẫn nguồn của bảng; indexOfRow trả đúng vị trí', () => {
      component.addAttachmentRow({ content: 'A' });
      component.addAttachmentRow({ content: 'B' });
      const second = component.attachmentRows()[1];
      expect(component.indexOfRow(second)).toBe(1);

      component.removeAttachmentRow(0);

      expect(component.attachments).toHaveSize(1);
      expect(component.attachmentRows()).toHaveSize(1);
      expect(component.indexOfRow(second)).toBe(0);
      expect(component.indexOfRow({})).toBe(-1);
    });

    it('bảng đính kèm có cột Nội dung, Tên file và Thao tác (chỉ khi không phải chế độ Xem)', () => {
      expect(component.attachmentColumns[0].map((c) => c.field)).toEqual(['content', 'fileName', '']);
    });

    it('chưa điền đủ bắt buộc thì Lưu không gọi API', () => {
      component.form.controls.name.setValue('Chỉ có tên');
      component.handleSubmit();
      expect(service.create).not.toHaveBeenCalled();
      expect(component.form.controls.taxCode.touched).toBeTrue();
      expect(component.form.controls.taxCode.errors?.['required']).toBeTrue();
    });

    it('chỉ toàn khoảng trắng thì coi như chưa nhập', () => {
      component.form.controls.name.setValue('    ');
      expect(component.form.controls.name.errors?.['required']).toBeTrue();
    });

    it('Loại tổ chức là multiselect bắt buộc: mảng rỗng là lỗi', () => {
      expect(component.form.controls.orgTypes.errors?.['required']).toBeTrue();
      component.form.controls.orgTypes.setValue(['GiamDinh']);
      expect(component.form.controls.orgTypes.valid).toBeTrue();
    });

    it('chỉ hiện ô "Loại tổ chức (khác)" khi tick Khác; bỏ tick thì xoá chữ đã nhập', () => {
      expect(component.showOrgTypeOther()).toBeFalse();
      expect(fixture.nativeElement.querySelector('#io-orgTypeOther')).toBeNull();

      component.form.controls.orgTypes.setValue(['ThuNghiem', 'Khac']);
      fixture.detectChanges();
      expect(component.showOrgTypeOther()).toBeTrue();
      expect(fixture.nativeElement.querySelector('#io-orgTypeOther')).not.toBeNull();

      component.form.controls.orgTypeOther.setValue('Loại lạ');
      component.form.controls.orgTypes.setValue(['ThuNghiem']);
      fixture.detectChanges();
      expect(component.form.controls.orgTypeOther.value).toBe('');
      expect(fixture.nativeElement.querySelector('#io-orgTypeOther')).toBeNull();
    });

    it('Phường/Xã chỉ liệt kê phường/xã của tỉnh đã chọn; chưa chọn tỉnh thì rỗng', () => {
      expect(component.wardSelectOptions()).toEqual([]);

      component.form.controls.province.setValue('Hà Nội');
      expect(component.wardSelectOptions().map((w) => w.value)).toEqual(['Phường Ba Đình', 'Phường Hoàn Kiếm']);

      component.form.controls.province.setValue('Hải Phòng');
      expect(component.wardSelectOptions().map((w) => w.value)).toEqual(['Phường Ngô Quyền']);
    });

    it('đổi Tỉnh thì bỏ Phường/Xã đã chọn', () => {
      component.form.controls.province.setValue('Hà Nội');
      component.form.controls.ward.setValue('Phường Ba Đình');

      component.form.controls.province.setValue('Hải Phòng');

      expect(component.form.controls.ward.value).toBeNull();
    });

    it('Email sai định dạng bị chặn, để trống thì hợp lệ', () => {
      component.form.controls.email.setValue('khong-phai-email');
      expect(component.form.controls.email.errors?.['pattern']).toBeTrue();
      component.form.controls.email.setValue('info@donvi.vn');
      expect(component.form.controls.email.valid).toBeTrue();
      component.form.controls.email.setValue('');
      expect(component.form.controls.email.valid).toBeTrue();
    });

    it('Số điện thoại chỉ nhận chữ số và + ( ) - .', () => {
      component.form.controls.phone.setValue('abc');
      expect(component.form.controls.phone.errors?.['pattern']).toBeTrue();
      component.form.controls.phone.setValue('+84 (24) 3825-1234');
      expect(component.form.controls.phone.errors).toBeNull();
    });

    it('Ngày hết hiệu lực trước Ngày hiệu lực là lỗi; cùng ngày thì được; đổi ngày hiệu lực kiểm lại', () => {
      component.form.controls.registrationEffectiveDate.setValue(new Date(2022, 5, 10));
      component.form.controls.registrationExpiryDate.setValue(new Date(2022, 5, 9));
      expect(component.form.controls.registrationExpiryDate.errors?.['dateOrder']).toBeTrue();

      component.form.controls.registrationExpiryDate.setValue(new Date(2022, 5, 10));
      expect(component.form.controls.registrationExpiryDate.errors).toBeNull();

      component.form.controls.registrationEffectiveDate.setValue(new Date(2022, 5, 11));
      expect(component.form.controls.registrationExpiryDate.errors?.['dateOrder']).toBeTrue();
    });

    it('điền đủ thì gọi create với ngày dạng yyyy-MM-dd, mã đã trim, rồi đóng dialog kèm isEdit=false', () => {
      fillRequired();
      component.form.controls.taxCode.setValue('  0300768428  ');

      component.handleSubmit();

      expect(service.create).toHaveBeenCalledTimes(1);
      const payload = service.create.calls.mostRecent().args[0];
      expect(payload.taxCode).toBe('0300768428');
      expect(payload.registrationEffectiveDate).toBe('2022-04-12');
      expect(payload.foundedDate).toBe('1990-01-01');
      expect(payload.registrationExpiryDate).toBeUndefined();
      expect(payload.orgTypes).toEqual(['ThuNghiem']);
      expect(payload.orgTypeOther).toBeUndefined();
      expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({ id: 99, isEdit: false }));
    });

    it('dòng tài liệu trống hoàn toàn không được gửi đi', () => {
      fillRequired();
      component.addAttachmentRow();
      component.addAttachmentRow({ content: 'GCN đăng ký', fileName: 'gcn.pdf', fileUrl: 'k/gcn.pdf' });

      component.handleSubmit();

      const attachments = service.create.calls.mostRecent().args[0].attachments ?? [];
      expect(attachments).toHaveSize(1);
      expect(attachments[0].fileName).toBe('gcn.pdf');
    });

    it('chọn tệp sai định dạng thì bị từ chối, không thêm vào dòng', () => {
      component.addAttachmentRow();
      const input = document.createElement('input');
      const bad = new File(['x'], 'data.csv');
      Object.defineProperty(input, 'files', { value: [bad] });

      component.onFileSelected({ target: input } as unknown as Event, 0);

      expect(component.attachments.at(0).get('fileName')?.value).toBe('');
    });
  });

  describe('Sửa', () => {
    beforeEach(() => create('edit', record));

    it('nạp đủ dữ liệu; Mã (MST) bị khóa; Lưu chưa bật', () => {
      expect(component.form.controls.taxCode.disabled).toBeTrue();
      expect(component.form.controls.taxCode.value).toBe('0100108456');
      expect(component.form.controls.province.value).toBe('Hải Phòng');
      expect(component.form.controls.ward.value).toBe('Phường Ngô Quyền');
      expect(component.form.controls.registrationEffectiveDate.value).toEqual(new Date(2022, 0, 15));
      expect(saveButtonDisabled()).toBeTrue();
    });

    it('gọi update kèm id, không gửi lại Mã mới, rồi đóng dialog kèm isEdit=true', () => {
      component.form.controls.name.setValue('Tên mới');
      fixture.detectChanges();
      expect(saveButtonDisabled()).toBeFalse();

      component.handleSubmit();

      expect(service.create).not.toHaveBeenCalled();
      const payload = service.update.calls.mostRecent().args[0];
      expect(payload.id).toBe(5);
      expect(payload.taxCode).toBe('0100108456');
      expect(payload.name).toBe('Tên mới');
      expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({ isEdit: true }));
    });

    it('Phường/Xã đã lưu mà không còn trong danh mục vẫn hiện được (không bị rỗng)', () => {
      TestBed.resetTestingModule();
      create('edit', { ...record, ward: 'Phường Đã Sáp Nhập' });

      expect(component.wardSelectOptions().map((w) => w.value)).toContain('Phường Đã Sáp Nhập');

      component.form.controls.province.setValue('Hà Nội');
      expect(component.wardSelectOptions().map((w) => w.value)).not.toContain('Phường Đã Sáp Nhập');
    });
  });

  describe('Xem', () => {
    beforeEach(() => create('view', { ...record, orgTypes: ['ThuNghiem', 'GiamDinh'] }));

    it('mọi trường bị khóa; chỉ có nút Đóng, không có Lưu/Hủy', () => {
      expect(component.form.disabled).toBeTrue();
      expect(fixture.nativeElement.querySelector('cmm-button[type="submit"]')).toBeNull();
      expect(fixture.nativeElement.textContent).toContain('common.close');
    });

    it('bảng đính kèm không có cột Thao tác', () => {
      expect(component.attachmentColumns[0].map((c) => c.field)).toEqual(['content', 'fileName']);
    });

    it('Lưu/handleSubmit chỉ đóng dialog, không gọi API', () => {
      component.handleSubmit();
      expect(service.update).not.toHaveBeenCalled();
      expect(service.create).not.toHaveBeenCalled();
      expect(dialogRef.close).toHaveBeenCalled();
    });
  });

  describe('Phường/Xã', () => {
    it('luôn là ô chọn (cmm-select), kể cả khi danh mục chưa có dữ liệu — không có ô gõ tay', () => {
      create('create', undefined, { wardOptions: [] });
      expect(fixture.nativeElement.querySelector('input#io-ward')).toBeNull();
      expect(component.wardSelectOptions()).toEqual([]);
      component.form.controls.province.setValue('Hà Nội');
      expect(component.wardSelectOptions()).toEqual([]);
    });
  });
});
