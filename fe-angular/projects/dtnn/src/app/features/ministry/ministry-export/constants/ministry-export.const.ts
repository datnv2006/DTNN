import type { MinistryScreenConfig } from '../../shared/ministry.const';

export const MINISTRY_EXPORT_REQUEST_ID = {
  SEARCH: 'MINISTRY_EXPORT_SEARCH',
  BY_ID: 'MINISTRY_EXPORT_BY_ID',
  CREATE: 'MINISTRY_EXPORT_CREATE',
  UPDATE: 'MINISTRY_EXPORT_UPDATE',
  DELETE: 'MINISTRY_EXPORT_DELETE',
  EXPORT: 'MINISTRY_EXPORT_EXPORT',
  TEMPLATE: 'MINISTRY_EXPORT_TEMPLATE',
  IMPORT: 'MINISTRY_EXPORT_IMPORT',
} as const;

export const MINISTRY_EXPORT_CONFIG: MinistryScreenConfig = {
  direction: 'EXPORT',
  i18n: 'ministryExport',
  documentType: 'MINISTRY_EXPORT',
  exportFileName: 'xuat-hang-bo-nganh.xlsx',
  templateFileName: 'bn-xuat-hang_mau.xlsx',
  resultFileName: 'bn-xuat-hang_ket-qua-nhap.xlsx',
};
