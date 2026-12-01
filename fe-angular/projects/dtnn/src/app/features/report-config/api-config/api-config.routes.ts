import { Routes } from '@angular/router';
import { ApiConfigFacade } from './api-config.facade';
import { ApiConfigService } from './services/api-config.service';
import { ApiConfigStore } from './store/api-config.store';

export const API_CONFIG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/api-config-list/api-config-list.component').then((m) => m.ApiConfigListComponent),
    providers: [ApiConfigStore, ApiConfigFacade, ApiConfigService],
  },
];
