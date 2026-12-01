import { signal } from '@angular/core';
import { type ComponentFixture, fakeAsync, TestBed, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import type { EndpointConfig } from '../../dto/endpoint-config.dto';
import { EndpointConfigFacade } from '../../endpoint-config.facade';
import { EndpointConfigListComponent } from './endpoint-config-list.component';

/**
 * Màn Cấu hình API — danh sách. Khóa các chỗ tester báo 07/10 chưa làm theo
 * `diem-ket-noi.md` §3: lọc ngay khi gõ, ghi chú đầu màn, cột STT, Loại/Xác thực dạng chip.
 */
describe('EndpointConfigListComponent', () => {
  let fixture: ComponentFixture<EndpointConfigListComponent>;
  let component: EndpointConfigListComponent;
  let facade: ReturnType<typeof createFacade>;

  const internalRow: EndpointConfig = {
    id: 1,
    code: 'API_WAREHOUSE_LOOKUP',
    name: 'Danh sách điểm kho',
    endpointType: 'INTERNAL_LOOKUP',
    baseUrl: 'http://category-service',
    path: '/api/warehouse/lookup',
    httpMethod: 'GET',
    authType: null,
    cacheTtlSec: 600,
    usedByCount: 0,
    active: 1,
  };
  const sendRow: EndpointConfig = {
    id: 2,
    code: 'ITG_QLVB_SEND',
    name: 'Gửi Quản lý văn bản',
    endpointType: 'EXTERNAL_SEND',
    baseUrl: 'https://qlvb.example.gov.vn',
    path: '/api/v1/document',
    httpMethod: 'POST',
    authType: 'BEARER',
    cacheTtlSec: 0,
    usedByCount: 3,
    active: 0,
  };

  function createFacade() {
    return {
      list: signal<EndpointConfig[]>([internalRow, sendRow]),
      totalRecords: signal(2),
      loading: signal(false),
      summary: signal({ total: 2, internal: 1, external: 1 }),
      currentPage: signal(0),
      pageSize: signal(10),
      init: jasmine.createSpy('init'),
      destroy: jasmine.createSpy('destroy'),
      search: jasmine.createSpy('search'),
      resetFilter: jasmine.createSpy('resetFilter'),
      changePage: jasmine.createSpy('changePage'),
      openFormDialog: jasmine.createSpy('openFormDialog'),
      confirmDeactivate: jasmine.createSpy('confirmDeactivate'),
    };
  }

  const text = (): string => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const q = <T extends Element>(selector: string): T | null => (fixture.nativeElement as HTMLElement).querySelector<T>(selector);

  beforeEach(async () => {
    facade = createFacade();
    await TestBed.configureTestingModule({
      imports: [EndpointConfigListComponent, NoopAnimationsModule, TranslateModule.forRoot()],
    })
      .overrideComponent(EndpointConfigListComponent, {
        set: { providers: [{ provide: EndpointConfigFacade, useValue: facade }] },
      })
      .compileComponents();

    fixture = TestBed.createComponent(EndpointConfigListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  describe('Lọc ngay khi gõ (§3.1)', () => {
    it('gõ từ khóa thì tự lọc sau 300ms, không cần bấm Tìm kiếm', fakeAsync(() => {
      component.filterForm.controls.keyword.setValue('WAREHOUSE');

      tick(299);
      expect(facade.search).not.toHaveBeenCalled();
      tick(1);

      expect(facade.search).toHaveBeenCalledOnceWith({ keyword: 'WAREHOUSE', endpointType: null, active: null });
    }));

    it('gõ liên tiếp chỉ bắn MỘT lần tìm (không bắn mỗi phím)', fakeAsync(() => {
      for (const typed of ['W', 'WA', 'WAR', 'WARE']) {
        component.filterForm.controls.keyword.setValue(typed);
        tick(100);
      }
      tick(300);

      expect(facade.search).toHaveBeenCalledTimes(1);
      expect(facade.search.calls.mostRecent().args[0].keyword).toBe('WARE');
    }));

    it('cắt dấu cách hai đầu; xóa hết chữ thì tìm với từ khóa rỗng (null) để hiện lại cả danh sách', fakeAsync(() => {
      component.filterForm.controls.keyword.setValue('  api  ');
      tick(300);
      expect(facade.search.calls.mostRecent().args[0].keyword).toBe('api');

      component.filterForm.controls.keyword.setValue('');
      tick(300);
      expect(facade.search.calls.mostRecent().args[0].keyword).toBeNull();
    }));

    it('đổi Loại hoặc Trạng thái thì lọc NGAY, không chờ', () => {
      component.filterForm.controls.endpointType.setValue('INTERNAL_LOOKUP');
      expect(facade.search).toHaveBeenCalledTimes(1);
      expect(facade.search.calls.mostRecent().args[0].endpointType).toBe('INTERNAL_LOOKUP');

      component.filterForm.controls.active.setValue(0);
      expect(facade.search).toHaveBeenCalledTimes(2);
      expect(facade.search.calls.mostRecent().args[0].active).toBe(0);
    });

    it('nút Tìm kiếm vẫn dùng được', () => {
      component.filterForm.controls.keyword.setValue('abc', { emitEvent: false });

      component.handleSearch();

      expect(facade.search).toHaveBeenCalledOnceWith({ keyword: 'abc', endpointType: null, active: null });
    });

    it('Đặt lại: gọi resetFilter đúng 1 lần, KHÔNG bắn thêm lần lọc nào do ô bị xóa', fakeAsync(() => {
      component.filterForm.patchValue({ keyword: 'abc', endpointType: 'EXTERNAL_SEND', active: 1 }, { emitEvent: false });

      component.handleReset();
      tick(300);

      expect(facade.resetFilter).toHaveBeenCalledTimes(1);
      expect(facade.search).not.toHaveBeenCalled();
      expect(component.filterForm.getRawValue()).toEqual({ keyword: '', endpointType: null, active: null });
    }));
  });

  describe('Bố cục (§3)', () => {
    it('có ghi chú đầu màn, nằm TRƯỚC thanh công cụ', () => {
      const note = q('.endpoint-config-list__note');
      const toolbar = q('form.endpoint-config-list__filter');

      expect(note).not.toBeNull();
      expect(note?.textContent).toContain('endpointConfig.note.noSql');
      expect(note && toolbar && note.compareDocumentPosition(toolbar) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it('cột đầu là "STT" (key common.order), không còn "TT" mặc định của thư viện', () => {
      const headers = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('th')).map((th) =>
        (th.textContent ?? '').trim(),
      );

      expect(headers).toContain('common.order');
      expect(headers).not.toContain('TT');
    });

    it('2 ô lọc Loại / Trạng thái có đủ lựa chọn đã dịch', () => {
      expect(component.typeOptions().map((o) => o.value)).toEqual([
        'INTERNAL_LOOKUP',
        'EXTERNAL_LOOKUP',
        'EXTERNAL_SEND',
      ]);
      expect(component.activeOptions().map((o) => o.value)).toEqual([1, 0]);
    });
  });

  describe('Chip (§3.2)', () => {
    it('Loại: đúng nhãn §1; nội bộ xanh lá, bên thứ 3 màu chủ đạo (như prototype)', () => {
      expect(component.typeLabel('INTERNAL_LOOKUP')).toBe('endpointConfig.type.internalLookup');
      expect(component.typeLabel('EXTERNAL_LOOKUP')).toBe('endpointConfig.type.externalLookup');
      expect(component.typeLabel('EXTERNAL_SEND')).toBe('endpointConfig.type.externalSend');
      expect(component.isInternalType('INTERNAL_LOOKUP')).toBeTrue();
      expect(component.isInternalType('EXTERNAL_LOOKUP')).toBeFalse();
      expect(component.isInternalType('EXTERNAL_SEND')).toBeFalse();
    });

    it('kiểu xác thực hiện nhãn thay vì mã thô; mã lạ thì hiện nguyên mã', () => {
      const send = (authType: string | null) => ({ endpointType: 'EXTERNAL_SEND', authType });
      expect(component.authLabel(send('BASIC'))).toBe('Basic');
      expect(component.authLabel(send('BEARER'))).toBe('Bearer');
      expect(component.authLabel(send('API_KEY'))).toBe('API Key');
      expect(component.authLabel(send('LA_HOAC'))).toBe('LA_HOAC');
    });

    it('không khai xác thực (trống/NONE): nội bộ = theo phiên đăng nhập, bên thứ 3 = không xác thực', () => {
      for (const authType of [null, '', 'NONE', 'none']) {
        expect(component.authLabel({ endpointType: 'INTERNAL_LOOKUP', authType })).toBe('endpointConfig.auth.session');
        expect(component.authLabel({ endpointType: 'EXTERNAL_LOOKUP', authType })).toBe('endpointConfig.auth.none');
        expect(component.authLabel({ endpointType: 'EXTERNAL_SEND', authType })).toBe('endpointConfig.auth.none');
      }
      expect(component.hasOwnAuth('NONE')).toBeFalse();
      expect(component.hasOwnAuth(null)).toBeFalse();
      expect(component.hasOwnAuth('BASIC')).toBeTrue();
    });

    it('mã loại lạ thì vẫn hiện (không vỡ bảng) để lần ra dữ liệu hỏng', () => {
      expect(component.typeLabel('LA_HOAC')).toBe('LA_HOAC');
      expect(component.isInternalType('LA_HOAC')).toBeFalse();
    });

    it('như prototype: chip cho Loại, kiểu xác thực, Cache, số nơi dùng; ô trống là chữ thường', () => {
      const root = fixture.nativeElement as HTMLElement;
      const tags = Array.from(root.querySelectorAll('cmm-tag'));
      const tagText = tags.map((tag) => (tag.textContent ?? '').trim());

      // dòng nội bộ: Loại + Cache(600s) là chip, Xác thực(phiên) + Dùng ở(chưa dùng) là chữ;
      // dòng gửi đi: Loại + BEARER + Dùng ở(3 nơi) là chip
      expect(tagText).toContain('endpointConfig.type.internalLookup');
      expect(tagText).toContain('endpointConfig.type.externalSend');
      expect(tagText).toContain('Bearer');
      expect(tagText).toContain('600s');
      expect(tagText).not.toContain('endpointConfig.auth.session');
      expect(tagText).not.toContain('endpointConfig.usedBy.none');
      expect(text()).toContain('endpointConfig.auth.session');
      expect(text()).toContain('endpointConfig.usedBy.none');

      const internal = tags.find((tag) => tag.textContent?.includes('endpointConfig.type.internalLookup'));
      const send = tags.find((tag) => tag.textContent?.includes('endpointConfig.type.externalSend'));
      expect(internal?.classList).toContain('endpoint-config-list__chip--live');
      expect(send?.classList).toContain('endpoint-config-list__chip--on');
    });
  });
});
