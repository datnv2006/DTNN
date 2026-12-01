import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { concatMap, from, toArray } from 'rxjs';
import { FilePreviewDialogComponent } from './components/file-preview-dialog.component';
import type { FilePreviewDialogData, StoredFile } from './dto/files-management.dto';
import { FilesManagementService } from './services/files-management.service';
import { FilesManagementStore } from './store/files-management.store';

const PREVIEWABLE_EXTENSIONS = new Set(['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp', 'pdf']);

const normalizeFolderPath = (path: string): string => {
  const normalized = path.trim().replaceAll('\\', '/');
  let start = 0;
  let end = normalized.length;

  while (normalized[start] === '/') {
    start++;
  }
  while (end > start && normalized[end - 1] === '/') {
    end--;
  }

  const trimmedPath = normalized.slice(start, end);
  return trimmedPath ? `${trimmedPath}/` : '';
};

const isPreviewable = (name: string): boolean => {
  const extensionSeparator = name.lastIndexOf('.');
  return extensionSeparator !== -1 && PREVIEWABLE_EXTENSIONS.has(name.slice(extensionSeparator + 1).toLowerCase());
};

@Injectable()
export class FilesManagementFacade extends FacadeRegistry {
  private readonly service = inject(FilesManagementService);
  private readonly store = inject(FilesManagementStore);
  private readonly dialogs = inject(CommonDialogService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private requestId = 0;

  readonly files = this.store.getFiles;
  readonly folderPath = this.store.getFolderPath;
  readonly loading = this.store.getLoading;
  readonly uploading = this.store.getUploading;

  init(): void {
    this.search('');
  }

  destroy(): void {
    this.requestId++;
    this.store.reset();
  }

  normalizePath(path: string): string {
    return normalizeFolderPath(path);
  }

  search(path: string): void {
    const prefix = normalizeFolderPath(path);
    const currentRequest = ++this.requestId;
    this.store.setFolderPath(prefix);
    this.store.setLoading(true);
    this.service.list(prefix).subscribe({
      next: (keys) => {
        if (currentRequest !== this.requestId) {
          return;
        }
        this.store.setFiles(
          (keys ?? []).map((entry) => ({
            ...entry,
            key: entry.path,
          })),
        );
        this.store.setLoading(false);
      },
      error: () => {
        if (currentRequest !== this.requestId) {
          return;
        }
        this.store.setFiles([]);
        this.store.setLoading(false);
        this.toast.error(this.translate.instant('filesManagement.message.loadFailed'));
      },
    });
  }

  upload(files: FileList | null): void {
    const selectedFiles = files ? Array.from(files) : [];
    if (!selectedFiles.length) {
      return;
    }
    this.store.setUploading(true);
    from(selectedFiles)
      .pipe(
        concatMap((file) => this.service.upload(file, this.store.getFolderPath())),
        toArray(),
      )
      .subscribe({
        next: () => {
          this.store.setUploading(false);
          this.toast.success(this.translate.instant('filesManagement.message.uploadSuccess'));
          this.search(this.store.getFolderPath());
        },
        error: (error: unknown) => {
          this.store.setUploading(false);
          const message =
            error instanceof HttpErrorResponse && error.status === 409
              ? 'filesManagement.message.fileAlreadyExists'
              : 'filesManagement.message.uploadFailed';
          this.toast.error(this.translate.instant(message));
        },
      });
  }

  download(file: StoredFile): void {
    this.service.download(file.key).subscribe({
      next: (blob) => saveAs(blob, file.name),
      error: () => this.toast.error(this.translate.instant('filesManagement.message.downloadFailed')),
    });
  }

  canPreview(file: StoredFile): boolean {
    return file.type === 'file' && isPreviewable(file.name);
  }

  preview(file: StoredFile): void {
    this.service.view(file.key).subscribe({
      next: (blob) => {
        const data: FilePreviewDialogData = { name: file.name, blob };
        this.dialogs.openDialog(FilePreviewDialogComponent, data, {
          width: 'min(1000px, 92vw)',
          dismissableMask: true,
        });
      },
      error: () => this.toast.error(this.translate.instant('filesManagement.message.previewFailed')),
    });
  }
}
