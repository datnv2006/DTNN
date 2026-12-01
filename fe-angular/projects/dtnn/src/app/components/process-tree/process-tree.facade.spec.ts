import { signal } from '@angular/core';
import { of, throwError } from 'rxjs';
import { ProcessTreeFacade } from './process-tree.facade';

/** Kết thúc nhập / xuất hàng đều đối chiếu số lượng trước khi xác nhận (checklist xuất hàng 2.2). */
describe('ProcessTreeFacade.checkEnd', () => {
  const lines = [{ goodsId: 1, goodsName: 'Gạo tẻ', uom: 'kg', quota: 1000, imported: 800, missing: 200 }];

  const facadeOf = (direction: 'import' | 'export', target: { id: number; branchUnitId: number | null } | null): any => {
    const facade: any = Object.create(ProcessTreeFacade.prototype);
    facade.direction = signal(direction);
    facade.store = { endTarget: () => target };
    facade.documentService = {
      checkFinishExecution: jasmine.createSpy('checkFinishExecution').and.returnValue(of({ shortfalls: lines, reason: null })),
    };
    return facade;
  };
  const result = (facade: any) => {
    let out: unknown;
    facade.checkEnd('chi-cuc-1-ket-thuc').subscribe((v: unknown) => (out = v));
    return out;
  };

  it('xuất: gọi đối chiếu theo QĐ đầu nhánh (không theo Chi cục trong lưới)', () => {
    const facade = facadeOf('export', { id: 21, branchUnitId: null });

    expect(result(facade)).toEqual(lines);
    expect(facade.documentService.checkFinishExecution).toHaveBeenCalledWith(21, null);
  });

  it('nhập giữ nguyên: vẫn đối chiếu chỉ tiêu', () => {
    const facade = facadeOf('import', { id: 11, branchUnitId: 6 });

    expect(result(facade)).toEqual(lines);
    expect(facade.documentService.checkFinishExecution).toHaveBeenCalledWith(11, 6);
  });

  it('không xác định được QĐ đầu nhánh: không gọi BE', () => {
    const facade = facadeOf('export', null);

    expect(result(facade)).toEqual([]);
    expect(facade.documentService.checkFinishExecution).not.toHaveBeenCalled();
  });
});

/** Mở lại hồ sơ xuất hàng đã kết thúc (checklist xuất hàng 2.3, md BR8). */
describe('ProcessTreeFacade.reopen', () => {
  const facadeOf = (target: { id: number; branchUnitId: number | null } | null, reopen: unknown): any => {
    const facade: any = Object.create(ProcessTreeFacade.prototype);
    facade.store = { endTarget: () => target };
    facade.documentService = { reopenExecution: jasmine.createSpy('reopenExecution').and.returnValue(reopen) };
    facade.refreshTree = jasmine.createSpy('refreshTree');
    return facade;
  };

  it('gọi BE theo QĐ đầu nhánh rồi nạp lại cây', () => {
    const facade = facadeOf({ id: 21, branchUnitId: null }, of({}));
    const done = jasmine.createSpy('done');

    facade.reopen('chi-cuc-1-ket-thuc', done);

    expect(facade.documentService.reopenExecution).toHaveBeenCalledWith(21);
    expect(facade.refreshTree).toHaveBeenCalled();
    expect(done).toHaveBeenCalledWith(true);
  });

  it('BE từ chối: báo lỗi của BE và vẫn nạp lại cây', () => {
    const facade = facadeOf({ id: 21, branchUnitId: null }, throwError(() => ({ error: { message: 'Chưa kết thúc' } })));
    const done = jasmine.createSpy('done');

    facade.reopen('chi-cuc-1-ket-thuc', done);

    expect(done).toHaveBeenCalledWith(false, 'Chưa kết thúc');
    expect(facade.refreshTree).toHaveBeenCalled();
  });

  it('không xác định được QĐ đầu nhánh: không gọi BE', () => {
    const facade = facadeOf(null, of({}));
    const done = jasmine.createSpy('done');

    facade.reopen('chi-cuc-1-ket-thuc', done);

    expect(facade.documentService.reopenExecution).not.toHaveBeenCalled();
    expect(done).toHaveBeenCalledWith(false);
  });
});
