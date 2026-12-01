import { Injectable } from '@angular/core';
import { StockCardListStore } from './stock-card-list.store';
import type { StockCardRecord } from '../dto/stock-card.dto';

/**
 * State màn Thẻ kiểm kê — lớp nền danh sách/phân trang/chọn dòng/viewMode là đủ; lưới chi tiết nằm
 * trong trang chi tiết.
 */
@Injectable()
export class StockCardStore extends StockCardListStore<StockCardRecord> {}
