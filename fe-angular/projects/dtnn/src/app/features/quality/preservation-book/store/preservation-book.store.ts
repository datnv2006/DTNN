import { Injectable, computed, signal } from '@angular/core';
import { QualityListStore } from '../../shared/store/quality-list.store';
import type { PreservationCluster } from '../constants/preservation-book.const';
import type { PreservationBook, PreservationLog } from '../dto/preservation-book.dto';

/**
 * State màn Sổ theo dõi bảo quản.
 *
 * Thêm `logs` so với lớp nền: nhật ký bảo quản bung INLINE dưới bảng sổ (đúng như
 * `#sotdInlineDetail` của prototype) và nạp riêng bằng `GET /{id}/logs`.
 */
@Injectable()
export class PreservationBookStore extends QualityListStore<PreservationBook> {
  private readonly logs = signal<PreservationLog[]>([]);
  private readonly logsLoading = signal(false);

  /** Cụm "Loại hàng" đang chọn trên màn danh sách (= cụm của sổ đang mở) — mặc định Lương thực như thanh chọn cụm. */
  private readonly cluster = signal<PreservationCluster>('LUONG_THUC');

  getLogs = computed(() => this.logs());
  getLogsLoading = computed(() => this.logsLoading());
  getCluster = computed(() => this.cluster());

  setCluster(cluster: PreservationCluster): void {
    this.cluster.set(cluster);
  }

  setLogs(rows: PreservationLog[]): void {
    this.logs.set(rows);
  }

  setLogsLoading(loading: boolean): void {
    this.logsLoading.set(loading);
  }

  override reset(): void {
    super.reset();
    this.logs.set([]);
    this.logsLoading.set(false);
  }
}
