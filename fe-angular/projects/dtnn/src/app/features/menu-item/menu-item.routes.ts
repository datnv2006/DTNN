import type { Routes } from '@angular/router';
import { MenuItemFacade } from './menu-item.facade';
import { MenuItemService } from './services/menu-item.service';
import { MenuItemStore } from './store/menu-item.store';

export const MENU_ITEM_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/menu-item-list/menu-item-list.component').then((m) => m.MenuItemListComponent),
    providers: [MenuItemStore, MenuItemFacade, MenuItemService],
  },
];
