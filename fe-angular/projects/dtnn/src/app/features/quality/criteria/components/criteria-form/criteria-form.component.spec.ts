import { ElementRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { QualityFileDownloadService } from '../../../shared/services/quality-file-download.service';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import type {
  QualityCriteriaFormData,
  QualityCriteriaGoodsNode,
  QualityCriteriaSet,
  QualityCriteriaSetRequest,
} from '../../dto/quality-criteria.dto';
import { QualityCriteriaFacade } from '../../quality-criteria.facade';
import { QualityCriteriaService } from '../../services/quality-criteria.service';
import { CriteriaFormComponent } from './criteria-form.component';

/**
 * Hành vi của form Thêm/Sửa bộ chỉ tiêu theo md 21/10 (màn Yêu cầu về chất lượng hàng) và md 12/10 (màn nhà kho).
 *
 * Test ở mức LỚP (không dựng template): form chỉ có logic khoá ô / kiểm hợp lệ / dựng payload, còn template chỉ nối
 * vào đó. Dựng bằng `runInInjectionContext` để field `inject()` chạy, không cần module UI.
 */
describe('CriteriaFormComponent', () => {
  const NODE: QualityCriteriaGoodsNode = {
    goodsId: 8,
    goodsCode: '0101',
    goodsName: 'Gạo tẻ',
    categoryId: 2,
    categoryName: 'Lương thực',
  };

  let service: jasmine.SpyObj<QualityCriteriaService>;
  /** "Quy chuẩn, tiêu chuẩn" của tên hàng mà `goodsLegalDoc` trả — rỗng = hàng chưa khai. */
  let goodsLegalDoc = '';

  const record = (over: Partial<QualityCriteriaSet> = {}): QualityCriteriaSet => ({
    id: 5,
    criteriaCode: 'CTH-0005',
    criteriaSetName: 'Bộ cũ',
    status: 1,
    ...over,
  });

  beforeEach(() => {
    goodsLegalDoc = '';
    service = jasmine.createSpyObj<QualityCriteriaService>('QualityCriteriaService', [
      'items',
      'attachments',
      'save',
      'syncAttachments',
    ]);
    service.items.and.returnValue(of([]));
    service.attachments.and.returnValue(of([]));
    service.save.and.callFake((payload: QualityCriteriaSetRequest) => of(record({ id: payload.id ?? 99 })));
    service.syncAttachments.and.returnValue(of([]));

    TestBed.configureTestingModule({
      providers: [
        { provide: QualityCriteriaService, useValue: service },
        {
          provide: QualityOptionService,
          useValue: {
            goodsCategories: () => of([]),
            goodsOptions: () => of([]),
            domainOptions: (_type: string, fallback: unknown[]) => of(fallback),
            goodsLegalDoc: () => of(goodsLegalDoc),
          },
        },
        // Form dựng bằng `new` trong injection context, không qua TestBed.createComponent — cấp thẻ chủ giả cho `focus*`.
        { provide: ElementRef, useValue: new ElementRef(document.createElement('div')) },
        { provide: QualityFileDownloadService, useValue: {} },
        { provide: QualityCriteriaFacade, useValue: {} },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
  });

  /** Dựng form và chạy `ngOnInit` với dữ liệu màn truyền vào. */
  const create = (data: Partial<QualityCriteriaFormData>): CriteriaFormComponent => {
    const component = TestBed.runInInjectionContext(() => new CriteriaFormComponent());
    component.data = {
      mode: 'add',
      goodsTree: true,
      warehouseScope: false,
      criteriaGroup: 'HANG',
      ...data,
    };
    component.ngOnInit();
    return component;
  };

  const savedPayload = (): QualityCriteriaSetRequest => service.save.calls.mostRecent().args[0];

  describe('Thêm mới bộ chất lượng hàng (HANG, có cây)', () => {
    it('khoá Mã/Loại hàng/Tên hàng/Ngày hiệu lực/Văn bản pháp lý và điền Loại hàng + Tên hàng theo node đang chọn', () => {
      const form = create({ goodsNode: NODE });

      for (const name of ['criteriaCode', 'goodsCategoryId', 'goodsId', 'effectiveDate', 'legalDoc']) {
        expect(form.form.get(name)?.disabled).withContext(name).toBeTrue();
      }
      expect(form.form.get('criteriaSetName')?.enabled).toBeTrue();
      expect(form.form.get('expiryDate')?.enabled).toBeTrue();
      expect(form.form.get('applyScope')?.enabled).toBeTrue();
      expect(form.form.getRawValue().goodsId).toBe(8);
      expect(form.form.getRawValue().goodsCategoryId).toBe(2);
      expect(form.lockedCode).toBe('0101');
      expect(form.lockedCategoryName).toBe('Lương thực');
      expect(form.lockedGoodsName).toBe('Gạo tẻ');
    });

    it('Ngày hiệu lực mặc định là hôm nay; bảng đính kèm có sẵn 1 dòng trống', () => {
      const form = create({ goodsNode: NODE });

      const effective = form.form.getRawValue().effectiveDate as Date;
      expect(effective.toDateString()).toBe(new Date().toDateString());
      expect(form.attachments()).toHaveSize(1);
      expect(form.attachments()[0].description).toBe('');
    });

    it('Ngày hết hiệu lực KHÔNG bắt buộc: chỉ cần Tên bộ + Điều kiện áp dụng là hợp lệ, không cần Hình thức bảo quản', () => {
      const form = create({ goodsNode: NODE });
      expect(form.form.valid).toBeFalse();

      form.form.patchValue({ criteriaSetName: 'Bộ chất lượng Gạo tẻ', applyScope: 'NhapHang' });

      expect(form.form.get('expiryDate')?.value).toBeNull();
      expect(form.form.valid).toBeTrue();
    });

    it('Ngày hết hiệu lực nhỏ hơn Ngày hiệu lực thì báo lỗi expiryBeforeEffective; bằng hoặc lớn hơn thì hợp lệ', () => {
      const form = create({ goodsNode: NODE });
      const expiry = form.form.get('expiryDate');
      const effective = form.form.getRawValue().effectiveDate as Date;

      expiry?.setValue(new Date(effective.getFullYear(), effective.getMonth(), effective.getDate() - 1));
      expect(expiry?.hasError('expiryBeforeEffective')).toBeTrue();

      expiry?.setValue(new Date(effective.getFullYear(), effective.getMonth(), effective.getDate()));
      expect(expiry?.errors).toBeNull();

      expiry?.setValue(new Date(effective.getFullYear(), effective.getMonth(), effective.getDate() + 30));
      expect(expiry?.errors).toBeNull();

      expiry?.setValue(null);
      expect(expiry?.errors).toBeNull();
    });

    it('Lưu: gửi mã rỗng (backend tự sinh), nhóm HANG, hàng + loại hàng của node, không có ngày hết hiệu lực', () => {
      const form = create({ goodsNode: NODE });
      form.form.patchValue({ criteriaSetName: 'Bộ chất lượng Gạo tẻ', applyScope: 'XuatHang' });
      const emitted: (string | undefined)[] = [];
      form.saved.subscribe((result) => emitted.push(result.savedMode));

      form.handleSubmit();

      expect(savedPayload()).toEqual(
        jasmine.objectContaining({
          id: undefined,
          criteriaCode: '',
          criteriaGroup: 'HANG',
          goodsId: 8,
          goodsCategoryId: 2,
          applyScope: 'XuatHang',
          expiryDate: null,
          riceType: null,
          brokenRate: null,
          preservationMethods: [],
        }),
      );
      expect(savedPayload().effectiveDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);
      // Dòng đính kèm trống không được lưu.
      expect(service.syncAttachments).not.toHaveBeenCalled();
      expect(emitted).toEqual(['add']);
    });

    it('Lưu khi Tên bộ trống: không gọi API', () => {
      const form = create({ goodsNode: NODE });
      form.form.patchValue({ applyScope: 'NhapHang' });

      form.handleSubmit();

      expect(service.save).not.toHaveBeenCalled();
    });
  });

  describe('Hủy', () => {
    it('quay lại ngay, KHÔNG hỏi xác nhận kể cả khi form đã sửa (md: "Không lưu, không hỏi xác nhận")', () => {
      const form = create({ goodsNode: NODE });
      form.form.patchValue({ criteriaSetName: 'đã gõ dở' });
      form.form.markAsDirty();
      let cancelled = 0;
      form.cancelled.subscribe(() => cancelled++);

      form.handleCancel();

      expect(cancelled).toBe(1);
    });
  });

  describe('Sửa bộ chất lượng hàng (HANG, có cây)', () => {
    const stored = record({
      criteriaCode: 'CTH-0005',
      goodsCode: '0101',
      goodsId: 8,
      goodsName: 'Gạo tẻ',
      goodsCategoryId: 2,
      goodsCategoryName: 'Lương thực',
      applyScope: 'NhapHang',
      effectiveDate: '2026-01-05',
      expiryDate: '2026-12-31',
      legalDoc: 'QCVN 01:2020/BTC',
      riceType: 'Gạo hạt dài',
      brokenRate: '10%',
    });

    it('khoá Mã/Loại hàng/Tên hàng/Ngày hiệu lực, giữ giá trị đã lưu; sửa được Tên bộ/Ngày hết hiệu lực/Điều kiện', () => {
      const form = create({ mode: 'edit', editData: stored });

      for (const name of ['criteriaCode', 'goodsCategoryId', 'goodsId', 'effectiveDate', 'legalDoc']) {
        expect(form.form.get(name)?.disabled).withContext(name).toBeTrue();
      }
      expect(form.form.get('criteriaSetName')?.enabled).toBeTrue();
      expect(form.form.get('expiryDate')?.enabled).toBeTrue();
      expect(form.form.get('applyScope')?.enabled).toBeTrue();
      expect(form.lockedCode).toBe('0101');
      expect(form.form.getRawValue().goodsId).toBe(8);
      expect(form.form.getRawValue().criteriaCode).toBe('CTH-0005');
      // Hàng chưa khai "Quy chuẩn, tiêu chuẩn" → giữ giá trị đã lưu (md: Sửa).
      expect(form.legalDocText()).toBe('QCVN 01:2020/BTC');
      // Không có vùng chỉ tiêu con trong form nên không tải chỉ tiêu con.
      expect(service.items).not.toHaveBeenCalled();
    });

    it('Văn bản pháp lý tự điền lại theo "Quy chuẩn, tiêu chuẩn" của Tên hàng hóa (md 21/10)', () => {
      goodsLegalDoc = 'QCVN 06:2019/BTC';
      expect(create({ mode: 'edit', editData: stored }).legalDocText()).toBe('QCVN 06:2019/BTC');
      expect(create({ mode: 'add', goodsNode: NODE }).legalDocText()).toBe('QCVN 06:2019/BTC');
    });

    it('Tên bộ chỉ tiêu chỉ có khoảng trắng tính là bỏ trống, không gửi lưu', () => {
      const form = create({ mode: 'edit', editData: stored });
      form.form.patchValue({ criteriaSetName: '   ' });

      form.handleSubmit();

      expect(form.form.get('criteriaSetName')?.hasError('required')).toBeTrue();
      expect(service.save).not.toHaveBeenCalled();
    });

    it('Lưu: giữ nguyên Loại hạt / Tỉ lệ tấm đã lưu của bộ cũ (form không còn hai ô này nhưng không được xóa dữ liệu)', () => {
      const form = create({ mode: 'edit', editData: stored });
      expect(form.showRiceType()).toBeFalse();
      expect(form.showBrokenRate()).toBeFalse();

      form.handleSubmit();

      expect(savedPayload()).toEqual(
        jasmine.objectContaining({
          id: 5,
          criteriaCode: 'CTH-0005',
          goodsId: 8,
          riceType: 'Gạo hạt dài',
          brokenRate: '10%',
          expiryDate: '2026-12-31',
        }),
      );
    });

    it('xóa Ngày hết hiệu lực khi sửa (để trống = không có hạn) vẫn lưu được', () => {
      const form = create({ mode: 'edit', editData: stored });

      form.form.patchValue({ expiryDate: null });
      form.handleSubmit();

      expect(savedPayload().expiryDate).toBeNull();
    });
  });

  describe('Màn nhà kho (KHO, có cây) vẫn giữ luật riêng', () => {
    it('Hình thức bảo quản vẫn BẮT BUỘC và được gửi đi; chưa chọn thì form không hợp lệ', () => {
      const form = create({ goodsNode: NODE, warehouseScope: true, criteriaGroup: 'KHO' });
      // `addValidators` không tự tính lại trạng thái; ngoài trình duyệt directive `formControlName` làm việc này khi dựng
      // template — test không dựng template nên tự gọi.
      form.form.get('preservationMethods')?.updateValueAndValidity();
      form.form.patchValue({ criteriaSetName: 'Bộ nhà kho Gạo tẻ', applyScope: 'NhapHang' });
      expect(form.form.valid).toBeFalse();

      form.form.patchValue({ preservationMethods: ['BaoQuanLanh'] });
      expect(form.form.valid).toBeTrue();

      form.handleSubmit();
      expect(savedPayload()).toEqual(
        jasmine.objectContaining({ criteriaGroup: 'KHO', preservationMethods: ['BaoQuanLanh'], criteriaCode: '' }),
      );
    });
  });

  describe('Cấu hình không cây (cờ goodsTree tắt)', () => {
    it('Mã/Loại hàng/Tên hàng/Ngày hiệu lực không bị khoá và vẫn dùng ô nhập tay, còn Ngày hết hiệu lực vẫn không bắt buộc', () => {
      const form = create({ goodsTree: false });

      expect(form.form.get('criteriaCode')?.enabled).toBeTrue();
      expect(form.form.get('goodsCategoryId')?.enabled).toBeTrue();
      expect(form.form.get('effectiveDate')?.enabled).toBeTrue();
      expect(form.form.get('expiryDate')?.hasError('required')).toBeFalse();
      expect(form.autoCode()).toBeFalse();
    });
  });
});
