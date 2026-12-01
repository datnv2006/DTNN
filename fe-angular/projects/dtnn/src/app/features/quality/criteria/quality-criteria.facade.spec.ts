import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { QualityOptionService } from '../shared/services/quality-option.service';
import { CRITERIA_GOODS_SCOPE, CRITERIA_WAREHOUSE_SCOPE } from './constants/quality-criteria.const';
import type { QualityCriteriaSet } from './dto/quality-criteria.dto';
import { QualityCriteriaFacade } from './quality-criteria.facade';
import { QualityCriteriaService } from './services/quality-criteria.service';
import { QualityCriteriaStore } from './store/quality-criteria.store';

describe('QualityCriteriaFacade', () => {
  let facade: QualityCriteriaFacade;
  let store: QualityCriteriaStore;
  let service: jasmine.SpyObj<QualityCriteriaService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;

  const row = (over: Partial<QualityCriteriaSet> = {}): QualityCriteriaSet => ({
    id: 1,
    criteriaCode: 'CTK-0001',
    goodsCode: '0101',
    criteriaSetName: 'Bộ nhà kho Gạo tẻ',
    status: 1,
    ...over,
  });
  const page = (rows: QualityCriteriaSet[]) => ({ content: rows, totalElements: rows.length, totalPages: 1, pageSize: 6 });

  /** Tham số của lần gọi `service.search` gần nhất. */
  const lastSearch = () => service.search.calls.mostRecent().args[0];

  beforeEach(() => {
    service = jasmine.createSpyObj<QualityCriteriaService>('QualityCriteriaService', [
      'search',
      'items',
      'delete',
      'exportList',
    ]);
    service.search.and.returnValue(of(page([row()])));
    service.items.and.returnValue(of([]));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));

    TestBed.configureTestingModule({
      providers: [
        QualityCriteriaStore,
        QualityCriteriaFacade,
        { provide: QualityCriteriaService, useValue: service },
        { provide: QualityOptionService, useValue: {} },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warn']) },
        {
          provide: TranslateService,
          useValue: { instant: (key: string, params?: object) => (params ? `${key}${JSON.stringify(params)}` : key) },
        },
      ],
    });
    facade = TestBed.inject(QualityCriteriaFacade);
    store = TestBed.inject(QualityCriteriaStore);
  });

  describe('configure', () => {
    it('màn có cây KHÔNG tải ngay (chờ node gốc đầu tiên) và đặt mặc định 6 dòng/trang', () => {
      facade.configure(CRITERIA_WAREHOUSE_SCOPE);

      expect(service.search).not.toHaveBeenCalled();
      expect(store.getPageSize()).toBe(6);
    });

    it('màn chất lượng hàng (md 21/10) cũng có cây: KHÔNG tải ngay, mặc định 6 dòng/trang, ép nhóm HANG khi tìm', () => {
      facade.configure(CRITERIA_GOODS_SCOPE);

      expect(service.search).not.toHaveBeenCalled();
      expect(store.getPageSize()).toBe(6);

      facade.search({ goodsIds: [11] });

      expect(lastSearch().criteriaGroup).toBe('HANG');
      expect(lastSearch().goodsIds).toEqual([11]);
      expect(lastSearch().pageSize).toBe(6);
    });

    it('màn không cây (cấu hình cũ, cờ tắt) vẫn tải ngay trang đầu với cỡ trang mặc định của phân hệ', () => {
      facade.configure({ ...CRITERIA_GOODS_SCOPE, goodsTree: false, defaultPageSize: undefined });

      expect(service.search).toHaveBeenCalledTimes(1);
      expect(lastSearch().criteriaGroup).toBe('HANG');
      expect(store.getPageSize()).toBe(10);
    });
  });

  describe('lọc theo node cây', () => {
    beforeEach(() => facade.configure(CRITERIA_WAREHOUSE_SCOPE));

    it('search gửi kèm goodsIds của node và ép nhóm KHO', () => {
      facade.search({ keyword: 'gao', goodsIds: [11, 12] });

      expect(lastSearch().goodsIds).toEqual([11, 12]);
      expect(lastSearch().criteriaGroup).toBe('KHO');
      expect(lastSearch().page).toBe(1);
    });

    it('goodsIds rỗng được giữ nguyên (node không có hàng ≠ không lọc)', () => {
      facade.search({ goodsIds: [] });

      expect(lastSearch().goodsIds).toEqual([]);
    });

    it('Làm mới xóa ô tìm nhanh + lọc nâng cao nhưng GIỮ node cây đang chọn', () => {
      facade.search({ keyword: 'gao', applyScope: 'NhapHang', status: 1, goodsIds: [11] });

      facade.resetFilter();

      const params = lastSearch();
      expect(params.goodsIds).toEqual([11]);
      expect(params.keyword).toBeUndefined();
      expect(params.applyScope).toBeUndefined();
      expect(params.status).toBeUndefined();
      expect(params.page).toBe(1);
    });

    it('Làm mới khi chưa có node nào thì không lọc theo cây', () => {
      facade.search({ keyword: 'gao' });

      facade.resetFilter();

      expect(lastSearch().goodsIds).toBeUndefined();
    });

    it('đổi node thì chọn lại và mở chỉ tiêu con của dòng ĐẦU TIÊN của kết quả mới', () => {
      facade.search({ goodsIds: [11] });
      expect(store.getSelectedSet()?.id).toBe(1);

      service.search.and.returnValue(of(page([row({ id: 9, goodsCode: '0202' })])));
      facade.search({ goodsIds: [20] });

      expect(store.getSelectedSet()?.id).toBe(9);
      expect(service.items).toHaveBeenCalledWith(9);
    });

    it('node không có dòng nào thì đóng khung yêu cầu về nhà kho', () => {
      facade.search({ goodsIds: [11] });
      service.search.and.returnValue(of(page([])));

      facade.search({ goodsIds: [99] });

      expect(store.getSelectedSet()).toBeNull();
    });
  });

  describe('xuất danh sách', () => {
    /** Chặn việc tải file thật và trả về tên file mà facade đặt cho thẻ <a download>. */
    const captureDownloadName = (): (() => string) => {
      let downloaded = '';
      const realCreate = document.createElement.bind(document);
      spyOn(document, 'createElement').and.callFake((tag: string) => {
        const el = realCreate(tag);
        if (tag === 'a') {
          Object.defineProperty(el, 'click', { value: () => { downloaded = (el as HTMLAnchorElement).download; } });
        }
        return el;
      });
      spyOn(URL, 'createObjectURL').and.returnValue('blob:x');
      spyOn(URL, 'revokeObjectURL');
      return () => downloaded;
    };

    it('màn kho xuất theo đúng điều kiện lọc gồm cả node cây, tên file theo md', () => {
      service.exportList.and.returnValue(of(new Blob(['x'])));
      const downloaded = captureDownloadName();
      facade.configure(CRITERIA_WAREHOUSE_SCOPE);
      facade.search({ goodsIds: [11, 12] });

      facade.exportList();

      expect(service.exportList.calls.mostRecent().args[0].goodsIds).toEqual([11, 12]);
      expect(service.exportList.calls.mostRecent().args[0].criteriaGroup).toBe('KHO');
      expect(downloaded()).toBe('Quan-ly-yeu-cau-ve-nha-kho.xlsx');
    });

    it('màn chất lượng hàng xuất theo node cây + nhóm HANG, tên file theo md 21/10 (không kèm ngày)', () => {
      service.exportList.and.returnValue(of(new Blob(['x'])));
      const downloaded = captureDownloadName();
      facade.configure(CRITERIA_GOODS_SCOPE);
      facade.search({ goodsIds: [7] });

      facade.exportList();

      expect(service.exportList.calls.mostRecent().args[0].goodsIds).toEqual([7]);
      expect(service.exportList.calls.mostRecent().args[0].criteriaGroup).toBe('HANG');
      expect(downloaded()).toBe('Quan-ly-yeu-cau-ve-chat-luong-hang.xlsx');
    });
  });

  describe('xóa mềm', () => {
    it('hỏi xóa gọi bằng Mã hàng DTQG người dùng đang thấy (cả hai màn), không phải mã nội bộ', () => {
      facade.configure(CRITERIA_GOODS_SCOPE);
      const confirm = spyOn(facade as unknown as { confirm: (...args: unknown[]) => void }, 'confirm');

      facade.confirmDelete(row({ criteriaCode: 'CTH-0007', goodsCode: '0101' }));

      const description = confirm.calls.mostRecent().args[1] as string;
      expect(description).toContain('"name":"0101"');
      expect(description).not.toContain('CTH-0007');
    });
  });
});
