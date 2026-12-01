export interface DossierType {
  dossierTypeId: number;

  code: string;
  name: string;

  processCode?: string;

  status: number;

  docs?: DossierTypeDoc[];

  createdBy?: string;
  createdAt?: string;

  updatedBy?: string;
  updatedAt?: string;
}

export interface DossierTypeSearchCriteria {
  code?: string | null;
  name?: string | null;
  processCode?: string | null;
  status?: number | null;
}

export interface DossierTypeSearchParams extends DossierTypeSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface DossierTypeRequest {
   dossierTypeId?: number;

  code: string;
  name: string;

  processCode?: string;

  status: number;

  docs?: DossierTypeDoc[];
}

export interface DossierTypePageResponse {
  content: DossierType[];
  totalElements: number;
  totalPages: number;
  pageNumber: number;
  pageSize: number;
}
export interface DossierTypeDoc {
  id?: number;
  documentCode?: string;
  documentName?: string;
  required?: boolean;
}
export type DossierTypeDialogMode = 'add' | 'edit' | 'copy';

export interface DossierTypeFormDialogData {
  mode: DossierTypeDialogMode;
  editData?: DossierType;
}
