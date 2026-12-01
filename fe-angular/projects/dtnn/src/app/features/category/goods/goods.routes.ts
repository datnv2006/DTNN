import { Routes } from '@angular/router';
import { GoodsStore } from './store/goods.store';
import { GoodsService } from './services/goods.service';
import { GoodsFacade } from './goods.facade';

export const GOODS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/goods-detail/goods-detail.component').then(
        (m) => m.GoodsDetailComponent
      ),

    providers: [
      GoodsStore,
      GoodsFacade,
      GoodsService,
    ],
  },
];