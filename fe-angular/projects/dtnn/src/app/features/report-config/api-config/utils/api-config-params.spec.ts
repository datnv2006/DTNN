import { extractSqlBindParams } from './api-config-params';

describe('extractSqlBindParams', () => {
  it('ignores colon-delimited text in SQL string literals', () => {
    const contents = "SELECT TO_CHAR(SYSDATE, 'HH24:MI') AS GIO FROM DUAL WHERE :loai IS NOT NULL";

    expect(extractSqlBindParams(contents)).toEqual(['loai']);
  });

  it('handles escaped quotes and returns unique bind parameters', () => {
    const contents = "SELECT ':ignored'' :alsoIgnored', :loai, :loai FROM DUAL";

    expect(extractSqlBindParams(contents)).toEqual(['loai']);
  });

  it('ignores bind-like text in SQL comments', () => {
    const contents = 'SELECT :loai FROM DUAL -- :commented\n/* :alsoCommented */';

    expect(extractSqlBindParams(contents)).toEqual(['loai']);
  });
});
