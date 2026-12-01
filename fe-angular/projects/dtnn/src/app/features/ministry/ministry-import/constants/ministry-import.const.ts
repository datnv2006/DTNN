import type { MinistryScreenConfig } from '../../shared/ministry.const';

export const MINISTRY_IMPORT_REQUEST_ID = {
  SEARCH: 'MINISTRY_IMPORT_SEARCH',
  BY_ID: 'MINISTRY_IMPORT_BY_ID',
  CREATE: 'MINISTRY_IMPORT_CREATE',
  UPDATE: 'MINISTRY_IMPORT_UPDATE',
  DELETE: 'MINISTRY_IMPORT_DELETE',
  EXPORT: 'MINISTRY_IMPORT_EXPORT',
  TEMPLATE: 'MINISTRY_IMPORT_TEMPLATE',
  IMPORT_FILE: 'MINISTRY_IMPORT_FILE',
} as const;

export const MINISTRY_IMPORT_CONFIG: MinistryScreenConfig = {
  direction: 'IMPORT',
  i18n: 'ministryImport',
  documentType: 'MINISTRY_IMPORT',
  exportFileName: 'nhap-hang-bo-nganh.xlsx',
  templateFileName: 'bn-nhap-hang_mau.xlsx',
  resultFileName: 'bn-nhap-hang_ket-qua-nhap.xlsx',
};
