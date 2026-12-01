export const CONNECTION_REQUEST_ID = {
  SEARCH: 'REPORT_CONNECTION_SEARCH',
  DETAIL: 'REPORT_CONNECTION_DETAIL',
  CREATE: 'REPORT_CONNECTION_CREATE',
  UPDATE: 'REPORT_CONNECTION_UPDATE',
  DELETE: 'REPORT_CONNECTION_DELETE',
  OPTIONS: 'REPORT_CONNECTION_OPTIONS',
  TEST_CONNECT: 'REPORT_CONNECTION_TEST_CONNECT',
} as const;

/** Backend sắp xếp; mặc định mới nhất lên trước. */
export const CONNECTION_DEFAULT_SORT = {
  sortField: 'reportConnectionId',
  sortDirection: 'DESC',
} as const;

/**
 * Độ dài tối đa theo ĐÚNG cột DB (`Document/database/database-design.md` §4·G).
 * Rule §11.4: cấm đặt số cứng 50/100/1000 cho mọi trường.
 */
export const CONNECTION_MAX_LENGTH = {
  CODE: 50,
  NAME: 250,
  URL: 500,
  DRIVER: 100,
  USERNAME: 50,
  PASSWORD: 100,
  PROPERTIES: 500,
  DESCRIPTION: 500,
} as const;

/** TYPE trong AP_DOMAIN dùng cho các lựa chọn driver JDBC của cấu hình kết nối báo cáo. */
export const CONNECTION_DRIVER_DOMAIN_TYPE = 'REPORT_CONNECTION_DRIVER';

export interface ConnectionDriverOption {
  label: string;
  value: string;
}

const CONNECTION_DRIVER_ALIASES: Record<string, string> = {
  oracle: 'oracle.jdbc.OracleDriver',
  postgresql: 'org.postgresql.Driver',
  postgres: 'org.postgresql.Driver',
  mysql: 'com.mysql.cj.jdbc.Driver',
  'sql server': 'com.microsoft.sqlserver.jdbc.SQLServerDriver',
  sqlserver: 'com.microsoft.sqlserver.jdbc.SQLServerDriver',
};

/** Chuẩn hóa tên DB legacy sang định dạng JDBC class; giữ nguyên driver tùy chỉnh. */
export const normalizeConnectionDriver = (driver?: string | null): string => {
  const value = driver?.trim() ?? '';
  return CONNECTION_DRIVER_ALIASES[value.toLowerCase()] ?? value;
};

/** AP_DOMAIN.NAME là nhãn hiển thị, VALUE là tên class JDBC được lưu vào cấu hình kết nối. */
export const toConnectionDriverOptions = (
  rows: readonly { code: string; name: string; value?: string }[],
  currentDriver?: string | null,
): ConnectionDriverOption[] => {
  const options = rows.flatMap((row) => {
    const value = normalizeConnectionDriver(row.value);
    return value ? [{ label: row.name.trim() || row.code, value }] : [];
  });
  const currentValue = normalizeConnectionDriver(currentDriver);
  if (currentValue && !options.some((option) => option.value === currentValue)) {
    options.push({ label: currentValue, value: currentValue });
  }
  return options;
};
