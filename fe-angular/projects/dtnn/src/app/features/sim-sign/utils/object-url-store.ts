/** Giữ các `blob:` URL đã tạo để thu hồi một lượt khi đóng màn hình (ĐT §7.3: không đặt URL API vào `<img src>`). */
export class ObjectUrlStore {
  private readonly urls = new Set<string>();
  private closed = false;

  /** Sau khi đã thu hồi hết (màn đóng) mà ảnh mới về muộn thì KHÔNG tạo URL nữa — trả `''` (không ai thu hồi được nó). */
  add(blob: Blob): string {
    if (this.closed) {
      return '';
    }
    const url = URL.createObjectURL(blob);
    this.urls.add(url);
    return url;
  }

  revoke(url: string | null | undefined): void {
    if (url && this.urls.delete(url)) {
      URL.revokeObjectURL(url);
    }
  }

  /** Thu hồi mọi URL và đóng kho: từ đây `add` không tạo URL mới. */
  revokeAll(): void {
    this.closed = true;
    for (const url of this.urls) {
      URL.revokeObjectURL(url);
    }
    this.urls.clear();
  }
}
