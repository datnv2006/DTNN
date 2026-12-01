import type { QualityApprovalStatus } from '../../../quality/shared/dto/quality-common.dto';

/** Dòng danh sách lô hàng lưu kho (Bảng cấp 1). */
export interface PreservationLotRecord {
  id: number;
  code: string;
  branchName: string;
  siteName: string;
  buildingName: string;
  compartmentName?: string | null;
  lotName: string;
  goodsCategoryId: number;
  goodsCategoryName: string;
  goodsId?: number | null;
  goodsName: string;
  qty?: number | null;
  uom?: string | null;
  importDate: string; // ISO yyyy-MM-dd
  totalDocCount: number;
  // Thông tin trang bìa Sổ theo dõi bảo quản (M05-HD)
  contractNo?: string | null;
  bookNo?: string | null;
  importFromDate?: string | null;
  importToDate?: string | null;
  keeper?: string | null;
  preservationMethod?: string | null;
}

/** Dòng lịch sử biên bản/phiếu của một lô hàng (Bảng cấp 2). */
export interface PreservationDocHistory {
  id: number;
  lotId: number;
  contractNo?: string | null; // Số hợp đồng gắn với chứng từ (DOC_HEADER.CONTRACT_NO)
  inspectionKind: string; // Loại kiểm tra (INSPECTION_KIND_LT / INSPECTION_KIND_VT)
  docType: string; // Tên loại biên bản/phiếu
  docTypeCode?: string | null;
  docNo: string; // Số biên bản/phiếu (vd: PKTCL-0001-2026-CCKV1-QLCL)
  docDate: string; // Ngày lập (ISO yyyy-MM-dd)
  creator: string; // Người lập
  creatorPosition?: string | null;
  approvalStatus: QualityApprovalStatus;
  subsystem: string; // Phân hệ sinh ra (Kiểm tra chất lượng / Quy trình kiểm tra kho / Sổ theo dõi bảo quản)
  formCode?: string | null; // Ký hiệu mẫu số (M06-HD, M06-KT, M05-HD...)
  signRoles?: string[]; // Khung ký
  content?: string | null; // Nội dung kiểm tra / ghi chép
  result?: string | null; // Đạt / Không đạt
  incidentHandling?: string | null; // Nguyên nhân và biện pháp xử lý
  criteria?: { name: string; standard: string }[]; // Chỉ tiêu theo dõi
  logPeriod?: string | null; // Kỳ ghi chép (Hàng ngày/Hàng tuần/...)
  signed?: boolean | null; // Đã ký số chưa (DOC_SIGNATURE)
  signerName?: string | null; // Họ tên người ký số (cột "Ký và ghi tên")
}

/** Tiêu chí tìm kiếm / lọc nâng cao của màn Tra cứu nhật ký bảo quản. */
export interface PreservationDiarySearchCriteria {
  quickKeyword?: string;
  locationId?: number | null;
  locationLevel?: string | null;
  locationPath?: string | null;
  goodsCategoryId?: number | null;
  goodsName?: string | null;
  inspectionKind?: string | null;
  docType?: string | null;
  approvalStatus?: string | null;
  fromDate?: string | null; // ISO yyyy-MM-dd
  toDate?: string | null; // ISO yyyy-MM-dd
}

/** Dữ liệu nạp vào popup xem trước biên bản / phiếu. */
export interface PreservationDocPreviewData {
  doc: PreservationDocHistory;
  lot: PreservationLotRecord;
}

/** Cấu trúc dòng phẳng dùng để xuất file Excel. */
export interface PreservationDiaryFlatExportRow {
  siteName: string;
  buildingName: string;
  lotName: string;
  goodsCategoryName: string;
  goodsName: string;
  inspectionKind: string;
  docType: string;
  docNo: string;
  logPeriod: string;
  subsystem: string;
  docDate: string;
  creator: string;
  content: string;
  result: string;
  approvalStatus: string;
}
