import { Routes } from '@angular/router';
import { GoodsAttributeFacade } from './goods-attribute.facade';
import { GoodsAttributeService } from './services/goods-attribute.service';
import { GoodsAttributeStore } from './store/goods-attribute.store';

export const GOODS_ATTRIBUTE_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/goods-attribute-list/goods-attribute-list.component').then((m) => m.GoodsAttributeListComponent),
    providers: [GoodsAttributeStore, GoodsAttributeFacade, GoodsAttributeService],
  },
];
