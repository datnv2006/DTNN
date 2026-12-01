export interface StorageEntryResponse {
  name: string;
  path: string;
  type: 'folder' | 'file';
}

export interface StoredFile extends StorageEntryResponse {
  key: string;
}

export interface FilePreviewDialogData {
  name: string;
  blob: Blob;
}
