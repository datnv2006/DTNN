import { TestBed } from '@angular/core/testing';
import { CommonDialogService } from '@cdtnn-core/ui';
import { of, throwError } from 'rxjs';
import { AuditClientAppService } from '../audit-client-app/services/audit-client-app.service';
import { AuditLogFacade } from './audit-log.facade';
import { AuditLogService } from './services/audit-log.service';
import { AuditLogStore } from './store/audit-log.store';

/** Bộ lọc/cột "Ứng dụng": danh mục app nạp qua `list()`, tên tra theo mã, lỗi nạp không chặn màn. */
describe('AuditLogFacade — ứng dụng', () => {
  let facade: AuditLogFacade;
  let search: jasmine.Spy;
  let list: jasmine.Spy;
  let openDialog: jasmine.Spy;
  let getDetail: jasmine.Spy;

  const setup = (listResult = of([{ id: 1, appCode: 'FPT', appName: 'Nội bộ', description: null, status: 1 }])) => {
    search = jasmine.createSpy('search').and.returnValue(of({ content: [], totalElements: 0 }));
    getDetail = jasmine.createSpy('getDetail').and.returnValue(
      of({ id: 'x', appCode: 'FPT', columns: [] }),
    );
    list = jasmine.createSpy('list').and.returnValue(listResult);
    openDialog = jasmine.createSpy('openDialog').and.returnValue(of(null));
    TestBed.configureTestingModule({
      providers: [
        AuditLogFacade,
        AuditLogStore,
        { provide: AuditLogService, useValue: { search, getDetail } },
        { provide: AuditClientAppService, useValue: { list } },
        { provide: CommonDialogService, useValue: { openDialog } },
      ],
    });
    facade = TestBed.inject(AuditLogFacade);
  };

  it('init nạp danh mục app và dựng option "appCode - appName"', () => {
    setup();
    facade.init();
    expect(list).toHaveBeenCalledTimes(1);
    expect(facade.appOptions()).toEqual([{ label: 'FPT - Nội bộ', value: 'FPT' }]);
  });

  it('appName: tra theo mã, mã lạ hiện mã thô, null hiện dấu gạch', () => {
    setup();
    facade.init();
    expect(facade.appName('FPT')).toBe('Nội bộ');
    expect(facade.appName('ZZZ')).toBe('ZZZ');
    expect(facade.appName(null)).toBe('—');
  });

  it('nạp danh mục lỗi: lưới vẫn nạp, tên app rơi về mã thô', () => {
    setup(throwError(() => new Error('boom')) as never);
    facade.init();
    expect(search).toHaveBeenCalled();
    expect(facade.appOptions()).toEqual([]);
    expect(facade.appName('FPT')).toBe('FPT');
  });

  it('search chuyển appCode xuống service', () => {
    setup();
    facade.search({ appCode: 'FPT' });
    expect(search.calls.mostRecent().args[0].appCode).toBe('FPT');
  });

  it('openDetail truyền tên app đã tra vào popup', () => {
    setup();
    facade.init();
    facade.openDetail({ id: 'x', appCode: 'FPT' } as never);
    expect(openDialog.calls.mostRecent().args[1]).toEqual(jasmine.objectContaining({ appName: 'Nội bộ' }));
  });
});
