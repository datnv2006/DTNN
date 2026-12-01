import { Injectable, computed, signal } from '@angular/core';

/**
 * Chép từ app dtnn (`projects/dtnn/src/app/...`, commit b4ee2f52) — sửa thì sửa CẢ HAI nơi.
 *
 * Đếm số request HTTP đang bay, tách làm 2 nhóm để UI phản ứng khác nhau:
 *
 * - **đọc** (`GET`/`HEAD`/`OPTIONS`) → thanh progress mảnh trên đỉnh trang, KHÔNG chặn thao tác.
 *   Ô tìm kiếm có debounce 300–500ms nên gõ phím là bắn `GET` liên tục; chặn ở đây là không dùng được.
 * - **ghi** (`POST`/`PUT`/`PATCH`/`DELETE`) → overlay chặn toàn trang, để người dùng không bấm Lưu
 *   hai lần hay bỏ đi giữa chừng khi bản ghi chưa commit.
 *
 * **Vì sao không dùng `LoadingService` của `@cdtnn-core/ui`** (dù `app-interceptor.ts` đang bơm vào
 * nó): service đó giữ một `Map<id, LoadingItem>` và `setLoading({isLoading:false})` chỉ ghi đè giá
 * trị chứ **không xoá key**. Map phình theo tổng số request từ lúc tải trang, còn `isAppLoading()`
 * thì `Array.from(map.values()).some(...)` lại toàn bộ map mỗi lần có thay đổi. Ở đây chỉ cần biết
 * "còn cái nào đang chạy không", nên 2 bộ đếm là đủ và không rò rỉ.
 *
 * Bộ đếm chứ không phải cờ boolean: nhiều request chạy song song (màn danh sách gọi list + đếm +
 * nạp dropdown một lượt), cái xong trước không được phép tắt loading của cái còn lại.
 */
@Injectable({ providedIn: 'root' })
export class GlobalLoadingService {
  private readonly readCount = signal(0);
  private readonly writeCount = signal(0);

  /** Có ít nhất một request đọc đang bay. */
  readonly isReading = computed(() => this.readCount() > 0);

  /** Có ít nhất một request ghi đang bay. */
  readonly isWriting = computed(() => this.writeCount() > 0);

  start(isWrite: boolean): void {
    const counter = isWrite ? this.writeCount : this.readCount;
    counter.update((n) => n + 1);
  }

  stop(isWrite: boolean): void {
    const counter = isWrite ? this.writeCount : this.readCount;
    // Chặn sàn ở 0: `finalize` có thể chạy nhiều hơn một lần cho cùng một request nếu stream bị
    // resubscribe (retry của `handleRefreshToken`). Để âm thì `> 0` sai và loading không bao giờ hiện lại.
    counter.update((n) => (n > 0 ? n - 1 : 0));
  }
}
