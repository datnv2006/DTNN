import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { apiDtnn } from '../../../core/api.dtnn.const';
import { FILES_MANAGEMENT_BUCKET } from '../files-management.constants';
import type { StorageEntryResponse } from '../dto/files-management.dto';

@Injectable({ providedIn: 'root' })
export class FilesManagementService {
  private readonly http = inject(AppHttpApiService);

  list(prefix: string): Observable<StorageEntryResponse[]> {
    const params = new URLSearchParams({ bucket: FILES_MANAGEMENT_BUCKET, prefix });
    return this.http.get<StorageEntryResponse[]>(null, `${apiDtnn.filesManagement.list}?${params}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'LIST_FILES_MANAGEMENT'),
    });
  }

  upload(file: File, folderPath: string): Observable<unknown> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    const params = new URLSearchParams({ bucket: FILES_MANAGEMENT_BUCKET, folderPath });
    return this.http.post<unknown, FormData>(null, formData, `${apiDtnn.filesManagement.upload}?${params}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'UPLOAD_FILES_MANAGEMENT'),
    });
  }

  download(key: string): Observable<Blob> {
    const params = new URLSearchParams({ bucket: FILES_MANAGEMENT_BUCKET, key, attachment: 'true' });
    return this.http.get<Blob>(null, `${apiDtnn.filesManagement.download}?${params}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'DOWNLOAD_FILES_MANAGEMENT'),
      responseType: 'blob' as 'json',
    });
  }

  view(key: string): Observable<Blob> {
    const params = new URLSearchParams({ bucket: FILES_MANAGEMENT_BUCKET, key });
    return this.http.get<Blob>(null, `${apiDtnn.filesManagement.view}?${params}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'VIEW_FILES_MANAGEMENT'),
      responseType: 'blob' as 'json',
    });
  }
}
