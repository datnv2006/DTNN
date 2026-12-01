import { MOBILE_BASE_URL_PATTERN, WEB_BASE_URL_PATTERN } from './client-app.const';

describe('client-app base URL patterns (khớp backend)', () => {
  it('MOBILE nhận scheme:// có/không prefix', () => {
    for (const v of ['dtnn://', 'DTNN://', 'dtnn://kho', 'dtnn://a/b']) {
      expect(MOBILE_BASE_URL_PATTERN.test(v)).withContext(v).toBeTrue();
    }
  });

  it('MOBILE từ chối scheme nguy hiểm, prefix có / đầu-cuối, ?, #, khoảng trắng, backslash', () => {
    for (const v of [
      'https://x',
      'javascript://x',
      'data://x',
      'file://x',
      'vbscript://x',
      'blob://x',
      'intent://x',
      'dtnn:///kho',
      'dtnn://kho/',
      'dtnn://a?b',
      'dtnn://a#b',
      'dtnn://a b',
      'dtnn://a\\b',
      'dtnn:/x',
    ]) {
      expect(MOBILE_BASE_URL_PATTERN.test(v)).withContext(v).toBeFalse();
    }
  });

  it('WEB nhận http(s)://host[:port][/path]', () => {
    for (const v of ['https://dtnn.vn', 'http://h:8080', 'https://dtnn.vn/kho', 'https://dtnn.vn/a/b']) {
      expect(WEB_BASE_URL_PATTERN.test(v)).withContext(v).toBeTrue();
    }
  });

  it('WEB từ chối / cuối, query, fragment, userinfo, backslash', () => {
    for (const v of [
      'https://dtnn.vn/',
      'https://dtnn.vn/kho/',
      'https://dtnn.vn?x=1',
      'https://dtnn.vn/a#b',
      'https://u@dtnn.vn',
      'https://dtnn.vn\\a',
      'ftp://dtnn.vn',
    ]) {
      expect(WEB_BASE_URL_PATTERN.test(v)).withContext(v).toBeFalse();
    }
  });
});
