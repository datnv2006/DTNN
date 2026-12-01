import { computed, Injectable, signal } from '@angular/core';
import { QualityListStore } from '../../../quality/shared/store/quality-list.store';
import type {
  PreservationDiarySearchCriteria,
  PreservationDocHistory,
  PreservationLotRecord,
} from '../dto/preservation-diary.dto';

@Injectable()
export class PreservationDiaryStore extends QualityListStore<PreservationLotRecord> {
  private readonly historyList = signal<PreservationDocHistory[]>([]);
  private readonly historyLoading = signal<boolean>(false);
  private readonly selectedLotRecord = signal<PreservationLotRecord | null>(null);
  private readonly currentCriteria = signal<PreservationDiarySearchCriteria>({});

  getHistoryList = computed(() => this.historyList());
  getHistoryLoading = computed(() => this.historyLoading());
  getSelectedLotRecord = computed(() => this.selectedLotRecord());
  getCurrentCriteria = computed(() => this.currentCriteria());

  setHistoryList(docs: PreservationDocHistory[]): void {
    this.historyList.set(docs);
  }

  setHistoryLoading(loading: boolean): void {
    this.historyLoading.set(loading);
  }

  setSelectedLotRecord(lot: PreservationLotRecord | null): void {
    this.selectedLotRecord.set(lot);
  }

  setCurrentCriteria(criteria: PreservationDiarySearchCriteria): void {
    this.currentCriteria.set(criteria);
  }

  override reset(): void {
    super.reset();
    this.historyList.set([]);
    this.historyLoading.set(false);
    this.selectedLotRecord.set(null);
    this.currentCriteria.set({});
  }
}
