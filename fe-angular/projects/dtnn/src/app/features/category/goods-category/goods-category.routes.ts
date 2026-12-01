import { Routes } from '@angular/router';
import { GoodsCategoryFacade } from './goods-category.facade';
import { GoodsCategoryService } from './services/goods-category.service';
import { GoodsCategoryStore } from './store/goods-category.store';

export const GOODS_CATEGORY_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/goods-category-list/goods-category-list.component').then((m) => m.GoodsCategoryListComponent),
    providers: [GoodsCategoryStore, GoodsCategoryFacade, GoodsCategoryService],
  },
];
