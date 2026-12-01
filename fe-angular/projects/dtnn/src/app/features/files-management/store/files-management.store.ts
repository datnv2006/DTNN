import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '../../../core/base/store';
import type { StoredFile } from '../dto/files-management.dto';

@Injectable()
export class FilesManagementStore extends StoreBase {
  private readonly files = signal<StoredFile[]>([]);
  private readonly folderPath = signal('');
  private readonly loading = signal(false);
  private readonly uploading = signal(false);

  readonly getFiles = computed(() => this.files());
  readonly getFolderPath = computed(() => this.folderPath());
  readonly getLoading = computed(() => this.loading());
  readonly getUploading = computed(() => this.uploading());

  setFiles(files: StoredFile[]): void {
    this.files.set(files);
  }

  setFolderPath(path: string): void {
    this.folderPath.set(path);
  }

  setLoading(value: boolean): void {
    this.loading.set(value);
  }

  setUploading(value: boolean): void {
    this.uploading.set(value);
  }

  override reset(): void {
    this.files.set([]);
    this.folderPath.set('');
    this.loading.set(false);
    this.uploading.set(false);
  }
}
