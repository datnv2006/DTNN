import { normalizeConnectionDriver, toConnectionDriverOptions } from './connection.const';

describe('normalizeConnectionDriver', () => {
  it('converts legacy database names to JDBC class names', () => {
    expect(normalizeConnectionDriver('Oracle')).toBe('oracle.jdbc.OracleDriver');
    expect(normalizeConnectionDriver(' PostgreSQL ')).toBe('org.postgresql.Driver');
  });

  it('preserves JDBC class names and custom drivers', () => {
    expect(normalizeConnectionDriver('oracle.jdbc.OracleDriver')).toBe('oracle.jdbc.OracleDriver');
    expect(normalizeConnectionDriver('com.test.CustomDriver')).toBe('com.test.CustomDriver');
  });

  it('returns an empty string for missing driver values', () => {
    expect(normalizeConnectionDriver(null)).toBe('');
    expect(normalizeConnectionDriver(undefined)).toBe('');
  });
});

describe('toConnectionDriverOptions', () => {
  it('uses AP_DOMAIN name as label and value as JDBC class', () => {
    expect(
      toConnectionDriverOptions([
        { code: 'ORACLE', name: 'Oracle', value: 'oracle.jdbc.OracleDriver' },
        { code: 'POSTGRES', name: 'PostgreSQL', value: 'org.postgresql.Driver' },
      ]),
    ).toEqual([
      { label: 'Oracle', value: 'oracle.jdbc.OracleDriver' },
      { label: 'PostgreSQL', value: 'org.postgresql.Driver' },
    ]);
  });

  it('omits entries without a JDBC value and keeps an unconfigured current edit driver', () => {
    expect(
      toConnectionDriverOptions([{ code: 'EMPTY', name: 'Empty' }], 'com.test.CustomDriver'),
    ).toEqual([{ label: 'com.test.CustomDriver', value: 'com.test.CustomDriver' }]);
  });
});
