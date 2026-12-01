import { HttpClient, type HttpContext } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { of } from 'rxjs';
import type { PreservationBookSearchParams } from '../dto/preservation-book.dto';
import { PreservationBookService } from './preservation-book.service';

describe('PreservationBookService — dữ liệu gửi lên backend', () => {
  let http: jasmine.SpyObj<AppHttpApiService>;
  let service: PreservationBookService;

  const baseParams: PreservationBookSearchParams = { page: 1, pageSize: 10 };

  /** Lấy `filter` của lần gọi POST gần nhất (đối số thứ 2 của `AppHttpApiService.post`). */
  const lastFilter = (): Record<string, unknown> =>
    (http.post.calls.mostRecent().args[1] as { filter: Record<string, unknown> }).filter;

  /** Đối số `options` (đối số thứ 4) của lần POST/PUT gần nhất — nơi mang `HttpContext`. */
  const lastContext = (method: 'post' | 'put'): HttpContext =>
    (http[method].calls.mostRecent().args[3] as { context: HttpContext }).context;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'put', 'get', 'delete']);
    http.post.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, pageSize: 10 }) as never);
    http.put.and.returnValue(of({ id: 7 }) as never);

    TestBed.configureTestingModule({
      providers: [
        PreservationBookService,
        { provide: AppHttpApiService, useValue: http },
        { provide: HttpClient, useValue: {} },
      ],
    });
    service = TestBed.inject(PreservationBookService);
  });

  describe('ô lọc "Số lượng" (md dòng 22: một ô chữ, khớp chứa)', () => {
    it('search gửi qtyKeyword (đã bỏ khoảng trắng thừa) và KHÔNG còn gửi khoảng qtyFrom/qtyTo', () => {
      service.search({ ...baseParams, qtyKeyword: '  500  ' }).subscribe();

      expect(lastFilter()['qtyKeyword']).toBe('500');
      expect('qtyFrom' in lastFilter()).toBeFalse();
      expect('qtyTo' in lastFilter()).toBeFalse();
    });

    it('ô để trống thì không gửi điều kiện (undefined), để backend không lọc', () => {
      service.search({ ...baseParams, qtyKeyword: '   ' }).subscribe();

      expect(lastFilter()['qtyKeyword']).toBeUndefined();
    });

    it('"Xuất danh sách" dùng đúng điều kiện qtyKeyword như tìm kiếm — hai endpoint không lệch nhau', () => {
      service.exportList({ qtyKeyword: '50000', approvalStatus: 'DaHuy' }).subscribe();

      expect(lastFilter()['qtyKeyword']).toBe('50000');
      expect(lastFilter()['approvalStatus']).toBe('DaHuy');
    });
  });

  describe('lưu trang bìa (md "Validate": lỗi hiện ở dải thông báo đầu form, không bật toast)', () => {
    it('tạo mới và cập nhật đều tắt toast lỗi toàn cục — form tự hiện thông báo của backend trong dải đầu trang', () => {
      service.create({ contractNo: 'HD01' } as never).subscribe();
      expect(lastContext('post').get(SKIP_ERROR_TOAST)).toBeTrue();

      service.update({ id: 7, contractNo: 'HD01' } as never).subscribe();
      expect(lastContext('put').get(SKIP_ERROR_TOAST)).toBeTrue();
    });

    it('các thao tác khác (đóng sổ, tìm kiếm) vẫn dùng toast lỗi toàn cục như cũ', () => {
      service.closeBook(7).subscribe();
      expect(lastContext('put').get(SKIP_ERROR_TOAST)).toBeFalse();

      service.search(baseParams).subscribe();
      expect(lastContext('post').get(SKIP_ERROR_TOAST)).toBeFalse();
    });
  });

  describe('Phụ kiện của popup Nhập kết quả xử lý sự cố (So-bao-quan.md 28/10, dòng 206)', () => {
    it('Danh mục bộ phận/phụ kiện CHƯA có API: trả danh sách RỖNG và không gọi backend (ô Phụ kiện hiện chú thích)', () => {
      let rows: unknown[] | undefined;

      service.accessoryOptions({ goodsId: 12, goodsCategoryId: 3 }).subscribe((value) => (rows = value));

      expect(rows).toEqual([]);
      expect(http.get).not.toHaveBeenCalled();
      expect(http.post).not.toHaveBeenCalled();
    });
  });

  describe('Lưu kết quả xử lý sự cố', () => {
    it('gửi nguyên body (kể cả 4 trường đối tượng của sổ Vật tư - thiết bị) tới đúng sổ + dòng nhật ký', () => {
      const body = {
        incidentTarget: 'ACCESSORY' as const,
        incidentAccessoryId: 77,
        incidentAccessoryName: 'Túi đựng nhà bạt (PK-NB-01)',
        incidentQty: 2,
        incidentScope: 'IN_AUTHORITY' as const,
        incidentSubmitForm: null,
        incidentHandling: 'Đã thay túi',
        documentIds: [],
      };

      service.saveIncident(7, 500, body).subscribe();

      expect(http.put.calls.mostRecent().args[1]).toEqual(body);
      expect(http.put.calls.mostRecent().args[3]).toEqual(jasmine.objectContaining({ id: 7, logId: 500 }));
    });
  });
});
