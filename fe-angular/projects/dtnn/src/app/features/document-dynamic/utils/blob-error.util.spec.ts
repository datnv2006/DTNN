import { blobErrorMessage } from './blob-error.util';

const jsonBlob = (body: unknown): Blob => new Blob([JSON.stringify(body)], { type: 'application/json' });

describe('blob-error.util', () => {
  it('đọc message của BE khi lỗi của API trả tệp nằm trong Blob', async () => {
    const err = { error: jsonBlob({ message: 'Danh sách có 12.345 dòng, vượt quá 10.000 dòng được xuất một lần.' }) };

    expect(await blobErrorMessage(err)).toBe('Danh sách có 12.345 dòng, vượt quá 10.000 dòng được xuất một lần.');
  });

  it('lỗi không phải Blob (JSON thường, mất mạng) thì không có message để đọc', async () => {
    expect(await blobErrorMessage({ error: { message: 'x' } })).toBeNull();
    expect(await blobErrorMessage(new Error('Network'))).toBeNull();
    expect(await blobErrorMessage(null)).toBeNull();
    expect(await blobErrorMessage(undefined)).toBeNull();
  });

  it('Blob không phải JSON hoặc thiếu message thì trả null thay vì ném lỗi', async () => {
    expect(await blobErrorMessage({ error: new Blob(['<html>502</html>'], { type: 'text/html' }) })).toBeNull();
    expect(await blobErrorMessage({ error: jsonBlob({ code: 400 }) })).toBeNull();
    expect(await blobErrorMessage({ error: jsonBlob({ message: '' }) })).toBeNull();
    expect(await blobErrorMessage({ error: jsonBlob({ message: 42 }) })).toBeNull();
  });
});
