import { Routes } from '@angular/router';
import { ApDomainFacade } from './ap-domain.facade';
import { ApDomainStore } from './store/ap-domain.store';
import { ApDomainService } from './services/ap-domain.service';

export const AP_DOMAIN_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/ap-domain-list/ap-domain-list.component').then((m) => m.ApDomainListComponent),
    providers: [ApDomainStore, ApDomainFacade, ApDomainService],
  },
];
