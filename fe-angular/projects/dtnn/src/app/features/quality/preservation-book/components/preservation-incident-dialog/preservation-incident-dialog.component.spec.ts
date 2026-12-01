import { TestBed } from '@angular/core/testing';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import type {
  PreservationAccessoryOption,
  PreservationIncidentDialogData,
  PreservationIncidentRequest,
  PreservationLog,
} from '../../dto/preservation-book.dto';
import { PreservationIncidentDialogComponent } from './preservation-incident-dialog.component';

describe('PreservationIncidentDialogComponent — Nhập kết quả xử lý sự cố (bỏ template)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;
  let toast: jasmine.SpyObj<ToastService>;
  let data: jasmine.SpyObj<PreservationIncidentDialogData> & PreservationIncidentDialogData;

  const saved: PreservationLog = { id: 500, hasIncident: true, incidentStatus: 'DA_XU_LY' };

  function create(log: PreservationLog, extra: Partial<PreservationIncidentDialogData> = {}): PreservationIncidentDialogComponent {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);
    data = {
      log,
      uploadFile: jasmine.createSpy('uploadFile').and.returnValues(of(901), of(902)),
      save: jasmine.createSpy('save').and.returnValue(of(saved)),
      openFile: jasmine.createSpy('openFile'),
      ...extra,
    } as unknown as typeof data;

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    TestBed.overrideComponent(PreservationIncidentDialogComponent, { set: { template: '', imports: [] } });
    return TestBed.createComponent(PreservationIncidentDialogComponent).componentInstance;
  }

  function pick(cmp: PreservationIncidentDialogComponent, name: string, size = 1024): void {
    const file = new File(['x'], name);
    Object.defineProperty(file, 'size', { value: size });
    const input = { files: [file], value: name } as unknown as HTMLInputElement;
    cmp.handleFilePicked({ target: input } as unknown as Event);
  }

  const sentBody = (): PreservationIncidentRequest => (data.save as jasmine.Spy).calls.mostRecent().args[0];

  it('mặc định Trong thẩm quyền chi cục, chưa hiện Hình thức trình; chọn Ngoài thẩm quyền thì hiện', () => {
    const cmp = create({ id: 500, hasIncident: true });

    expect(cmp.form.controls.incidentScope.value).toBe('IN_AUTHORITY');
    expect(cmp.outOfAuthority()).toBeFalse();
    cmp.form.controls.incidentScope.setValue('OUT_AUTHORITY');
    expect(cmp.outOfAuthority()).toBeTrue();
    expect(cmp.form.controls.incidentSubmitForm.value).toBe('TO_TRINH');
  });

  it('thiếu Kết quả xử lý → báo đặc tả, không gọi API', () => {
    const cmp = create({ id: 500, hasIncident: true });
    cmp.form.controls.incidentHandling.setValue('   ');

    cmp.handleSubmit();

    expect(toast.warn).toHaveBeenCalledWith('qualityPreservationBook.incident.handlingRequired');
    expect(data.save).not.toHaveBeenCalled();
  });

  it('Trong thẩm quyền: không gửi Hình thức trình; file cũ giữ id, file mới upload LẦN LƯỢT theo thứ tự dòng', () => {
    const cmp = create({
      id: 500,
      hasIncident: true,
      incidentFiles: [{ documentId: 77, fileId: 5, fileName: 'cu.pdf' }],
    });
    pick(cmp, 'moi-1.png');
    pick(cmp, 'moi-2.pdf');
    cmp.form.controls.incidentHandling.setValue('  Đã khử trùng lại kho  ');

    cmp.handleSubmit();

    expect(data.uploadFile).toHaveBeenCalledTimes(2);
    expect(sentBody()).toEqual({
      incidentScope: 'IN_AUTHORITY',
      incidentSubmitForm: null,
      incidentHandling: 'Đã khử trùng lại kho',
      documentIds: [77, 901, 902],
    });
    expect(toast.success).toHaveBeenCalledWith('qualityPreservationBook.incident.saved');
    expect(dialogRef.close).toHaveBeenCalledWith(saved);
  });

  it('Ngoài thẩm quyền: gửi kèm Hình thức trình đã chọn', () => {
    const cmp = create({ id: 500, hasIncident: true });
    cmp.form.patchValue({ incidentScope: 'OUT_AUTHORITY', incidentSubmitForm: 'CONG_VAN', incidentHandling: 'Gửi công văn' });

    cmp.handleSubmit();

    expect(sentBody().incidentSubmitForm).toBe('CONG_VAN');
  });

  it('chặn file sai định dạng và file > 20MB; xóa dòng thì không gửi id đó', () => {
    const cmp = create({ id: 500, hasIncident: true, incidentFiles: [{ documentId: 77, fileName: 'cu.pdf' }] });
    pick(cmp, 'bang.xlsx');
    pick(cmp, 'to.pdf', 21 * 1024 * 1024);

    expect(toast.warn).toHaveBeenCalledWith('qualityPreservationBook.incident.fileTypeInvalid');
    expect(toast.warn).toHaveBeenCalledWith('qualityPreservationBook.incident.fileTooLarge');
    expect(cmp.files()).toHaveSize(1);

    cmp.handleRemoveFile(cmp.files()[0]);
    cmp.form.controls.incidentHandling.setValue('Xong');
    cmp.handleSubmit();
    expect(sentBody().documentIds).toEqual([]);
  });

  it('upload lỗi → không lưu, không đóng popup, cho bấm Lưu lại', () => {
    const cmp = create({ id: 500, hasIncident: true });
    (data.uploadFile as jasmine.Spy).and.returnValue(throwError(() => new Error('upload')));
    pick(cmp, 'moi.pdf');
    cmp.form.controls.incidentHandling.setValue('Xong');

    cmp.handleSubmit();

    expect(data.save).not.toHaveBeenCalled();
    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(cmp.saving()).toBeFalse();
  });

  // ───── Sổ Vật tư - thiết bị: khối Đối tượng có sự cố / Phụ kiện / Số lượng (So-bao-quan.md 28/10, dòng 201, 205-207, 213) ─────
  describe('Sổ Vật tư - thiết bị', () => {
    const accessory = (id: number, code: string, name: string): PreservationAccessoryOption => ({ id, code, name });
    const tent = accessory(77, 'PK-NB-01', 'Túi đựng nhà bạt');

    function createVttb(log: PreservationLog = { id: 500, hasIncident: true }, accessories: PreservationAccessoryOption[] = [tent]) {
      return create(log, { showAccessoryBlock: true, loadAccessories: () => of(accessories) });
    }

    it('Lương thực / Muối (không bật khối): KHÔNG gửi 4 trường đối tượng, kể cả khi form có giá trị', () => {
      const cmp = create({ id: 500, hasIncident: true });
      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentAccessoryId: 77, incidentQty: 5, incidentHandling: 'Xong' });

      cmp.handleSubmit();

      expect(sentBody()).toEqual({
        incidentScope: 'IN_AUTHORITY',
        incidentSubmitForm: null,
        incidentHandling: 'Xong',
        documentIds: [],
      });
      expect(cmp.isAccessory()).toBeFalse();
    });

    it('mặc định đối tượng Hàng hóa, chưa hiện ô Phụ kiện; chọn Phụ kiện thì hiện ô Phụ kiện và đổi nhãn ô Số lượng', () => {
      const cmp = createVttb();

      expect(cmp.form.controls.incidentTarget.value).toBe('GOODS');
      expect(cmp.isAccessory()).toBeFalse();
      expect(cmp.qtyLabelKey()).toBe('qualityPreservationBook.incident.qtyGoods');

      cmp.form.controls.incidentTarget.setValue('ACCESSORY');
      expect(cmp.isAccessory()).toBeTrue();
      expect(cmp.qtyLabelKey()).toBe('qualityPreservationBook.incident.qtyAccessory');
    });

    it('Hàng hóa + Số lượng 5: gửi GOODS + SL, không có phụ kiện', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentQty: 5, incidentHandling: 'Đã thay' });

      cmp.handleSubmit();

      expect(sentBody()).toEqual(
        jasmine.objectContaining({
          incidentTarget: 'GOODS',
          incidentAccessoryId: null,
          incidentAccessoryName: null,
          incidentQty: 5,
        }),
      );
    });

    it('chọn Phụ kiện: gửi id + "Tên (Mã)" để BE lưu sẵn; Số lượng để trống thì gửi null', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentAccessoryId: 77, incidentHandling: 'Đã thay túi' });

      cmp.handleSubmit();

      expect(sentBody()).toEqual(
        jasmine.objectContaining({
          incidentTarget: 'ACCESSORY',
          incidentAccessoryId: 77,
          incidentAccessoryName: 'Túi đựng nhà bạt (PK-NB-01)',
          incidentQty: null,
        }),
      );
    });

    it('đổi lại về Hàng hóa thì bỏ phụ kiện đã chọn khỏi body', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentAccessoryId: 77, incidentHandling: 'x' });
      cmp.form.controls.incidentTarget.setValue('GOODS');

      cmp.handleSubmit();

      expect(sentBody().incidentTarget).toBe('GOODS');
      expect(sentBody().incidentAccessoryId).toBeNull();
      expect(sentBody().incidentAccessoryName).toBeNull();
    });

    it('chọn Phụ kiện mà chưa chọn phụ kiện nào → "Vui lòng chọn Phụ kiện có sự cố.", không gọi API', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentHandling: 'x' });

      cmp.handleSubmit();

      expect(toast.warn).toHaveBeenCalledOnceWith('qualityPreservationBook.incident.accessoryRequired');
      expect(data.save).not.toHaveBeenCalled();
    });

    it('khối đầu kiểm TRƯỚC Phạm vi / Kết quả xử lý: thiếu cả hai thì báo lỗi của khối đầu', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentHandling: '' });

      cmp.handleSubmit();

      expect(toast.warn).toHaveBeenCalledOnceWith('qualityPreservationBook.incident.accessoryRequired');
    });

    it('Số lượng có nhập phải là số nguyên > 0: 0, âm, thập phân bị chặn (câu theo đối tượng); trống thì được', () => {
      const cmp = createVttb();
      cmp.form.patchValue({ incidentHandling: 'x' });

      for (const bad of [0, -3, 1.5]) {
        toast.warn.calls.reset();
        cmp.form.controls.incidentQty.setValue(bad);
        cmp.handleSubmit();
        expect(toast.warn).withContext(`${bad}`).toHaveBeenCalledOnceWith('qualityPreservationBook.incident.qtyInvalidGoods');
      }
      expect(data.save).not.toHaveBeenCalled();

      cmp.form.patchValue({ incidentTarget: 'ACCESSORY', incidentAccessoryId: 77, incidentQty: 0 });
      toast.warn.calls.reset();
      cmp.handleSubmit();
      expect(toast.warn).toHaveBeenCalledOnceWith('qualityPreservationBook.incident.qtyInvalidAccessory');

      cmp.form.controls.incidentQty.setValue(null);
      cmp.handleSubmit();
      expect(data.save).toHaveBeenCalledTimes(1);
    });

    it('phụ kiện nạp từ danh mục sắp theo Mã, hiển thị "Tên (Mã)"', () => {
      const cmp = createVttb(undefined, [accessory(2, 'PK-B', 'Dây'), accessory(1, 'PK-A', 'Cọc')]);

      expect(cmp.accessoryOptions().map((option) => option.label)).toEqual(['Cọc (PK-A)', 'Dây (PK-B)']);
    });

    it('hàng hóa chưa có phụ kiện nào trong danh mục: ô Phụ kiện không có lựa chọn và hiện chú thích', () => {
      const cmp = createVttb(undefined, []);

      expect(cmp.accessoryOptions()).toEqual([]);
      expect(cmp.noAccessory()).toBeFalse(); // chưa chọn Phụ kiện thì chưa hiện chú thích
      cmp.form.controls.incidentTarget.setValue('ACCESSORY');
      expect(cmp.noAccessory()).toBeTrue();
    });

    it('mở lại dòng đã lưu có phụ kiện nay đã Hết hiệu lực: vẫn hiện giá trị đã lưu và giữ khi Lưu lại', () => {
      const cmp = createVttb(
        {
          id: 500,
          hasIncident: true,
          incidentTarget: 'ACCESSORY',
          incidentAccessoryId: 99,
          incidentAccessoryName: 'Dây buộc cũ (PK-OLD)',
          incidentQty: 3,
          incidentHandling: 'Đã thay',
        },
        [tent],
      );

      expect(cmp.form.controls.incidentTarget.value).toBe('ACCESSORY');
      expect(cmp.form.controls.incidentAccessoryId.value).toBe(99);
      expect(cmp.form.controls.incidentQty.value).toBe(3);
      expect(cmp.accessoryOptions().map((option) => option.value)).toEqual([77, 99]);

      cmp.handleSubmit();

      expect(sentBody()).toEqual(
        jasmine.objectContaining({ incidentAccessoryId: 99, incidentAccessoryName: 'Dây buộc cũ (PK-OLD)', incidentQty: 3 }),
      );
    });

    it('nạp phụ kiện lỗi coi như rỗng, popup vẫn dùng được', () => {
      const cmp = create(
        { id: 500, hasIncident: true },
        { showAccessoryBlock: true, loadAccessories: () => throwError(() => new Error('500')) },
      );

      expect(cmp.accessoryOptions()).toEqual([]);
      cmp.form.patchValue({ incidentHandling: 'x' });
      cmp.handleSubmit();
      expect(data.save).toHaveBeenCalledTimes(1);
    });
  });
});
