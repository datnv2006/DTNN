import { type Observable, of } from 'rxjs';
import type {
  DocumentManagement,
  DocumentManagementPage,
  DocumentManagementSearchCriteria,
} from '../dto/document-management.dto';

const row = (over: Partial<DocumentManagement> & Pick<DocumentManagement, 'id'>): DocumentManagement => ({
  docTypeCode: 'QDNH',
  nhapXuat: 'nhap',
  loaiHang: 'LT',
  hinhThuc: 'NHAP_DTHAU',
  loaiQd: 'Quyết định nhập kho',
  documentNo: '112/QĐ-DTNN',
  capThucHien: 'Cấp Cục',
  ngayBanHanh: '2026-10-01',
  donViBanHanh: 'Cục Dự trữ Nhà nước',
  trichYeu: 'Đề nghị phê duyệt kế hoạch nhập kho thóc',
  trangThai: 'DuThao',
  trangThaiThucHien: 'ChuaThucHien',
  lyDo: '',
  source: 'soan-thao',
  ...over,
});

/** Dữ liệu mẫu: 2 quyết định nhập (một Dự thảo chưa thực hiện, một Đã duyệt) và 1 quyết định xuất. */
export const FAKE_DOCUMENT_MANAGEMENT_ROWS: DocumentManagement[] = [
  row({
    id: 3,
    docTypeCode: 'QDXH',
    nhapXuat: 'xuat',
    hinhThuc: 'XUAT_XBAN',
    loaiQd: null,
    documentNo: '38/QĐ-CDTNNKV-II',
  }),
  row({ id: 2, trangThai: 'DaDuyet', trangThaiThucHien: 'DangThucHien', loaiHang: 'MUOI', documentNo: '09/QĐ-CDTNN' }),
  row({ id: 1 }),
];

/** Bản giả của `DocumentManagementService` cho test danh sách — lọc đơn giản trong bộ nhớ, không gọi HTTP. */
export class FakeDocumentManagementService {
  readonly deleted: number[] = [];

  search(
    criteria: DocumentManagementSearchCriteria,
    page: number,
    pageSize: number,
  ): Observable<DocumentManagementPage> {
    const keyword = (criteria.keyword ?? '').trim().toLowerCase();
    const filtered = FAKE_DOCUMENT_MANAGEMENT_ROWS.filter(
      (r) =>
        (!criteria.nhapXuat || r.nhapXuat === criteria.nhapXuat) &&
        (!criteria.loaiHang || r.loaiHang === criteria.loaiHang) &&
        (!criteria.hinhThuc || r.hinhThuc === criteria.hinhThuc) &&
        (!keyword || `${r.documentNo} ${r.trichYeu}`.toLowerCase().includes(keyword)),
    );
    const start = (page - 1) * pageSize;
    return of({ content: filtered.slice(start, start + pageSize), totalElements: filtered.length });
  }

  searchAll(criteria: DocumentManagementSearchCriteria): Observable<DocumentManagement[]> {
    return of(FAKE_DOCUMENT_MANAGEMENT_ROWS.filter((r) => !criteria.nhapXuat || r.nhapXuat === criteria.nhapXuat));
  }

  listDonVi(): Observable<string[]> {
    return of(['Cục Dự trữ Nhà nước', 'Chi cục Hà Nội']);
  }

  listApprovalStatuses(): Observable<{ value: string; label: string }[]> {
    return of([
      { value: 'DuThao', label: 'Dự thảo' },
      { value: 'HetHieuLuc', label: 'Hết hiệu lực' },
    ]);
  }

  delete(id: number): Observable<void> {
    this.deleted.push(id);
    return of(undefined);
  }
}
