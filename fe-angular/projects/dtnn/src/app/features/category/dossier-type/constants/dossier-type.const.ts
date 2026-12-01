export const DOSSIER_TYPE_REQUEST_ID = {
  SEARCH: 'DOSSIER_TYPE_SEARCH',
  CREATE: 'DOSSIER_TYPE_CREATE',
  UPDATE: 'DOSSIER_TYPE_UPDATE',
  DELETE: 'DOSSIER_TYPE_DELETE',
  BY_TYPE_ACTIVE: 'DOSSIER_TYPE_BY_TYPE_ACTIVE',
} as const;

// AP_DOMAIN rows of this type feed the Status dropdown across every "danh mục" screen (self-referential).
export const DOSSIER_TYPE_COMMON_STATUS_TYPE = 'COMMON_STATUS';

export const DOSSIER_TYPE_DEFAULT_PAGE_SIZE = 10;

export const DOSSIER_TYPE_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const DOSSIER_TYPE_DEFAULT_SORT = {
  sortField: 'id',
  sortDirection: 'DESC',
} as const;
