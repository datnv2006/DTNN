import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CommonDialogService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { provideTranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, Subject } from 'rxjs';
import { newAttachmentRow } from '../ministry-attachment-table/ministry-attachment-table.component';
import { MINISTRY_ATTACHMENT_MAX_BYTES } from '../../ministry.const';
import type { MinistryFormMode, MinistryRecord } from '../../ministry.dto';
import type { MinistryFacadeBase } from '../../ministry.facade';
import { MinistryFormDialogComponent } from './ministry-form-dialog.component';

const day = (offset = 0): Date => {
  const d = new Date();
  d.setDate(d.getDate() + offset);
  return new Date(d.getFullYear(), d.getMonth(), d.getDate());
};

describe('MinistryFormDialogComponent', () => {
  let fixture: ComponentFixture<MinistryFormDialogComponent>;
  let component: MinistryFormDialogComponent;
  let facade: jasmine.SpyObj<MinistryFacadeBase>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let close: jasmine.Spy;

  const goods = [{ id: 10, code: 'GAO', name: 'Gạo', label: 'GAO — Gạo', uom: 'kg' }];
  const saved = { id: 5 } as MinistryRecord;

  const fillValid = () => {
    component.form.controls.ministryCode.setValue('BQP');
    component.form.controls.goodsCategoryId.setValue(1);
    component.form.controls.goodsId.setValue(10);
    component.form.patchValue({ date: day(), method: 'XUAT_BAN', qty: 80, unitPrice: 500, note: '  ghi chú  ' });
    component.handleWarehouseSelected({ key: '100', label: 'K1', data: 100 });
  };

  const build = async (mode: MinistryFormMode = 'create', record?: MinistryRecord) => {
    facade = jasmine.createSpyObj('MinistryFacade', [
      'categories',
      'goods',
      'warehouses',
      'getRecord',
      'save',
      'uploadDocument',
      'downloadAttachment',
    ]) as jasmine.SpyObj<MinistryFacadeBase>;
    Object.assign(facade, {
      config: { i18n: 'ministryExport', direction: 'EXPORT' },
      ministries: signal([]),
      methods: signal([]),
      params: signal({ validDays: 7, lockDays: 7 }),
    });
    facade.categories.and.returnValue(of([{ id: 1, code: 'LT', name: 'Lương thực', label: 'LT — Lương thực', uom: null }]));
    facade.goods.and.returnValue(of(goods));
    facade.warehouses.and.returnValue(of([{ value: 100, label: 'Kho 1', code: 'K1' }]));
    facade.save.and.returnValue(of(saved));
    if (record) {
      facade.getRecord.and.returnValue(of(record));
    }
    feedback = jasmine.createSpyObj('CrudFeedbackService', ['showLocalError']);
    close = jasmine.createSpy('close');
    await TestBed.configureTestingModule({
      imports: [MinistryFormDialogComponent],
      providers: [
        provideTranslateService(),
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: DynamicDialogRef, useValue: { close } },
        {
          provide: DynamicDialogConfig,
          useValue: { data: { facade, mode, id: record?.id, defaultMinistryCode: 'BQP' } },
        },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(MinistryFormDialogComponent);
    component = fixture.componentInstance;
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();
  };

  afterEach(() => fixture?.nativeElement.remove());

  it('Thêm mới: Bộ chọn sẵn theo Bộ đang lọc, Ngày mặc định TRỐNG, con bị khoá khi cha trống', async () => {
    await build();
    expect(component.form.controls.ministryCode.value).toBe('BQP');
    expect(component.form.controls.date.value).toBeNull();
    expect(component.form.controls.goodsCategoryId.enabled).toBeTrue();
    expect(component.form.controls.goodsId.disabled).toBeTrue();
    expect(component.form.controls.warehouseId.enabled).toBeTrue();
  });

  it('tiêu đề đúng md theo chế độ (Xuất)', async () => {
    await build();
    expect(component.title).toBe('ministryExport.form.addTitle');
  });

  it('đổi Bộ → xoá Danh mục / Tên hàng / Kho đã chọn và khoá lại Tên hàng', async () => {
    await build();
    fillValid();
    component.form.controls.ministryCode.setValue('BCT');
    expect(component.form.controls.goodsCategoryId.value).toBeNull();
    expect(component.form.controls.goodsId.value).toBeNull();
    expect(component.form.controls.warehouseId.value).toBeNull();
    expect(component.form.controls.goodsId.disabled).toBeTrue();
  });

  it('chọn Tên hàng → tự điền Đơn vị tính; Giá trị = Số lượng × Đơn giá và tự cập nhật', async () => {
    await build();
    component.form.controls.goodsCategoryId.setValue(1);
    component.form.controls.goodsId.setValue(10);
    expect(component.form.controls.uom.value).toBe('kg');
    component.form.patchValue({ qty: 12, unitPrice: 1500 });
    expect(component.amountText()).toBe('18.000');
    component.form.controls.qty.setValue(20);
    expect(component.amountText()).toBe('30.000');
  });

  it('thiếu trường bắt buộc → không gọi save, các ô được đánh dấu lỗi', async () => {
    await build();
    component.handleSubmit();
    expect(facade.save).not.toHaveBeenCalled();
    expect(component.form.controls.method.touched).toBeTrue();
  });

  it('Lưu hợp lệ → save đúng payload (files gửi kèm Nội dung) và đóng với savedMode=create', async () => {
    await build();
    fillValid();
    component.fileRows.push(newAttachmentRow({ content: ' Hợp đồng ', documentId: 77, fileName: 'a.pdf' }));
    component.fileRows.push(newAttachmentRow());

    component.handleSubmit();

    const [mode, id, body] = facade.save.calls.mostRecent().args;
    expect(mode).toBe('create');
    expect(id).toBeUndefined();
    expect(body.qty).toBe(80);
    expect(body.unitPrice).toBe(500);
    expect(body.warehouseId).toBe(100);
    expect(body.note).toBe('ghi chú');
    expect(body.files).toEqual([{ documentId: 77, content: 'Hợp đồng' }]);
    expect(close).toHaveBeenCalledWith({ savedMode: 'create', ministryCode: 'BQP' });
  });

  it('ngày tương lai → futureDate; cũ hơn N ngày → pastWindow', async () => {
    await build();
    const date = component.form.controls.date;
    date.setValue(day(1));
    expect(date.hasError('futureDate')).toBeTrue();
    date.setValue(day(-8));
    expect(date.hasError('pastWindow')).toBeTrue();
    date.setValue(day(-7));
    expect(date.valid).toBeTrue();
  });

  it('Số lượng / Đơn giá = 0 → lỗi positive (Đơn giá cũng phải > 0)', async () => {
    await build();
    component.form.patchValue({ qty: 0, unitPrice: 0 });
    expect(component.form.controls.qty.hasError('positive')).toBeTrue();
    expect(component.form.controls.unitPrice.hasError('positive')).toBeTrue();
  });

  it('chưa chọn kho → lỗi required ở ô Kho dự trữ', async () => {
    await build();
    fillValid();
    component.handleWarehouseSelected(null);
    component.handleSubmit();
    expect(component.form.controls.warehouseId.hasError('required')).toBeTrue();
    expect(facade.save).not.toHaveBeenCalled();
  });

  it('chế độ Xem: nạp theo getRecord, form khoá, Lưu không gọi save', async () => {
    await build('view', {
      id: 5,
      ministryCode: 'BQP',
      date: '2026-10-20',
      method: 'XUAT_BAN',
      goodsCategoryId: 1,
      goodsId: 10,
      uom: 'kg',
      qty: 3,
      unitPrice: 4,
      amount: 12,
      warehouseId: 100,
      note: 'x',
      files: [{ documentId: 1, fileId: 2, fileName: 'a.pdf', fileSize: 1, content: 'Nội dung' }],
    } as MinistryRecord);
    expect(facade.getRecord).toHaveBeenCalledWith(5);
    expect(component.form.disabled).toBeTrue();
    expect(component.form.controls.qty.value).toBe(3);
    expect(component.fileRows.length).toBe(1);
    expect(component.fileRows.disabled).toBeTrue();
    expect(component.fileRows.at(0).disabled).toBeTrue();
    expect(component.form.controls.uom.value).toBe('kg');
    component.handleSubmit();
    expect(facade.save).not.toHaveBeenCalled();
  });

  const pick = (file: File) => component.handleFileSelected({ index: 0, file });

  it('bảo mật: tệp đuôi nguy hiểm hoặc quá 20MB bị chặn, không upload', async () => {
    await build();
    component.addFileRow();
    pick(new File(['x'], 'virus.exe'));
    pick(new File(['x'], 'shell.html'));
    const big = new File(['x'], 'a.pdf');
    Object.defineProperty(big, 'size', { value: MINISTRY_ATTACHMENT_MAX_BYTES + 1 });
    pick(big);
    expect(facade.uploadDocument).not.toHaveBeenCalled();
    expect(feedback.showLocalError).toHaveBeenCalledTimes(3);
  });

  it('tệp hợp lệ → upload qua facade và gắn documentId + tên file vào dòng', async () => {
    await build();
    component.addFileRow();
    facade.uploadDocument.and.returnValue(of({ documentId: 42 }));
    pick(new File(['x'], 'bien-ban.pdf'));
    expect(component.fileRows.at(0).getRawValue().documentId).toBe(42);
    expect(component.fileRows.at(0).getRawValue().fileName).toBe('bien-ban.pdf');
  });

  it('xoá dòng trong lúc tải: tệp không rơi sang dòng khác', async () => {
    await build();
    component.addFileRow();
    component.addFileRow();
    const upload = new Subject<{ documentId: number }>();
    facade.uploadDocument.and.returnValue(upload);
    const first = component.fileRows.at(0);
    pick(new File(['x'], 'a.pdf'));
    component.removeFileRow(0);
    upload.next({ documentId: 5 });
    expect(component.fileRows.length).toBe(1);
    expect(component.fileRows.at(0).getRawValue().documentId).toBeNull();
    expect(first.getRawValue().documentId).toBe(5);
  });
});
