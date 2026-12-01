import type { Observable } from 'rxjs';
import type {
  MinistryFilter,
  MinistryImportOutcome,
  MinistryPage,
  MinistryRecord,
  MinistryRequest,
} from './ministry.dto';

/**
 * Hợp đồng của service từng màn (Nhập / Xuất). Facade dùng chung chỉ biết giao diện này;
 * việc đổi tên trường BE ↔ mô hình chung nằm trong từng service.
 */
export interface MinistryApi {
  /** `page` đếm từ 1 (BE). */
  search(filter: MinistryFilter, page: number, size: number): Observable<MinistryPage>;
  getById(id: number): Observable<MinistryRecord>;
  create(body: MinistryRequest): Observable<MinistryRecord>;
  update(id: number, body: MinistryRequest): Observable<MinistryRecord>;
  delete(id: number): Observable<void>;
  exportList(filter: MinistryFilter): Observable<Blob>;
  downloadTemplate(): Observable<Blob>;
  importFile(file: File): Observable<MinistryImportOutcome>;
}
