import { CREDENTIAL_MAX_BYTES } from '../constants/client-app.const';

const REQUIRED_FIELDS = ['client_email', 'private_key', 'client_id', 'private_key_id'] as const;

export type CredentialCheck = { ok: true; projectId: string } | { ok: false; errorKey: string };

/**
 * Kiểm NHẸ ở FE file khoá Firebase service-account (luật chính ở backend):
 * JSON hợp lệ, `type === 'service_account'`, có `project_id`, `client_email`, `private_key`, `client_id`, `private_key_id`. Không trả lại nội dung.
 */
export function checkServiceAccountJson(text: string): CredentialCheck {
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    return { ok: false, errorKey: 'notifyClientApp.credential.errorNotJson' };
  }
  if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
    return { ok: false, errorKey: 'notifyClientApp.credential.errorNotJson' };
  }
  const obj = parsed as Record<string, unknown>;
  if (obj['type'] !== 'service_account') {
    return { ok: false, errorKey: 'notifyClientApp.credential.errorNotServiceAccount' };
  }
  const str = (k: string): string => (typeof obj[k] === 'string' ? (obj[k] as string).trim() : '');
  const projectId = str('project_id');
  if (!projectId) {
    return { ok: false, errorKey: 'notifyClientApp.credential.errorNoProjectId' };
  }
  // Backend bắt buộc thêm 4 field này — thiếu thì báo ngay ở FE.
  if (REQUIRED_FIELDS.some((k) => !str(k))) {
    return { ok: false, errorKey: 'notifyClientApp.credential.errorMissingField' };
  }
  return { ok: true, projectId };
}

/** Đọc file người dùng chọn → kiểm. Quá cỡ thì không đọc. Không bao giờ ném lỗi. */
export async function readServiceAccountFile(
  file: File,
): Promise<{ text: string; projectId: string } | { errorKey: string }> {
  if (file.size > CREDENTIAL_MAX_BYTES) {
    return { errorKey: 'notifyClientApp.credential.errorTooLarge' };
  }
  let text: string;
  try {
    text = await file.text();
  } catch {
    return { errorKey: 'notifyClientApp.credential.errorRead' };
  }
  const check = checkServiceAccountJson(text);
  return check.ok ? { text, projectId: check.projectId } : { errorKey: check.errorKey };
}
