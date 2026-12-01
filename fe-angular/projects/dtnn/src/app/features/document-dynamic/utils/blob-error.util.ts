/**
 * Lỗi của API trả tệp (`responseType: 'blob'`) cũng nằm trong Blob nên interceptor chung chỉ thấy câu
 * "Http failure response…". Đọc `message` của BE ra để báo người dùng; không đọc được thì trả `null`.
 */
export async function blobErrorMessage(err: unknown): Promise<string | null> {
  const body = (err as { error?: unknown } | null | undefined)?.error;
  if (!(body instanceof Blob)) {
    return null;
  }
  try {
    const parsed = JSON.parse(await body.text()) as { message?: unknown };
    return typeof parsed.message === 'string' && parsed.message ? parsed.message : null;
  } catch {
    return null;
  }
}
