import { CREDENTIAL_MAX_BYTES } from '../constants/client-app.const';
import { checkServiceAccountJson, readServiceAccountFile } from './service-account-credential.util';

describe('service-account-credential.util', () => {
  const valid = JSON.stringify({
    type: 'service_account',
    project_id: 'dtnn-test',
    client_email: 'a@dtnn-test.iam.gserviceaccount.com',
    private_key: 'k',
    client_id: '1',
    private_key_id: 'kid',
  });

  describe('checkServiceAccountJson', () => {
    it('nhận file hợp lệ và trả project_id', () => {
      expect(checkServiceAccountJson(valid)).toEqual({ ok: true, projectId: 'dtnn-test' });
    });

    it('từ chối chuỗi không phải JSON', () => {
      expect(checkServiceAccountJson('{oops')).toEqual({
        ok: false,
        errorKey: 'notifyClientApp.credential.errorNotJson',
      });
    });

    it('từ chối JSON không phải đối tượng', () => {
      expect(checkServiceAccountJson('[1,2]')).toEqual({
        ok: false,
        errorKey: 'notifyClientApp.credential.errorNotJson',
      });
    });

    it('từ chối khi type khác service_account', () => {
      const text = JSON.stringify({ type: 'authorized_user', project_id: 'p' });
      expect(checkServiceAccountJson(text)).toEqual({
        ok: false,
        errorKey: 'notifyClientApp.credential.errorNotServiceAccount',
      });
    });

    it('từ chối khi thiếu hoặc rỗng project_id', () => {
      const text = JSON.stringify({ type: 'service_account', project_id: '  ' });
      expect(checkServiceAccountJson(text)).toEqual({
        ok: false,
        errorKey: 'notifyClientApp.credential.errorNoProjectId',
      });
    });
  });

  it('từ chối khi thiếu client_email / private_key / client_id / private_key_id', () => {
    for (const field of ['client_email', 'private_key', 'client_id', 'private_key_id']) {
      const obj = JSON.parse(valid) as Record<string, unknown>;
      delete obj[field];
      expect(checkServiceAccountJson(JSON.stringify(obj))).toEqual({
        ok: false,
        errorKey: 'notifyClientApp.credential.errorMissingField',
      });
    }
  });

  describe('readServiceAccountFile', () => {
    it('đọc file hợp lệ', async () => {
      const file = new File([valid], 'key.json', { type: 'application/json' });
      expect(await readServiceAccountFile(file)).toEqual({ text: valid, projectId: 'dtnn-test' });
    });

    it('không đọc file quá cỡ', async () => {
      const file = new File([new Uint8Array(CREDENTIAL_MAX_BYTES + 1)], 'big.json');
      expect(await readServiceAccountFile(file)).toEqual({
        errorKey: 'notifyClientApp.credential.errorTooLarge',
      });
    });
  });
});
