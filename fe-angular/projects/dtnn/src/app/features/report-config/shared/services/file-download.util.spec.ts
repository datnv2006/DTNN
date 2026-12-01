import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { extractFileName, openBlobInNewTab, saveBlobResponse } from './file-download.util';

describe('file-download.util', () => {
  it('prefers RFC 5987 filename and decodes UTF-8', () => {
    expect(extractFileName("attachment; filename*=UTF-8''Bao%20cao%20gao.xlsx", 'fallback.xlsx')).toBe(
      'Bao cao gao.xlsx',
    );
  });

  it('falls back to the provided filename when the response has no disposition', () => {
    expect(extractFileName(null, 'CLGNK.xlsx')).toBe('CLGNK.xlsx');
  });

  it('saves using the response filename and releases the temporary URL', () => {
    const response = new HttpResponse<Blob>({
      body: new Blob(['xlsx']),
      headers: new HttpHeaders({ 'content-disposition': 'attachment; filename="Bao-cao.xlsx"' }),
    });
    spyOn(URL, 'createObjectURL').and.returnValue('blob:http://localhost/download');
    const revoke = spyOn(URL, 'revokeObjectURL');
    const click = spyOn(HTMLAnchorElement.prototype, 'click');

    saveBlobResponse(response, 'CLGNK.xlsx');

    const anchor = click.calls.first().object as HTMLAnchorElement;
    expect(anchor.href).toBe('blob:http://localhost/download');
    expect(anchor.download).toBe('Bao-cao.xlsx');
    expect(revoke).toHaveBeenCalledOnceWith('blob:http://localhost/download');
  });

  it('returns null when there is no file body', () => {
    expect(openBlobInNewTab(new HttpResponse<Blob>({ body: null }))).toBeNull();
  });
});
