import { Injectable } from '@angular/core';
import { BinCardListStore } from './bin-card-list.store';
import type { BinCardRecord } from '../dto/bin-card.dto';

/** State màn Thẻ kho — lớp nền danh sách/phân trang/chọn dòng/viewMode là đủ. */
@Injectable()
export class BinCardStore extends BinCardListStore<BinCardRecord> {}
