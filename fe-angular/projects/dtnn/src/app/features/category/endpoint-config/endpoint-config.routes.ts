import type { Routes } from '@angular/router';
import { EndpointConfigFacade } from './endpoint-config.facade';
import { EndpointConfigService } from './services/endpoint-config.service';
import { EndpointConfigStore } from './store/endpoint-config.store';

export const ENDPOINT_CONFIG_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/endpoint-config-list/endpoint-config-list.component').then((m) => m.EndpointConfigListComponent),
    providers: [EndpointConfigStore, EndpointConfigFacade, EndpointConfigService],
  },
];
