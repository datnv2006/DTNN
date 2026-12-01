import type { Provider } from '@angular/core';
import type { Route, Routes } from '@angular/router';
import type { StorageFlow } from './shared/dto/storage-common.dto';
import { GoodsCategoryOptionService } from './shared/services/goods-category-option.service';
import { BinCardFacade } from './bin-card/bin-card.facade';
import { BinCardOptionService } from './bin-card/services/bin-card-option.service';
import { BinCardService } from './bin-card/services/bin-card.service';
import { BinCardStore } from './bin-card/store/bin-card.store';
import { StockCardOptionService } from './stock-card/services/stock-card-option.service';
import { StockCardService } from './stock-card/services/stock-card.service';
import { StockCardFacade } from './stock-card/stock-card.facade';
import { StockCardStore } from './stock-card/store/stock-card.store';

/**
 * Route nhóm **Lưu kho** (menu Quản lý nhập hàng › Lưu kho) — khớp thư mục prototype
 * `Business/modules/nhap-hang-du-tru-quoc-gia/Luu-kho/`.
 *
 * Store/Facade/Service khai ở `providers` của từng route nên chỉ sống khi màn đang mở (cùng cách
 * `quality.routes.ts`).
 */
const STOCK_CARD_PROVIDERS: Provider[] = [
  StockCardService,
  StockCardStore,
  StockCardFacade,
  StockCardOptionService,
  GoodsCategoryOptionService,
];

/** Key màn Thẻ kiểm kê đặt ở `data.flow` — component đọc rồi lọc Loại hàng / đặt tiêu đề theo key; bỏ `flow` ⇒ hiện mọi Loại hàng. */
const STOCK_CARD_ROUTE = (path: string, flow?: StorageFlow): Route => ({
  path,
  data: flow ? { flow } : {},
  loadComponent: () =>
    import('./stock-card/pages/stock-card-list/stock-card-list.component').then((m) => m.StockCardListComponent),
  providers: STOCK_CARD_PROVIDERS,
});

/** Như `STOCK_CARD_ROUTE`: key màn đặt ở `data.flow`; bỏ `flow` ⇒ màn hiện mọi Loại hàng đang hoạt động. */
const BIN_CARD_ROUTE = (path: string, flow?: StorageFlow): Route => ({
  path,
  data: flow ? { flow } : {},
  loadComponent: () =>
    import('./bin-card/pages/bin-card-list/bin-card-list.component').then((m) => m.BinCardListComponent),
  providers: [BinCardService, BinCardStore, BinCardFacade, BinCardOptionService, GoodsCategoryOptionService],
});

export const STORAGE_ROUTES: Routes = [
  // Thẻ kiểm kê (id menu `lk-the-kk`) — MỘT màn, khung LOẠI HÀNG đầu trang (Lương thực · Muối · Vật tư) như prototype
  // `The-kiem-ke-luong-thuc` / `The-kiem-ke-vat-tu`. Menu `NHAP_THE_KIEM_KE` đã trỏ về đây (`/storage/the-kiem-ke`).
  STOCK_CARD_ROUTE('the-kiem-ke'),
  // 2 route theo luồng — giữ để link cũ vẫn vào được, mỗi màn chỉ hiện loại hàng của luồng đó
  STOCK_CARD_ROUTE('the-kiem-ke-luong-thuc', 'BULK'),
  STOCK_CARD_ROUTE('the-kiem-ke-vat-tu', 'EQUIPMENT'),
  // Thẻ kho (id menu `lk-the-nk`) — MỘT màn, tab ngang Loại hàng (Lương thực · Muối · Vật tư) như khung LOẠI HÀNG
  // của prototype `The-nhap-kho-luong-thuc` / `The-nhap-kho-vat-tu`. Menu `NHAP_THE_KHO` trỏ về đây.
  BIN_CARD_ROUTE('the-kho'),
  // 2 route theo luồng — giữ để link cũ vẫn vào được, mỗi màn chỉ hiện tab của luồng đó
  BIN_CARD_ROUTE('the-kho-luong-thuc', 'BULK'),
  BIN_CARD_ROUTE('the-kho-vat-tu', 'EQUIPMENT'),
];
