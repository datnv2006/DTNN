import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import type { StockInventory, WarehouseTreeNodeDto } from './dto/stock-inventory.dto';
import { StockInventoryService } from './services/stock-inventory.service';
import { StockInventoryFacade } from './stock-inventory.facade';
import { StockInventoryStore } from './store/stock-inventory.store';

/**
 * Rule §13: facade là tầng điều phối ⇒ bắt buộc có spec. Khoá các quy tắc của `tra-cuu-hang-ton-kho.md`:
 * BR8/BR10 (cây luôn đứng ở nhánh đầu), BR9 (3 điều kiện giao nhau), BR11 (tự chọn dòng đầu),
 * §6.3 (bấm lại nhánh đang chọn không lọc lại), §7.3 (vùng F theo dòng đang chọn), trang 1-based.
 */
describe('StockInventoryFacade', () => {
  let facade: StockInventoryFacade;
  let store: StockInventoryStore;
  let service: jasmine.SpyObj<StockInventoryService>;

  const row = (id: number, manageSerial: boolean): StockInventory => ({
    id,
    warehouseId: 5,
    goodsId: id * 10,
    goodsCategoryName: 'Loại',
    goodsCode: null,
    goodsName: `Hàng ${id}`,
    branchName: null,
    siteName: null,
    buildingName: null,
    compartmentName: null,
    lotName: null,
    totalQty: 100,
    availableQty: 70,
    holdQty: 30,
    uom: 'Bộ',
    manageSerial,
  });

  const page = <T>(content: T[]) => ({ content, totalElements: content.length, totalPages: 1, pageNumber: 0, pageSize: 10 });

  const tree: WarehouseTreeNodeDto[] = [
    {
      id: 100,
      code: 'TC',
      name: 'Cục',
      whLevel: 'DEPT',
      parentId: null,
      children: [
        { id: 1, code: 'CC1', name: 'Chi cục I', whLevel: 'BRANCH', parentId: 100, children: [] },
        { id: 2, code: 'CC2', name: 'Chi cục II', whLevel: 'BRANCH', parentId: 100, children: [] },
      ],
    },
  ];

  beforeEach(() => {
    service = jasmine.createSpyObj<StockInventoryService>('StockInventoryService', [
      'search',
      'serials',
      'export',
      'warehouseTree',
      'goodsTree',
    ]);
    service.warehouseTree.and.returnValue(of(tree));
    service.goodsTree.and.returnValue(of([]));
    service.search.and.returnValue(of(page([row(1, false), row(2, true)])));
    service.serials.and.returnValue(of(page([])));

    TestBed.configureTestingModule({
      providers: [StockInventoryStore, StockInventoryFacade, { provide: StockInventoryService, useValue: service }],
    });
    facade = TestBed.inject(StockInventoryFacade);
    store = TestBed.inject(StockInventoryStore);
  });

  it('init() bỏ cấp trên Chi cục, chọn sẵn nhánh đầu tiên rồi tra trang 1 theo nhánh đó', () => {
    facade.init();

    expect(facade.warehouseTree().map((node) => node.label)).toEqual(['Chi cục I', 'Chi cục II']);
    expect(facade.selectedWarehouse()?.data).toBe(1);
    const [criteria, pageNo, size] = service.search.calls.mostRecent().args;
    expect(criteria.warehouseId).toBe(1);
    expect(pageNo).toBe(1);
    expect(size).toBe(10);
  });

  it('mỗi lần nạp lại tự chọn dòng đầu; dòng không serial thì vùng F đóng', () => {
    facade.init();

    expect(facade.selectedRow()?.id).toBe(1);
    expect(facade.serialPanelOpen()).toBeFalse();
    expect(service.serials).not.toHaveBeenCalled();
  });

  it('dòng đầu có serial thì mở vùng F và nạp trang serial 1', () => {
    service.search.and.returnValue(of(page([row(2, true)])));
    facade.init();

    expect(facade.serialPanelOpen()).toBeTrue();
    expect(service.serials).toHaveBeenCalledWith(2, 1, 10);
  });

  it('chọn dòng không serial đóng vùng F; nút ✕ đóng vùng F', () => {
    facade.init();
    facade.selectRow(row(2, true));
    expect(facade.serialPanelOpen()).toBeTrue();

    facade.selectRow(row(1, false));
    expect(facade.serialPanelOpen()).toBeFalse();
    expect(facade.selectedRow()?.id).toBe(1);

    facade.selectRow(row(2, true));
    facade.closeSerialPanel();
    expect(facade.serialPanelOpen()).toBeFalse();
  });

  it('bấm nhánh khác lọc ngay về trang 1; bấm lại nhánh đang chọn không gọi lại API', () => {
    facade.init();
    store.setCurrentPage(3);
    const calls = service.search.calls.count();

    facade.selectWarehouse(facade.selectedWarehouse()!);
    expect(service.search.calls.count()).toBe(calls);

    facade.selectWarehouse(facade.warehouseTree()[1]);
    expect(service.search.calls.count()).toBe(calls + 1);
    const [criteria, pageNo] = service.search.calls.mostRecent().args;
    expect(criteria.warehouseId).toBe(2);
    expect(pageNo).toBe(1);
  });

  it('tìm kiếm giữ nhánh kho đang chọn (điều kiện giao nhau) và về trang 1', () => {
    facade.init();
    store.setCurrentPage(2);

    facade.search({ keyword: 'bạt', goodsIds: [20] });

    const [criteria, pageNo] = service.search.calls.mostRecent().args;
    expect(criteria).toEqual({ keyword: 'bạt', goodsIds: [20], warehouseId: 1 });
    expect(pageNo).toBe(1);
  });

  it('changePage(): paginator 1-based giữ nguyên số trang gửi đi', () => {
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

    const [, pageNo, size] = service.search.calls.mostRecent().args;
    expect(pageNo).toBe(2);
    expect(size).toBe(20);
  });

  it('phân trang serial độc lập với danh sách', () => {
    service.search.and.returnValue(of(page([row(2, true)])));
    facade.init();
    const searchCalls = service.search.calls.count();

    facade.changeSerialPage({ currentPage: 3, recordPerPage: 5 } as never);

    expect(service.serials.calls.mostRecent().args).toEqual([2, 3, 5]);
    expect(service.search.calls.count()).toBe(searchCalls);
  });

  it('API lỗi: bảng rỗng, bỏ chọn dòng, đóng vùng F', () => {
    facade.init();
    service.search.and.returnValue(throwError(() => new Error('500')));

    facade.search({});

    expect(facade.list()).toEqual([]);
    expect(facade.selectedRow()).toBeNull();
    expect(facade.serialPanelOpen()).toBeFalse();
  });

  it('xuất danh sách gửi đúng điều kiện đang áp dụng, gồm nhánh kho', () => {
    service.export.and.returnValue(of({ body: null, headers: { get: () => null } }) as never);
    facade.init();
    facade.search({ keyword: 'gạo' });

    facade.export();

    expect(service.export).toHaveBeenCalledWith({ keyword: 'gạo', warehouseId: 1 });
  });

  it('phản hồi danh sách về muộn của lượt cũ bị bỏ qua', () => {
    facade.init();
    const slow = new Subject<ReturnType<typeof page<StockInventory>>>();
    service.search.and.returnValue(slow);
    facade.search({ keyword: 'cũ' });
    service.search.and.returnValue(of(page([row(9, false)])));
    facade.search({ keyword: 'mới' });

    slow.next(page([row(7, false)]));

    expect(facade.list().map((r) => r.id)).toEqual([9]);
    expect(facade.selectedRow()?.id).toBe(9);
  });

  it('destroy() xoá điều kiện cũ và trạng thái màn', () => {
    facade.init();
    facade.search({ keyword: 'x' });
    facade.destroy();

    expect(facade.list()).toEqual([]);
    expect(facade.selectedWarehouse()).toBeNull();
    facade.init();
    expect(service.search.calls.mostRecent().args[0].keyword).toBeUndefined();
  });
});
