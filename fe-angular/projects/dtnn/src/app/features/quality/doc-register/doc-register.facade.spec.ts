import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { Observable, Subject, of, throwError } from 'rxjs';
import type { QualityPageResponse } from '../shared/dto/quality-common.dto';
import { DocRegisterFormDialogComponent } from './components/doc-register-form-dialog/doc-register-form-dialog.component';
import { DocRegisterImportDialogComponent } from './components/doc-register-import-dialog/doc-register-import-dialog.component';
import { DocRegisterFacade } from './doc-register.facade';
import type {
  DocRegisterFormDialogData,
  DocRegisterOptions,
  DocRegisterRecord,
  DocRegisterTree,
} from './dto/doc-register.dto';
import { DocRegisterService } from './services/doc-register.service';
import { DocRegisterStore } from './store/doc-register.store';
import { DOC_REGISTER_TREE_ALL } from './utils/doc-register.util';

describe('DocRegisterFacade', () => {
  let facade: DocRegisterFacade;
  let store: DocRegisterStore;
  let service: jasmine.SpyObj<DocRegisterService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toastService: jasmine.SpyObj<ToastService>;

  const row: DocRegisterRecord = { id: 7, docNo: '26C01GND04453-01', docTypeCode: 'CTGD', status: 1 };
  const page = (rows: DocRegisterRecord[]) => ({
    content: rows,
    totalElements: rows.length,
    totalPages: 1,
    pageSize: 10,
  });
  const options: DocRegisterOptions = {
    docTypes: [{ code: 'CTGD', name: 'Chứng thư giám định' }],
    contracts: [{ code: 'HD01', name: 'HD01', date: '2026-05-21' }],
    warehouses: [],
    suppliers: [],
    inspectionOrgs: [],
    goodsCategories: [],
    goods: [],
    bidPackages: [],
    currentOrgUnitId: 3,
    currentOrgUnitName: 'Chi cục DTNN khu vực I',
  };
  const tree: DocRegisterTree = {
    total: 5,
    categories: [{ id: 1, name: 'Lương thực', count: 3, goods: [{ id: 11, name: 'Gạo tẻ', count: 2 }] }],
  };

  const fakeRef = () => jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);

  /** Lấy `submitHandler` của hộp xác nhận mở gần nhất rồi bấm xác nhận. */
  const pressConfirm = () => {
    const data = dialog.openDialog.calls.mostRecent().args[1] as { submitHandler: (ref: DynamicDialogRef) => void };
    const ref = fakeRef();
    data.submitHandler(ref);
    return ref;
  };

  /** Tham số của lần gọi `service.search` gần nhất. */
  const lastSearch = () => service.search.calls.mostRecent().args[0];

  beforeEach(() => {
    service = jasmine.createSpyObj<DocRegisterService>('DocRegisterService', [
      'search',
      'getById',
      'delete',
      'tree',
      'options',
      'exportList',
    ]);
    service.search.and.returnValue(of(page([row])));
    service.tree.and.returnValue(of(tree));
    service.options.and.returnValue(of(options));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        DocRegisterStore,
        DocRegisterFacade,
        { provide: DocRegisterService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toastService },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(DocRegisterFacade);
    store = TestBed.inject(DocRegisterStore);
  });

  describe('nạp màn', () => {
    it('vào màn nạp nguồn combobox, cây và trang đầu (mới nhất lên đầu)', () => {
      facade.init();

      expect(service.options).toHaveBeenCalledTimes(1);
      expect(service.tree).toHaveBeenCalledTimes(1);
      expect(lastSearch()).toEqual(
        jasmine.objectContaining({
          page: 1,
          pageSize: 10,
          sortField: 'createdAt',
          sortDirection: 'DESC',
          treeGoodsCategoryId: null,
          treeGoodsId: null,
        }),
      );
      expect(facade.list()).toEqual([row]);
      expect(facade.totalRecords()).toBe(1);
      expect(facade.tree()).toEqual(tree);
      expect(facade.options()?.currentOrgUnitName).toBe('Chi cục DTNN khu vực I');
      expect(facade.treeSelection()).toEqual(DOC_REGISTER_TREE_ALL);
      expect(facade.loading()).toBeFalse();
    });

    it('nạp danh sách lỗi thì lưới rỗng và tắt loading', () => {
      service.search.and.returnValue(throwError(() => new Error('500')));

      facade.init();

      expect(facade.list()).toEqual([]);
      expect(facade.totalRecords()).toBe(0);
      expect(facade.loading()).toBeFalse();
    });

    it('nạp cây lỗi thì giữ cây cũ và tắt loading cây', () => {
      facade.init();
      service.tree.and.returnValue(throwError(() => new Error('500')));

      facade.loadTree();

      expect(facade.tree()).toEqual(tree);
      expect(facade.treeLoading()).toBeFalse();
    });

    it('rời màn xóa sạch state VÀ điều kiện lọc đã nhớ — vào lại không lọc theo từ khóa cũ', () => {
      facade.init();
      facade.search({ keyword: 'gao', warehouseId: 4 });
      facade.selectTreeNode({ categoryId: 1, goodsId: null });

      facade.destroy();

      expect(facade.list()).toEqual([]);
      expect(facade.tree()).toBeNull();
      expect(facade.options()).toBeNull();
      expect(facade.treeSelection()).toEqual(DOC_REGISTER_TREE_ALL);

      facade.init();
      expect(lastSearch().keyword).toBeUndefined();
      expect(lastSearch().warehouseId).toBeUndefined();
      expect(lastSearch().treeGoodsCategoryId).toBeNull();
    });

    it('rời màn hủy lần nạp cây và nguồn combobox đang chờ — kết quả về muộn không ghi vào state đã xóa', () => {
      const pendingTree = new Subject<DocRegisterTree>();
      const pendingOptions = new Subject<DocRegisterOptions>();
      service.tree.and.returnValue(pendingTree);
      service.options.and.returnValue(pendingOptions);

      facade.init();
      facade.destroy();
      pendingTree.next(tree);
      pendingOptions.next(options);

      expect(facade.tree()).toBeNull();
      expect(facade.options()).toBeNull();
    });
  });

  describe('lọc', () => {
    it('tìm kiếm quay về trang đầu và gửi đúng điều kiện, giữ cỡ trang đang chọn', () => {
      facade.init();
      facade.changePage({ currentPage: 3, recordPerPage: 20 });
      expect(store.getCurrentPage()).toBe(2);

      facade.search({ keyword: 'gao', warehouseId: 4, docDateFrom: '2026-06-01' });

      expect(store.getCurrentPage()).toBe(0);
      expect(lastSearch()).toEqual(
        jasmine.objectContaining({ keyword: 'gao', warehouseId: 4, docDateFrom: '2026-06-01', page: 1, pageSize: 20 }),
      );
    });

    it('bấm nút cây: lọc lại từ trang đầu, GIỮ điều kiện tìm nhanh + lọc nâng cao (ghép AND)', () => {
      facade.init();
      facade.search({ keyword: 'gao', supplierId: 9 });
      facade.changePage({ currentPage: 2, recordPerPage: 10 });
      service.search.calls.reset();

      facade.selectTreeNode({ categoryId: 1, goodsId: 11 });

      expect(store.getCurrentPage()).toBe(0);
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(lastSearch()).toEqual(
        jasmine.objectContaining({
          keyword: 'gao',
          supplierId: 9,
          treeGoodsCategoryId: 1,
          treeGoodsId: 11,
          page: 1,
        }),
      );
      expect(facade.treeSelection()).toEqual({ categoryId: 1, goodsId: 11 });
    });

    it('bấm một Loại hàng chỉ gửi Loại hàng; bấm "Tất cả chứng thư" bỏ lọc cây', () => {
      facade.init();

      facade.selectTreeNode({ categoryId: 1, goodsId: null });
      expect(lastSearch()).toEqual(jasmine.objectContaining({ treeGoodsCategoryId: 1, treeGoodsId: null }));

      facade.selectTreeNode(DOC_REGISTER_TREE_ALL);
      expect(lastSearch()).toEqual(jasmine.objectContaining({ treeGoodsCategoryId: null, treeGoodsId: null }));
    });

    it('gõ liên tiếp: lần tìm mới hủy lần tìm cũ — kết quả cũ về muộn không đè kết quả mới', () => {
      const older = new Subject<QualityPageResponse<DocRegisterRecord>>();
      const newer = new Subject<QualityPageResponse<DocRegisterRecord>>();
      service.search.and.returnValues(older, newer);

      facade.search({ keyword: 'g' });
      facade.search({ keyword: 'ga' });
      newer.next(page([{ ...row, id: 2 }]));
      older.next(page([{ ...row, id: 1 }]));

      expect(facade.list().map((item) => item.id)).toEqual([2]);
      expect(facade.loading()).toBeFalse();
    });

    it('rời màn hủy lần nạp đang chờ — kết quả về muộn không ghi vào state đã xóa', () => {
      const pending = new Subject<QualityPageResponse<DocRegisterRecord>>();
      service.search.and.returnValue(pending);

      facade.search({ keyword: 'g' });
      facade.destroy();
      pending.next(page([row]));

      expect(facade.list()).toEqual([]);
    });

    it('bấm lại ĐÚNG nút đang chọn thì không gọi lại API', () => {
      facade.init();
      facade.selectTreeNode({ categoryId: 1, goodsId: null });
      service.search.calls.reset();

      facade.selectTreeNode({ categoryId: 1, goodsId: null });

      expect(service.search).not.toHaveBeenCalled();
    });

    it('sắp xếp theo cột: nạp lại từ trang đầu; cùng cột cùng chiều thì bỏ qua; thiếu cột thì bỏ qua', () => {
      facade.init();
      facade.changePage({ currentPage: 3, recordPerPage: 10 });
      service.search.calls.reset();

      facade.changeSort({ field: 'docNo', order: -1 });

      expect(store.getCurrentPage()).toBe(0);
      expect(lastSearch()).toEqual(jasmine.objectContaining({ sortField: 'docNo', sortDirection: 'DESC', page: 1 }));

      service.search.calls.reset();
      facade.changeSort({ field: 'docNo', order: -1 });
      facade.changeSort({ order: 1 });
      facade.changeSort(null);
      expect(service.search).not.toHaveBeenCalled();

      facade.changeSort({ field: 'docNo', order: 1 });
      expect(lastSearch()).toEqual(jasmine.objectContaining({ sortField: 'docNo', sortDirection: 'ASC' }));
    });
  });

  describe('xóa mềm', () => {
    beforeEach(() => facade.init());

    it('hộp xác nhận dùng câu của md ("Hết hiệu lực" in đậm) và nút Quay lại / Xác nhận', () => {
      facade.confirmDelete(row);
      const data = dialog.openDialog.calls.mostRecent().args[1] as Record<string, string>;

      expect(data['description']).toBe('qualityDocRegister.message.deleteConfirm');
      expect(data['title']).toBe('common.deleteTitle');
      expect(data['btnCancelLabel']).toBe('common.back');
      expect(data['btnConfirmLabel']).toBe('common.confirm');
    });

    it('xác nhận thì gọi xóa đúng bản ghi, báo thành công rồi nạp lại lưới + cây', () => {
      service.delete.and.returnValue(of(undefined));
      service.search.calls.reset();
      service.tree.calls.reset();

      facade.confirmDelete(row);
      const ref = pressConfirm();

      expect(service.delete).toHaveBeenCalledWith(7);
      expect(ref.close).toHaveBeenCalledWith(true);
      expect(toastService.success).toHaveBeenCalledWith('qualityDocRegister.message.deleteSuccess');
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(service.tree).toHaveBeenCalledTimes(1);
    });

    it('backend từ chối (vd bản ghi đã Hết hiệu lực) thì đóng hộp, không báo thành công, không nạp lại', () => {
      service.delete.and.returnValue(throwError(() => new Error('400')));
      service.search.calls.reset();

      facade.confirmDelete(row);
      const ref = pressConfirm();

      expect(ref.close).toHaveBeenCalledWith(false);
      expect(toastService.success).not.toHaveBeenCalled();
      expect(service.search).not.toHaveBeenCalled();
    });

    it('bấm xác nhận hai lần liên tiếp (Enter + nút) chỉ gửi MỘT lệnh xóa', () => {
      service.delete.and.returnValue(new Subject<void>());

      facade.confirmDelete(row);
      const data = dialog.openDialog.calls.mostRecent().args[1] as { submitHandler: (ref: DynamicDialogRef) => void };
      data.submitHandler(fakeRef());
      data.submitHandler(fakeRef());

      expect(service.delete).toHaveBeenCalledTimes(1);
    });
  });

  describe('popup Thêm / Sửa / Xem', () => {
    const formData = () => dialog.openDialog.calls.mostRecent().args[1] as DocRegisterFormDialogData;

    it('rời màn hủy lần nạp chi tiết đang chờ — chi tiết về muộn không mở popup', () => {
      facade.init();
      const pending = new Subject<DocRegisterRecord>();
      service.getById.and.returnValue(pending);

      facade.openFormDialog('edit', row);
      facade.destroy();
      pending.next({ ...row, attachments: [] });

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });

    it('Thêm mới mở ngay popup, kèm nguồn combobox đã nạp', () => {
      facade.init();

      facade.openFormDialog('add');

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(DocRegisterFormDialogComponent);
      expect(formData().mode).toBe('add');
      expect(formData().record).toBeUndefined();
      expect(formData().options).toEqual(options);
      expect(service.getById).not.toHaveBeenCalled();
    });

    it('chưa nạp được nguồn combobox thì nạp ngay rồi mới mở popup', () => {
      facade.openFormDialog('add');

      expect(service.options).toHaveBeenCalledTimes(1);
      expect(formData().options).toEqual(options);
    });

    it('nạp nguồn combobox lỗi thì không mở popup', () => {
      service.options.and.returnValue(throwError(() => new Error('500')));

      facade.openFormDialog('add');

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });

    it('Sửa / Xem nạp lại chi tiết (kèm tệp đính kèm) từ backend rồi mới mở popup', () => {
      const detail: DocRegisterRecord = { ...row, attachments: [{ documentId: 5, documentName: 'Bản scan' }] };
      service.getById.and.returnValue(of(detail));
      facade.init();

      facade.openFormDialog('edit', row);

      expect(service.getById).toHaveBeenCalledWith(7);
      expect(formData().mode).toBe('edit');
      expect(formData().record).toEqual(detail);

      facade.openFormDialog('view', row);
      expect(formData().mode).toBe('view');
    });

    it('nạp chi tiết lỗi thì không mở popup và bấm lại được', () => {
      facade.init();
      service.getById.and.returnValue(throwError(() => new Error('404')));

      facade.openFormDialog('edit', row);
      expect(dialog.openDialog).not.toHaveBeenCalled();

      service.getById.and.returnValue(of(row));
      facade.openFormDialog('edit', row);
      expect(dialog.openDialog).toHaveBeenCalledTimes(1);
    });

    it('Lưu thêm mới: báo thành công, về trang đầu, nạp lại lưới + cây + nguồn combobox', () => {
      facade.init();
      facade.changePage({ currentPage: 3, recordPerPage: 10 });
      dialog.openDialog.and.returnValue(of({ record: { ...row, id: 9 }, savedMode: 'add' }));
      service.search.calls.reset();
      service.tree.calls.reset();
      service.options.calls.reset();

      facade.openFormDialog('add');

      expect(toastService.success).toHaveBeenCalledWith('qualityDocRegister.message.createSuccess');
      expect(store.getCurrentPage()).toBe(0);
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(service.tree).toHaveBeenCalledTimes(1);
      expect(service.options).toHaveBeenCalledTimes(1);
    });

    it('Lưu sửa: báo cập nhật thành công và Ở LẠI trang đang xem', () => {
      facade.init();
      facade.changePage({ currentPage: 3, recordPerPage: 10 });
      service.getById.and.returnValue(of(row));
      dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'edit' }));
      service.search.calls.reset();

      facade.openFormDialog('edit', row);

      expect(toastService.success).toHaveBeenCalledWith('qualityDocRegister.message.updateSuccess');
      expect(store.getCurrentPage()).toBe(2);
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('Đóng popup không lưu (kết quả rỗng) thì không báo gì và không nạp lại', () => {
      facade.init();
      service.search.calls.reset();
      service.tree.calls.reset();

      facade.openFormDialog('add');

      expect(toastService.success).not.toHaveBeenCalled();
      expect(service.search).not.toHaveBeenCalled();
      expect(service.tree).not.toHaveBeenCalled();
    });
  });

  describe('xuất danh sách', () => {
    const spySave = () => spyOn(facade as unknown as { saveBlob: (blob: Blob, name: string) => void }, 'saveBlob');

    it('xuất theo ĐÚNG điều kiện đang áp dụng, gồm cả nút cây, rồi lưu file Quan-ly-chung-thu.xlsx', () => {
      const blob = new Blob(['x']);
      service.exportList.and.returnValue(of(blob));
      const save = spySave();
      facade.init();
      facade.search({ keyword: 'gao', bidPackage: 'Gói thầu 10' });
      facade.selectTreeNode({ categoryId: 1, goodsId: 11 });

      facade.exportList();

      expect(service.exportList).toHaveBeenCalledWith(
        jasmine.objectContaining({
          keyword: 'gao',
          bidPackage: 'Gói thầu 10',
          treeGoodsCategoryId: 1,
          treeGoodsId: 11,
        }),
      );
      expect(save).toHaveBeenCalledWith(blob, 'Quan-ly-chung-thu.xlsx');
      expect(facade.exporting()).toBeFalse();
    });

    it('xuất lỗi thì không lưu file và mở khóa nút Xuất', () => {
      service.exportList.and.returnValue(throwError(() => new Error('500')));
      const save = spySave();

      facade.exportList();

      expect(save).not.toHaveBeenCalled();
      expect(facade.exporting()).toBeFalse();
    });

    it('đang xuất thì bấm Xuất lần nữa bị bỏ qua', () => {
      service.exportList.and.returnValue(new Observable<Blob>(() => undefined));
      spySave();

      facade.exportList();
      facade.exportList();

      expect(service.exportList).toHaveBeenCalledTimes(1);
      expect(facade.exporting()).toBeTrue();
    });
  });

  describe('nhập từ file', () => {
    it('mở popup nhập; đóng lại có dòng đã nhập thì nạp lại lưới + cây từ trang đầu', () => {
      facade.init();
      facade.changePage({ currentPage: 3, recordPerPage: 10 });
      dialog.openDialog.and.returnValue(of({ imported: 3, skipped: 1, errors: ['Dòng 5: thiếu Số hợp đồng'] }));
      service.search.calls.reset();
      service.tree.calls.reset();

      facade.openImportDialog();

      expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(DocRegisterImportDialogComponent);
      expect(store.getCurrentPage()).toBe(0);
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(service.tree).toHaveBeenCalledTimes(1);
      // Có dòng lỗi: popup đã hiện kết quả, không báo thêm toast
      expect(toastService.success).not.toHaveBeenCalled();
    });

    it('md: nhập xong không dòng nào lỗi → báo "Đã nhập N bản ghi." và nạp lại', () => {
      facade.init();
      service.search.calls.reset();
      dialog.openDialog.and.returnValue(of({ imported: 458, skipped: 0, errors: [] }));

      facade.openImportDialog();

      expect(toastService.success).toHaveBeenCalledOnceWith('qualityDocRegister.import.success');
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('không dòng nào được nhập (hoặc đóng không có kết quả) thì không nạp lại', () => {
      facade.init();
      service.search.calls.reset();
      service.tree.calls.reset();

      dialog.openDialog.and.returnValue(of({ imported: 0, skipped: 2, errors: ['Dòng 2: lỗi', 'Dòng 3: lỗi'] }));
      facade.openImportDialog();
      dialog.openDialog.and.returnValue(of(null));
      facade.openImportDialog();

      expect(service.search).not.toHaveBeenCalled();
      expect(service.tree).not.toHaveBeenCalled();
    });
  });
});
