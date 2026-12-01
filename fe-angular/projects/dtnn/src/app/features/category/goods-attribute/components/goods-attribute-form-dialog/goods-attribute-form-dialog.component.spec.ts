import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { GoodsRow, OptionItem } from '../../constants/goods-attribute.const';
import { GoodsAttribute } from '../../dto/goods-attribute.dto';
import { GoodsAttributeService } from '../../services/goods-attribute.service';
import { GoodsAttributeFormDialogComponent } from './goods-attribute-form-dialog.component';

describe('GoodsAttributeFormDialogComponent — cascade Loại hàng → Tên hàng → Quy cách', () => {
  let service: jasmine.SpyObj<GoodsAttributeService>;

  const categories: OptionItem<number | null>[] = [
    { value: 0, label: 'Tất cả', displayLabel: 'Tất cả' },
    { value: 1, label: 'Lương thực', displayLabel: '01 - Lương thực', rawName: 'Lương thực' },
    { value: 2, label: 'Vật tư, thiết bị cứu hộ, cứu nạn', displayLabel: '02 - Vật tư', rawName: 'Vật tư, thiết bị cứu hộ, cứu nạn' },
  ];
  const rows: GoodsRow[] = [
    { id: 10, name: 'Áo phao', parentId: null },
    { id: 11, name: 'Xuồng', parentId: null },
    { id: 20, name: 'Áo phao người lớn', parentId: 10 },
    { id: 30, name: 'Xuồng 4 chỗ', parentId: 11 },
  ];

  function create(data: { mode: string; editData?: GoodsAttribute }): GoodsAttributeFormDialogComponent {
    service = jasmine.createSpyObj<GoodsAttributeService>('GoodsAttributeService', [
      'getGoodsCategoryOptions',
      'getGoodsRows',
      'getById',
      'create',
      'update',
      'resolveGoodsLabel',
    ]);
    service.getGoodsCategoryOptions.and.returnValue(of(categories));
    service.getGoodsRows.and.returnValue(of(rows));
    service.getById.and.returnValue(of({} as GoodsAttribute));
    service.create.and.returnValue(of({} as GoodsAttribute));
    service.update.and.returnValue(of({} as GoodsAttribute));

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: GoodsAttributeService, useValue: service },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    // Chỉ kiểm logic form — bỏ template để khỏi kéo cả bộ cmm-* của core.
    TestBed.overrideComponent(GoodsAttributeFormDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(GoodsAttributeFormDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const values = (opts: OptionItem<number>[]) => opts.map((o) => o.value);

  it('Tên hàng chỉ gồm "Tất cả" + dòng cấp 2; Quy cách trống cho tới khi chọn Tên hàng', () => {
    const cmp = create({ mode: 'add' });
    cmp.form.patchValue({ goodsCategoryId: 2 });

    expect(values(cmp.goodsOptions())).toEqual([0, 10, 11]);
    expect(values(cmp.specOptions())).toEqual([0]);

    cmp.form.patchValue({ goodsId: 10 });
    expect(values(cmp.specOptions())).toEqual([0, 20]);
  });

  it('Quy cách chỉ hiện với loại Vật tư; Lương thực / Tất cả thì ẩn', () => {
    const cmp = create({ mode: 'add' });
    expect(cmp.showSpec()).toBeFalse();

    cmp.form.patchValue({ goodsCategoryId: 2 });
    expect(cmp.showSpec()).toBeTrue();

    cmp.form.patchValue({ goodsCategoryId: 1 });
    expect(cmp.showSpec()).toBeFalse();
  });

  it('đổi Tên hàng ⇒ reset Quy cách; đổi Loại hàng ⇒ reset cả Tên hàng lẫn Quy cách', () => {
    const cmp = create({ mode: 'add' });
    cmp.form.patchValue({ goodsCategoryId: 2 });
    cmp.form.patchValue({ goodsId: 10 });
    cmp.form.patchValue({ specGoodsId: 20 });

    cmp.form.patchValue({ goodsId: 11 });
    expect(cmp.form.get('specGoodsId')?.value).toBe(0);

    cmp.form.patchValue({ specGoodsId: 30 });
    cmp.form.patchValue({ goodsCategoryId: 1 });
    expect(cmp.form.get('goodsId')?.value).toBe(0);
    expect(cmp.form.get('specGoodsId')?.value).toBe(0);
  });

  function fillRequired(cmp: GoodsAttributeFormDialogComponent): void {
    cmp.form.patchValue({ maThuocTinh: 'TT-A', tenThuocTinh: 'Thuộc tính A', kieuDuLieu: 'TEXT' });
  }

  it('payload: gửi goodsId + specGoodsId, KHÔNG gửi manageSerial/status; "Tất cả" (0) ⇒ null', () => {
    const cmp = create({ mode: 'add' });
    fillRequired(cmp);
    cmp.form.patchValue({ goodsCategoryId: 2 });
    cmp.form.patchValue({ goodsId: 10 });
    cmp.form.patchValue({ specGoodsId: 20 });

    cmp.handleSubmit();
    let payload = service.create.calls.mostRecent().args[0];
    expect(payload.goodsId).toBe(10);
    expect(payload.specGoodsId).toBe(20);
    expect('manageSerial' in payload).toBeFalse();
    expect('status' in payload).toBeFalse();
    expect('trangThaiHl' in payload).toBeFalse();

    cmp.form.patchValue({ specGoodsId: 0 });
    cmp.handleSubmit();
    payload = service.create.calls.mostRecent().args[0];
    expect(payload.specGoodsId).toBeNull();
  });

  it('ô Quy cách ẩn (loại Lương thực) ⇒ specGoodsId = null dù control còn giá trị', () => {
    const cmp = create({ mode: 'add' });
    fillRequired(cmp);
    cmp.form.patchValue({ goodsCategoryId: 1 });
    cmp.form.patchValue({ goodsId: 10 });
    cmp.form.get('specGoodsId')?.setValue(20, { emitEvent: false });

    cmp.handleSubmit();

    const payload = service.create.calls.mostRecent().args[0];
    expect(payload.goodsId).toBe(10);
    expect(payload.specGoodsId).toBeNull();
  });

  it('Sửa: nạp goodsId/specGoodsId từ DTO; quy cách đã Hết hiệu lực vẫn hiện đúng tên', () => {
    const cmp = create({
      mode: 'edit',
      editData: {
        id: 7,
        attributeCode: 'TT-A',
        attributeName: 'A',
        dataType: 'TEXT',
        goodsCategoryId: 2,
        goodsId: 10,
        specGoodsId: 99,
        specGoodsName: 'Quy cách cũ',
      },
    });

    expect(cmp.form.get('goodsId')?.value).toBe(10);
    expect(cmp.form.get('specGoodsId')?.value).toBe(99);
    expect(cmp.showSpec()).toBeTrue();
    expect(cmp.specOptions().find((o) => o.value === 99)?.label).toBe('Quy cách cũ');
  });
});

describe('GoodsAttributeFormDialogComponent — bảng File đính kèm + độ dài trường (md 20/10)', () => {
  let service: jasmine.SpyObj<GoodsAttributeService>;
  let toast: jasmine.SpyObj<ToastService>;

  function create(data: { mode: string; editData?: GoodsAttribute }): GoodsAttributeFormDialogComponent {
    service = jasmine.createSpyObj<GoodsAttributeService>('GoodsAttributeService', [
      'getGoodsCategoryOptions',
      'getGoodsRows',
      'getById',
      'create',
      'update',
      'uploadFile',
      'resolveGoodsLabel',
    ]);
    service.getGoodsCategoryOptions.and.returnValue(of([]));
    service.getGoodsRows.and.returnValue(of([]));
    service.getById.and.returnValue(of({} as GoodsAttribute));
    service.create.and.returnValue(of({} as GoodsAttribute));
    service.update.and.returnValue(of({} as GoodsAttribute));
    service.uploadFile.and.returnValue(of({ key: 'category/moi.pdf', originalFilename: 'moi.pdf', size: 3 }));
    toast = jasmine.createSpyObj('ToastService', ['success', 'error']);

    TestBed.configureTestingModule({
      providers: [
        { provide: DynamicDialogRef, useValue: jasmine.createSpyObj('DynamicDialogRef', ['close']) },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: GoodsAttributeService, useValue: service },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    TestBed.overrideComponent(GoodsAttributeFormDialogComponent, { set: { template: '', imports: [] } });
    const fixture = TestBed.createComponent(GoodsAttributeFormDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  function fileEvent(file: File): Event {
    const input = document.createElement('input');
    input.type = 'file';
    Object.defineProperty(input, 'files', { value: [file] });
    return { target: input } as unknown as Event;
  }

  function fillRequired(cmp: GoodsAttributeFormDialogComponent): void {
    cmp.form.patchValue({ maThuocTinh: 'TT-A', tenThuocTinh: 'Thuộc tính A', kieuDuLieu: 'TEXT' });
  }

  it('Lưu: dòng chưa chọn tệp bị bỏ, dòng có tệp gửi kèm Nội dung (đã trim)', () => {
    const cmp = create({ mode: 'add' });
    fillRequired(cmp);
    cmp.addAttachmentRow();
    cmp.addAttachmentRow();
    cmp.updateAttachmentContent(0, '  Hướng dẫn đo  ');
    cmp.onAttachmentFileSelected(fileEvent(new File(['abc'], 'moi.pdf')), 0);
    cmp.updateAttachmentContent(1, 'Dòng không có tệp');

    cmp.handleSubmit();

    const sent = service.create.calls.mostRecent().args[0].fileDinhKem ?? [];
    expect(sent).toHaveSize(1);
    expect(sent[0].name).toBe('moi.pdf');
    expect(sent[0].key).toBe('category/moi.pdf');
    expect(sent[0].content).toBe('Hướng dẫn đo');
  });

  it('chọn tệp sai định dạng ⇒ báo lỗi, dòng vẫn chưa có tệp', () => {
    const cmp = create({ mode: 'add' });
    cmp.addAttachmentRow();

    cmp.onAttachmentFileSelected(fileEvent(new File(['x'], 'du-lieu.exe')), 0);

    expect(toast.error).toHaveBeenCalled();
    expect(cmp.attachments()[0].name).toBe('');
  });

  it('Sửa: tệp đã lưu giữ documentId + Nội dung khi Lưu', () => {
    const cmp = create({
      mode: 'edit',
      editData: {
        id: 7,
        attributeCode: 'TT-A',
        attributeName: 'A',
        dataType: 'TEXT',
        fileDinhKem: [{ fileId: 8, documentId: 70, name: 'cu.pdf', key: 'category/cu.pdf', content: 'Cũ' }],
      },
    });
    cmp.updateAttachmentContent(0, 'Mới');

    cmp.handleSubmit();

    const sent = service.update.calls.mostRecent().args[0].fileDinhKem ?? [];
    expect(sent).toEqual([jasmine.objectContaining({ documentId: 70, fileId: 8, content: 'Mới' })]);
    expect(service.uploadFile).not.toHaveBeenCalled();
  });

  it('Đơn vị đo tối đa 50 ký tự (trước là 30)', () => {
    const cmp = create({ mode: 'add' });
    const unit = cmp.form.get('donViDo');

    unit?.setValue('D'.repeat(50));
    expect(unit?.valid).toBeTrue();
    unit?.setValue('D'.repeat(51));
    expect(unit?.hasError('maxlength')).toBeTrue();
  });
});
