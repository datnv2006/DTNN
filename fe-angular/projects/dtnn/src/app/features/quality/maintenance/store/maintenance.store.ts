import { Injectable, computed, signal } from '@angular/core';
import { QualityListStore } from '../../shared/store/quality-list.store';
import type { MaintenanceRecord } from '../dto/maintenance.dto';

/**
 * State màn Quản lý bảo hành bảo dưỡng.
 *
 * Thêm `serviceLogs` so với lớp nền: panel "Lịch sử bảo hành / sửa chữa" bung inline dưới bảng,
 * nạp riêng bằng `GET /{id}/service-logs` chứ không đi kèm bản ghi danh sách.
 */
@Injectable()
export class MaintenanceStore extends QualityListStore<MaintenanceRecord> {
  private readonly serviceLogs = signal<MaintenanceRecord[]>([]);
  private readonly serviceLogsLoading = signal(false);

  getServiceLogs = computed(() => this.serviceLogs());
  getServiceLogsLoading = computed(() => this.serviceLogsLoading());

  setServiceLogs(rows: MaintenanceRecord[]): void {
    this.serviceLogs.set(rows);
  }

  setServiceLogsLoading(loading: boolean): void {
    this.serviceLogsLoading.set(loading);
  }

  override reset(): void {
    super.reset();
    this.serviceLogs.set([]);
    this.serviceLogsLoading.set(false);
  }
}
