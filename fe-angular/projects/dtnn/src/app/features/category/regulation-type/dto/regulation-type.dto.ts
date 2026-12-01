export interface RegulationTypeAttachment {
  linkId?: number;
  documentId?: number;
  objectId?: number;
  content?: string;
  fileName?: string;
  filePath?: string;
  fileSize?: number;
}

export interface RegulationType {
  id: number;
  docCode: string;
  standardType: string;
  standardTypeOther?: string;
  symbol: string;
  docName: string;
  goodClassName?: string;
  issuerCode: string;
  issuerName?: string;
  issuedDate: string;
  effectiveDate: string;
  circularNo?: string;
  circularEffectiveDate?: string;
  circularIssuerCode?: string;
  circularIssuerName?: string;
  soThongTu?: string;
  ngayHieuLucTT?: string;
  donViBanHanh?: string;
  status: number;
  note?: string;
  updatedAt?: string;
  updatedBy?: string;
  documentLinks?: RegulationTypeAttachment[];
}

export interface RegulationTypePageResponse {
  content: RegulationType[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

export interface RegulationTypeRequest {
  id?: number;
  docCode: string;
  standardType: string;
  standardTypeOther?: string;
  symbol: string;
  docName: string;
  goodClassName?: string;
  issuerCode: string;
  issuedDate?: string | null;
  effectiveDate?: string | null;
  circularNo?: string | null;
  circularEffectiveDate?: string | null;
  circularIssuerCode?: string | null;
  status: number;
  note?: string;
  documentLinks?: RegulationTypeAttachment[];
}

// Tìm nhanh
export interface RegulationTypeSearchCriteria {
  keyword?: string | null;
  standardType?: string | null;
  issuerCode?: string | null;
  status?: number | null;
}

export interface RegulationTypeSearchParams extends RegulationTypeSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export type RegulationTypeDialogMode = 'add' | 'edit' | 'view' | 'copy';

export interface RegulationTypeFormDialogData {
  mode: RegulationTypeDialogMode;
  editData?: RegulationType;
}

export interface RegulationTypeDialogResult {
  record?: RegulationType;
  savedMode?: RegulationTypeDialogMode;
  deleteRequested?: boolean;
}
