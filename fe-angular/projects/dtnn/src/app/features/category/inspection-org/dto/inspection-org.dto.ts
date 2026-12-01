export interface AttachmentDto {
  linkId?: number;
  documentId?: number;
  fileId?: number;
  /** Cột "Nội dung" của dòng tài liệu. */
  content?: string;
  fileName?: string;
  /** Khóa lưu trữ do endpoint upload trả về. */
  fileUrl?: string;
  fileSize?: number;
  contentType?: string;
  name?: string;
  url?: string;
  size?: number;
  key?: string;
}

/** Ngày dạng chuỗi `yyyy-MM-dd` (chuẩn API); đổi sang `Date` chỉ khi đưa vào control lịch. */
export interface InspectionOrgDto {
  id?: number;
  /** Mã tổ chức = Mã số thuế. */
  taxCode: string;
  name: string;
  shortName?: string;
  /** Mã `AP_DOMAIN ORG_TYPE`: ThuNghiem / GiamDinh / KiemDinh / HieuChuan / Khac. */
  orgTypes: string[];
  orgTypeOther?: string;
  representative: string;
  representativeIdNo: string;
  province: string;
  ward: string;
  address: string;
  phone: string;
  email?: string;
  website?: string;
  registrationNo: string;
  registrationEffectiveDate: string;
  registrationExpiryDate?: string;
  foundedDate: string;
  note?: string;
  /** 1 = Hiệu lực, 0 = Hết hiệu lực. */
  status?: number;
  attachments?: AttachmentDto[];
  createdAt?: string;
  createdBy?: string;
  updatedAt?: string;
  updatedBy?: string;
}

export interface InspectionOrgSearchParams {
  keyword?: string;
  shortName?: string;
  orgType?: string;
  representative?: string;
  representativeIdNo?: string;
  province?: string;
  ward?: string;
  registrationNo?: string;
  phone?: string;
  email?: string;
  registrationEffectiveFrom?: string;
  registrationEffectiveTo?: string;
  registrationExpiryFrom?: string;
  registrationExpiryTo?: string;
  foundedFrom?: string;
  foundedTo?: string;
  updatedFrom?: string;
  updatedTo?: string;
  updatedBy?: string;
  status?: number;
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface InspectionOrgPageResponse {
  content: InspectionOrgDto[];
  totalElements: number;
}

export type InspectionOrgDialogMode = 'create' | 'edit' | 'view';

export interface InspectionOrgImportResultDto {
  totalRows: number;
  successCount: number;
  errorCount: number;
  fileContent?: string;
  fileName?: string;
  errorDetails?: string[];
  successList?: InspectionOrgDto[];
}

/** Một lựa chọn của combobox (Loại tổ chức, Trạng thái, Tỉnh, Phường/Xã). */
export interface InspectionOrgOption<T = string> {
  value: T;
  label: string;
}

/** Tỉnh/TP: `code` là mã `AP_DOMAIN` — khóa để lọc Phường/Xã cùng tỉnh. Giá trị lưu vào DB là TÊN (`value`). */
export interface ProvinceOption extends InspectionOrgOption {
  code: string;
}

/** Phường/Xã: `provinceCode` = `AP_DOMAIN.DESCRIPTION` (mã tỉnh cha). */
export interface WardOption extends InspectionOrgOption {
  provinceCode?: string;
}
