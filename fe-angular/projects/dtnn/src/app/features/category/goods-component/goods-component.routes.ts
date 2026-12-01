import { Routes } from '@angular/router';
import { GoodsComponentFacade } from './goods-component.facade';
import { GoodsComponentService } from './services/goods-component.service';
import { GoodsComponentStore } from './store/goods-component.store';

export const GOODS_COMPONENT_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/goods-component-list/goods-component-list.component').then((c) => c.GoodsComponentListComponent),
    providers: [GoodsComponentStore, GoodsComponentFacade, GoodsComponentService],
  },
];
